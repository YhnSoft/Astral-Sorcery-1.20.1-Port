/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.render.tile;

import com.mojang.blaze3d.vertex.PoseStack;
import hellfirepvp.astralsorcery.client.crafting.effect.altar.AltarRecipeEffect;
import hellfirepvp.astralsorcery.client.crafting.effect.altar.AltarRecipeEffects;
import hellfirepvp.astralsorcery.common.crafting.recipe.ActiveSimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.tile.BlockEntityAltar;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;

/** Renders recipe effects for an active altar craft. */
@OnlyIn(Dist.CLIENT)
public class RenderAltar implements BlockEntityRenderer<BlockEntityAltar> {

    public RenderAltar(@Nonnull BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(@Nonnull BlockEntityAltar altar,
                       float partialTick,
                       @Nonnull PoseStack poseStack,
                       @Nonnull MultiBufferSource bufferSource,
                       int packedLight,
                       int packedOverlay) {
        if (!altar.isCrafting()) return;

        AltarRecipeEffect effect = AltarRecipeEffects.getDefaultEffect(altar.getAltarType());
        if (effect != null) {
            effect.onRender(altar, ActiveSimpleAltarRecipe.CraftState.ACTIVE,
                    poseStack, bufferSource, partialTick, packedLight);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(@Nonnull BlockEntityAltar altar) {
        return altar.isCrafting();
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
