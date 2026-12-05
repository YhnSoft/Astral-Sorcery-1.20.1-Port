package hellfirepvp.astralsorcery.common.tile;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.crafting.recipe.LiquidInfusion;
import hellfirepvp.astralsorcery.common.data.config.CommonConfig;
import hellfirepvp.astralsorcery.common.network.PacketChannel;
import hellfirepvp.astralsorcery.common.network.play.server.PktParticleEvent;
import hellfirepvp.astralsorcery.common.network.play.server.PktPlayEffect;
import hellfirepvp.astralsorcery.common.lib.BlockEntityTypesAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.starlight.IStarlightReceiver;
import hellfirepvp.astralsorcery.common.starlight.StarlightNetworkHelper;
import hellfirepvp.astralsorcery.client.util.sound.PositionedLoopSound;
import hellfirepvp.astralsorcery.common.lib.SoundsAS;
import hellfirepvp.astralsorcery.common.lib.StructuresAS;
import hellfirepvp.astralsorcery.common.tile.base.BlockEntityTick;
import hellfirepvp.astralsorcery.client.util.sound.ClientSoundHelper;
import hellfirepvp.astralsorcery.common.util.tile.PrecisionSingleFluidTank;
import hellfirepvp.astralsorcery.common.util.tile.TileInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Block entity for the Starlight Infuser.
 * Performs liquid starlight infusion recipes on a single input item.
 * Requires a valid multiblock structure and liquid starlight in the tank.
 *
 * <p>1.16 -> 1.20 changes:
 * TileEntity -> BlockEntity, tick via BlockEntityTicker,
 * CapabilityItemHandler -> ForgeCapabilities.ITEM_HANDLER,
 * CapabilityFluidHandler -> ForgeCapabilities.FLUID_HANDLER,
 * LazyOptional pattern unchanged</p>
 */
public class BlockEntityInfuser extends BlockEntityTick implements IStarlightReceiver {

    private static final int SLOT_COUNT = 1;
    private static final int CAPACITY_MB = 4000;
    private static final double MAX_STARLIGHT_PER_TICK = 300.0;
    private static final int CHALICE_RANGE = 8;
    private static final List<BlockPos> POOL_OFFSETS = List.of(
            new BlockPos(-1, -1, -2), new BlockPos(0, -1, -2), new BlockPos(1, -1, -2),
            new BlockPos(-1, -1, 2), new BlockPos(0, -1, 2), new BlockPos(1, -1, 2),
            new BlockPos(-2, -1, -1), new BlockPos(-2, -1, 0), new BlockPos(-2, -1, 1),
            new BlockPos(2, -1, -1), new BlockPos(2, -1, 0), new BlockPos(2, -1, 1));

    @Nonnull
    private final TileInventory inventory;
    private final LazyOptional<IItemHandler> itemCap;

    @Nonnull
    private final PrecisionSingleFluidTank tank;
    private final LazyOptional<IFluidHandler> fluidCap;

    private int recipeTick = 0;
    private int craftingProgress = 0;
    private int scaledFluidRequired = 0;
    private int fluidSpent = 0;
    private boolean usesWorldPool = false;
    private boolean structureValid = false;

    @Nullable
    private ResourceLocation activeRecipeId = null;
    @Nullable
    private ResourceLocation receivedConstellation;
    private long constellationTick = Long.MIN_VALUE;
    private boolean registeredInNetwork = false;

    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    private Object clientCraftSound;

