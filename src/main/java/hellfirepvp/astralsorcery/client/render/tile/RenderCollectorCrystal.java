/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.render.tile;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.lib.RenderTypesAS;
import hellfirepvp.astralsorcery.common.tile.BlockEntityCollectorCrystal;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;
import java.util.Random;

/**
 * Block entity renderer for collector crystals (rock crystal and celestial).
 *
 * <p>Adds the collector's soft animated starlight rays. The crystal geometry and
 * its translucent core are rendered by the block model's separate render layers.
 */
@OnlyIn(Dist.CLIENT)
public class RenderCollectorCrystal implements BlockEntityRenderer<BlockEntityCollectorCrystal> {

    private static final int RAY_COUNT = 12;

    public RenderCollectorCrystal(@Nonnull BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(@Nonnull BlockEntityCollectorCrystal crystal,
                        float partialTick,
                        @Nonnull PoseStack poseStack,
                        @Nonnull MultiBufferSource bufferSource,
                        int packedLight,
                        int packedOverlay) {
        if (!crystal.isCollecting()) return;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        renderStarlightRays(crystal, poseStack, bufferSource);
        poseStack.popPose();
    }

    /** A short, softly fading fan around the crystal instead of a solid beam. */
    private void renderStarlightRays(@Nonnull BlockEntityCollectorCrystal crystal,
                                      @Nonnull PoseStack poseStack,
                                      @Nonnull MultiBufferSource bufferSource) {
        int rgb = crystal.getConstellationColor();
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8)  & 0xFF) / 255f;
        float b = (rgb         & 0xFF) / 255f;
        var buffer = bufferSource.getBuffer(RenderTypesAS.EFFECT_LIGHTRAY_FAN);
        var matrix = poseStack.last().pose();
        Random random = new Random(crystal.getBlockPos().asLong());
        poseStack.mulPose(Axis.YP.rotationDegrees(crystal.getTicksExisted() * 0.2f));
        float alpha = 0.12f;
        for (int i = 0; i < RAY_COUNT; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(random.nextFloat() * 360f));
            poseStack.mulPose(Axis.YP.rotationDegrees(random.nextFloat() * 360f));
            poseStack.mulPose(Axis.ZP.rotationDegrees(random.nextFloat() * 360f));
            matrix = poseStack.last().pose();
            float length = 0.8f + random.nextFloat() * 1.5f;
            float width = 0.06f + random.nextFloat() * 0.05f;
            vertex(buffer, matrix, 0, 0, 0, r, g, b, alpha);
            vertex(buffer, matrix, 0, 0, 0, r, g, b, alpha);
            vertex(buffer, matrix, -width, length, -width, r, g, b, 0);
            vertex(buffer, matrix, width, length, -width, r, g, b, 0);
            vertex(buffer, matrix, 0, 0, 0, r, g, b, alpha);
            vertex(buffer, matrix, 0, 0, 0, r, g, b, alpha);
            vertex(buffer, matrix, width, length, -width, r, g, b, 0);
            vertex(buffer, matrix, 0, length, width, r, g, b, 0);
            vertex(buffer, matrix, 0, 0, 0, r, g, b, alpha);
            vertex(buffer, matrix, 0, 0, 0, r, g, b, alpha);
            vertex(buffer, matrix, 0, length, width, r, g, b, 0);
            vertex(buffer, matrix, -width, length, -width, r, g, b, 0);
            poseStack.popPose();
        }
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer buffer,
                               org.joml.Matrix4f matrix,
                               float x, float y, float z,
                               float r, float g, float b, float a) {
        buffer.vertex(matrix, x, y, z).color(r, g, b, a).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(@Nonnull BlockEntityCollectorCrystal crystal) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
