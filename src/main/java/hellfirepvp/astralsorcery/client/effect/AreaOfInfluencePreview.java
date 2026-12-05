package hellfirepvp.astralsorcery.client.effect;

import hellfirepvp.astralsorcery.common.tile.BlockEntityRitualPedestal;
import hellfirepvp.astralsorcery.common.tile.BlockEntityTreeBeacon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nullable;

/** Draws the operating bounds of the machine selected with the Domic Resonator. */
@OnlyIn(Dist.CLIENT)
public final class AreaOfInfluencePreview {

    @Nullable
    private static BlockPos selected;
    @Nullable
    private static ResourceKey<Level> dimension;

    private AreaOfInfluencePreview() {}

    public static void toggle(Level level, BlockPos pos) {
        if (pos.equals(selected) && level.dimension().equals(dimension)) {
            clear();
        } else {
            selected = pos.immutable();
            dimension = level.dimension();
        }
    }

    public static void clear() {
        selected = null;
        dimension = null;
    }

    public static void render(RenderLevelStageEvent event, MultiBufferSource buffers) {
        Level level = Minecraft.getInstance().level;
        BlockPos pos = selected;
        if (pos == null || level == null || !level.dimension().equals(dimension)) return;

        Vec3 camera = event.getCamera().getPosition();
        if (Vec3.atCenterOf(pos).distanceToSqr(camera) > 48.0 * 48.0) return;

        BlockEntity blockEntity = level.getBlockEntity(pos);
        AABB bounds;
        if (blockEntity instanceof BlockEntityTreeBeacon beacon) {
            bounds = beacon.getGrowthBounds();
        } else if (blockEntity instanceof BlockEntityRitualPedestal ritual) {
            if (!ritual.isRitualActive()) return;
            bounds = new AABB(pos).inflate(ritual.getEffectRange());
        } else {
            clear();
            return;
        }

        LevelRenderer.renderLineBox(event.getPoseStack(), buffers.getBuffer(RenderType.lines()),
                bounds.move(-camera.x, -camera.y, -camera.z), 0.42F, 0.70F, 1.0F, 0.8F);
    }
}