    public BlockEntityInfuser(@Nonnull BlockPos pos, @Nonnull BlockState state) {
        super(BlockEntityTypesAS.INFUSER.get(), pos, state);
        this.inventory = new TileInventory(this, () -> SLOT_COUNT) {
            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
        this.itemCap = LazyOptional.of(() -> inventory);
        this.tank = new PrecisionSingleFluidTank(CAPACITY_MB);
        this.fluidCap = LazyOptional.of(() -> new TankWrapper(tank));
    }

    @Override
    protected void onFirstTick() {
        super.onFirstTick();
        if (!isClientSide() && !registeredInNetwork) {
            StarlightNetworkHelper.registerReceiver(getLevel(), getBlockPos(), this);
            registeredInNetwork = true;
            hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler handler =
                    StarlightNetworkHelper.getHandler(getLevel());
            if (handler != null) handler.attemptAutoLinkTo(getBlockPos());
        }
    }

    // ---- IStarlightReceiver ----

    @Override
    public void receiveStarlight(double amount, @Nullable ResourceLocation constellation) {
        Level level = getLevel();
        if (level != null && amount > 0.0) {
            receivedConstellation = constellation;
            constellationTick = level.getGameTime();
        }
    }

    @Override
    public double getMaxStarlightInput() {
        return MAX_STARLIGHT_PER_TICK;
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

    /** Structure check interval (ticks). */
    private static final int STRUCTURE_CHECK_INTERVAL = 40;

    /** Recipe scan interval when idle (ticks). */
    private static final int RECIPE_SCAN_INTERVAL = 10;

    @Nullable
    private LiquidInfusion cachedRecipe = null;

    @Override
    public void tick() {
        super.tick();
        if (isClientSide()) {
            doInfuserSound();
            return;
        }

        Level level = getLevel();
        if (level == null) return;

        // Periodically validate multiblock structure
        if (getTicksExisted() % STRUCTURE_CHECK_INTERVAL == 0) {
            structureValid = validateStructure();
        }

        if (!structureValid) {
            if (craftingProgress > 0) {
                abortInfusion();
            }
            return;
        }

        // Pull liquid starlight from adjacent chalice when tank is below 50%
        if (!usesWorldPool && tank.getFluidAmount() < tank.getCapacity() / 2 && getTicksExisted() % 20 == 0
                && (activeRecipeId != null || !hasFilledPool(level))) {
            pullFromAdjacentChalice(level);
        }

        // Active infusion in progress
        if (activeRecipeId != null) {
            if (cachedRecipe == null) {
                if (!(level.getRecipeManager().byKey(activeRecipeId).orElse(null) instanceof LiquidInfusion recipe)
                        || recipeTick <= 0) {
                    abortInfusion();
                    return;
                }
                cachedRecipe = recipe;
            }
            tickInfusion(level);
        } else if (getTicksExisted() % RECIPE_SCAN_INTERVAL == 0 && !hasFilledPool(level)) {
            // Scan for matching recipe
            tryFindInfusionRecipe(level);
        }
    }

    private void pullFromAdjacentChalice(@Nonnull Level level) {
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            BlockEntity adj = level.getBlockEntity(worldPosition.relative(dir));
            if (!(adj instanceof BlockEntityChalice chalice)) continue;
            FluidStack available = chalice.getTank().drain(500, IFluidHandler.FluidAction.SIMULATE);
            if (!isLiquidStarlight(available)) continue;
            int fillable = tank.fill(available, IFluidHandler.FluidAction.SIMULATE);
            if (fillable <= 0) continue;
            FluidStack toMove = new FluidStack(available.getFluid(), Math.min(fillable, available.getAmount()));
            chalice.getTank().drain(toMove, IFluidHandler.FluidAction.EXECUTE);
            tank.fill(toMove, IFluidHandler.FluidAction.EXECUTE);
            chalice.markForUpdate();
            markForUpdate();
            return;
        }
    }

    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    private void doInfuserSound() {
        boolean crafting = activeRecipeId != null;
        if (ClientSoundHelper.getSoundVolume(SoundSource.BLOCKS) <= 0) {
            clientCraftSound = null;
            return;
        }
        if (crafting) {
            if (clientCraftSound == null || ((PositionedLoopSound) clientCraftSound).hasStoppedPlaying()) {
                net.minecraft.world.phys.Vec3 center = net.minecraft.world.phys.Vec3.atCenterOf(worldPosition);
                clientCraftSound = ClientSoundHelper.playSoundLoopFadeInClient(
                        SoundsAS.INFUSER_CRAFT_LOOP.get(), SoundSource.BLOCKS, center, 0.5F, 1F, false,
                        s -> isRemoved() || ClientSoundHelper.getSoundVolume(SoundSource.BLOCKS) <= 0
                                || activeRecipeId == null)
                        .setFadeInTicks(30).setFadeOutTicks(15);
            }
        } else {
            clientCraftSound = null;
        }
    }


    /**
     * Progresses the active infusion.
     */
    private void tickInfusion(@Nonnull Level level) {
        LiquidInfusion cr = cachedRecipe;
        if (cr == null) {
            abortInfusion();
            return;
        }

        // Verify input is still present
        ItemStack input = inventory.getStackInSlot(0);
        if (input.isEmpty() || !cr.getInputItem().test(input)) {
            abortInfusion();
            return;
        }

        if (!hasRequiredConstellation(cr, level)) return;

        if (usesWorldPool) {
            if (!hasFilledPool(level)) {
                abortInfusion();
                return;
            }
        } else if (!chargeBasinForTick()) {
            return;
        }

        craftingProgress++;

        if (craftingProgress >= recipeTick) {
            completeInfusion(level);
        } else if (craftingProgress % 10 == 0) {
            markForUpdate();
        } else {
            setChanged();
        }
    }

    private boolean chargeBasinForTick() {
        FluidStack stored = tank.getFluid();
        if (!CommonConfig.CONFIG.infusionConsumesLiquid.get()) return isLiquidStarlight(stored);

        int expectedSpent = (int) ((long) scaledFluidRequired * (craftingProgress + 1) / recipeTick);
        int due = Math.max(0, expectedSpent - fluidSpent);
        if (due == 0) return true;
        if (!isLiquidStarlight(stored) || stored.getAmount() < due) return false;
        tank.drain(due, IFluidHandler.FluidAction.EXECUTE);
        fluidSpent += due;
        return true;
    }

    /**
     * Attempts to find a matching infusion recipe for the current input + fluid.
     */
    private void tryFindInfusionRecipe(@Nonnull Level level) {
        ItemStack input = inventory.getStackInSlot(0);
        if (input.isEmpty()) return;

        FluidStack stored = tank.getFluid();
        if (!isLiquidStarlight(stored)) return;

        List<LiquidInfusion> allRecipes = level.getRecipeManager()
                .getAllRecipesFor(RecipeTypesAS.LIQUID_INFUSION.get());

        double costMult = CommonConfig.CONFIG.infusionCostMultiplier.get();
        for (LiquidInfusion recipe : allRecipes) {
            if (recipe.getInputItem().test(input) && hasRequiredConstellation(recipe, level)) {
                int required = (int) Math.ceil(recipe.getFluidMbRequired() * costMult);
                if (recipe.getCraftDuration() > 0 && stored.getAmount() >= required) {
                    startInfusion(recipe, required, recipe.getCraftDuration(), false);
                    return;
                }
            }
        }
    }

    private static boolean isLiquidStarlight(@Nonnull FluidStack stack) {
        return !stack.isEmpty() && stack.getFluid() == FluidsAS.LIQUID_STARLIGHT.get();
    }

    private boolean hasRequiredConstellation(@Nonnull LiquidInfusion recipe, @Nonnull Level level) {
        ResourceLocation required = recipe.getRequiredConstellation();
        return required == null || required.equals(receivedConstellation)
                && constellationTick >= level.getGameTime() - 1;
    }

    public boolean startPoolInfusion(@Nonnull Player player) {
        Level level = getLevel();
        if (level == null || level.isClientSide() || activeRecipeId != null || !doesSeeSky(worldPosition.above())
                || !StructuresAS.getInfuser().matches(level, worldPosition) || !hasFilledPool(level)) {
            return false;
        }
        ItemStack input = inventory.getStackInSlot(0);
        for (LiquidInfusion recipe : level.getRecipeManager().getAllRecipesFor(RecipeTypesAS.LIQUID_INFUSION.get())) {
            if (recipe.getCraftDuration() <= 0 || !recipe.matches(input) || !hasRequiredConstellation(recipe, level)
                    || !(player.isCreative() || recipe.hasProgressionServer(player))) {
                continue;
            }
            int baseDuration = recipe.getCraftDuration();
            int minimumDuration = Math.round(baseDuration * 0.25F);
            int supportingChalices = findPoolChalices(level, recipe).size();
            int duration = Math.max(1, minimumDuration + (baseDuration - minimumDuration) / (supportingChalices + 1));
            structureValid = true;
            startInfusion(recipe, 0, duration, true);
            return true;
        }
        return false;
    }

    private boolean hasFilledPool(@Nonnull Level level) {
        for (BlockPos offset : POOL_OFFSETS) {
            FluidState fluid = level.getFluidState(worldPosition.offset(offset));
            if (!fluid.isSource() || !fluid.is(FluidsAS.LIQUID_STARLIGHT.get())) return false;
        }
        return true;
    }

    private static int getPoolChaliceCost(LiquidInfusion recipe) {
        int cost = (int) (Math.round(1000 * recipe.getPoolConsumptionChance()) * 0.75F);
        return recipe.doesConsumeMultiple() ? cost * POOL_OFFSETS.size() : cost;
    }

    private List<BlockEntityChalice> findPoolChalices(@Nonnull Level level, @Nonnull LiquidInfusion recipe) {
        int required = getPoolChaliceCost(recipe);
        if (!recipe.acceptsChaliceInput() || required <= 0) return List.of();

        List<BlockEntityChalice> available = new ArrayList<>();
        BlockPos from = worldPosition.offset(-CHALICE_RANGE, -CHALICE_RANGE, -CHALICE_RANGE);
        BlockPos to = worldPosition.offset(CHALICE_RANGE, CHALICE_RANGE, CHALICE_RANGE);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (pos.distSqr(worldPosition) <= CHALICE_RANGE * CHALICE_RANGE && level.isLoaded(pos)
                    && level.getBlockEntity(pos) instanceof BlockEntityChalice chalice
                    && isLiquidStarlight(chalice.getTank().getFluid())) {
                available.add(chalice);
                required -= chalice.getFluidAmount();
                if (required <= 0) return available;
            }
        }
        return List.of();
    }

