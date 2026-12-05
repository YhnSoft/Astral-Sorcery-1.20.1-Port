/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.lib;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.block.tile.BlockAltar;
import hellfirepvp.astralsorcery.common.block.tile.fountain.BlockFountainPrime;
import hellfirepvp.astralsorcery.common.lib.structure.MatchableState;
import hellfirepvp.astralsorcery.common.lib.structure.PatternBlockArray;
import hellfirepvp.astralsorcery.common.tile.BlockEntityCollectorCrystal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nonnull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Defines all multiblock structure patterns for Astral Sorcery.
 * These patterns are used to validate whether the correct blocks
 * surround altars, pedestals, and other multiblock machines.
 *
 * <p>Patterns are defined as relative offsets from the center block
 * (the altar/pedestal block entity). Matching is done block-by-block
 * using {@link PatternBlockArray#matches(net.minecraft.world.level.Level, net.minecraft.core.BlockPos)}.</p>
 *
 * <p>Replaces ObserverLib pattern definitions. All patterns are built
 * lazily on first access (after block registry is frozen) to avoid
 * RegistryObject resolution during class loading.</p>
 */
public final class StructuresAS {

    private StructuresAS() {}

    private static final List<PatternBlockArray> ALL_PATTERNS = new ArrayList<>();

    // Patterns are built lazily to avoid RegistryObject resolution at class-load time
    private static boolean initialized = false;

    private static PatternBlockArray patternAltarDiscovery;
    private static PatternBlockArray patternAltarAttunement;
    private static PatternBlockArray patternAltarConstellation;
    private static PatternBlockArray patternAltarRadiance;
    private static PatternBlockArray patternAttunementAltar;
    private static PatternBlockArray patternInfuser;
    private static PatternBlockArray patternRitualPedestal;
    private static PatternBlockArray patternGateway;
    private static PatternBlockArray patternFountain;
    private static PatternBlockArray patternTreeBeacon;
    private static PatternBlockArray patternEnhancedCollectorCrystal;
    private static PatternBlockArray patternSpectralRelay;

    /**
     * Initialize all structure patterns. Must be called after registry freeze
     * (e.g., during FMLCommonSetupEvent).
     */
    public static void init() {
        if (initialized) return;
        initialized = true;

        patternAltarDiscovery = buildAltarDiscovery();
        patternAltarAttunement = buildAltarAttunement();
        patternAltarConstellation = buildAltarConstellation();
        patternAltarRadiance = buildAltarRadiance();
        patternAttunementAltar = buildAttunementAltar();
        patternInfuser = buildInfuser();
        patternRitualPedestal = buildRitualPedestal();
        patternGateway = buildGateway();
        patternFountain = buildFountain();
        patternTreeBeacon = buildTreeBeacon();
        patternEnhancedCollectorCrystal = buildEnhancedCollectorCrystal();
        patternSpectralRelay = buildSpectralRelay();
    }

    // ---- Accessors ----

    public static PatternBlockArray getAltarDiscovery() { ensureInit(); return patternAltarDiscovery; }
    public static PatternBlockArray getAltarAttunement() { ensureInit(); return patternAltarAttunement; }
    public static PatternBlockArray getAltarConstellation() { ensureInit(); return patternAltarConstellation; }
    public static PatternBlockArray getAltarRadiance() { ensureInit(); return patternAltarRadiance; }
    public static PatternBlockArray getAttunementAltar() { ensureInit(); return patternAttunementAltar; }
    public static PatternBlockArray getInfuser() { ensureInit(); return patternInfuser; }
    public static PatternBlockArray getRitualPedestal() { ensureInit(); return patternRitualPedestal; }
    public static PatternBlockArray getGateway() { ensureInit(); return patternGateway; }
    public static PatternBlockArray getFountain() { ensureInit(); return patternFountain; }
    public static PatternBlockArray getTreeBeacon() { ensureInit(); return patternTreeBeacon; }
    public static PatternBlockArray getEnhancedCollectorCrystal() { ensureInit(); return patternEnhancedCollectorCrystal; }
    public static PatternBlockArray getSpectralRelay() { ensureInit(); return patternSpectralRelay; }

    /**
     * Returns an unmodifiable list of all registered patterns.
     */
    public static List<PatternBlockArray> getAllPatterns() {
        ensureInit();
        return Collections.unmodifiableList(ALL_PATTERNS);
    }

    private static void ensureInit() {
        if (!initialized) {
            init();
        }
    }

    // ========================================================================
    // Pattern builders
    // ========================================================================

    private static PatternBlockArray buildSpectralRelay() {
        PatternBlockArray pattern = register("spectral_relay");
        BlockState chiseled = BlocksAS.MARBLE_CHISELED.get().defaultBlockState();
        BlockState arch = BlocksAS.MARBLE_ARCH.get().defaultBlockState();

        pattern.addBlock(BlocksAS.SPECTRAL_RELAY.get().defaultBlockState(), 0, 0, 0);
        pattern.addBlock(BlocksAS.BLACK_MARBLE_RAW.get().defaultBlockState(), 0, -1, 0);
        for (int x : new int[]{-1, 1}) {
            for (int z : new int[]{-1, 1}) {
                pattern.addBlock(chiseled, x, -1, z);
            }
            pattern.addBlock(arch, x, -1, 0);
            pattern.addBlock(arch, 0, -1, x);
        }
        return pattern;
    }

    private static PatternBlockArray buildAltarDiscovery() {
        return register("altar_discovery");
    }

    private static PatternBlockArray buildAltarAttunement() {
        PatternBlockArray pattern = register("altar_attunement");
        BlockState chiseled = BlocksAS.MARBLE_CHISELED.get().defaultBlockState();
        BlockState bricks = BlocksAS.MARBLE_BRICKS.get().defaultBlockState();
        BlockState arch = BlocksAS.MARBLE_ARCH.get().defaultBlockState();
        BlockState sooty = BlocksAS.BLACK_MARBLE_RAW.get().defaultBlockState();
        BlockState pillar = BlocksAS.MARBLE_PILLAR.get().defaultBlockState();

        pattern.addBlockCube(sooty, -3, -1, -3, 3, -1, 3);
        for (int i = -3; i <= 3; i++) {
            pattern.addBlock(arch, i, -1, -4);
            pattern.addBlock(arch, i, -1, 4);
            pattern.addBlock(arch, -4, -1, i);
            pattern.addBlock(arch, 4, -1, i);
            pattern.addBlock(bricks, i, -1, -3);
            pattern.addBlock(bricks, i, -1, 3);
            pattern.addBlock(bricks, -3, -1, i);
            pattern.addBlock(bricks, 3, -1, i);
        }
        for (int x : new int[]{-3, 3}) {
            for (int z : new int[]{-3, 3}) {
                pattern.addBlock(chiseled, x, -1, z);
                pattern.addBlock(pillar, x, 0, z);
                pattern.addBlock(pillar, x, 1, z);
                pattern.addBlock(chiseled, x, 2, z);
            }
        }
        pattern.addBlock(bricks, -2, -1, 0);
        pattern.addBlock(bricks, 2, -1, 0);
        pattern.addBlock(bricks, 0, -1, -2);
        pattern.addBlock(bricks, 0, -1, 2);
        addAltarCenter(pattern, BlockAltar.AltarType.ATTUNEMENT);
        return pattern;
    }

    private static PatternBlockArray buildAltarConstellation() {
        PatternBlockArray pattern = register("altar_constellation");
        BlockState bricks = BlocksAS.MARBLE_BRICKS.get().defaultBlockState();
        BlockState sooty = BlocksAS.BLACK_MARBLE_RAW.get().defaultBlockState();
        BlockState raw = BlocksAS.MARBLE_RAW.get().defaultBlockState();
        BlockState runed = BlocksAS.MARBLE_RUNED.get().defaultBlockState();
        BlockState pillar = BlocksAS.MARBLE_PILLAR.get().defaultBlockState();
        BlockState chiseled = BlocksAS.MARBLE_CHISELED.get().defaultBlockState();

        pattern.addBlockCube(bricks, -4, -1, -4, 4, -1, 4);
        pattern.addBlockCube(sooty, -3, -1, -3, 3, -1, 3);
        for (int x : new int[]{-1, 1}) {
            for (int z : new int[]{-1, 1}) {
                pattern.addBlock(raw, 4 * x, -1, 4 * z);
                pattern.addBlock(raw, 4 * x, -1, 3 * z);
                pattern.addBlock(raw, 3 * x, -1, 4 * z);
                pattern.addBlock(bricks, 5 * x, -1, 5 * z);
                for (int i = 3; i <= 4; i++) {
                    pattern.addBlock(bricks, 5 * x, -1, i * z);
                    pattern.addBlock(bricks, i * x, -1, 5 * z);
                }
                pattern.addBlock(runed, 4 * x, 0, 4 * z);
                pattern.addBlock(pillar, 4 * x, 1, 4 * z);
                pattern.addBlock(pillar, 4 * x, 2, 4 * z);
                pattern.addBlock(chiseled, 4 * x, 3, 4 * z);
            }
        }
        addAltarCenter(pattern, BlockAltar.AltarType.CONSTELLATION);
        return pattern;
    }

    private static PatternBlockArray buildAltarRadiance() {
        PatternBlockArray pattern = register("altar_radiance");
        patternAltarConstellation.getPattern().forEach((pos, state) ->
                pattern.addBlock(state, pos.getX(), pos.getY(), pos.getZ()));
        addAltarCenter(pattern, BlockAltar.AltarType.RADIANCE);

        BlockState bricks = BlocksAS.MARBLE_BRICKS.get().defaultBlockState();
        for (int x : new int[]{-1, 1}) {
            for (int z : new int[]{-1, 1}) {
                pattern.addBlock(bricks, 4 * x, 3, 3 * z);
                pattern.addBlock(bricks, 3 * x, 3, 4 * z);
                pattern.addBlock(bricks, 3 * x, 4, 3 * z);
                for (int i = 1; i <= 2; i++) {
                    pattern.addBlock(bricks, 3 * x, 4, i * z);
                    pattern.addBlock(bricks, i * x, 4, 3 * z);
                }
            }
        }
        return pattern;
    }

    private static void addAltarCenter(PatternBlockArray pattern, BlockAltar.AltarType tier) {
        BlockState altar = BlocksAS.ALTAR.get().defaultBlockState().setValue(BlockAltar.ALTAR_TYPE, tier);
        pattern.addBlock(new MatchableState() {
            @Override
            public boolean matches(@Nonnull BlockState state) {
                return state == altar;
            }

            @Override
            @Nonnull
            public BlockState getDescriptiveState(long tick) {
                return altar;
            }
        }, 0, 0, 0);
    }

    /**
     * Attunement altar: the constellation attunement structure.
     * Uses a circular marble platform with sodalite (marble_chiseled) pillars.
     */
    private static PatternBlockArray buildAttunementAltar() {
        PatternBlockArray pattern = register("attunement_altar");
        // Circular marble platform at y=-1
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx * dx + dz * dz <= 10) { // Circular radius ~3.1
                    pattern.addBlock(BlocksAS.MARBLE_RAW.get().defaultBlockState(), dx, -1, dz);
                }
            }
        }

        // Chiseled marble pillars at cardinal +3 positions
        for (int y = 0; y <= 2; y++) {
            pattern.addBlock(BlocksAS.MARBLE_CHISELED.get().defaultBlockState(), 3, y, 0);
            pattern.addBlock(BlocksAS.MARBLE_CHISELED.get().defaultBlockState(), -3, y, 0);
            pattern.addBlock(BlocksAS.MARBLE_CHISELED.get().defaultBlockState(), 0, y, 3);
            pattern.addBlock(BlocksAS.MARBLE_CHISELED.get().defaultBlockState(), 0, y, -3);
        }
        return pattern;
    }

    /**
     * Starlight infuser: marble platform with a liquid starlight pool.
     */
    private static PatternBlockArray buildInfuser() {
        PatternBlockArray pattern = register("infuser");
        pattern.addBlock(BlocksAS.INFUSER.get().defaultBlockState(), 0, 0, 0);
        pattern.addBlock(net.minecraft.world.level.block.Blocks.LAPIS_BLOCK.defaultBlockState(), 0, -1, 0);
        addSquareBorder(pattern, BlocksAS.MARBLE_RAW.get().defaultBlockState(), 2, -2);
        addSquareBorder(pattern, BlocksAS.MARBLE_RUNED.get().defaultBlockState(), 1, -1);

        BlockState runed = BlocksAS.MARBLE_RUNED.get().defaultBlockState();
        for (int offset = -1; offset <= 1; offset++) {
            pattern.addBlock(runed, offset, -1, -3);
            pattern.addBlock(runed, offset, -1, 3);
            pattern.addBlock(runed, -3, -1, offset);
            pattern.addBlock(runed, 3, -1, offset);
        }

        BlockState pillars = BlocksAS.MARBLE_PILLAR.get().defaultBlockState();
        BlockState chiseled = BlocksAS.MARBLE_CHISELED.get().defaultBlockState();
        for (int x = -2; x <= 2; x += 4) {
            for (int z = -2; z <= 2; z += 4) {
                pattern.addBlock(chiseled, x, -1, z);
                pattern.addBlock(pillars, x, 0, z);
                pattern.addBlock(chiseled, x, 1, z);
            }
        }
        return pattern;
    }

    private static void addSquareBorder(PatternBlockArray pattern, BlockState state, int radius, int y) {
        for (int i = -radius; i <= radius; i++) {
            pattern.addBlock(state, i, y, -radius);
            pattern.addBlock(state, i, y, radius);
            pattern.addBlock(state, -radius, y, i);
            pattern.addBlock(state, radius, y, i);
        }
    }

    /**
     * Ritual pedestal: marble ring with pillar supports.
     */
    private static PatternBlockArray buildRitualPedestal() {
        PatternBlockArray pattern = register("ritual_pedestal");
        // Marble ring at y=-1
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    pattern.addBlock(BlocksAS.MARBLE_RAW.get().defaultBlockState(), dx, -1, dz);
                }
            }
        }
        // Pillar at each cardinal +2
        pattern.addBlock(BlocksAS.MARBLE_PILLAR.get().defaultBlockState(), 2, 0, 0);
        pattern.addBlock(BlocksAS.MARBLE_PILLAR.get().defaultBlockState(), -2, 0, 0);
        pattern.addBlock(BlocksAS.MARBLE_PILLAR.get().defaultBlockState(), 0, 0, 2);
        pattern.addBlock(BlocksAS.MARBLE_PILLAR.get().defaultBlockState(), 0, 0, -2);
        return pattern;
    }

    /**
     * Gateway: celestial gateway teleportation structure.
     * A sooty marble floor with a marble arch border and engraved corners.
     */
    private static PatternBlockArray buildGateway() {
        PatternBlockArray pattern = register("gateway");
        pattern.addBlock(BlocksAS.GATEWAY.get().defaultBlockState(), 0, 0, 0);
        pattern.addBlockCube(BlocksAS.BLACK_MARBLE_RAW.get().defaultBlockState(), -2, -1, -2, 2, -1, 2);
        addSquareBorder(pattern, BlocksAS.MARBLE_ARCH.get().defaultBlockState(), 3, -1);
        for (int x = -3; x <= 3; x += 6) {
            for (int z = -3; z <= 3; z += 6) {
                pattern.addBlock(BlocksAS.MARBLE_RUNED.get().defaultBlockState(), x, -1, z);
                pattern.addBlock(BlocksAS.MARBLE_ENGRAVED.get().defaultBlockState(), x, 0, z);
            }
        }
        return pattern;
    }

    /**
     * Fountain: starlight fountain prime.
     */
    private static PatternBlockArray buildFountain() {
        PatternBlockArray pattern = register("fountain");
        // 3x3 marble base at y=-1
        pattern.addBlockCube(BlocksAS.MARBLE_RAW.get().defaultBlockState(),
                -1, -1, -1, 1, -1, 1);
        // Override center (0,-1,0): accept marble_raw OR any BlockFountainPrime placed by the player
        pattern.addBlock(new MatchableState() {
            @Override
            @Nonnull
            public BlockState getDescriptiveState(long tick) {
                return BlocksAS.MARBLE_RAW.get().defaultBlockState();
            }

            @Override
            public boolean matches(@Nonnull BlockState state) {
                return state.getBlock() == BlocksAS.MARBLE_RAW.get()
                        || state.getBlock() instanceof BlockFountainPrime;
            }
        }, 0, -1, 0);
        // Engraved corners at y=0
        pattern.addBlock(BlocksAS.MARBLE_ENGRAVED.get().defaultBlockState(), -1, 0, -1);
        pattern.addBlock(BlocksAS.MARBLE_ENGRAVED.get().defaultBlockState(), 1, 0, -1);
        pattern.addBlock(BlocksAS.MARBLE_ENGRAVED.get().defaultBlockState(), -1, 0, 1);
        pattern.addBlock(BlocksAS.MARBLE_ENGRAVED.get().defaultBlockState(), 1, 0, 1);
        return pattern;
    }

    /**
     * Tree beacon: infused wood frame around a natural tree.
     */
    private static PatternBlockArray buildTreeBeacon() {
        PatternBlockArray pattern = register("tree_beacon");
        // Infused wood ring at y=0
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if ((Math.abs(dx) == 2) != (Math.abs(dz) == 2)) {
                    // Ring edges only (not corners for XOR ring)
                    continue;
                }
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    pattern.addBlock(BlocksAS.INFUSED_WOOD.get().defaultBlockState(), dx, 0, dz);
                }
            }
        }
        // Corner pillars of infused wood
        for (int y = 0; y <= 2; y++) {
            pattern.addBlock(BlocksAS.INFUSED_WOOD_COLUMN.get().defaultBlockState(), -2, y, -2);
            pattern.addBlock(BlocksAS.INFUSED_WOOD_COLUMN.get().defaultBlockState(), 2, y, -2);
            pattern.addBlock(BlocksAS.INFUSED_WOOD_COLUMN.get().defaultBlockState(), -2, y, 2);
            pattern.addBlock(BlocksAS.INFUSED_WOOD_COLUMN.get().defaultBlockState(), 2, y, 2);
        }
        return pattern;
    }

    /**
     * Enhanced collector crystal multiblock. Centered on the celestial collector crystal
     * at (0,0,0). Requires a ring of liquid starlight at y=-4, a marble column below the
     * crystal, decorative corners and edges at y=-4/-3, and a raw marble floor at y=-5.
     * The 3×3×3 volume immediately around the crystal (y=-1 to y=1) must be clear air.
     *
     * <p>When built, celestial collector crystals gain a ×2 starlight production bonus.</p>
     */
    private static PatternBlockArray buildEnhancedCollectorCrystal() {
        PatternBlockArray pattern = register("enhanced_collector_crystal");

        BlockState chiseled = BlocksAS.MARBLE_CHISELED.get().defaultBlockState();
        BlockState raw      = BlocksAS.MARBLE_RAW.get().defaultBlockState();
        BlockState runed    = BlocksAS.MARBLE_RUNED.get().defaultBlockState();
        BlockState engraved = BlocksAS.MARBLE_ENGRAVED.get().defaultBlockState();

        MatchableState requiresAir = new MatchableState() {
            @Override
            @Nonnull
            public BlockState getDescriptiveState(long tick) {
                return Blocks.AIR.defaultBlockState();
            }
            @Override
            public boolean matches(@Nonnull BlockState state) {
                return state.isAir();
            }
        };

        MatchableState requiresLiquidStarlight = new MatchableState() {
            @Override
            @Nonnull
            public BlockState getDescriptiveState(long tick) {
                return BlocksAS.FLUID_LIQUID_STARLIGHT.get().defaultBlockState();
            }
            @Override
            public boolean matches(@Nonnull BlockState state) {
                return state.getBlock() == BlocksAS.FLUID_LIQUID_STARLIGHT.get();
            }
        };

        // Raw marble floor at y=-5
        pattern.addBlockCube(raw, -1, -5, -1, 1, -5, 1);

        // 3×3×3 air zone around the crystal (y=-1 to y=1); center (0,0,0) is
        // overwritten below with the celestial crystal block check.
        for (int xx = -1; xx <= 1; xx++) {
            for (int yy = -1; yy <= 1; yy++) {
                for (int zz = -1; zz <= 1; zz++) {
                    pattern.addBlock(requiresAir, xx, yy, zz);
                }
            }
        }

        // The crystal itself must be a celestial collector crystal
        pattern.addBlock(BlocksAS.CELESTIAL_COLLECTOR_CRYSTAL.get().defaultBlockState(), 0, 0, 0);

        // Liquid starlight ring at y=-4
        for (BlockPos offset : BlockEntityCollectorCrystal.OFFSETS_LIQUID_STARLIGHT) {
            pattern.addBlock(requiresLiquidStarlight, offset.getX(), offset.getY(), offset.getZ());
        }

        // Central column: chiseled → pillar → engraved
        pattern.addBlock(chiseled, 0, -2, 0);
        pattern.addBlock(BlocksAS.MARBLE_PILLAR.get().defaultBlockState(), 0, -3, 0);
        pattern.addBlock(engraved,  0, -4, 0);

        // Corner decorations at y=-4 (chiseled) and y=-3 (engraved)
        pattern.addBlock(chiseled, -2, -4, -2);
        pattern.addBlock(chiseled, -2, -4,  2);
        pattern.addBlock(chiseled,  2, -4,  2);
        pattern.addBlock(chiseled,  2, -4, -2);
        pattern.addBlock(engraved, -2, -3, -2);
        pattern.addBlock(engraved, -2, -3,  2);
        pattern.addBlock(engraved,  2, -3,  2);
        pattern.addBlock(engraved,  2, -3, -2);

        // Runed marble edges at y=-4
        pattern.addBlock(runed, -2, -4, -1);
        pattern.addBlock(runed, -2, -4,  0);
        pattern.addBlock(runed, -2, -4,  1);
        pattern.addBlock(runed,  2, -4, -1);
        pattern.addBlock(runed,  2, -4,  0);
        pattern.addBlock(runed,  2, -4,  1);
        pattern.addBlock(runed, -1, -4, -2);
        pattern.addBlock(runed,  0, -4, -2);
        pattern.addBlock(runed,  1, -4, -2);
        pattern.addBlock(runed, -1, -4,  2);
        pattern.addBlock(runed,  0, -4,  2);
        pattern.addBlock(runed,  1, -4,  2);

        return pattern;
    }

    // ========================================================================
    // Registration helper
    // ========================================================================

    private static PatternBlockArray register(String name) {
        PatternBlockArray pattern = new PatternBlockArray(AstralSorcery.key(name));
        ALL_PATTERNS.add(pattern);
        return pattern;
    }
}
