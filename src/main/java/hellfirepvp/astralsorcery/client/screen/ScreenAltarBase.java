package hellfirepvp.astralsorcery.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import hellfirepvp.astralsorcery.client.lib.SpritesAS;
import hellfirepvp.astralsorcery.client.resource.SpriteSheetResource;
import hellfirepvp.astralsorcery.common.container.ContainerAltarBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

abstract class ScreenAltarBase<T extends ContainerAltarBase> extends ScreenContainerBaseAS<T> {

    private static final int SHEET_WIDTH = 1024;
    private static final int SHEET_HEIGHT = 512;
    private static final int BAR_HEIGHT = 10;

    private final int barX;
    private final int barY;
    private final int barWidth;

    protected ScreenAltarBase(T menu, Inventory inventory, Component title, ResourceLocation texture,
                              int width, int height, int barX, int barY, int barWidth) {
        super(menu, inventory, title, texture, width, height);
        this.barX = barX;
        this.barY = barY;
        this.barWidth = barWidth;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = barY - 12;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // The opening in the panel texture shapes the rectangular meter beneath it.
        drawStarlightBar(graphics);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        RenderSystem.disableBlend();
    }

    private void drawStarlightBar(GuiGraphics graphics) {
        int x = leftPos + barX;
        int y = topPos + barY;
        graphics.fill(x, y, x + barWidth, y + BAR_HEIGHT, 0xFF000000);
        graphics.flush();

        float capacity = menu.getStarlightCapacity();
        float ratio = capacity > 0 ? Mth.clamp(menu.getStarlightStored() / capacity, 0f, 1f) : 0f;
        int filledWidth = (int) (barWidth * ratio);
        if (filledWidth == 0) return;

        SpriteSheetResource sheet = SpritesAS.SPR_STARLIGHT_STORE;
        int frameWidth = SHEET_WIDTH / sheet.getColumns();
        int frameHeight = SHEET_HEIGHT / sheet.getRows();
        int frame = Math.floorMod(menu.getAltar().getTicksExisted(), sheet.getFrameCount());
        int u = frame % sheet.getColumns() * frameWidth;
        int v = frame / sheet.getColumns() * frameHeight;
        int sampledWidth = Math.max(1, frameWidth * filledWidth / barWidth);
        graphics.blit(sheet.getResource().getKey(), x, y, filledWidth, BAR_HEIGHT,
                u, v, sampledWidth, frameHeight, SHEET_WIDTH, SHEET_HEIGHT);
    }
}
