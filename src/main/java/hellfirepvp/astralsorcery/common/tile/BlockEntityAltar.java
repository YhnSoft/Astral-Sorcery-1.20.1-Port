package hellfirepvp.astralsorcery.common.tile;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.advancement.AstralAdvancementTriggers;
import hellfirepvp.astralsorcery.common.data.config.CommonConfig;
import hellfirepvp.astralsorcery.common.block.tile.BlockAltar;
import hellfirepvp.astralsorcery.common.constellation.world.CelestialHandler;
import hellfirepvp.astralsorcery.common.container.ContainerAltarAttunement;
import hellfirepvp.astralsorcery.common.container.ContainerAltarConstellation;
import hellfirepvp.astralsorcery.common.container.ContainerAltarDiscovery;
import hellfirepvp.astralsorcery.common.container.ContainerAltarRadiance;
import hellfirepvp.astralsorcery.common.crafting.recipe.SimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.network.PacketChannel;
import hellfirepvp.astralsorcery.common.network.play.server.PktParticleEvent;
import hellfirepvp.astralsorcery.common.network.play.server.PktPlayEffect;
import hellfirepvp.astralsorcery.common.crafting.recipe.altar.AltarUpgradeRecipe;
import hellfirepvp.astralsorcery.common.lib.BlockEntityTypesAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.StructuresAS;
import hellfirepvp.astralsorcery.common.lib.structure.PatternBlockArray;
import hellfirepvp.astralsorcery.common.starlight.IStarlightReceiver;
import hellfirepvp.astralsorcery.common.starlight.StarlightNetworkHelper;
import hellfirepvp.astralsorcery.common.tile.base.BlockEntityTick;
import hellfirepvp.astralsorcery.client.util.sound.PositionedLoopSound;
import hellfirepvp.astralsorcery.common.lib.SoundsAS;
import hellfirepvp.astralsorcery.client.crafting.effect.altar.AltarRecipeEffect;
import hellfirepvp.astralsorcery.client.crafting.effect.altar.AltarRecipeEffects;
import hellfirepvp.astralsorcery.client.util.sound.ClientSoundHelper;
import hellfirepvp.astralsorcery.common.crafting.recipe.ActiveSimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.util.tile.TileInventory;
import hellfirepvp.astralsorcery.common.util.world.SkyCollectionHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Block entity for the Starlight Crafting Altar.
 * The core crafting machine of Astral Sorcery.
 * Handles inventory, starlight accumulation, and recipe processing.
 *
 * <p>The altar has 4 tiers, each unlocking more recipe slots and capabilities:
 * <ul>
 *   <li>Discovery: 3x3 grid (9 slots), 1000 SL capacity</li>
 *   <li>Attunement: 5x5 cross pattern (13 slots), 2000 SL capacity</li>
 *   <li>Constellation: 5x5 full grid (21 slots), 4000 SL capacity</li>
 *   <li>Radiance: 5x5 + outer relays (25 slots + 4 relay), 8000 SL capacity</li>
 * </ul></p>
 *
 * <p>Implements {@link IStarlightReceiver} to accept starlight from the
 * transmission network (collector crystals → lenses → altar).</p>
 *
 * <p>1.16 -> 1.20 changes:
 * TileEntity -> BlockEntity, tick via BlockEntityTicker,
 * CapabilityItemHandler -> ForgeCapabilities.ITEM_HANDLER,
 * Container/Menu system for player interaction</p>
 */
public class BlockEntityAltar extends BlockEntityTick implements IStarlightReceiver, MenuProvider {

    private static final int MAX_SLOTS = 25;

    /** How often to scan for recipes when idle (ticks). */
    private static final int RECIPE_SCAN_INTERVAL = 20;

    @Nonnull
    private final TileInventory inventory;
    private final LazyOptional<IItemHandler> itemCap;

    private double storedStarlight = 0;
    private double starlightCapacity = 1000;
    private int recipeTick = 0;
    private float skyFieldStrength = -1;

    private boolean isCrafting = false;
    private boolean registeredInNetwork = false;

    @Nullable
    private ResourceLocation receivedConstellation = null;

    @Nullable
    private SimpleAltarRecipe activeRecipe = null;

    @Nullable
    private ResourceLocation activeRecipeId = null;

