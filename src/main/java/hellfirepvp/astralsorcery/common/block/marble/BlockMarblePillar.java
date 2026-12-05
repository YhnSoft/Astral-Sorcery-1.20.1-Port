package hellfirepvp.astralsorcery.common.block.marble;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Marble Pillar — directional log-style block (rotates on placement).
 *
 * <p>1.16 → 1.20: RotatedPillarBlock API stable.
 * Material.ROCK → MapColor.QUARTZ + properties builder.</p>
 */
public class BlockMarblePillar extends RotatedPillarBlock {

    private static final VoxelShape X_SHAPE = Block.box(0, 2, 2, 16, 14, 14);
    private static final VoxelShape Y_SHAPE = Block.box(2, 0, 2, 14, 16, 14);
    private static final VoxelShape Z_SHAPE = Block.box(2, 2, 0, 14, 14, 16);

    public BlockMarblePillar() {
        super(Properties.of()
                .mapColor(MapColor.QUARTZ)
                .strength(1.0F, 5.0F)
                .sound(SoundType.STONE)
                .requiresCorrectToolForDrops());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AXIS)) {
            case X -> X_SHAPE;
            case Y -> Y_SHAPE;
            case Z -> Z_SHAPE;
        };
    }
}
