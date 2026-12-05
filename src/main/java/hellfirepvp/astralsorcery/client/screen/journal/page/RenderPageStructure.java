/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.screen.journal.page;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.common.data.journal.JournalPage;
import hellfirepvp.astralsorcery.common.data.journal.RenderablePage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nonnull;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Journal page renderer that displays a structure schematic as a rotatable 3D isometric view.
 *
 * <p>Displays the same block pattern used by the machine's structure check.</p>
 *
 * <p>Controls:
 * <ul>
 *   <li>Mouse drag — rotate the schematic around the Y axis</li>
 *   <li>S button — toggle slice/full view</li>
 *   <li>A button — toggle air block visibility</li>
 *   <li>+/- buttons — step through Y slices</li>
 * </ul>
 *
 */
public class RenderPageStructure implements RenderablePage {

    private static final float BLOCK_SCALE = 7f;
    private static final int COLOR_LABEL = 0x88AAAACC;

    private final List<BlockEntry> sortedBlocks;
    private final Vec3i size;

    private float rotationY = 225f;
    private Optional<Integer> slice = Optional.empty();
    private boolean showAir = false;

    // Current-frame button bounds (rebuilt each render call)
    private Rectangle.Float btnToggleSlice;
    private Rectangle.Float btnToggleAir;
    private Rectangle.Float btnSliceUp;
    private Rectangle.Float btnSliceDown;