    // Client-side sound instances typed as Object to avoid server-side class loading.
    // NOT @OnlyIn: dist-cleaner strips @OnlyIn instance fields but not their constructor
    // initializers, causing NoSuchFieldError on the dedicated server.
    private Object clientCraftSound;
    private Object clientWaitSound;

    // Tracks whether we were crafting last tick, to detect the finish transition.
    private boolean clientWasCrafting = false;

    public BlockEntityAltar(@Nonnull BlockPos pos, @Nonnull BlockState state) {
        super(BlockEntityTypesAS.ALTAR.get(), pos, state);
        this.inventory = new TileInventory(this, () -> MAX_SLOTS);
        this.itemCap = LazyOptional.of(() -> inventory);
    }

    @Override
    protected void onFirstTick() {
        super.onFirstTick();
        updateCapacityFromTier();
        if (!isClientSide() && !registeredInNetwork) {
            StarlightNetworkHelper.registerReceiver(getLevel(), getBlockPos(), this);
            registeredInNetwork = true;
            // Auto-link any collector crystals above and within range
            hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler handler =
                    StarlightNetworkHelper.getHandler(getLevel());
            if (handler != null) {
                handler.attemptAutoLinkTo(getBlockPos());
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (isClientSide()) {
            doCraftSound();
            doClientCraftEffects();
            return;
        }

        Level level = getLevel();
        if (level == null) return;

        // Server-side crafting logic:
        if (isCrafting) {
            if (activeRecipe == null) {
                // Post-world-load: resolve the recipe from its ID
                resolveActiveRecipe(level);
            }
            if (activeRecipe != null) {
                tickCrafting(level);
            }
        } else if (getTicksExisted() % RECIPE_SCAN_INTERVAL == 0) {
            // Periodically scan for matching recipes when idle
            tryFindRecipe(level);
        }

        if (getTicksExisted() % 20 == 0 && level instanceof ServerLevel serverLevel) {
            gatherSkyStarlight(serverLevel);
        }
    }

    private void gatherSkyStarlight(@Nonnull ServerLevel level) {
        double previous = storedStarlight;
        float distribution = CelestialHandler.getStarlightDistributionFactor(level);
        if (doesSeeSky() && distribution > 0) {
            if (skyFieldStrength < 0) {
                skyFieldStrength = Mth.sqrt(SkyCollectionHelper.getSkyNoiseDistribution(level, worldPosition));
            }
            int tier = getAltarType().ordinal() + 1;
            float height = Mth.clamp((float) Math.pow(Math.max(0, worldPosition.getY()) / 7.0, 1.5) / 65.0F, 0F, 1F);
            double collected = (60 * height + 65 * skyFieldStrength) * tier * distribution;
            setStoredStarlight(storedStarlight + collected);
        } else if (!isCrafting) {
            setStoredStarlight(storedStarlight - 10);
        }
        if (storedStarlight != previous) {
            setChanged();
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void doCraftSound() {
        if (ClientSoundHelper.getSoundVolume(SoundSource.BLOCKS) <= 0) {
            clientCraftSound = null;
            clientWaitSound = null;
            return;
        }
        if (isCrafting) {
            Vec3 center = Vec3.atCenterOf(worldPosition);
            if (clientCraftSound == null || ((PositionedLoopSound) clientCraftSound).hasStoppedPlaying()) {
                net.minecraft.sounds.SoundEvent loopSound = switch (getAltarType()) {
                    case ATTUNEMENT -> SoundsAS.ALTAR_CRAFT_LOOP_T2.get();
                    case CONSTELLATION -> SoundsAS.ALTAR_CRAFT_LOOP_T3.get();
                    case RADIANCE -> SoundsAS.ALTAR_CRAFT_LOOP_T4.get();
                    default -> SoundsAS.ALTAR_CRAFT_LOOP_T1.get();
                };
                clientCraftSound = ClientSoundHelper.playSoundLoopFadeInClient(
                        loopSound, SoundSource.BLOCKS, center, 0.6F, 1F, false,
                        s -> isRemoved() || ClientSoundHelper.getSoundVolume(SoundSource.BLOCKS) <= 0 || !isCrafting)
                        .setFadeInTicks(40).setFadeOutTicks(20);
            }
            if (getAltarType() == BlockAltar.AltarType.RADIANCE
                    && (clientWaitSound == null || ((PositionedLoopSound) clientWaitSound).hasStoppedPlaying())) {
                clientWaitSound = ClientSoundHelper.playSoundLoopFadeInClient(
                        SoundsAS.ALTAR_CRAFT_LOOP_T4_WAITING.get(), SoundSource.BLOCKS, center, 0.7F, 1F, false,
                        s -> isRemoved() || ClientSoundHelper.getSoundVolume(SoundSource.BLOCKS) <= 0 || !isCrafting)
                        .setFadeInTicks(30).setFadeOutTicks(10);
            }
        } else {
            clientCraftSound = null;
            clientWaitSound = null;
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void doClientCraftEffects() {
        AltarRecipeEffect effect = AltarRecipeEffects.getDefaultEffect(getAltarType());
        if (effect == null) return;

        if (isCrafting) {
            effect.onTick(this, ActiveSimpleAltarRecipe.CraftState.ACTIVE);
            clientWasCrafting = true;
        } else if (clientWasCrafting) {
            // Transition: crafting just finished (or aborted)
            effect.onCraftingFinish(this, false);
            clientWasCrafting = false;
        }
    }

    private void tickCrafting(@Nonnull Level level) {
        SimpleAltarRecipe recipe = activeRecipe;
        if (recipe == null || !matchesStructure(level) || !recipe.matches(inventory.toContainer(), level)) {
            abortCrafting();
            return;
        }
        if (hasCraftingStarlight(recipe)) {
            recipeTick++;
            setChanged();
            int tierDifference = getAltarType().ordinal() - recipe.getAltarType().ordinal();
            int duration = Math.max(1, recipe.getCraftDuration() / (1 << Math.max(0, tierDifference)));
            if (recipeTick >= duration) {
                if (findRelayInputs(level, recipe) == null) {
                    recipeTick = duration - 1;
                    return;
                }
                completeCrafting(level);
            }
        }
    }

    private void tryFindRecipe(@Nonnull Level level) {
        if (isCrafting || !matchesStructure(level)) {
            return;
        }
        BlockAltar.AltarType currentTier = getAltarType();
        Container contents = inventory.toContainer();
        for (SimpleAltarRecipe recipe : level.getRecipeManager().getAllRecipesFor(RecipeTypesAS.ALTAR.get())) {
            if (currentTier.isAtLeast(recipe.getAltarType())
                    && hasCraftingStarlight(recipe)
                    && recipe.matches(contents, level)) {
                startCraftingRecipe(recipe);
                return;
            }
        }
    }

    private boolean hasCraftingStarlight(SimpleAltarRecipe recipe) {
        ResourceLocation focus = recipe.getFocusConstellation();
        return storedStarlight >= recipe.getStarlightRequired()
                && (focus == null || focus.equals(receivedConstellation));
    }

    private boolean matchesStructure(Level level) {
        PatternBlockArray structure = switch (getAltarType()) {
            case DISCOVERY -> StructuresAS.getAltarDiscovery();
            case ATTUNEMENT -> StructuresAS.getAltarAttunement();
            case CONSTELLATION -> StructuresAS.getAltarConstellation();
            case RADIANCE -> StructuresAS.getAltarRadiance();
        };
        return structure.matches(level, worldPosition);
    }

    /**
     * Begins crafting the given recipe.
     */
    private void startCraftingRecipe(@Nonnull SimpleAltarRecipe recipe) {
        this.activeRecipe = recipe;
        this.activeRecipeId = recipe.getId();
        this.isCrafting = true;
        this.recipeTick = 0;
        markForUpdate();
        AstralSorcery.log.debug("Altar started crafting {} at {}",
                recipe.getId(), worldPosition.toShortString());
    }

    /**
     * Completes the active recipe: consumes inputs, produces output.
     */
    private void completeCrafting(@Nonnull Level level) {
        SimpleAltarRecipe recipe = activeRecipe;
        if (recipe == null) return;

        List<BlockEntitySpectralRelay> relays = findRelayInputs(level, recipe);
        if (relays == null) return;

        // Compute outputs BEFORE consuming inputs so subclasses can read ingredient stacks
        List<ItemStack> results = recipe.getOutputs(this);

        for (BlockEntitySpectralRelay relay : relays) {
            relay.getInventory().extractItem(0, 1, false);
        }

        // Consume inputs: one item from each non-empty slot
        int slotCount = recipe.getExpectedSlotCount();
        for (int i = 0; i < slotCount; i++) {
            ItemStack slot = inventory.getStackInSlot(i);
            if (!slot.isEmpty()) {
                // Handle container items (buckets, etc.)
                ItemStack containerItem = slot.getCraftingRemainingItem();
                inventory.extractItem(i, 1, false);
                if (!containerItem.isEmpty()) {
                    inventory.insertItem(i, containerItem, false);
                }
            }
        }

        // Spawn all output items above the altar
        for (ItemStack result : results) {
            spawnCraftResult(result);
        }

        // Capture before clearing for advancement trigger
        SimpleAltarRecipe completedRecipe = this.activeRecipe;
        ItemStack primaryOutput = results.isEmpty() ? ItemStack.EMPTY : results.get(0);

        // Upgrade recipe post-completion hook (block state change + tier grant)
        boolean wasUpgrade = false;
        if (completedRecipe instanceof AltarUpgradeRecipe upgradeRecipe) {
            wasUpgrade = true;
            upgradeRecipe.onRecipeCompletion(this);
            // setBlockState() was called synchronously inside onRecipeCompletion → update cached capacity
            updateCapacityFromTier();
        }

        // Reset state
        this.activeRecipe = null;
        this.activeRecipeId = null;
        this.isCrafting = false;
        this.recipeTick = 0;
        markForUpdate();

        AstralSorcery.log.debug("Altar craft complete at {}: produced {} item type(s)",
                worldPosition.toShortString(), results.size());

        Player nearest = level.getNearestPlayer(
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                16.0, null);
        if (nearest instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (completedRecipe != null) {
                AstralAdvancementTriggers.ALTAR_CRAFT.trigger(sp, completedRecipe, primaryOutput);
            }
            if (wasUpgrade) {
                AstralAdvancementTriggers.ALTAR_UPGRADE.trigger(sp);
            }
            // Grant BASIC_CRAFT progression on any altar craft (upgrade recipes grant their own tiers)
            if (!wasUpgrade) {
                hellfirepvp.astralsorcery.common.data.research.ResearchManager
                        .informCraftedAltar(sp, hellfirepvp.astralsorcery.common.block.tile.BlockAltar.AltarType.DISCOVERY);
            }
        }

        PacketChannel.sendToAllTracking(
                new PktParticleEvent(PktParticleEvent.ALTAR_CRAFT, worldPosition),
                (net.minecraft.server.level.ServerLevel) level, worldPosition);
        PacketChannel.sendToAllTracking(
                new PktPlayEffect(PktPlayEffect.EffectType.ALTAR_CRAFT_COMPLETE, worldPosition),
                (net.minecraft.server.level.ServerLevel) level, worldPosition);
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.BLOCKS, 1.0F, 0.8F + level.random.nextFloat() * 0.2F);
    }

    @Nullable
    private List<BlockEntitySpectralRelay> findRelayInputs(Level level, SimpleAltarRecipe recipe) {
        List<Ingredient> required = recipe.getRelayInputs();
        if (required.isEmpty()) return List.of();

        List<BlockEntitySpectralRelay> available = new ArrayList<>();
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (x == 0 && z == 0) continue;
                BlockPos pos = worldPosition.offset(x, 0, z);
                if (level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) instanceof BlockEntitySpectralRelay relay
                        && !relay.getInventory().getStackInSlot(0).isEmpty()) {
                    available.add(relay);
                }
            }
        }
        available.sort(Comparator.comparing(BlockEntitySpectralRelay::getBlockPos));
        List<BlockEntitySpectralRelay> assigned = new ArrayList<>();
        return assignRelayInputs(required, available, assigned, 0) ? assigned : null;
    }

    private boolean assignRelayInputs(List<Ingredient> required,
                                      List<BlockEntitySpectralRelay> available,
                                      List<BlockEntitySpectralRelay> assigned, int index) {
        if (index == required.size()) return true;
        for (BlockEntitySpectralRelay relay : available) {
            if (!assigned.contains(relay)
                    && required.get(index).test(relay.getInventory().getStackInSlot(0))) {
                assigned.add(relay);
                if (assignRelayInputs(required, available, assigned, index + 1)) return true;
                assigned.remove(assigned.size() - 1);
            }
        }
        return false;
    }

    /**
     * Spawns the crafted result as an item entity above the altar.
     */
    private void spawnCraftResult(@Nonnull ItemStack result) {
        Level level = getLevel();
        if (level == null || result.isEmpty()) return;

        net.minecraft.world.entity.item.ItemEntity itemEntity =
                new net.minecraft.world.entity.item.ItemEntity(
                        level,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 1.5,
                        worldPosition.getZ() + 0.5,
                        result);
        itemEntity.setDeltaMovement(0, 0.1, 0);
        itemEntity.setPickUpDelay(20); // Brief delay before pickup
        level.addFreshEntity(itemEntity);
    }

    // ========================================================================
    // IStarlightReceiver implementation
    // ========================================================================

    @Override
    public void receiveStarlight(double amount, @Nullable ResourceLocation constellation) {
        if (amount > 0) {
            setStoredStarlight(storedStarlight + amount);
            this.receivedConstellation = constellation;
            setChanged();
        }
    }

    @Override
    public double getMaxStarlightInput() {
        // Accept up to 10% of capacity per tick
        return starlightCapacity * 0.1;
    }

    @Nullable
    @Override
    public Level getReceiverLevel() {
        return getLevel();
    }

    @Nonnull
    @Override
    public BlockPos getLocationPos() {
        return getBlockPos();
    }

    // ========================================================================
    // Public API
    // ========================================================================

    @Nonnull
    public BlockAltar.AltarType getAltarType() {
        return getBlockState().getValue(BlockAltar.ALTAR_TYPE);
    }

    @Nonnull
    public TileInventory getInventory() {
        return inventory;
    }

    public double getStoredStarlight() {
        return storedStarlight;
    }

    public void setStoredStarlight(double starlight) {
        this.storedStarlight = Math.max(0, Math.min(starlightCapacity, starlight));
    }

    /**
     * Get stored starlight as a float, for use by renderers.
     */
    public float getStarlightStored() {
        return (float) storedStarlight;
    }

    /**
     * Get the starlight capacity for the current altar tier, for use by renderers.
     */
    public float getStarlightCapacity() {
        return (float) starlightCapacity;
    }

    /**
     * Get the fill percentage [0, 1] of stored starlight.
     */
    public float getStarlightPercentage() {
        return starlightCapacity > 0 ? (float) (storedStarlight / starlightCapacity) : 0;
    }

    public int getRecipeTick() {
        return recipeTick;
    }

    public boolean isCrafting() {
        return isCrafting;
    }

    /**
     * Called client-side by ContainerData sync to update dynamic display fields
     * while the GUI is open. Uses the same indices as ContainerAltarBase.DATA_*.
     */
    public void syncFromContainerData(int index, int value) {
        switch (index) {
            case 0 -> this.storedStarlight = value;
            case 1 -> this.starlightCapacity = value;
            case 2 -> this.isCrafting = value != 0;
            case 3 -> this.recipeTick = value;
            default -> {}
        }
    }

    /**
     * Start the crafting process externally (e.g., from a GUI interaction).
     * Typically called after the player places ingredients and the altar
     * auto-detects a recipe match, but can be triggered manually.
     */
    public void startCrafting() {
        Level level = getLevel();
        if (level != null && !level.isClientSide()) {
            tryFindRecipe(level);
        }
    }

    /**
     * Abort the current crafting process (e.g., structure broken, items removed).
     */
    public void abortCrafting() {
        this.isCrafting = false;
        this.recipeTick = 0;
        this.activeRecipe = null;
        this.activeRecipeId = null;
        markForUpdate();
    }

    /**
     * Get the maximum number of active crafting slots for the current tier.
     */
    public int getActiveSlotCount() {
        return switch (getAltarType()) {
            case DISCOVERY -> 9;
            case ATTUNEMENT -> 13;
            case CONSTELLATION -> 21;
            case RADIANCE -> 25;
        };
    }

    /**
     * Gets the constellation of the starlight currently being received (for VFX).
     */
    @Nullable
    public ResourceLocation getReceivedConstellation() {
        return receivedConstellation;
    }

    // ========================================================================
    // MenuProvider implementation
    // ========================================================================

    @Nonnull
    @Override
    public Component getDisplayName() {
        return Component.translatable("block.astralsorcery.altar");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, @Nonnull Inventory playerInv,
                                            @Nonnull Player player) {
        return switch (getAltarType()) {
            case DISCOVERY -> new ContainerAltarDiscovery(containerId, playerInv, this);
            case ATTUNEMENT -> new ContainerAltarAttunement(containerId, playerInv, this);
            case CONSTELLATION -> new ContainerAltarConstellation(containerId, playerInv, this);
            case RADIANCE -> new ContainerAltarRadiance(containerId, playerInv, this);
        };
    }

    /**
     * Updates the internal capacity based on the altar tier.
     * Called on first tick and when the block state changes.
     */
    private void updateCapacityFromTier() {
        CommonConfig cfg = CommonConfig.CONFIG;
        this.starlightCapacity = switch (getAltarType()) {
            case DISCOVERY     -> cfg.altarStarlightDiscovery.get();
            case ATTUNEMENT    -> cfg.altarStarlightAttunement.get();
            case CONSTELLATION -> cfg.altarStarlightConstellation.get();
            case RADIANCE      -> cfg.altarStarlightRadiance.get();
        };
    }

    // ========================================================================
    // Capabilities
    // ========================================================================

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
    }

    // ========================================================================
    // Lifecycle
    // ========================================================================

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (!isClientSide()) {
            hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler handler =
                    StarlightNetworkHelper.getHandler(getLevel());
            if (handler != null) {
                handler.removeAutoLinkTo(getBlockPos());
            }
            StarlightNetworkHelper.removeNode(getLevel(), getBlockPos());
        }
    }