    private void consumePoolFluid(@Nonnull Level level, @Nonnull LiquidInfusion recipe) {
        if (!CommonConfig.CONFIG.infusionConsumesLiquid.get()) return;

        List<BlockEntityChalice> chalices = findPoolChalices(level, recipe);
        if (!chalices.isEmpty()) {
            int remaining = getPoolChaliceCost(recipe);
            for (BlockEntityChalice chalice : chalices) {
                remaining -= chalice.getTank().drain(remaining, IFluidHandler.FluidAction.EXECUTE).getAmount();
                chalice.markForUpdate();
            }
            return;
        }

        List<BlockPos> candidates = recipe.doesConsumeMultiple() ? POOL_OFFSETS
                : List.of(POOL_OFFSETS.get(level.random.nextInt(POOL_OFFSETS.size())));
        for (BlockPos offset : candidates) {
            if (level.random.nextFloat() < recipe.getPoolConsumptionChance()) {
                level.setBlockAndUpdate(worldPosition.offset(offset), Blocks.AIR.defaultBlockState());
            }
        }
    }

    /**
     * Starts an infusion process.
     */
    private void startInfusion(@Nonnull LiquidInfusion recipe, int scaledRequired, int duration, boolean usePool) {
        this.activeRecipeId = recipe.getId();
        this.cachedRecipe = recipe;
        this.recipeTick = duration;
        this.craftingProgress = 0;
        this.scaledFluidRequired = scaledRequired;
        this.fluidSpent = 0;
        this.usesWorldPool = usePool;
        markForUpdate();
        AstralSorcery.log.debug("Infuser started recipe {} at {}",
                recipe.getId(), worldPosition.toShortString());
    }