    public RenderPageStructure(@Nonnull Map<BlockPos, BlockState> pattern) {
        if (pattern.isEmpty()) {
            sortedBlocks = List.of();
            size = Vec3i.ZERO;
            return;
        }

        BlockPos min = pattern.keySet().iterator().next();
        BlockPos max = min;
        for (BlockPos pos : pattern.keySet()) {
            min = new BlockPos(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()),
                    Math.min(min.getZ(), pos.getZ()));
            max = new BlockPos(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()),
                    Math.max(max.getZ(), pos.getZ()));
        }

        size = max.subtract(min).offset(1, 1, 1);
        sortedBlocks = new ArrayList<>(pattern.size());
        for (Map.Entry<BlockPos, BlockState> entry : pattern.entrySet()) {
            sortedBlocks.add(new BlockEntry(entry.getKey().subtract(min), entry.getValue()));
        }
        sortedBlocks.sort(Comparator.comparingInt((BlockEntry entry) -> entry.pos().getY())
                .thenComparingInt(entry -> -entry.pos().getZ())
                .thenComparingInt(entry -> entry.pos().getX()));
    }

    // =========================================================================
    // RenderablePage
    // =========================================================================

    @Override
    public void render(GuiGraphics graphics, int offsetX, int offsetY,
                        float partialTick, int mouseX, int mouseY) {
        renderStructure(graphics, offsetX, offsetY);
        renderInfo(graphics, offsetX, offsetY);
        renderControls(graphics, offsetX, offsetY, mouseX, mouseY);
    }

    @Override
    public boolean propagateMouseDrag(double dx, double dy) {
        rotationY = (rotationY + (float) dx * 2f) % 360f;
        return true;
    }

    @Override
    public boolean propagateMouseClick(double mouseX, double mouseY) {
        if (btnToggleSlice != null && btnToggleSlice.contains(mouseX, mouseY)) {
            slice = slice.isPresent() ? Optional.empty() : Optional.of(getMinSlice());
            return true;
        }
        if (btnToggleAir != null && btnToggleAir.contains(mouseX, mouseY)) {
            showAir = !showAir;
            return true;
        }
        if (btnSliceUp != null && slice.isPresent() && btnSliceUp.contains(mouseX, mouseY)) {
            slice = Optional.of(Math.min(slice.get() + 1, getMaxSlice()));
            return true;
        }
        if (btnSliceDown != null && slice.isPresent() && btnSliceDown.contains(mouseX, mouseY)) {
            slice = Optional.of(Math.max(slice.get() - 1, getMinSlice()));
            return true;
        }
        return false;
    }

    // =========================================================================
    // Rendering helpers
    // =========================================================================

    private void renderStructure(@Nonnull GuiGraphics graphics, int offsetX, int offsetY) {
        if (sortedBlocks.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        PoseStack pose = graphics.pose();

        float cx = offsetX + JournalPage.DEFAULT_WIDTH  * 0.5f;
        float cy = offsetY + JournalPage.DEFAULT_HEIGHT * 0.52f;

        pose.pushPose();
        pose.translate(cx, cy, 200);
        double footprint = Math.hypot(size.getX(), size.getZ());
        float scale = Math.min(BLOCK_SCALE, (JournalPage.DEFAULT_WIDTH - 24f) / (float) footprint);
        // Flip the GUI's vertical axis in screen space so the rotation exposes the top.
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(30));
        pose.mulPose(Axis.YP.rotationDegrees(rotationY));
        pose.translate(-size.getX() * 0.5, -size.getY() * 0.5, -size.getZ() * 0.5);

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (BlockEntry entry : sortedBlocks) {
            BlockState state = entry.state();
            if (state.isAir() && !showAir) continue;
            if (slice.isPresent() && entry.pos().getY() != slice.get()) continue;

            pose.pushPose();
            pose.translate(entry.pos().getX(), entry.pos().getY(), entry.pos().getZ());
            mc.getBlockRenderer().renderSingleBlock(
                    state, pose, bufferSource,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, RenderType.cutoutMipped());
            pose.popPose();
        }

        bufferSource.endBatch();
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private void renderInfo(@Nonnull GuiGraphics graphics, int offsetX, int offsetY) {
        if (size.equals(Vec3i.ZERO)) return;
        String szText = size.getX() + " x " + size.getY() + " x " + size.getZ();
        graphics.drawString(Minecraft.getInstance().font, szText, offsetX + 2, offsetY + 8, COLOR_LABEL, false);

        if (slice.isPresent()) {
            int min = getMinSlice();
            int max = getMaxSlice();
            String layerText = "Layer " + (slice.get() - min + 1) + "/" + (max - min + 1);
            graphics.drawString(Minecraft.getInstance().font, layerText, offsetX + 2, offsetY + 20, COLOR_LABEL, false);
        }
    }

    private void renderControls(@Nonnull GuiGraphics graphics, int offsetX, int offsetY,
                                 int mouseX, int mouseY) {
        float bx = offsetX + JournalPage.DEFAULT_WIDTH - 20f;
        float by = offsetY + 6f;

        // [S] toggle slice mode
        btnToggleSlice = new Rectangle.Float(bx, by, 16, 14);
        int sliceColor = slice.isPresent() ? 0xFF4488BB : 0xFF334455;
        drawButton(graphics, btnToggleSlice, sliceColor, "S", mouseX, mouseY);

        // [A] toggle air blocks
        btnToggleAir = new Rectangle.Float(bx - 18, by, 16, 14);
        int airColor = showAir ? 0xFF4488BB : 0xFF334455;
        drawButton(graphics, btnToggleAir, airColor, "A", mouseX, mouseY);

        // [+] / [-] slice step (only in slice mode)
        btnSliceUp   = null;
        btnSliceDown = null;
        if (slice.isPresent()) {
            float sbx = bx;
            float sby = by + 16f;
            if (slice.get() < getMaxSlice()) {
                btnSliceUp = new Rectangle.Float(sbx, sby, 16, 14);
                drawButton(graphics, btnSliceUp, 0xFF336644, "+", mouseX, mouseY);
            }
            if (slice.get() > getMinSlice()) {
                btnSliceDown = new Rectangle.Float(sbx, sby + 16f, 16, 14);
                drawButton(graphics, btnSliceDown, 0xFF664433, "-", mouseX, mouseY);
            }
        }
    }

    private static void drawButton(@Nonnull GuiGraphics graphics, @Nonnull Rectangle.Float rect,
                                    int bgColor, @Nonnull String label,
                                    int mouseX, int mouseY) {
        boolean hovered = rect.contains(mouseX, mouseY);
        int color = hovered ? (bgColor | 0xFF888888) : bgColor;
        graphics.fill((int) rect.x, (int) rect.y,
                (int) (rect.x + rect.width), (int) (rect.y + rect.height), 0xFF000000 | color);
        graphics.drawString(Minecraft.getInstance().font, label,
                (int) (rect.x + 5), (int) (rect.y + 3), 0xFFFFFF, false);
    }

    // =========================================================================
    // Slice helpers
    // =========================================================================

    private int getMinSlice() {
        return sortedBlocks.stream()
                .filter(e -> !e.state().isAir() || showAir)
                .mapToInt(e -> e.pos().getY())
                .min().orElse(0);
    }

    private int getMaxSlice() {
        return sortedBlocks.stream()
                .filter(e -> !e.state().isAir() || showAir)
                .mapToInt(e -> e.pos().getY())
                .max().orElse(0);
    }

    // =========================================================================
    // Data
    // =========================================================================

    private record BlockEntry(@Nonnull BlockPos pos, @Nonnull BlockState state) {}
}