    // ========================================================================
    // NBT serialization
    // ========================================================================

    @Override
    public void readCustomNBT(@Nonnull CompoundTag compound) {
        super.readCustomNBT(compound);
        this.inventory.deserialize(compound.getCompound("inventory"));
        this.storedStarlight = compound.getDouble("storedStarlight");
        this.starlightCapacity = compound.contains("starlightCapacity")
                ? compound.getDouble("starlightCapacity") : 1000.0;
        this.isCrafting = compound.getBoolean("isCrafting");
        this.recipeTick = compound.getInt("recipeTick");
        if (compound.contains("receivedConstellation")) {
            this.receivedConstellation = ResourceLocation.tryParse(
                    compound.getString("receivedConstellation"));
        } else {
            this.receivedConstellation = null;
        }
        if (compound.contains("activeRecipeId")) {
            this.activeRecipeId = ResourceLocation.tryParse(compound.getString("activeRecipeId"));
            this.activeRecipe = null;
        } else {
            this.activeRecipeId = null;
            this.activeRecipe = null;
        }
    }

    @Override
    public void writeCustomNBT(@Nonnull CompoundTag compound) {
        super.writeCustomNBT(compound);
        compound.put("inventory", this.inventory.serializeNBT());
        compound.putDouble("storedStarlight", storedStarlight);
        compound.putDouble("starlightCapacity", starlightCapacity);
        compound.putBoolean("isCrafting", isCrafting);
        compound.putInt("recipeTick", recipeTick);
        ResourceLocation rc = receivedConstellation;
        if (rc != null) {
            compound.putString("receivedConstellation", rc.toString());
        }
        ResourceLocation ari = activeRecipeId;
        if (ari != null) {
            compound.putString("activeRecipeId", ari.toString());
        }
    }

    /**
     * Resolves the active recipe from its ID after world load.
     * Called lazily on first tick when isCrafting is true but activeRecipe is null.
     */
    private void resolveActiveRecipe(@Nonnull Level level) {
        ResourceLocation recipeId = activeRecipeId;
        if (recipeId == null) {
            abortCrafting();
            return;
        }

        if (level.getRecipeManager().byKey(recipeId).orElse(null) instanceof SimpleAltarRecipe recipe
                && getAltarType().isAtLeast(recipe.getAltarType())) {
            this.activeRecipe = recipe;
        } else {
            AstralSorcery.log.warn("Altar at {} could not resolve recipe {} after load — aborting",
                    worldPosition.toShortString(), recipeId);
            abortCrafting();
        }
    }
}
