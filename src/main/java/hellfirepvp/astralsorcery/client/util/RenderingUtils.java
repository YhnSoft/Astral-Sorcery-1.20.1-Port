/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.function.Consumer;

/**
 * Core rendering utilities: vertex submission helpers, coordinate transforms,
 * color handling, and commonly used render operations.
 *
 * <p>1.16 → 1.20 changes:
 * {@code MatrixStack} → {@code PoseStack}.
 * {@code IVertexBuilder} → {@code VertexConsumer}.
 * {@code IRenderTypeBuffer} → {@code MultiBufferSource}.
 * {@code Matrix4f} moved to JOML ({@code org.joml.Matrix4f}).
 * {@code Vector3f} → {@code org.joml.Vector3f}.
 * {@code RenderSystem.pushMatrix()} / {@code popMatrix()} removed — use PoseStack.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class RenderingUtils {

    private RenderingUtils() {}

    // =========================================================================
    // Vertex submission helpers
    // =========================================================================

    /**
     * Submit a position+color vertex.
     */
    public static void vertex(@Nonnull VertexConsumer buffer,
                               Matrix4f matrix,
                               float x, float y, float z,
                               float r, float g, float b, float a) {
        buffer.vertex(matrix, x, y, z).color(r, g, b, a).endVertex();
    }

    /**
     * Submit a position+color+texture vertex.
     */
    public static void vertex(@Nonnull VertexConsumer buffer,
                               Matrix4f matrix,
                               float x, float y, float z,
                               float r, float g, float b, float a,
                               float u, float v) {
        buffer.vertex(matrix, x, y, z).color(r, g, b, a).uv(u, v).endVertex();
    }

    /**
     * Submit a position+color+texture+lightmap vertex.
     */
    public static void vertex(@Nonnull VertexConsumer buffer,
                               Matrix4f matrix,
                               float x, float y, float z,
                               float r, float g, float b, float a,
                               float u, float v,
                               int packedLight) {
        buffer.vertex(matrix, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .uv2(packedLight)
                .endVertex();
    }

    /**
     * Submit a full BLOCK format vertex (position, color, uv, uv2/light, normal).
     */
    public static void vertexBlock(@Nonnull VertexConsumer buffer,
                                    Matrix4f matrix,
                                    float x, float y, float z,
                                    float r, float g, float b, float a,
                                    float u, float v,
                                    int overlay, int packedLight,
                                    float nx, float ny, float nz) {
        buffer.vertex(matrix, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(packedLight)
                .normal(nx, ny, nz)
                .endVertex();
    }

    // =========================================================================
    // Textured quad helpers
    // =========================================================================

    /**
     * Render a camera-facing (billboarded) textured quad at a world position.
     *
     * @param buffer     vertex consumer for the render type
     * @param poseStack  current pose stack (should include camera transform)
     * @param x          center X
     * @param y          center Y
     * @param z          center Z
     * @param scale      half-size of the quad
     * @param r          red 0-1
     * @param g          green 0-1
     * @param b          blue 0-1
     * @param a          alpha 0-1
     */
    public static void renderFacingQuad(@Nonnull VertexConsumer buffer,
                                         @Nonnull PoseStack poseStack,
                                         float x, float y, float z,
                                         float scale,
                                         float r, float g, float b, float a) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);

        // Billboard: face camera
        Minecraft mc = Minecraft.getInstance();
        float yaw = -mc.gameRenderer.getMainCamera().getYRot();
        float pitch = mc.gameRenderer.getMainCamera().getXRot();
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(pitch));

        Matrix4f mat = poseStack.last().pose();
        vertex(buffer, mat, -scale, -scale, 0, r, g, b, a, 0, 1);
        vertex(buffer, mat,  scale, -scale, 0, r, g, b, a, 1, 1);
        vertex(buffer, mat,  scale,  scale, 0, r, g, b, a, 1, 0);
        vertex(buffer, mat, -scale,  scale, 0, r, g, b, a, 0, 0);

        poseStack.popPose();
    }

    /**
     * Render a flat textured quad in the XZ plane (horizontal).
     */
    public static void renderHorizontalQuad(@Nonnull VertexConsumer buffer,
                                             Matrix4f matrix,
                                             float x, float z,
                                             float scale,
                                             float y,
                                             float r, float g, float b, float a) {
        vertex(buffer, matrix, x - scale, y, z - scale, r, g, b, a, 0, 0);
        vertex(buffer, matrix, x - scale, y, z + scale, r, g, b, a, 0, 1);
        vertex(buffer, matrix, x + scale, y, z + scale, r, g, b, a, 1, 1);
        vertex(buffer, matrix, x + scale, y, z - scale, r, g, b, a, 1, 0);
    }

    // =========================================================================
    // Light beam rendering
    // =========================================================================

    /**
     * Render a light beam between two world positions.
     * The beam is a camera-facing strip (two triangles per segment).
     *
     * @param buffer    vertex consumer (should use EFFECT_FX_LIGHTBEAM render type)
     * @param poseStack current pose stack
     * @param from      start position
     * @param to        end position
     * @param beamWidth half-width of the beam
     * @param r         red 0-1
     * @param g         green 0-1
     * @param b         blue 0-1
     * @param a         alpha 0-1
     */
    public static void renderLightBeam(@Nonnull VertexConsumer buffer,
                                        @Nonnull PoseStack poseStack,
                                        @Nonnull Vec3 from,
                                        @Nonnull Vec3 to,
                                        float beamWidth,
                                        float r, float g, float b, float a) {
        // The lightbeam texture is a sprite sheet; use its first frame by default.
        renderLightBeam(buffer, poseStack, from, to, beamWidth, r, g, b, a, 0, 0, 1, 1);
    }

    /**
     * Render a light beam sampling an explicit sub-rectangle of the beam texture. The beam texture
     * is a sprite sheet (grid of animation frames); callers must pass a single frame's UV rect —
     * mapping the whole sheet (0..1) renders mostly the sheet's black gaps and, under additive
     * blending, an invisible beam.
     */
    public static void renderLightBeam(@Nonnull VertexConsumer buffer,
                                        @Nonnull PoseStack poseStack,
                                        @Nonnull Vec3 from,
                                        @Nonnull Vec3 to,
                                        float beamWidth,
                                        float r, float g, float b, float a,
                                        float uMin, float vMin, float uMax, float vMax) {
        Vec3 delta = to.subtract(from);
        double len = delta.length();
        if (len < 1.0e-4) {
            return; // degenerate beam (source == target)
        }
        Vec3 beamDir = delta.scale(1.0 / len);

        // Camera-facing perpendicular. Guard the parallel case (camera in line with the beam),
        // where the cross product is ~zero and normalize() would yield NaN vertices (invisible beam).
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 cameraToBeam = from.subtract(cameraPos);
        cameraToBeam = cameraToBeam.lengthSqr() < 1.0e-6 ? new Vec3(0, 0, 1) : cameraToBeam.normalize();
        Vec3 perpendicular = beamDir.cross(cameraToBeam);
        if (perpendicular.lengthSqr() < 1.0e-6) {
            // Beam parallel to view: pick any stable perpendicular to the beam.
            perpendicular = Math.abs(beamDir.y) < 0.99 ? beamDir.cross(new Vec3(0, 1, 0))
                                                       : beamDir.cross(new Vec3(1, 0, 0));
        }
        perpendicular = perpendicular.normalize().scale(beamWidth);

        // Translate the (camera-relative) pose stack to the source and emit the quad in local
        // coordinates — the same proven pattern as renderFacingQuad. Emitting absolute world
        // coordinates through the raw matrix does not render reliably.
        poseStack.pushPose();
        poseStack.translate(from.x, from.y, from.z);
        Matrix4f mat = poseStack.last().pose();
        float dx = (float) delta.x;
        float dy = (float) delta.y;
        float dz = (float) delta.z;
        float px = (float) perpendicular.x;
        float py = (float) perpendicular.y;
        float pz = (float) perpendicular.z;

        vertex(buffer, mat, -px, -py, -pz, r, g, b, a, uMin, vMin);
        vertex(buffer, mat, dx - px, dy - py, dz - pz, r, g, b, a, uMin, vMax);
        vertex(buffer, mat, dx + px, dy + py, dz + pz, r, g, b, a, uMax, vMax);
        vertex(buffer, mat, px, py, pz, r, g, b, a, uMax, vMin);
        poseStack.popPose();
    }

    // =========================================================================
    // Color utilities
    // =========================================================================

    /**
     * Extract RGBA float components from a {@link Color}.
     *
     * @param color the color
     * @return float[4] {r, g, b, a} each in [0, 1]
     */
    @Nonnull
    public static float[] colorToFloats(@Nonnull Color color) {
        return new float[] {
                color.getRed() / 255f,
                color.getGreen() / 255f,
                color.getBlue() / 255f,
                color.getAlpha() / 255f
        };
    }

    /**
     * Linearly interpolate between two colors.
     *
     * @param from the start color
     * @param to   the end color
     * @param t    interpolation factor [0, 1]
     * @return the interpolated color
     */
    @Nonnull
    public static Color lerpColor(@Nonnull Color from, @Nonnull Color to, float t) {
        float clamped = Math.max(0, Math.min(1, t));
        int r = (int) (from.getRed()   + (to.getRed()   - from.getRed())   * clamped);
        int g = (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * clamped);
        int b = (int) (from.getBlue()  + (to.getBlue()  - from.getBlue())  * clamped);
        int a = (int) (from.getAlpha() + (to.getAlpha() - from.getAlpha()) * clamped);
        return new Color(r, g, b, a);
    }

    // =========================================================================
    // Coordinate utilities
    // =========================================================================

    /**
     * Get the camera-relative position for rendering.
     * In 1.20, all world rendering is relative to the camera.
     *
     * @param worldPos the absolute world position
     * @return the camera-relative position
     */
    @Nonnull
    public static Vec3 getCameraRelative(@Nonnull Vec3 worldPos) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return worldPos.subtract(cam);
    }

    /**
     * Full-bright packed lightmap value (skyLight=15, blockLight=15).
     */
    public static final int FULL_BRIGHT_LIGHT = 0xF000F0;

    // =========================================================================
    // Immediate-mode quad drawing (journal / GUI)
    // =========================================================================

    /**
     * Draw a textured, colored quad using the currently bound texture.
     * Caller is responsible for blend state and shader setup.
     *
     * @param matrix  the pose matrix
     * @param x       left edge
     * @param y       top edge
     * @param w       width
     * @param h       height
     * @param r       red 0-1
     * @param g       green 0-1
     * @param b       blue 0-1
     * @param a       alpha 0-1
     */
    public static void drawColorTex(Matrix4f matrix,
                                     float x, float y, float w, float h,
                                     float r, float g, float b, float a) {
        drawColorTex(matrix, x, y, w, h, r, g, b, a, 0, 0, 1, 1);
    }

    public static void drawColorTex(Matrix4f matrix,
                                     float x, float y, float w, float h,
                                     float r, float g, float b, float a,
                                     float u0, float v0, float u1, float v1) {
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        buf.vertex(matrix, x,     y + h, 0).color(r, g, b, a).uv(u0, v1).endVertex();
        buf.vertex(matrix, x + w, y + h, 0).color(r, g, b, a).uv(u1, v1).endVertex();
        buf.vertex(matrix, x + w, y,     0).color(r, g, b, a).uv(u1, v0).endVertex();
        buf.vertex(matrix, x,     y,     0).color(r, g, b, a).uv(u0, v0).endVertex();
        BufferUploader.drawWithShader(buf.end());
    }

    /**
     * Draw a textured quad, binding the given texture and setting the position+color+tex shader.
     */
    public static void drawTexturedQuad(@Nonnull ResourceLocation texture,
                                         Matrix4f matrix,
                                         float x, float y, float w, float h,
                                         float r, float g, float b, float a) {
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.setShaderTexture(0, texture);
        drawColorTex(matrix, x, y, w, h, r, g, b, a);
    }

    /**
     * Draw a colored (no texture) quad using the position+color shader.
     */
    public static void drawColorQuad(Matrix4f matrix,
                                      float x, float y, float w, float h,
                                      float r, float g, float b, float a) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.vertex(matrix, x,     y + h, 0).color(r, g, b, a).endVertex();
        buf.vertex(matrix, x + w, y + h, 0).color(r, g, b, a).endVertex();
        buf.vertex(matrix, x + w, y,     0).color(r, g, b, a).endVertex();
        buf.vertex(matrix, x,     y,     0).color(r, g, b, a).endVertex();
        BufferUploader.drawWithShader(buf.end());
    }

    /**
     * Execute {@code filler} inside a QUADS + POSITION_COLOR_TEX buffer.
     * Sets the position+color+tex shader; caller must bind the texture first.
     */
    public static void drawTexQuads(Matrix4f matrix,
                                     @Nonnull Consumer<BufferBuilder> filler) {
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        filler.accept(buf);
        BufferUploader.drawWithShader(buf.end());
    }
}
