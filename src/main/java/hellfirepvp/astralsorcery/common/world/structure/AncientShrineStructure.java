/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.world.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.data.config.CommonConfig;
import hellfirepvp.astralsorcery.common.constellation.IMajorConstellation;
import hellfirepvp.astralsorcery.common.crystal.CrystalAttributes;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import hellfirepvp.astralsorcery.common.tile.BlockEntityCollectorCrystal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * An ancient shrine structure that generates on the surface.
 * Contains a small marble structure with a discovery table or
 * starlight collection device inside.
 *
 * <p>Uses jigsaw-based placement in 1.20 (template pool system).
 * The actual structure layout is defined in the template pool JSON.</p>
 *
 * <p>1.16 -> 1.20 changes:
 * Complete rewrite — Structure registration is now codec-based.
 * Template structures use StructureTemplatePool + JigsawPlacement.
 * Structure placement is data-driven via structure_set JSONs.
 * DATA-mode structure blocks in templates are placed as actual structure
 * blocks (no BlockIgnoreStructureProcessor). afterPlace() scans for
 * them and calls the appropriate handler per marker metadata string.</p>
 */
public class AncientShrineStructure extends Structure {

    public static final Codec<AncientShrineStructure> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    settingsCodec(instance),
                    StructureTemplatePool.CODEC.fieldOf("start_pool")
                            .forGetter(s -> s.startPool),
                    Codec.intRange(0, 7).optionalFieldOf("max_depth", 1)
                            .forGetter(s -> s.maxDepth),
                    HeightProvider.CODEC.fieldOf("start_height")
                            .forGetter(s -> s.startHeight),
                    Heightmap.Types.CODEC.optionalFieldOf("project_start_to_heightmap")
                            .forGetter(s -> s.projectStartToHeightmap),
                    Codec.intRange(-16, 0).optionalFieldOf("vertical_offset", -7)
                            .forGetter(s -> s.verticalOffset)
            ).apply(instance, AncientShrineStructure::new)
    );

    private final Holder<StructureTemplatePool> startPool;
    private final int maxDepth;
    private final HeightProvider startHeight;
    private final Optional<Heightmap.Types> projectStartToHeightmap;
    private final int verticalOffset;

    public AncientShrineStructure(@Nonnull StructureSettings settings,
                                  @Nonnull Holder<StructureTemplatePool> startPool,
                                  int maxDepth,
                                  @Nonnull HeightProvider startHeight,
                                  @Nonnull Optional<Heightmap.Types> projectStartToHeightmap,
                                  int verticalOffset) {
        super(settings);
        this.startPool = startPool;
        this.maxDepth = maxDepth;
        this.startHeight = startHeight;
        this.projectStartToHeightmap = projectStartToHeightmap;
        this.verticalOffset = verticalOffset;
    }

    @Override
    @Nonnull
    public Optional<GenerationStub> findGenerationPoint(@Nonnull GenerationContext context) {
        if (!CommonConfig.CONFIG.generateShrines.get()) {
            return Optional.empty();
        }
        int x = context.chunkPos().getMinBlockX() + context.random().nextInt(16);
        int z = context.chunkPos().getMinBlockZ() + context.random().nextInt(16);
        int y = projectStartToHeightmap
                .map(heightmap -> context.chunkGenerator().getBaseHeight(
                        x, z, heightmap, context.heightAccessor(), context.randomState()))
                .orElseGet(() -> startHeight.sample(context.random(),
                        new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor())))
                + verticalOffset;
        BlockPos blockPos = new BlockPos(x, y, z);

        return JigsawPlacement.addPieces(
                context,
                startPool,
                Optional.empty(),
                maxDepth,
                blockPos,
                false,
                Optional.empty(),
                80
        );
    }

    @Override
    @Nonnull
    public StructureType<?> type() {
        return StructureTypesAS.ANCIENT_SHRINE.get();
    }

    @Override
    public void afterPlace(@Nonnull WorldGenLevel world, @Nonnull StructureManager structureManager,
                           @Nonnull ChunkGenerator chunkGenerator, @Nonnull RandomSource random,
                           @Nonnull BoundingBox boundingBox, @Nonnull ChunkPos chunkPos,
                           @Nonnull PiecesContainer pieces) {
        ShrineMarkers.processMarkers(world, boundingBox, random);

        // Vanilla's jigsaw placement strips DATA-mode structure blocks before
        // Structure.afterPlace runs. Restore the ancient shrine's two key
        // contents from the symmetric template coordinates when that happens.
        BoundingBox structureBounds = pieces.calculateBoundingBox();
        int centerX = (structureBounds.minX() + structureBounds.maxX()) / 2;
        int centerZ = (structureBounds.minZ() + structureBounds.maxZ()) / 2;
        BlockPos crystalPos = new BlockPos(centerX, structureBounds.minY() + 4, centerZ);
        if (boundingBox.isInside(crystalPos)
                && !world.getBlockState(crystalPos).is(BlocksAS.COLLECTOR_CRYSTAL.get())) {
            placeCrystal(world, crystalPos, random);
        }

        for (int dx : new int[]{-4, 4}) {
            for (int dz : new int[]{-4, 4}) {
                BlockPos chestPos = new BlockPos(centerX + dx, structureBounds.minY() + 2, centerZ + dz);
                if (boundingBox.isInside(chestPos)
                        && !world.getBlockState(chestPos).is(Blocks.CHEST)) {
                    placeChest(world, chestPos, random, false);
                }
            }
        }
    }

    static void placeCrystal(@Nonnull WorldGenLevel world, @Nonnull BlockPos pos,
                              @Nonnull RandomSource random) {
        world.setBlock(pos, BlocksAS.COLLECTOR_CRYSTAL.get().defaultBlockState(), 3);
        BlockEntity be = world.getBlockEntity(pos);
        if (be instanceof BlockEntityCollectorCrystal crystal) {
            List<IMajorConstellation> majors = new ArrayList<>(
                    ConstellationRegistry.getMajorConstellations());
            if (!majors.isEmpty()) {
                crystal.setAttunedConstellation(majors.get(random.nextInt(majors.size())));
            }
            CrystalAttributes attrs = CrystalAttributes.Builder.newBuilder(false)
                    .addProperty(CrystalPropertiesAS.Properties.PROPERTY_SIZE, 2)
                    .addProperty(CrystalPropertiesAS.Properties.PROPERTY_SHAPE, 2)
                    .addProperty(CrystalPropertiesAS.Properties.PROPERTY_PURITY, 2)
                    .addProperty(CrystalPropertiesAS.Properties.PROPERTY_COLLECTOR_COLLECTION_RATE, 2)
                    .build();
            crystal.setAttributes(attrs);
        }
    }

    static void placeChest(@Nonnull WorldGenLevel world, @Nonnull BlockPos pos,
                            @Nonnull RandomSource random, boolean brickFallback) {
        if (brickFallback && random.nextBoolean()) {
            world.setBlock(pos, BlocksAS.MARBLE_BRICKS.get().defaultBlockState(), 3);
            return;
        }
        world.setBlock(pos, Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.NORTH), 3);
        RandomizableContainerBlockEntity.setLootTable(world, random, pos,
                new ResourceLocation(AstralSorcery.MODID, "shrine_chest"));
    }
}