    /**
     * Completes the infusion: replaces input with output.
     */
    private void completeInfusion(@Nonnull Level level) {
        LiquidInfusion cr = cachedRecipe;
        if (cr == null) return;

        ItemStack input = inventory.getStackInSlot(0);
        ItemStack result = cr.getOutput().copy();
        if (usesWorldPool) consumePoolFluid(level, cr);
        if (cr.doesCopyNBTToOutputs() && !input.isEmpty() && input.hasTag()) {
            result.setTag(input.getOrCreateTag().copy());
        }
        if (input.getCount() > 1) {
            dropItemOnTop(input.copyWithCount(input.getCount() - 1));
        }
        inventory.setStackInSlot(0, result);

        AstralSorcery.log.debug("Infuser completed recipe {} at {}: produced {}",
                cr.getId(), worldPosition.toShortString(),
                result.getDisplayName().getString());

        this.activeRecipeId = null;
        this.cachedRecipe = null;
        this.recipeTick = 0;
        this.craftingProgress = 0;
        this.scaledFluidRequired = 0;
        this.fluidSpent = 0;
        this.usesWorldPool = false;
        markForUpdate();

        PacketChannel.sendToAllTracking(
                new PktParticleEvent(PktParticleEvent.INFUSER_CRAFT, worldPosition),
                (net.minecraft.server.level.ServerLevel) level, worldPosition);
        PacketChannel.sendToAllTracking(
                new PktPlayEffect(PktPlayEffect.EffectType.INFUSION_COMPLETE, worldPosition),
                (net.minecraft.server.level.ServerLevel) level, worldPosition);
        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);

