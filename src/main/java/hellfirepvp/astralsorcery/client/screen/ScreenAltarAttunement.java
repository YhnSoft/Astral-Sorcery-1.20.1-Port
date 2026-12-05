/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.screen;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.container.ContainerAltarAttunement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;

/**
 * Screen for the Attunement-tier altar (Starlight Crafting Altar).
 * Displays a 5x5 crafting grid (13 active slots) plus starlight meter.
 */
@OnlyIn(Dist.CLIENT)
public class ScreenAltarAttunement extends ScreenAltarBase<ContainerAltarAttunement> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(AstralSorcery.MODID, "textures/gui/container_altar_attunement.png");

    private static final int BG_WIDTH = 256;
    private static final int BG_HEIGHT = 202;

    public ScreenAltarAttunement(@Nonnull ContainerAltarAttunement menu,
                                  @Nonnull Inventory playerInventory,
                                  @Nonnull Component title) {
        super(menu, playerInventory, title, TEXTURE, BG_WIDTH, BG_HEIGHT, 11, 104, 232);
    }

    @Override
    protected void renderLabels(@Nonnull GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY,
                0xCCCCFF, false);
        graphics.drawString(this.font, this.playerInventoryTitle,
                this.inventoryLabelX, this.inventoryLabelY, 0x404040, false);
    }

}
