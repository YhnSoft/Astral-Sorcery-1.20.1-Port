package hellfirepvp.astralsorcery.client.crafting.effect.altar;

import com.mojang.blaze3d.vertex.PoseStack;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.common.crafting.recipe.ActiveSimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.tile.BlockEntityAltar;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;
import java.awt.Color;

/** Sparse white sparkles scattered across the altar surface while crafting. */
@OnlyIn(Dist.CLIENT)
public class EffectAltarDefaultSparkle extends AltarRecipeEffect {

    @Override
    public void onTick(@Nonnull BlockEntityAltar altar,
                        @Nonnull ActiveSimpleAltarRecipe.CraftState state) {
        if (state != ActiveSimpleAltarRecipe.CraftState.ACTIVE) return;
        Vec3 center = altarCenter(altar);
        double reach = pillarReach(altar.getAltarType());
        Vec3 focus = reach == 0 ? center : center.add(randomPillarOffset(altar.getAltarType()));
        double spread = reach == 0 ? 0.7 : 0.55;
        Vec3 at = new Vec3(
                focus.x - spread / 2 + RAND.nextDouble() * spread,
                center.y + 0.02,
                focus.z - spread / 2 + RAND.nextDouble() * spread);
        EffectHelper.sparkleFloating(at, Color.WHITE,
                0.1f + RAND.nextFloat() * 0.1f, 25 + RAND.nextInt(20));
    }

    @Override
    public void onRender(@Nonnull BlockEntityAltar altar,
                          @Nonnull ActiveSimpleAltarRecipe.CraftState state,
                          @Nonnull PoseStack poseStack, @Nonnull MultiBufferSource bufferSource,
                          float partialTick, int packedLight) {}

    @Override
    public void onCraftingFinish(@Nonnull BlockEntityAltar altar, boolean isChaining) {}
}
