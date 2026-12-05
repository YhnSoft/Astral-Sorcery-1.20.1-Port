/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.screen;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.container.ContainerAltarRadiance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;

/**
 * Screen for the Radiance-tier altar (Iridescent Altar).
 * The highest tier. Displays the full 5x5 grid (25 active slots)
 * with relay slots, trait constellation focus, and dual starlight meters.
 */
@OnlyIn(Dist.CLIENT)
public class ScreenAltarRadiance extends ScreenAltarBase<ContainerAltarRadiance> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(AstralSorcery.MODID, "textures/gui/container_altar_radiance.png");

    private static final int BG_WIDTH = 255;
    private static final int BG_HEIGHT = 202;

    public ScreenAltarRadiance(@Nonnull ContainerAltarRadiance menu,
                                @Nonnull Inventory playerInventory,
                                @Nonnull Component title) {
        super(menu, playerInventory, title, TEXTURE, BG_WIDTH, BG_HEIGHT, 11, 104, 232);
        this.inventoryLabelX = 180;
    }

    @Override
    protected void renderLabels(@Nonnull GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY,
                0xEECCFF, false);
        graphics.drawString(this.font, this.playerInventoryTitle,
                this.inventoryLabelX, this.inventoryLabelY, 0x404040, false);
    }

}
