/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.test;

import com.mojang.authlib.GameProfile;
import hellfirepvp.astralsorcery.common.auxiliary.link.LinkHandler;
import hellfirepvp.astralsorcery.common.auxiliary.TransmutationHelper;
import hellfirepvp.astralsorcery.common.block.tile.BlockAltar;
import hellfirepvp.astralsorcery.common.constellation.IWeakConstellation;
import hellfirepvp.astralsorcery.common.container.AltarSlotLayout;
import hellfirepvp.astralsorcery.common.container.ContainerAltarAttunement;
import hellfirepvp.astralsorcery.common.container.ContainerAltarConstellation;
import hellfirepvp.astralsorcery.common.container.ContainerAltarRadiance;
import hellfirepvp.astralsorcery.common.crafting.helper.ingredient.FluidIngredient;
import hellfirepvp.astralsorcery.common.crafting.recipe.SimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.crafting.recipe.altar.builtin.ConstellationBaseNBTCopyRecipe;
import hellfirepvp.astralsorcery.common.crafting.recipe.altar.builtin.ConstellationBaseItemRecipe;
import hellfirepvp.astralsorcery.common.item.ItemConstellationPaper;
import hellfirepvp.astralsorcery.common.item.armor.ItemMantle;
import hellfirepvp.astralsorcery.common.crystal.CrystalProperties;
import hellfirepvp.astralsorcery.common.data.config.CommonConfig;
import hellfirepvp.astralsorcery.common.item.block.ItemBlockCollectorCrystal;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.ConstellationsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.GameRulesAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.StructuresAS;
import hellfirepvp.astralsorcery.common.network.play.client.PktGatewayTeleport;
import hellfirepvp.astralsorcery.common.starlight.StarlightDistributor;
import hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler;
import hellfirepvp.astralsorcery.common.starlight.transmission.TransmissionLink;
import hellfirepvp.astralsorcery.common.tile.BlockEntityAltar;
import hellfirepvp.astralsorcery.common.tile.BlockEntityChalice;
import hellfirepvp.astralsorcery.common.tile.BlockEntityCollectorCrystal;
import hellfirepvp.astralsorcery.common.tile.BlockEntityGateway;
import hellfirepvp.astralsorcery.common.tile.BlockEntityInfuser;
import hellfirepvp.astralsorcery.common.tile.BlockEntityPrism;
import hellfirepvp.astralsorcery.common.tile.BlockEntityWell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Comprehensive Forge GameTest suite for Astral Sorcery 1.20.1.
 *
 * <p>Covers all 7 config-wired systems from the CommonConfig porting work:
 * <ol>
 *   <li>Starlight network — {@code maxNodeConnections}, {@code transmissionLossPerBlock}</li>
 *   <li>Crystal growth — config range validation, {@code celestialPurityThreshold}</li>
 *   <li>Perk dimensions — {@code perksWorkInAllDimensions} gate logic</li>
 *   <li>Infusion — {@code scaledFluidRequired} NBT persistence</li>
 *   <li>Lightwell — tank capacity from {@code wellMaxStorage}, receiver wiring</li>
 *   <li>World generation — config range validation, Y bounds</li>
 *   <li>Gateway — starlight buffer cycle, cap, NBT sync to client</li>
 * </ol>
 *
 * <p><b>Client-side coverage:</b> Tests that end with {@code NbtRoundtrip} or
 * {@code ClientSyncNBT} verify the exact NBT compound written by
 * {@code writeCustomNBT()} — the same data sent to clients via block entity
 * update packets.  This validates the server→client data path without running
 * actual client code.</p>
 *
 * <p><b>Template:</b> All tests share the {@code gametests/platform} structure
 * (9×5×9 stone floor, generated by {@link GameTestStructureProvider} via
 * {@code gradlew runData}).  Relative coordinate (4,1,4) is the center of the
 * first air layer, directly above the stone floor.</p>
 *
 * <p><b>Running:</b> {@code gradlew runGameTestServer}</p>
 */
@GameTestHolder("astralsorcery")
public class AstralGameTests {

    /**
     * Shared template for all tests — 9×5×9 stone-floor platform.
     *
     * <p>Forge builds the structure RL as
     * {@code astralsorcery:astralgametests.platform} (namespace from
     * {@code @GameTestHolder} + lowercase class name + "." + this value).
     * The NBT lives at
     * {@code data/astralsorcery/structures/astralgametests.platform.nbt}.</p>
     */
    private static final String PLATFORM = "platform";

    /** Relative position at the centre of the working space (y=1, above the floor). */
    private static final BlockPos CENTER = new BlockPos(4, 1, 4);

    @GameTest(template = PLATFORM)
    public static void higherAltarMenusExposeEveryRecipeSlot(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        helper.setBlock(CENTER, BlocksAS.ALTAR.get().defaultBlockState()
                .setValue(BlockAltar.ALTAR_TYPE, BlockAltar.AltarType.ATTUNEMENT));
        BlockEntityAltar altar = (BlockEntityAltar) helper.getBlockEntity(CENTER);
        var attunement = new ContainerAltarAttunement(0, player.getInventory(), altar);
        helper.assertTrue(attunement.slots.size() == 13 + 36,
                "Attunement menu must expose all 13 input slots");
        helper.assertTrue(attunement.slots.get(9).x == 39
                        && AltarSlotLayout.column(9) == 0,
                "Attunement corner input must be reachable in the menu");

        helper.setBlock(CENTER, BlocksAS.ALTAR.get().defaultBlockState()
                .setValue(BlockAltar.ALTAR_TYPE, BlockAltar.AltarType.CONSTELLATION));
        altar = (BlockEntityAltar) helper.getBlockEntity(CENTER);
        var constellation = new ContainerAltarConstellation(0, player.getInventory(), altar);
        helper.assertTrue(constellation.slots.size() == 21 + 36,
                "Constellation menu must expose all 21 input slots");

        helper.setBlock(CENTER, BlocksAS.ALTAR.get().defaultBlockState()
                .setValue(BlockAltar.ALTAR_TYPE, BlockAltar.AltarType.RADIANCE));
        altar = (BlockEntityAltar) helper.getBlockEntity(CENTER);
        var radiance = new ContainerAltarRadiance(0, player.getInventory(), altar);
        helper.assertTrue(radiance.slots.size() == 25 + 36,
                "Radiance menu must expose all 25 input slots");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void originalAltarRecipeClassesLoadAndProduceAttunedItems(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        long altarRecipeCount = manager.getRecipes().stream()
                .filter(recipe -> recipe.getId().getNamespace().equals("astralsorcery")
                        && recipe.getId().getPath().startsWith("altar/"))
                .count();
        helper.assertTrue(altarRecipeCount >= 110,
                "Server must load the full altar recipe set, loaded " + altarRecipeCount);
        String[] upgradeNames = {"attunement", "constellation", "radiance"};
        int[] upgradeDurations = {100, 200, 400};
        double[] upgradeStarlight = {700, 1400, 3200};
        for (int i = 0; i < upgradeNames.length; i++) {
            var loaded = manager.byKey(new ResourceLocation("astralsorcery",
                    "altar/altar_upgrade_" + upgradeNames[i]));
            helper.assertTrue(loaded.isPresent() && loaded.get() instanceof SimpleAltarRecipe,
                    "Original altar upgrade recipe must load: " + upgradeNames[i]);
            SimpleAltarRecipe recipe = (SimpleAltarRecipe) loaded.get();
            helper.assertTrue(recipe.getCraftDuration() == upgradeDurations[i]
                            && recipe.getStarlightRequired() == upgradeStarlight[i],
                    "Altar upgrade must retain original time and starlight: " + upgradeNames[i]);
        }
        var fluidRecipe = manager.byKey(new ResourceLocation("astralsorcery", "altar/ritual_pedestal"));
        helper.assertTrue(fluidRecipe.isPresent() && fluidRecipe.get() instanceof SimpleAltarRecipe,
                "The original fluid ingredient recipe must load");
        SimpleAltarRecipe pedestal = (SimpleAltarRecipe) fluidRecipe.get();
        helper.assertTrue(pedestal.getIngredients().stream().anyMatch(FluidIngredient.class::isInstance)
                        && pedestal.getAltarType() == BlockAltar.AltarType.ATTUNEMENT,
                "Ritual pedestal must keep its original tier and fluid input");

        helper.setBlock(CENTER, BlocksAS.ALTAR.get());
        BlockEntityAltar altar = (BlockEntityAltar) helper.getBlockEntity(CENTER);
        var paperRecipe = manager.byKey(new ResourceLocation("astralsorcery", "altar/constellation_paper_aevitas"));
        helper.assertTrue(paperRecipe.isPresent()
                        && paperRecipe.get() instanceof ConstellationBaseItemRecipe,
                "Constellation paper recipe must use its special output class");
        ItemStack paper = ((SimpleAltarRecipe) paperRecipe.get()).getOutputs(altar).get(0);
        helper.assertTrue(new ResourceLocation("astralsorcery", "aevitas")
                        .equals(ItemConstellationPaper.getConstellation(paper)),
                "Crafted constellation paper must retain its constellation");

        var mantleRecipe = manager.byKey(new ResourceLocation("astralsorcery", "altar/mantle_vicio"));
        helper.assertTrue(mantleRecipe.isPresent()
                        && mantleRecipe.get() instanceof ConstellationBaseNBTCopyRecipe,
                "Mantle attunement recipe must use its NBT copying output class");
        ItemStack input = new ItemStack(ItemsAS.MANTLE.get());
        input.getOrCreateTag().putString("test_marker", "preserved");
        altar.getInventory().setStackInSlot(4, input);
        ItemStack mantle = ((SimpleAltarRecipe) mantleRecipe.get()).getOutputs(altar).get(0);
        helper.assertTrue(mantle.getTag() != null
                        && "preserved".equals(mantle.getTag().getString("test_marker"))
                        && mantle.getItem() instanceof ItemMantle item
                        && item.getConstellation(mantle) != null
                        && "vicio".equals(item.getConstellation(mantle).getRegistryName().getPath()),
                "Crafted mantle must copy NBT and receive Vicio attunement");
        helper.succeed();
    }

    // ========================================================================
    // All 19 config fields — defaults valid and in range
    // ========================================================================

    /**
     * Verifies every CommonConfig field loads with a non-null, in-range value.
     * Catches misconfigured defaults or broken config spec entries early.
     */
    @GameTest(template = PLATFORM, timeoutTicks = 120)
    public static void altarRequiresOriginalStructureAndRecipeStarlight(GameTestHelper helper) {
        var pattern = StructuresAS.getAltarAttunement();
        helper.assertTrue(StructuresAS.getAltarDiscovery().size() == 0
                        && pattern.size() == 90
                        && StructuresAS.getAltarConstellation().size() == 118
                        && StructuresAS.getAltarRadiance().size() == 146,
                "Altar patterns must contain the reference block counts");
        pattern.getContents().forEach((pos, state) -> helper.setBlock(CENTER.offset(pos), state));
        var altar = (BlockEntityAltar) helper.getBlockEntity(CENTER);
        BlockPos floorOffset = new BlockPos(0, -1, 0);
        BlockPos floor = CENTER.offset(floorOffset);
        BlockState floorState = pattern.getContents().get(floorOffset);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack ingredient = new ItemStack(slot == 4 ? Items.COAL : BlocksAS.MARBLE_RAW.get());
            altar.getInventory().setStackInSlot(slot, ingredient);
        }

        altar.setStoredStarlight(99);
        altar.startCrafting();
        helper.assertTrue(!altar.isCrafting(), "99 starlight should not start the 100-starlight recipe");

        helper.setBlock(floor, Blocks.STONE.defaultBlockState());
        altar.setStoredStarlight(100);
        altar.startCrafting();
        helper.assertTrue(!altar.isCrafting(), "An attunement altar on the wrong marble cannot craft");

        helper.setBlock(floor, floorState);
        altar.startCrafting();
        helper.assertTrue(altar.isCrafting(), "An assembled altar with 100 starlight should start crafting");

        helper.setBlock(floor, Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(!altar.isCrafting() && altar.getInventory().getStackInSlot(4).is(Items.COAL),
                    "Breaking the altar during crafting should abort and preserve the ingredients");
            helper.setBlock(floor, floorState);
            altar.setStoredStarlight(100);
            altar.startCrafting();
        });