        net.minecraft.world.entity.player.Player nearest = level.getNearestPlayer(
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                16.0, null);
        if (nearest instanceof net.minecraft.server.level.ServerPlayer sp) {
            hellfirepvp.astralsorcery.common.advancement.AstralAdvancementTriggers.INFUSION_CRAFT.trigger(sp);
            hellfirepvp.astralsorcery.common.data.research.ResearchManager.grantTier(
                    sp, hellfirepvp.astralsorcery.common.data.research.ProgressionTier.BASIC_CRAFT);
            hellfirepvp.astralsorcery.common.data.research.PlayerProgressManager.syncProgress(sp);
        }
    }

    /**
     * Aborts the current infusion process.
     */
    private void abortInfusion() {
        this.activeRecipeId = null;
        this.cachedRecipe = null;
        this.recipeTick = 0;
        this.craftingProgress = 0;
        this.scaledFluidRequired = 0;
        this.fluidSpent = 0;
        this.usesWorldPool = false;
        markForUpdate();
    }

    /**
     * Validates the infuser multiblock structure.
     * Also accepts the earlier port pattern to preserve existing installations.
     */
    private boolean validateStructure() {
        Level level = getLevel();
        if (level == null) return false;

        // Must have sky access
        if (!doesSeeSky(worldPosition.above())) {
            return false;
        }
        if (StructuresAS.getInfuser().matches(level, worldPosition)) {
            return true;
        }

        // Check for support blocks at cardinal and diagonal positions
        BlockPos[] supportPositions = {
                worldPosition.offset(1, 0, 0),
                worldPosition.offset(-1, 0, 0),
                worldPosition.offset(0, 0, 1),
                worldPosition.offset(0, 0, -1),
                worldPosition.offset(1, 0, 1),
                worldPosition.offset(-1, 0, 1),
                worldPosition.offset(1, 0, -1),
                worldPosition.offset(-1, 0, -1)
        };

        for (BlockPos support : supportPositions) {
            if (level.getBlockState(support).isAir()) {
                return false;
            }
        }
        return true;
    }

    @Nonnull
    public TileInventory getInventory() {
        return inventory;
    }

    @Nonnull
    public PrecisionSingleFluidTank getTank() {
        return tank;
    }

    public int getRecipeTick() {
        return recipeTick;
    }

    public int getCraftingProgress() {
        return craftingProgress;
    }

    public boolean isStructureValid() {
        return structureValid;
    }

    @Nullable
    public ResourceLocation getActiveRecipeId() {
        return activeRecipeId;
    }

    public void setActiveRecipeId(@Nullable ResourceLocation recipeId) {
        this.activeRecipeId = recipeId;
        markForUpdate();
    }

    /**
     * Get the number of ticks this block entity has existed.
     * Used for renderer animations.
     */

    /**
     * Whether an infusion recipe is currently in progress.
     * Used by the renderer to show infusion particle effects.
     */
    public boolean isInfusing() {
        return activeRecipeId != null && craftingProgress > 0;
    }

    /**
     * Get the infusion progress as a ratio [0, 1].
     * Used by the renderer for progress visualization.
     */
    public float getInfusionProgress() {
        if (recipeTick <= 0) return 0f;
        return Math.min(1.0f, (float) craftingProgress / (float) recipeTick);
    }

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
        fluidCap.invalidate();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (!isClientSide()) {
            hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler handler =
                    StarlightNetworkHelper.getHandler(getLevel());
            if (handler != null) handler.removeAutoLinkTo(getBlockPos());
            StarlightNetworkHelper.removeNode(getLevel(), getBlockPos());
        }
    }

    @Override
    public void readCustomNBT(@Nonnull CompoundTag compound) {
        super.readCustomNBT(compound);
        this.inventory.deserialize(compound.getCompound("inventory"));
        this.tank.readNBT(compound.getCompound("tank"));
        if (compound.contains("activeRecipe")) {
            this.activeRecipeId = ResourceLocation.tryParse(compound.getString("activeRecipe"));
        } else {
            this.activeRecipeId = null;
        }
        this.craftingProgress = compound.getInt("craftingProgress");
        this.scaledFluidRequired = compound.getInt("scaledFluidRequired");
        this.recipeTick = compound.getInt("recipeTick");
        this.usesWorldPool = compound.getBoolean("usesWorldPool");
    }

    @Override
    public void writeCustomNBT(@Nonnull CompoundTag compound) {
        super.writeCustomNBT(compound);
        compound.put("inventory", this.inventory.serializeNBT());
        compound.put("tank", tank.writeNBT());
        ResourceLocation ari = activeRecipeId;
        if (ari != null) {
            compound.putString("activeRecipe", ari.toString());
        }
        compound.putInt("craftingProgress", craftingProgress);
        compound.putInt("scaledFluidRequired", scaledFluidRequired);
        compound.putInt("recipeTick", recipeTick);
        compound.putBoolean("usesWorldPool", usesWorldPool);
    }

    @Override
    public void readSaveNBT(@Nonnull CompoundTag compound) {
        super.readSaveNBT(compound);
        this.cachedRecipe = null;
        if (compound.contains("fluidSpent")) {
            this.fluidSpent = compound.getInt("fluidSpent");
        } else {
            // Existing saves charged 2 mB per elapsed tick before settling the balance at completion.
            this.fluidSpent = CommonConfig.CONFIG.infusionConsumesLiquid.get()
                    ? (int) Math.min(scaledFluidRequired, 2L * craftingProgress) : 0;
        }
        this.structureValid = compound.getBoolean("structureValid");
    }

    @Override
    public void writeSaveNBT(@Nonnull CompoundTag compound) {
        super.writeSaveNBT(compound);
        compound.putInt("fluidSpent", fluidSpent);
        compound.putBoolean("structureValid", structureValid);
    }

    /**
     * Wraps the IFluidTank as a full IFluidHandler for capability exposure.
     * Allows both fill and drain for the infuser basin.
     */
    private static class TankWrapper implements IFluidHandler {

        private final PrecisionSingleFluidTank tank;

        TankWrapper(@Nonnull PrecisionSingleFluidTank tank) {
            this.tank = tank;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Nonnull
        @Override
        public FluidStack getFluidInTank(int tankIndex) {
            return tank.getFluid();
        }

        @Override
        public int getTankCapacity(int tankIndex) {
            return tank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int tankIndex, FluidStack stack) {
            return isLiquidStarlight(stack) && tank.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return isLiquidStarlight(resource) ? tank.fill(resource, action) : 0;
        }

        @Nonnull
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidStack stored = tank.getFluid();
            if (stored.isEmpty() || !stored.isFluidEqual(resource)) {
                return FluidStack.EMPTY;
            }
            return drain(resource.getAmount(), action);
        }

        @Nonnull
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return tank.drain(maxDrain, action);
        }
    }
}