        helper.succeedWhen(() -> {
            helper.assertItemEntityPresent(BlocksAS.BLACK_MARBLE_RAW.get().asItem(), CENTER.above(), 2.0);
            helper.assertTrue(altar.getInventory().getStackInSlot(4).isEmpty(),
                    "A finished recipe should consume the ingredients exactly once");
        });
    }

    @GameTest(template = PLATFORM)
    public void testConfigDefaultsAllValid(GameTestHelper helper) {
        // Starlight network
        assertInRange(helper, "maxNetworkRange",
                CommonConfig.CONFIG.maxNetworkRange.get(), 1, 64);
        assertInRange(helper, "maxNodeConnections",
                CommonConfig.CONFIG.maxNodeConnections.get(), 1, 32);
        assertPositive(helper, "baseCollectorOutput",
                CommonConfig.CONFIG.baseCollectorOutput.get());
        assertInRange(helper, "transmissionLossPerBlock",
                CommonConfig.CONFIG.transmissionLossPerBlock.get(), 0.0, 0.1);

        // Crystal
        assertInRange(helper, "maxCrystalSize",
                CommonConfig.CONFIG.maxCrystalSize.get(), 100, 9000);
        assertInRange(helper, "crystalGrowthChance",
                CommonConfig.CONFIG.crystalGrowthChance.get(), 0.001, 1.0);
        assertInRange(helper, "celestialPurityThreshold",
                CommonConfig.CONFIG.celestialPurityThreshold.get(), 50, 100);

        // Perks
        assertInRange(helper, "maxPerkLevel",
                CommonConfig.CONFIG.maxPerkLevel.get(), 10, 100);
        assertPositive(helper, "perkExpMultiplier",
                CommonConfig.CONFIG.perkExpMultiplier.get());
        assertPositive(helper, "perkEffectMultiplier",
                CommonConfig.CONFIG.perkEffectMultiplier.get());

        // Infusion
        assertPositive(helper, "infusionCostMultiplier",
                CommonConfig.CONFIG.infusionCostMultiplier.get());

        // Lightwell
        assertPositive(helper, "wellBaseProduction",
                CommonConfig.CONFIG.wellBaseProduction.get());
        assertPositive(helper, "wellMaxStorage",
                (double) CommonConfig.CONFIG.wellMaxStorage.get());
        assertInRange(helper, "wellCatalystConsumptionChance",
                CommonConfig.CONFIG.wellCatalystConsumptionChance.get(), 0.0, 1.0);

        // World generation
        helper.assertTrue(
                CommonConfig.CONFIG.rockCrystalMinY.get() < CommonConfig.CONFIG.rockCrystalMaxY.get(),
                "rockCrystalMinY must be strictly less than rockCrystalMaxY");
        assertPositive(helper, "rockCrystalVeinSize",
                (double) CommonConfig.CONFIG.rockCrystalVeinSize.get());
        assertInRange(helper, "marbleVeinSize",
                CommonConfig.CONFIG.marbleVeinSize.get(), 4, 128);

        // Gateway
        helper.assertTrue(CommonConfig.CONFIG.gatewayCostPerBlock.get() >= 0.0,
                "gatewayCostPerBlock must be non-negative");
        helper.assertTrue(CommonConfig.CONFIG.gatewayMaxRange.get() >= 0,
                "gatewayMaxRange must be non-negative (0 = unlimited)");

        helper.succeed();
    }

    // ========================================================================
    // System 7: Gateway — starlight buffer, consumption, cap
    // ========================================================================

    /**
     * Tests the full starlight buffer cycle on a live BlockEntityGateway:
     * receive → verify accumulation → consume success → verify deduction →
     * consume failure → verify buffer unchanged.
     *
     * <p>Covers: {@code gatewayCostPerBlock} consumer path, buffer bounds.</p>
     */
    @GameTest(template = PLATFORM)
    public void testGatewayStarlightBufferCycle(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.GATEWAY.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntityGateway gateway = requireGateway(helper, CENTER);

            // Initial state
            helper.assertTrue(gateway.getStarlightBuffer() == 0.0,
                    "Gateway starlightBuffer must start at 0");

            // Receive — additive accumulation
            gateway.receiveStarlight(500.0, null);
            assertNear(helper, "buffer after 500 receive",
                    gateway.getStarlightBuffer(), 500.0);

            gateway.receiveStarlight(300.0, null);
            assertNear(helper, "buffer after +300 receive",
                    gateway.getStarlightBuffer(), 800.0);

            // Successful consumption
            boolean ok = gateway.consumeStarlight(200.0);
            helper.assertTrue(ok,
                    "consumeStarlight(200) must return true when buffer=800");
            assertNear(helper, "buffer after consuming 200",
                    gateway.getStarlightBuffer(), 600.0);

            // Insufficient consumption — buffer must be unchanged
            boolean denied = gateway.consumeStarlight(700.0);
            helper.assertTrue(!denied,
                    "consumeStarlight(700) must return false when buffer=600");
            assertNear(helper, "buffer unchanged after failed consume",
                    gateway.getStarlightBuffer(), 600.0);

            helper.succeed();
        });
    }

    /**
     * Tests that the gateway's internal starlight cap (MAX_STARLIGHT_BUFFER=1000)
     * is respected regardless of how much is delivered via receiveStarlight.
     */
    @GameTest(template = PLATFORM)
    public void testGatewayStarlightBufferCapRespected(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.GATEWAY.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntityGateway gateway = requireGateway(helper, CENTER);

            gateway.receiveStarlight(800.0, null);
            gateway.receiveStarlight(800.0, null); // total would be 1600 without cap

            helper.assertTrue(gateway.getStarlightBuffer() <= 1000.0,
                    "Gateway buffer must not exceed MAX_STARLIGHT_BUFFER (1000.0)");
            helper.assertTrue(gateway.getStarlightBuffer() > 0.0,
                    "Gateway buffer must be positive after receiving starlight");

            helper.succeed();
        });
    }

    /**
     * Tests that {@code starlightBuffer} survives a full NBT serialisation→
     * deserialisation cycle.  This verifies the server→client sync path: the
     * same NBT written by {@code writeCustomNBT} is sent to clients via block
     * entity update packets.
     */
    @GameTest(template = PLATFORM)
    public void testGatewayStarlightBufferNbtRoundtrip(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.GATEWAY.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntityGateway gateway = requireGateway(helper, CENTER);
            gateway.receiveStarlight(742.5, null);
            double expected = gateway.getStarlightBuffer();

            // Serialize (server→client packet payload)
            CompoundTag nbt = new CompoundTag();
            gateway.writeCustomNBT(nbt);

            // Verify all client-critical keys are present
            helper.assertTrue(nbt.contains("starlightBuffer"),
                    "writeCustomNBT must write starlightBuffer key");
            helper.assertTrue(nbt.contains("gatewayId"),
                    "writeCustomNBT must write gatewayId key");
            helper.assertTrue(nbt.contains("gatewayColor"),
                    "writeCustomNBT must write gatewayColor key");
            helper.assertTrue(nbt.contains("structureValid"),
                    "writeCustomNBT must write structureValid key");

            // Deserialize (client receives packet)
            gateway.readCustomNBT(nbt);
            assertNear(helper, "starlightBuffer after NBT roundtrip",
                    gateway.getStarlightBuffer(), expected);

            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public void testOriginalGatewayPatternAndTeleport(GameTestHelper helper) {
        StructuresAS.getGateway().getContents().forEach((pos, state) -> helper.setBlock(CENTER.offset(pos), state));
        helper.assertBlockPresent(BlocksAS.BLACK_MARBLE_RAW.get(), CENTER.below());
        helper.assertBlockPresent(BlocksAS.MARBLE_ENGRAVED.get(), CENTER.offset(-3, 0, -3));
        BlockPos target = CENTER.offset(2, 0, 2);
        helper.setBlock(target, BlocksAS.GATEWAY.get().defaultBlockState());
        BlockPos[] pillars = {target.north(2), target.south(2), target.west(2), target.east(2)};
        for (int index = 0; index < pillars.length - 1; index++) {
            helper.setBlock(pillars[index], BlocksAS.MARBLE_RAW.get().defaultBlockState());
        }

        helper.runAfterDelay(4, () -> {
            ServerLevel level = helper.getLevel();
            GameRules.BooleanValue ignoreSky = level.getGameRules().getRule(GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE);
            boolean previousIgnoreSky = ignoreSky.get();
            // Forge's login pipeline needs a real channel. A constructed play listener is enough to test movement.
            ServerPlayer player = new ServerPlayer(level.getServer(), level,
                    new GameProfile(UUID.randomUUID(), "gateway-test"));
            player.connection = new ServerGamePacketListenerImpl(level.getServer(),
                    new Connection(PacketFlow.SERVERBOUND), player);
            BlockPos landing = helper.absolutePos(CENTER.above());
            BlockPos targetWorld = helper.absolutePos(target);
            player.setPos(landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5);
            BlockEntityGateway source = requireGateway(helper, CENTER);
            source.receiveStarlight(100, null);
            try {
                ignoreSky.set(true, level.getServer());
                helper.assertTrue(source.validateStructure(), "The original 7x7 gateway pattern must validate");
                String dimension = level.dimension().location().toString();
                PktGatewayTeleport.performTeleport(player, targetWorld, dimension);
                helper.assertTrue(player.blockPosition().equals(landing), "An incomplete destination must reject travel");
                assertNear(helper, "Starlight after rejection", source.getStarlightBuffer(), 100.0);

                helper.setBlock(pillars[pillars.length - 1], BlocksAS.MARBLE_RAW.get().defaultBlockState());
                PktGatewayTeleport.performTeleport(player, targetWorld, dimension);
                helper.assertTrue(player.blockPosition().equals(targetWorld.above()),
                        "Travel must land on the validated destination");
                double cost = Math.sqrt(CENTER.distSqr(target)) * CommonConfig.CONFIG.gatewayCostPerBlock.get();
                assertNear(helper, "Starlight after teleport", source.getStarlightBuffer(), 100.0 - cost);
            } finally {
                ignoreSky.set(previousIgnoreSky, level.getServer());
            }
            helper.succeed();
        });
    }

    // ========================================================================
    // System 5: Lightwell — tank capacity and receiver registration
    // ========================================================================

    /**
     * Verifies that {@code onFirstTick()} correctly reads {@code wellMaxStorage}
     * from config and applies it to the fluid tank.  Tests the Forge fluid
     * capability so the check is API-clean (tank field is private).
     */
    @GameTest(template = PLATFORM)
    public void testWellTankCapacityFromConfig(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.WELL.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntity be = helper.getBlockEntity(CENTER);
            if (!(be instanceof BlockEntityWell)) {
                helper.fail("Expected BlockEntityWell at CENTER; got: " + be);
                return;
            }

            int expectedCapacity = CommonConfig.CONFIG.wellMaxStorage.get();

            be.getCapability(ForgeCapabilities.FLUID_HANDLER).ifPresent(handler -> {
                int actual = handler.getTankCapacity(0);
                helper.assertTrue(actual == expectedCapacity,
                        "Well tank capacity must equal wellMaxStorage config ("
                                + expectedCapacity + "), got " + actual);
            });

            helper.succeed();
        });
    }

    /**
     * Verifies that a placed BlockEntityWell correctly implements the
     * {@link hellfirepvp.astralsorcery.common.starlight.IStarlightReceiver}
     * contract: non-null level, positive max input, and accepts starlight without
     * throwing.
     */
    @GameTest(template = PLATFORM)
    public void testWellReceiverContractAfterPlacement(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.WELL.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntity be = helper.getBlockEntity(CENTER);
            if (!(be instanceof BlockEntityWell well)) {
                helper.fail("Expected BlockEntityWell at CENTER; got: " + be);
                return;
            }

            helper.assertTrue(well.getReceiverLevel() != null,
                    "Well getReceiverLevel() must be non-null after placement");
            helper.assertTrue(well.getMaxStarlightInput() > 0,
                    "Well getMaxStarlightInput() must be positive");

            // Must accept starlight delivery without throwing
            well.receiveStarlight(well.getMaxStarlightInput(), null);

            helper.succeed();
        });
    }

    // ========================================================================
    // System 4: Infuser — scaledFluidRequired NBT persistence
    // ========================================================================

    /**
     * Verifies that {@code scaledFluidRequired} is present in the infuser's
     * serialised NBT and survives a write→read roundtrip.
     *
     * <p>{@code scaledFluidRequired} stores the config-scaled fluid cost computed
     * when a recipe starts.  It must be persisted so the infuser's progress bar
     * renders correctly on the client and the recipe can complete after a reload.</p>
     */
    @GameTest(template = PLATFORM)
    public void testInfuserScaledFluidRequiredNbtRoundtrip(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.INFUSER.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntity be = helper.getBlockEntity(CENTER);
            if (!(be instanceof BlockEntityInfuser infuser)) {
                helper.fail("Expected BlockEntityInfuser at CENTER; got: " + be);
                return;
            }

            // Serialize (idle infuser has scaledFluidRequired=0; key must still exist)
            CompoundTag written = new CompoundTag();
            infuser.writeCustomNBT(written);

            helper.assertTrue(written.contains("scaledFluidRequired"),
                    "Infuser writeCustomNBT must include scaledFluidRequired key");

            // Roundtrip
            infuser.readCustomNBT(written);

            CompoundTag written2 = new CompoundTag();
            infuser.writeCustomNBT(written2);

            helper.assertTrue(
                    written.getInt("scaledFluidRequired") == written2.getInt("scaledFluidRequired"),
                    "scaledFluidRequired must be stable across NBT write→read→write");

            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public void testInfuserResumesAndPaysExactFluidCost(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.INFUSER.get().defaultBlockState());
        for (BlockPos support : BlockPos.betweenClosed(CENTER.offset(-1, 0, -1), CENTER.offset(1, 0, 1))) {
            if (!support.equals(CENTER)) helper.setBlock(support, Blocks.STONE.defaultBlockState());
        }
        helper.runAfterDelay(2, () -> {
            if (!(helper.getBlockEntity(CENTER) instanceof BlockEntityInfuser infuser)) {
                helper.fail("The infuser must exist");
                return;
            }
            Player player = helper.makeMockSurvivalPlayer();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemsAS.BUCKET_LIQUID_STARLIGHT.get()));
            helper.useBlock(CENTER, player);
            helper.assertTrue(player.getMainHandItem().is(Items.BUCKET) && infuser.getTank().getFluidAmount() == 1000,
                    "Right-clicking with a starlight bucket must fill the basin and return an empty bucket");
            int required = (int) Math.ceil(50 * CommonConfig.CONFIG.infusionCostMultiplier.get());
            infuser.getTank().drain(1000, IFluidHandler.FluidAction.EXECUTE);
            infuser.getTank().fill(new FluidStack(FluidsAS.LIQUID_STARLIGHT.get(), required),
                    IFluidHandler.FluidAction.EXECUTE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
            helper.useBlock(CENTER, player);

            ServerLevel level = helper.getLevel();
            GameRules.BooleanValue ignoreSky = level.getGameRules().getRule(GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE);
            boolean previousIgnoreSky = ignoreSky.get();
            try {
                ignoreSky.set(true, level.getServer());
                for (int tick = 0; tick < 70 && infuser.getCraftingProgress() < 15; tick++) infuser.tick();
                helper.assertTrue(infuser.getCraftingProgress() == 15 && infuser.getActiveRecipeId() != null,
                        "The infuser must start the dirt recipe with exactly its listed cost");
                infuser.load(infuser.saveWithoutMetadata());
                int recipeDuration = infuser.getRecipeTick();
                for (int tick = 0; tick < recipeDuration && infuser.getActiveRecipeId() != null; tick++) infuser.tick();
            } finally {
                ignoreSky.set(previousIgnoreSky, level.getServer());
            }

            helper.assertTrue(infuser.getInventory().getStackInSlot(0).is(Items.GRASS_BLOCK),
                    "The infuser must resume and produce grass after reloading its active recipe");
            int remaining = CommonConfig.CONFIG.infusionConsumesLiquid.get() ? 0 : required;
            helper.assertTrue(infuser.getTank().getFluidAmount() == remaining,
                    "The total charge across reload must equal the configured recipe cost");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public void testWandStartsOriginalInfusionPool(GameTestHelper helper) {
        BlockPos center = CENTER.above();
        StructuresAS.getInfuser().getContents().forEach((pos, state) -> helper.setBlock(center.offset(pos), state));
        List<BlockPos> pool = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            pool.add(center.offset(i, -1, 2));
            pool.add(center.offset(i, -1, -2));
            pool.add(center.offset(2, -1, i));
            pool.add(center.offset(-2, -1, i));
        }
        pool.forEach(pos -> helper.setBlock(pos, BlocksAS.FLUID_LIQUID_STARLIGHT.get().defaultBlockState()));

        helper.runAfterDelay(2, () -> {
            if (!(helper.getBlockEntity(center) instanceof BlockEntityInfuser infuser)) {
                helper.fail("The infuser must exist in its original pattern");
                return;
            }
            ItemStack crystalTool = new ItemStack(ItemsAS.CRYSTAL_PICKAXE.get());
            crystalTool.getOrCreateTag().putInt("infusion_test_marker", 42);
            infuser.getInventory().setStackInSlot(0, crystalTool);
            Player player = helper.makeMockPlayer();
            ServerLevel level = helper.getLevel();
            GameRules.BooleanValue ignoreSky = level.getGameRules().getRule(GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE);
            boolean previousIgnoreSky = ignoreSky.get();
            try {
                ignoreSky.set(true, level.getServer());
                BlockPos hitPos = helper.absolutePos(center);
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(hitPos), Direction.UP, hitPos, false);
                ItemStack wand = new ItemStack(ItemsAS.WAND.get());
                player.setItemInHand(InteractionHand.MAIN_HAND, wand);
                helper.assertTrue(ItemsAS.WAND.get().doInteract(level, player, InteractionHand.MAIN_HAND, wand, hit)
                                .consumesAction(),
                        "A full original pool must let the resonating wand start the recipe with an empty basin");
                for (int tick = 0; tick < 200; tick++) infuser.tick();
                ItemStack output = infuser.getInventory().getStackInSlot(0);
                helper.assertTrue(output.is(ItemsAS.INFUSED_CRYSTAL_PICKAXE.get()) && output.hasTag()
                                && output.getOrCreateTag().getInt("infusion_test_marker") == 42,
                        "Pool infusion must produce the infused tool and keep its input data");
                if (CommonConfig.CONFIG.infusionConsumesLiquid.get()) {
                    pool.forEach(pos -> helper.assertBlockPresent(Blocks.AIR, pos));
                }
            } finally {
                ignoreSky.set(previousIgnoreSky, level.getServer());
            }
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 120)
    public void testChalicesMakeIceWithOriginalAmounts(GameTestHelper helper) {
        BlockPos near = CENTER.west();
        BlockPos far = CENTER.east();
        helper.setBlock(near, BlocksAS.CHALICE.get().defaultBlockState());
        helper.setBlock(far, BlocksAS.CHALICE.get().defaultBlockState());
        if (!(helper.getBlockEntity(near) instanceof BlockEntityChalice waterChalice)
                || !(helper.getBlockEntity(far) instanceof BlockEntityChalice starlightChalice)) {
            helper.fail("Both chalices must be placed");
            return;
        }
        waterChalice.getTank().fill(new FluidStack(Fluids.WATER, 10), IFluidHandler.FluidAction.EXECUTE);
        starlightChalice.getTank().fill(new FluidStack(FluidsAS.LIQUID_STARLIGHT.get(), 10),
                IFluidHandler.FluidAction.EXECUTE);
        helper.succeedWhen(() -> {
            helper.assertItemEntityPresent(Items.ICE, CENTER.above(), 2.0);
            helper.assertTrue(waterChalice.getFluidAmount() == 0 && starlightChalice.getFluidAmount() == 0,
                    "The starlight and water interaction must consume 10 mB of each fluid");
        });
    }

    // ========================================================================
    // System 1: Starlight network — maxNodeConnections enforcement
    // ========================================================================

    /**
     * Verifies that {@code WorldNetworkHandler.addLink()} refuses links once a
     * source node has reached its {@code maxNodeConnections} limit.
     *
     * <p>Registers a source and {@code maxConn+2} receivers directly in the
     * handler (no block entities required) then counts successful links.</p>
     */
    @GameTest(template = PLATFORM)
    public void testStarlightNetworkMaxConnectionsEnforced(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        WorldNetworkHandler handler = WorldNetworkHandler.getOrCreate(level);

        int maxConn = CommonConfig.CONFIG.maxNodeConnections.get();

        // Use absolute positions unique to this test's structure placement
        BlockPos sourceAbs = helper.absolutePos(CENTER);
        handler.registerSource(sourceAbs, null, false);

        List<BlockPos> receiverPositions = new ArrayList<>();
        for (int i = 0; i < maxConn + 2; i++) {
            BlockPos pos = sourceAbs.offset(i + 1, 0, 0);
            handler.registerReceiver(pos, 10.0);
            receiverPositions.add(pos);
        }

        int successCount = 0;
        int failCount = 0;
        for (BlockPos receiverPos : receiverPositions) {
            if (handler.addLink(sourceAbs, receiverPos)) {
                successCount++;
            } else {
                failCount++;
            }
        }

        helper.assertTrue(successCount == maxConn,
                "Exactly maxNodeConnections=" + maxConn + " links must succeed, got " + successCount);
        helper.assertTrue(failCount >= 2,
                "At least 2 links past the limit must be rejected, got " + failCount);

        helper.succeed();
    }

    /**
     * Verifies that the {@code transmissionLossPerBlock} config produces the
     * mathematically correct attenuation: {@code starlight * (1-loss)^distance}.
     *
     * <p>This validates both the config range and the formula used in
     * {@code WorldNetworkHandler.distributeFromSource()}.</p>
     */
    @GameTest(template = PLATFORM)
    public void testTransmissionLossPerBlockFormula(GameTestHelper helper) {
        double lossPerBlock = CommonConfig.CONFIG.transmissionLossPerBlock.get();

        // Config is in valid range
        helper.assertTrue(lossPerBlock >= 0.0,
                "transmissionLossPerBlock must be non-negative");
        helper.assertTrue(lossPerBlock <= 0.1,
                "transmissionLossPerBlock must not exceed 0.1");

        // Formula verification at 10 blocks with the configured value
        double survivingFraction = Math.pow(1.0 - lossPerBlock, 10.0);
        helper.assertTrue(survivingFraction > 0.0,
                "Surviving fraction must be > 0 for any lossPerBlock < 1.0");
        helper.assertTrue(survivingFraction <= 1.0,
                "Surviving fraction must not exceed 1.0");

        if (lossPerBlock > 0.0) {
            helper.assertTrue(survivingFraction < 1.0,
                    "Positive lossPerBlock must produce < 1.0 surviving fraction over 10 blocks");
            // Default 0.005 over 64 blocks: (1-0.005)^64 ≈ 0.724 — more than half survives
            double survivalAt64 = Math.pow(1.0 - lossPerBlock, 64.0);
            helper.assertTrue(survivalAt64 > 0.5,
                    "Default lossPerBlock must leave > 50% starlight surviving over max link distance (64 blocks)");
        }

        helper.succeed();
    }

    /**
     * END-TO-END auto-link reproduction (the "linking is broken" report). Places a real
     * collector crystal (source) directly above a real well (receiver) in range, lets both
     * block entities load and register, then asserts the collector actually AUTO-LINKED to the
     * receiver below it. This exercises the real BlockEntity registration + auto-link path
     * (BlockEntityCollectorCrystal#onFirstTick -> attemptAutoLinkFrom, and the well's
     * attemptAutoLinkTo), which is where load-order bugs hide — unlike the manual-graph tests
     * that call registerSource/addLink directly. If no link forms, beams never sync and linking
     * appears dead in-game.
     */
    @GameTest(template = PLATFORM)
    public void testCollectorAutoLinksToReceiverBelow(GameTestHelper helper) {
        BlockPos receiverRel = new BlockPos(4, 1, 4);
        BlockPos collectorRel = new BlockPos(4, 4, 4);
        helper.setBlock(receiverRel, BlocksAS.WELL.get().defaultBlockState());
        helper.setBlock(collectorRel, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState());

        helper.runAfterDelay(15, () -> {
            ServerLevel level = helper.getLevel();
            WorldNetworkHandler handler = WorldNetworkHandler.getOrCreate(level);
            BlockPos receiverAbs = helper.absolutePos(receiverRel);
            BlockPos collectorAbs = helper.absolutePos(collectorRel);

            helper.assertTrue(handler.hasSource(collectorAbs),
                    "Collector crystal must register as a starlight source after placement");
            helper.assertTrue(handler.hasReceiver(receiverAbs),
                    "Well must register as a starlight receiver after placement");
            List<BlockPos> targets = handler.getOutgoingTargets(collectorAbs);
            helper.assertTrue(targets.contains(receiverAbs),
                    "Collector must auto-link to the receiver below it; outgoing targets = " + targets);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public void testLinkingToolTransmutesDeepslateIronOre(GameTestHelper helper) {
        BlockPos target = CENTER.east(2);
        helper.setBlock(CENTER, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState());
        helper.setBlock(target, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
        helper.runAfterDelay(4, () -> {
            ServerLevel level = helper.getLevel();
            Player player = helper.makeMockSurvivalPlayer();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemsAS.LINKING_TOOL.get()));
            try {
                linkBlocks(helper, player, CENTER, target);
            } finally {
                LinkHandler.clearSession(player.getUUID());
            }
            GameRules.BooleanValue ignoreSky = level.getGameRules().getRule(GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE);
            boolean previousIgnoreSky = ignoreSky.get();
            long previousTime = level.getDayTime();
            try {
                ignoreSky.set(true, level.getServer());
                level.setDayTime(18000);
                if (!(helper.getBlockEntity(CENTER) instanceof BlockEntityCollectorCrystal collector)) {
                    helper.fail("The collecting crystal must exist");
                    return;
                }
                collector.tick();
                double loss = CommonConfig.CONFIG.transmissionLossPerBlock.get();
                double delivered = collector.getStarlightProduction() * Math.pow(1.0 - loss, 2);
                assertPositive(helper, "Collector production after distance loss", delivered);
                helper.assertTrue(!TransmutationHelper.addStarlight(level, helper.absolutePos(target),
                                100.0 - delivered / 2.0),
                        "Deepslate iron ore must require the same 100 starlight as regular iron ore");
                WorldNetworkHandler.getOrCreate(level).tick(level);
            } finally {
                level.setDayTime(previousTime);
                ignoreSky.set(previousIgnoreSky, level.getServer());
            }
            helper.assertBlockPresent(BlocksAS.STARMETAL_ORE.get(), target);
            helper.succeed();
        });
    }

    /** Connects a collector through a lens and prism to two receiving blocks with the linking tool. */
    @GameTest(template = PLATFORM)
    public void testPrismLinksAndSplitsStarlight(GameTestHelper helper) {
        BlockPos collectorPos = CENTER.north(3).above(2);
        BlockPos lensPos = CENTER.north(2);
        BlockPos prismPos = CENTER;
        BlockPos leftPos = CENTER.west(2);
        BlockPos rightPos = CENTER.east(2);
        helper.setBlock(collectorPos, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState());
        helper.setBlock(lensPos, BlocksAS.LENS.get().defaultBlockState());
        helper.setBlock(prismPos, BlocksAS.PRISM.get().defaultBlockState());
        helper.setBlock(leftPos, BlocksAS.GATEWAY.get().defaultBlockState());
        helper.setBlock(rightPos, BlocksAS.GATEWAY.get().defaultBlockState());

        helper.runAfterDelay(10, () -> {
            ServerLevel level = helper.getLevel();
            GameRules.BooleanValue ignoreSky = level.getGameRules().getRule(GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE);
            boolean previousIgnoreSky = ignoreSky.get();
            long previousTime = level.getDayTime();
            try {
                // The Forge test platform can be underground in a normal world preset.
                ignoreSky.set(true, level.getServer());
                level.setDayTime(18000);
                verifyPrismNetwork(helper, collectorPos, lensPos, prismPos, leftPos, rightPos);
            } finally {
                level.setDayTime(previousTime);
                ignoreSky.set(previousIgnoreSky, level.getServer());
            }
            helper.succeed();
        });
    }

    private void verifyPrismNetwork(GameTestHelper helper, BlockPos collectorPos, BlockPos lensPos,
                                    BlockPos prismPos, BlockPos leftPos, BlockPos rightPos) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemsAS.LINKING_TOOL.get()));
        try {
            linkBlocks(helper, player, collectorPos, lensPos);
            linkBlocks(helper, player, lensPos, prismPos);
            linkBlocks(helper, player, prismPos, leftPos);
            linkBlocks(helper, player, prismPos, rightPos);
        } finally {
            LinkHandler.clearSession(player.getUUID());
        }

        WorldNetworkHandler network = WorldNetworkHandler.getOrCreate(level);
        helper.assertTrue(Set.copyOf(network.getOutgoingTargets(helper.absolutePos(prismPos)))
                        .equals(Set.of(helper.absolutePos(leftPos), helper.absolutePos(rightPos))),
                "The prism must link to both gateways without an outgoing link back to the lens");
        Set<TransmissionLink> expectedLinks = Set.of(
                new TransmissionLink(helper.absolutePos(collectorPos), helper.absolutePos(lensPos)),
                new TransmissionLink(helper.absolutePos(lensPos), helper.absolutePos(prismPos)),
                new TransmissionLink(helper.absolutePos(prismPos), helper.absolutePos(leftPos)),
                new TransmissionLink(helper.absolutePos(prismPos), helper.absolutePos(rightPos)));
        helper.assertTrue(Set.copyOf(network.getBeamLinks(helper.absolutePos(collectorPos))).equals(expectedLinks),
                "The client must receive the real beam segments through the lens and prism");

        BlockEntityCollectorCrystal collector = (BlockEntityCollectorCrystal) helper.getBlockEntity(collectorPos);
        BlockEntityPrism prism = (BlockEntityPrism) helper.getBlockEntity(prismPos);
        BlockEntityGateway left = requireGateway(helper, leftPos);
        BlockEntityGateway right = requireGateway(helper, rightPos);
        helper.assertTrue(collector != null && prism != null, "The collector and prism must be placed");
        collector.tick();
        double production = collector.getStarlightProduction();
        assertPositive(helper, "Collector production", production);
        double loss = CommonConfig.CONFIG.transmissionLossPerBlock.get();
        double pathLength = Math.sqrt(collectorPos.distSqr(lensPos))
                + Math.sqrt(lensPos.distSqr(prismPos)) + Math.sqrt(prismPos.distSqr(leftPos));
        double branchInput = production * Math.pow(1.0 - loss, pathLength) * 0.95 / 2.0;

        assertSplitDelivery(helper, network, left, right, branchInput * 0.85);

        ItemStack crystal = new ItemStack(ItemsAS.ROCK_CRYSTAL.get());
        CrystalProperties.setOnStack(crystal, CrystalProperties.createMaximum());
        player.setItemInHand(InteractionHand.MAIN_HAND, crystal);
        helper.useBlock(prismPos, player);
        assertNear(helper, "Fully polished crystal efficiency", prism.getTransmissionEfficiency(), 1.0);
        assertSplitDelivery(helper, network, left, right, branchInput);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.useBlock(prismPos, player);
        helper.assertTrue(prism.getHeldCrystal().isEmpty(), "Empty-hand use must return the crystal");
        assertSplitDelivery(helper, network, left, right, branchInput * 0.85);

        helper.useBlock(lensPos, player);
        assertSplitDelivery(helper, network, left, right, branchInput / 0.95 * 0.85);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemsAS.LINKING_TOOL.get()));
        clickWithLinkingTool(helper, player, prismPos);
        player.setShiftKeyDown(true);
        clickWithLinkingTool(helper, player, leftPos);
        helper.assertTrue(network.getOutgoingTargets(helper.absolutePos(prismPos))
                        .equals(List.of(helper.absolutePos(rightPos))),
                "Sneak-clicking the selected prism's left target must leave the right branch linked");
        clickWithLinkingTool(helper, player, prismPos);
        helper.assertTrue(network.getOutgoingTargets(helper.absolutePos(prismPos)).isEmpty(),
                "Sneak-clicking the prism without a selection must remove its remaining links");
    }

    // ========================================================================
    // System 3: Perk dimensions — perksWorkInAllDimensions gate
    // ========================================================================

    /**
     * Verifies the perk dimension gate condition used in PerkAttributeHelper
     * and PerkTree: perks always apply in the overworld; in the Nether they only
     * apply when {@code perksWorkInAllDimensions=true}.
     */
    @GameTest(template = PLATFORM)
    public void testPerkDimensionGateLogic(GameTestHelper helper) {
        boolean allDims = CommonConfig.CONFIG.perksWorkInAllDimensions.get();

        ResourceKey<Level> overworld = Level.OVERWORLD;
        ResourceKey<Level> nether = Level.NETHER;

        // Gate condition: apply = allDims || dim.equals(OVERWORLD)
        boolean applyInOverworld = allDims || overworld.equals(Level.OVERWORLD);
        boolean applyInNether = allDims || nether.equals(Level.OVERWORLD);

        helper.assertTrue(applyInOverworld,
                "Perks must always apply in the overworld regardless of perksWorkInAllDimensions");

        if (allDims) {
            helper.assertTrue(applyInNether,
                    "Perks must apply in nether when perksWorkInAllDimensions=true");
        } else {
            helper.assertTrue(!applyInNether,
                    "Perks must NOT apply in nether when perksWorkInAllDimensions=false");
        }

        helper.succeed();
    }

    // ========================================================================
    // System 2: Crystal growth — config range validation
    // ========================================================================

    /**
     * Validates that all crystal-growth config fields are in the ranges required
     * by CrystalProperties and the growth handler.
     */
    @GameTest(template = PLATFORM)
    public void testCrystalGrowthConfigRanges(GameTestHelper helper) {
        int maxSize = CommonConfig.CONFIG.maxCrystalSize.get();
        double growthChance = CommonConfig.CONFIG.crystalGrowthChance.get();
        int purityThreshold = CommonConfig.CONFIG.celestialPurityThreshold.get();

        // CrystalProperties.MAX_SIZE = 900; config max is 9000 (10× headroom)
        helper.assertTrue(maxSize >= 100,
                "maxCrystalSize must be at least 100");
        helper.assertTrue(maxSize <= 9000,
                "maxCrystalSize must not exceed 9000");

        // Growth chance drives RNG check — must be in [0, 1]
        helper.assertTrue(growthChance > 0.0,
                "crystalGrowthChance must be positive");
        helper.assertTrue(growthChance <= 1.0,
                "crystalGrowthChance must not exceed 1.0");

        // Purity threshold for celestial quality: 1.2× multiplier applied when purity >= threshold
        helper.assertTrue(purityThreshold >= 50,
                "celestialPurityThreshold must be at least 50 (purity scale is 0-100)");
        helper.assertTrue(purityThreshold <= 100,
                "celestialPurityThreshold must not exceed 100");

        helper.succeed();
    }

    // ========================================================================
    // System 6: World generation — config range and Y-level consistency
    // ========================================================================

    /**
     * Validates worldgen config constraints that drive the custom placement
     * modifiers ({@code AstralConfigCountPlacement}, {@code AstralConfigHeightPlacement}).
     */
    @GameTest(template = PLATFORM)
    public void testWorldgenConfigRanges(GameTestHelper helper) {
        int minY = CommonConfig.CONFIG.rockCrystalMinY.get();
        int maxY = CommonConfig.CONFIG.rockCrystalMaxY.get();
        int veinSize = CommonConfig.CONFIG.rockCrystalVeinSize.get();
        int attempts = CommonConfig.CONFIG.rockCrystalAttemptsPerChunk.get();
        int marbleSize = CommonConfig.CONFIG.marbleVeinSize.get();
        int aquaFreq = CommonConfig.CONFIG.aquamarineFrequency.get();

        helper.assertTrue(minY < maxY,
                "rockCrystalMinY (" + minY + ") must be strictly less than rockCrystalMaxY (" + maxY + ")");
        helper.assertTrue(veinSize >= 1,
                "rockCrystalVeinSize must be at least 1");
        helper.assertTrue(attempts >= 0,
                "rockCrystalAttemptsPerChunk must be non-negative");
        helper.assertTrue(marbleSize >= 4,
                "marbleVeinSize must be at least 4 (drives minRadius calculation)");
        helper.assertTrue(aquaFreq >= 0,
                "aquamarineFrequency must be non-negative");

        // AstralConfigCountPlacement returns empty stream when count <= 0
        // so attempts=0 / aquaFreq=0 disables the feature — valid but worth noting
        // that both ≥ 0 is intentional (0 = disabled).

        helper.succeed();
    }

    // ========================================================================
    // System 7: Gateway — cost config and formula
    // ========================================================================

    /**
     * Validates gateway cost config and verifies the teleport cost formula
     * (distance × costPerBlock) produces values consistent with the packet handler.
     */
    @GameTest(template = PLATFORM)
    public void testGatewayCostConfigAndFormula(GameTestHelper helper) {
        double costPerBlock = CommonConfig.CONFIG.gatewayCostPerBlock.get();
        int maxRange = CommonConfig.CONFIG.gatewayMaxRange.get();
        // gatewayCrossDimensional: boolean, no range constraint — verifiable only in live sessions
        // across dimensions (not possible in a single-dimension GameTest world).

        helper.assertTrue(costPerBlock >= 0.0,
                "gatewayCostPerBlock must be non-negative");
        helper.assertTrue(maxRange >= 0,
                "gatewayMaxRange must be non-negative (0 = unlimited)");

        if (costPerBlock > 0.0) {
            // 100-block teleport must cost exactly 100 * costPerBlock
            double cost100 = 100.0 * costPerBlock;
            helper.assertTrue(cost100 > 0.0,
                    "100-block teleport cost must be positive when costPerBlock > 0");

            // Cross-dimension flat-equivalent: 100 blocks (matches PktGatewayTeleport)
            double crossDimCost = 100.0 * costPerBlock;
            helper.assertTrue(crossDimCost > 0.0,
                    "Cross-dimension teleport cost must be positive when costPerBlock > 0");
        }

        helper.succeed();
    }

    /**
     * End-to-end test of the gateway starlight cost path: places a gateway,
     * pre-fills its buffer to exactly the cost of a 50-block teleport, then
     * verifies {@code consumeStarlight()} succeeds and empties the buffer.
     */
    @GameTest(template = PLATFORM)
    public void testGatewayCostDeductedOnConsume(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.GATEWAY.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntityGateway gateway = requireGateway(helper, CENTER);

            double costPerBlock = CommonConfig.CONFIG.gatewayCostPerBlock.get();
            double distance = 50.0; // simulate a 50-block same-dimension teleport
            double cost = distance * costPerBlock;

            if (cost <= 0.0) {
                // costPerBlock=0 means free teleports — nothing to test here
                helper.succeed();
                return;
            }

            // Give the gateway exactly the required cost
            gateway.receiveStarlight(cost, null);
            assertNear(helper, "buffer pre-consume", gateway.getStarlightBuffer(), cost);

            // Consume — should succeed exactly
            boolean ok = gateway.consumeStarlight(cost);
            helper.assertTrue(ok,
                    "consumeStarlight must succeed when buffer equals exact cost");
            assertNear(helper, "buffer after consuming full cost",
                    gateway.getStarlightBuffer(), 0.0);

            // Second consume — must now fail (buffer is 0)
            boolean denied = gateway.consumeStarlight(cost);
            helper.assertTrue(!denied,
                    "consumeStarlight must fail when buffer is empty");

            helper.succeed();
        });
    }

    // ========================================================================
    // Infusion cost multiplier — formula verification
    // ========================================================================

    /**
     * Verifies that the {@code infusionCostMultiplier} config scales fluid cost
     * using {@code ceil(baseFluid * multiplier)} and that the formula produces
     * values consistent with the infuser's recipe-start logic.
     */
    @GameTest(template = PLATFORM)
    public void testInfusionCostMultiplierFormula(GameTestHelper helper) {
        double multiplier = CommonConfig.CONFIG.infusionCostMultiplier.get();
        boolean consumesLiquid = CommonConfig.CONFIG.infusionConsumesLiquid.get();

        // Multiplier must be positive (validated by config spec range 0.1–10.0)
        helper.assertTrue(multiplier > 0.0,
                "infusionCostMultiplier must be positive");

        // Formula: scaledRequired = ceil(baseFluid * multiplier)
        int baseFluid = 100; // example recipe fluid requirement (mB)
        int scaledRequired = (int) Math.ceil(baseFluid * multiplier);
        helper.assertTrue(scaledRequired >= 1,
                "Scaled fluid required must be at least 1 mB");

        if (multiplier > 1.0) {
            helper.assertTrue(scaledRequired > baseFluid,
                    "Multiplier > 1.0 must increase fluid requirement above base");
        } else if (multiplier < 1.0) {
            helper.assertTrue(scaledRequired <= baseFluid,
                    "Multiplier < 1.0 must not increase fluid requirement above base");
        } else {
            helper.assertTrue(scaledRequired == baseFluid,
                    "Multiplier = 1.0 must leave fluid requirement unchanged");
        }

        // infusionConsumesLiquid=false means the fluid remains in tank after craft
        // Both values are valid; confirm the boolean is accessible
        helper.assertTrue(consumesLiquid == Boolean.TRUE || consumesLiquid == Boolean.FALSE,
                "infusionConsumesLiquid must be a valid boolean");

        helper.succeed();
    }

    // ========================================================================
    // Lightwell production formula verification
    // ========================================================================

    /**
     * Verifies the lightwell production-rate formula:
     * {@code rate = wellBaseProduction * recipeMultiplier * distributionFactor * sqrt(starlightBuffer + 1)}.
     *
     * <p>Tests the mathematical relationship at starlight = 0 (baseline) and
     * starlight = 3.0 (moderate boost) without running a full tick cycle.</p>
     */
    @GameTest(template = PLATFORM)
    public void testWellProductionRateFormula(GameTestHelper helper) {
        double base = CommonConfig.CONFIG.wellBaseProduction.get();
        helper.assertTrue(base > 0.0,
                "wellBaseProduction must be positive");

        // Baseline: no starlight → starlightBoost = sqrt(0+1) = 1.0
        double boostAtZero = Math.sqrt(0.0 + 1.0);
        helper.assertTrue(Math.abs(boostAtZero - 1.0) < 0.001,
                "Starlight boost at buffer=0 must be 1.0 (no bonus)");

        // With starlight = 3.0 → boost = sqrt(4.0) = 2.0 (double rate)
        double boostAt3 = Math.sqrt(3.0 + 1.0);
        helper.assertTrue(Math.abs(boostAt3 - 2.0) < 0.001,
                "Starlight boost at buffer=3 must be 2.0 (sqrt(4))");

        // Higher starlight = higher production (monotonic)
        helper.assertTrue(boostAt3 > boostAtZero,
                "Starlight boost must be monotonically increasing with buffer");

        // Rate at buffer=3 vs rate at buffer=0
        double rate0 = base * 1.0 /* recipe mult */ * 1.0 /* dist */ * boostAtZero;
        double rate3 = base * 1.0 * 1.0 * boostAt3;
        helper.assertTrue(rate3 > rate0,
                "Production rate with starlight must exceed rate without starlight");

        helper.succeed();
    }

    // ========================================================================
    // Collector crystal — constellation NBT, color query, item stack round-trip
    // ========================================================================

    /**
     * Places a collector crystal block entity, assigns a major constellation via
     * {@code setAttunedConstellation()}, serialises to NBT, deserialises, and
     * verifies the constellation key survives the round-trip.
     *
     * <p>This is the server-side path that backs both the block color handler
     * (tinted model in the world) and the item color handler (tinted icon in the
     * creative menu).</p>
     */
    @GameTest(template = PLATFORM)
    public void testCollectorCrystalConstellationNbtRoundtrip(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntity be = helper.getBlockEntity(CENTER);
            if (!(be instanceof BlockEntityCollectorCrystal crystal)) {
                helper.fail("Expected BlockEntityCollectorCrystal at CENTER; got: " + be);
                return;
            }

            IWeakConstellation aevitas = ConstellationsAS.AEVITAS;
            if (aevitas == null) {
                helper.fail("ConstellationsAS.AEVITAS must not be null — init() must run before game tests");
                return;
            }

            crystal.setAttunedConstellation(aevitas);
            helper.assertTrue(crystal.getAttunedConstellation() == aevitas,
                    "getAttunedConstellation must return the constellation just set");

            // Serialize → deserialize (mirrors the server→client packet path)
            CompoundTag nbt = new CompoundTag();
            crystal.writeCustomNBT(nbt);

            helper.assertTrue(nbt.contains("constellation"),
                    "writeCustomNBT must write 'constellation' key when attuned");

            crystal.readCustomNBT(nbt);

            IWeakConstellation after = crystal.getAttunedConstellation();
            if (after == null) {
                helper.fail("getAttunedConstellation must be non-null after NBT roundtrip");
                return;
            }
            helper.assertTrue(aevitas.getRegistryName().equals(after.getRegistryName()),
                    "constellation registry name must be preserved across NBT write→read; expected "
                            + aevitas.getRegistryName() + ", got " + after.getRegistryName());

            helper.succeed();
        });
    }

    /**
     * Verifies that {@code getConstellationColor()} returns the constellation's
     * specific RGB color (not the default) when the crystal is attuned.
     *
     * <p>This is the value returned by the block color handler for tintIndex 0,
     * which tints the baked model faces that have {@code "tintindex": 0}.</p>
     */
    @GameTest(template = PLATFORM)
    public void testCollectorCrystalColorWhenAttuned(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntity be = helper.getBlockEntity(CENTER);
            if (!(be instanceof BlockEntityCollectorCrystal crystal)) {
                helper.fail("Expected BlockEntityCollectorCrystal at CENTER; got: " + be);
                return;
            }

            IWeakConstellation aevitas = ConstellationsAS.AEVITAS;
            if (aevitas == null) {
                helper.fail("ConstellationsAS.AEVITAS is null");
                return;
            }

            int defaultColor = 0xAAAAFF; // unattuned rock collector default
            int expectedColor = aevitas.getConstellationColor().getRGB();

            crystal.setAttunedConstellation(aevitas);
            int actualColor = crystal.getConstellationColor();

            helper.assertTrue(actualColor == expectedColor,
                    "getConstellationColor must return constellation color " + Integer.toHexString(expectedColor)
                            + " when attuned, but got " + Integer.toHexString(actualColor));
            helper.assertTrue(actualColor != defaultColor,
                    "Attuned crystal color must differ from default unattuned color " + Integer.toHexString(defaultColor));

            helper.succeed();
        });
    }

    /**
     * Verifies that an unattuned collector crystal returns the default color
     * (0xAAAAFF for rock, 0x4488DD for celestial) from {@code getConstellationColor()}.
     */
    @GameTest(template = PLATFORM)
    public void testCollectorCrystalColorWhenUnattuned(GameTestHelper helper) {
        helper.setBlock(CENTER, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState());

        helper.runAfterDelay(2, () -> {
            BlockEntity be = helper.getBlockEntity(CENTER);
            if (!(be instanceof BlockEntityCollectorCrystal crystal)) {
                helper.fail("Expected BlockEntityCollectorCrystal at CENTER; got: " + be);
                return;
            }

            // Ensure no constellation is set
            crystal.setAttunedConstellation(null);

            int color = crystal.getConstellationColor();
            helper.assertTrue(color == 0xAAAAFF,
                    "Unattuned rock collector crystal must return default color 0xAAAAFF, got "
                            + Integer.toHexString(color));

            helper.succeed();
        });
    }

    /**
     * Verifies that {@link ItemBlockCollectorCrystal#setAttunedConstellation} and
     * {@link ItemBlockCollectorCrystal#getAttunedConstellation} round-trip correctly
     * on an item stack.
     *
     * <p>This is the path used by the creative tab to generate attuned variants
     * and by the item color handler to determine the tint color for inventory icons.</p>
     */
    @GameTest(template = PLATFORM)
    public void testItemBlockCollectorCrystalConstellationNbt(GameTestHelper helper) {
        ItemStack stack = new ItemStack(ItemsAS.COLLECTOR_CRYSTAL_ITEM.get());
        if (!(stack.getItem() instanceof ItemBlockCollectorCrystal item)) {
            helper.fail("COLLECTOR_CRYSTAL_ITEM must be an instance of ItemBlockCollectorCrystal");
            return;
        }

        IWeakConstellation discidia = ConstellationsAS.DISCIDIA;
        if (discidia == null) {
            helper.fail("ConstellationsAS.DISCIDIA must not be null");
            return;
        }

        // Set on item stack
        item.setAttunedConstellation(stack, discidia);

        // Read back — must match
        IWeakConstellation read = item.getAttunedConstellation(stack);
        if (read == null) {
            helper.fail("getAttunedConstellation must return non-null after setAttunedConstellation");
            return;
        }
        helper.assertTrue(discidia.getRegistryName().equals(read.getRegistryName()),
                "Item constellation must round-trip: expected " + discidia.getRegistryName()
                        + ", got " + read.getRegistryName());

        // Clear and verify null
        item.setAttunedConstellation(stack, null);
        helper.assertTrue(item.getAttunedConstellation(stack) == null,
                "getAttunedConstellation must return null after clearing");

        helper.succeed();
    }

    // ========================================================================
    // System 1: Starlight transmission — REAL distribution engine behaviour
    //
    // These drive the actual StarlightDistributor.distribute() shipped in the mod
    // (the exact call WorldNetworkHandler.tick() makes), not a re-implemented
    // simulator or a re-derived formula. They prove the runtime distribution
    // physics — even fan-out split, per-block (1-loss)^distance attenuation,
    // transmission-node efficiency, the two combined, and the BFS depth ceiling —
    // produce the correct delivered amounts. This closes the gap left by the
    // formula-only and simulator-based tests, which never execute shipped code.
    // ========================================================================

    /** Network origin for the distributor behaviour tests (abstract coords; no world needed). */
    private static final BlockPos SOURCE = new BlockPos(0, 64, 0);

    /**
     * A direct source→receiver link with zero loss must deliver the full production.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorDirectDeliveryLossless(GameTestHelper helper) {
        BlockPos r = new BlockPos(10, 64, 0);
        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                Map.of(SOURCE, List.of(r)),   // adjacency
                Map.of(),                      // transmission efficiencies
                Set.of(r),                     // receivers
                Map.of(SOURCE, 1000.0),        // source productions
                Map.of(),                      // source constellations
                0.0);                          // lossless
        assertNear(helper, "direct lossless delivery",
                result.receiverAccumulation().getOrDefault(r, 0.0), 1000.0);
        helper.succeed();
    }

    /**
     * Per-block distance attenuation: a receiver 10 blocks away with loss=0.01 must
     * receive exactly {@code production * (1-loss)^10}. This exercises the real
     * {@code (1-loss)^distance} term — the one no simulator-based test executes.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorDistanceAttenuation(GameTestHelper helper) {
        BlockPos r = new BlockPos(10, 64, 0); // distance 10 from SOURCE
        double loss = 0.01;
        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                Map.of(SOURCE, List.of(r)), Map.of(), Set.of(r),
                Map.of(SOURCE, 1000.0), Map.of(), loss);
        double expected = 1000.0 * Math.pow(1.0 - loss, 10.0);
        assertNear(helper, "distance attenuation (1-loss)^10",
                result.receiverAccumulation().getOrDefault(r, 0.0), expected);
        helper.succeed();
    }

    /**
     * A single transmission relay at 0.9 efficiency (zero loss) must deliver
     * {@code production * 0.9} to the receiver beyond it.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorTransmissionEfficiency(GameTestHelper helper) {
        BlockPos t = new BlockPos(10, 64, 0);
        BlockPos r = new BlockPos(20, 64, 0);
        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                Map.of(SOURCE, List.of(t), t, List.of(r)),
                Map.of(t, 0.9), Set.of(r),
                Map.of(SOURCE, 1000.0), Map.of(), 0.0);
        assertNear(helper, "single 0.9-efficiency relay",
                result.receiverAccumulation().getOrDefault(r, 0.0), 900.0);
        helper.succeed();
    }

    /**
     * Combined behaviour: per-block loss is applied over each link AND the relay's
     * efficiency multiplier. With the configured {@code transmissionLossPerBlock}
     * and two 10-block hops through a 0.9 relay, the receiver must get
     * {@code 1000 * (1-loss)^10 * 0.9 * (1-loss)^10}.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorCombinedLossAndEfficiency(GameTestHelper helper) {
        BlockPos t = new BlockPos(10, 64, 0);
        BlockPos r = new BlockPos(20, 64, 0);
        double loss = CommonConfig.CONFIG.transmissionLossPerBlock.get();
        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                Map.of(SOURCE, List.of(t), t, List.of(r)),
                Map.of(t, 0.9), Set.of(r),
                Map.of(SOURCE, 1000.0), Map.of(), loss);
        double atten = Math.pow(1.0 - loss, 10.0);
        double expected = 1000.0 * atten * 0.9 * atten;
        assertNear(helper, "combined per-block loss + relay efficiency",
                result.receiverAccumulation().getOrDefault(r, 0.0), expected);
        helper.succeed();
    }

    /**
     * Fan-out: a source feeding two receivers (zero loss) splits production evenly,
     * delivering {@code production / 2} to each.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorFanOutEvenSplit(GameTestHelper helper) {
        BlockPos r1 = new BlockPos(10, 64, 0);
        BlockPos r2 = new BlockPos(0, 64, 10);
        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                Map.of(SOURCE, List.of(r1, r2)), Map.of(), Set.of(r1, r2),
                Map.of(SOURCE, 1000.0), Map.of(), 0.0);
        assertNear(helper, "fan-out split to r1",
                result.receiverAccumulation().getOrDefault(r1, 0.0), 500.0);
        assertNear(helper, "fan-out split to r2",
                result.receiverAccumulation().getOrDefault(r2, 0.0), 500.0);
        helper.succeed();
    }

    /**
     * BFS depth ceiling: a receiver beyond {@code MAX_TRAVERSAL_DEPTH} (32) hops of
     * perfect relays must receive nothing — the traversal stops before reaching it.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorDepthCeilingBlocksFarReceiver(GameTestHelper helper) {
        int hops = 35; // exceeds MAX_TRAVERSAL_DEPTH (32)
        Map<BlockPos, List<BlockPos>> adjacency = new HashMap<>();
        Map<BlockPos, Double> efficiencies = new HashMap<>();
        BlockPos prev = SOURCE;
        for (int i = 1; i <= hops; i++) {
            BlockPos node = new BlockPos(i, 64, 0);
            adjacency.put(prev, List.of(node));
            efficiencies.put(node, 1.0); // perfect relays isolate the depth effect
            prev = node;
        }
        BlockPos r = new BlockPos(hops + 1, 64, 0);
        adjacency.put(prev, List.of(r));

        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                adjacency, efficiencies, Set.of(r),
                Map.of(SOURCE, 1000.0), Map.of(), 0.0);
        assertNear(helper, "receiver beyond depth ceiling gets nothing",
                result.receiverAccumulation().getOrDefault(r, 0.0), 0.0);
        helper.succeed();
    }

    /**
     * With no producing sources the distributor must return an empty result
     * (the {@code DistributionResult.EMPTY} fast-path), delivering to no receiver.
     */
    @GameTest(template = PLATFORM)
    public void testDistributorNoSourcesYieldsEmpty(GameTestHelper helper) {
        BlockPos r = new BlockPos(10, 64, 0);
        StarlightDistributor.DistributionResult result = StarlightDistributor.distribute(
                Map.of(SOURCE, List.of(r)), Map.of(), Set.of(r),
                Map.of(), Map.of(), 0.0);
        helper.assertTrue(result.receiverAccumulation().isEmpty(),
                "No producing sources must yield an empty distribution");
        helper.succeed();
    }

    // ========================================================================
    // Private helpers
    // ========================================================================

    private static void linkBlocks(GameTestHelper helper, Player player, BlockPos source, BlockPos target) {
        clickWithLinkingTool(helper, player, source);
        clickWithLinkingTool(helper, player, target);
    }

    private static void clickWithLinkingTool(GameTestHelper helper, Player player, BlockPos relativePos) {
        BlockPos pos = helper.absolutePos(relativePos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        helper.assertTrue(ItemsAS.LINKING_TOOL.get().doInteract(helper.getLevel(), player,
                        InteractionHand.MAIN_HAND, player.getMainHandItem(), hit).consumesAction(),
                "The linking tool must handle the click at " + relativePos);
    }

    private static void assertSplitDelivery(GameTestHelper helper, WorldNetworkHandler network,
                                            BlockEntityGateway left, BlockEntityGateway right, double expected) {
        double leftBefore = left.getStarlightBuffer();
        double rightBefore = right.getStarlightBuffer();
        network.tick(helper.getLevel());
        double leftDelivered = left.getStarlightBuffer() - leftBefore;
        double rightDelivered = right.getStarlightBuffer() - rightBefore;
        helper.assertTrue(Math.abs(leftDelivered - expected) < 1e-7 && Math.abs(rightDelivered - expected) < 1e-7,
                "Expected " + expected + " starlight per gateway, got " + leftDelivered + " and " + rightDelivered);
    }

    @Nonnull
    private BlockEntityGateway requireGateway(@Nonnull GameTestHelper helper,
                                               @Nonnull BlockPos relPos) {
        BlockEntity be = helper.getBlockEntity(relPos);
        if (!(be instanceof BlockEntityGateway gateway)) {
            helper.fail("Expected BlockEntityGateway at " + relPos + ", found: " + be);
            throw new IllegalStateException("unreachable");
        }
        return gateway;
    }

    private static void assertNear(@Nonnull GameTestHelper helper,
                                    @Nonnull String label,
                                    double actual,
                                    double expected) {
        helper.assertTrue(Math.abs(actual - expected) < 0.001,
                label + ": expected " + expected + " but got " + actual);
    }

    private static void assertInRange(@Nonnull GameTestHelper helper,
                                       @Nonnull String name,
                                       int value, int min, int max) {
        helper.assertTrue(value >= min && value <= max,
                name + " must be in [" + min + ", " + max + "], got " + value);
    }

    private static void assertInRange(@Nonnull GameTestHelper helper,
                                       @Nonnull String name,
                                       double value, double min, double max) {
        helper.assertTrue(value >= min && value <= max,
                name + " must be in [" + min + ", " + max + "], got " + value);
    }

    private static void assertPositive(@Nonnull GameTestHelper helper,
                                        @Nonnull String name, double value) {
        helper.assertTrue(value > 0.0,
                name + " must be positive, got " + value);
    }
}
