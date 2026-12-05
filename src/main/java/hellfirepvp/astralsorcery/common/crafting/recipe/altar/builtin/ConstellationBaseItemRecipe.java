/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.crafting.recipe.altar.builtin;

import hellfirepvp.astralsorcery.common.block.tile.BlockAltar;
import hellfirepvp.astralsorcery.common.crafting.recipe.SimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.constellation.IWeakConstellation;
import hellfirepvp.astralsorcery.common.item.ItemConstellationPaper;
import hellfirepvp.astralsorcery.common.item.armor.ItemMantle;
import hellfirepvp.astralsorcery.common.tile.BlockEntityAltar;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Base class for altar recipes that involve constellation-based crystal item crafting.
 * Subclasses apply CrystalProperties transformations (average, merge, copy stats).
 */
public class ConstellationBaseItemRecipe extends SimpleAltarRecipe {

    public ConstellationBaseItemRecipe(@Nonnull ResourceLocation id,
                                       @Nonnull BlockAltar.AltarType altarType,
                                       int craftDuration, double starlightRequired,
                                       @Nonnull ItemStack output,
                                       @Nonnull NonNullList<Ingredient> inputs,
                                       @Nullable ResourceLocation focusConstellation) {
        super(id, altarType, craftDuration, starlightRequired, output, inputs, focusConstellation);
    }

    public static ConstellationBaseItemRecipe convertToThis(@Nonnull SimpleAltarRecipe other) {
        return new ConstellationBaseItemRecipe(
                other.getId(), other.getAltarType(), other.getCraftDuration(),
                other.getStarlightRequired(), other.getOutput(),
                other.getIngredients(), other.getFocusConstellation());
    }

    @Nonnull
    @Override
    public List<ItemStack> getOutputs(@Nonnull BlockEntityAltar altar) {
        List<ItemStack> outputs = super.getOutputs(altar);
        outputs.forEach(this::applyOutputConstellation);
        return outputs;
    }

    protected void applyOutputConstellation(@Nonnull ItemStack stack) {
        ResourceLocation constellation = getOutputConstellation();
        if (constellation == null) return;
        if (stack.getItem() instanceof ItemConstellationPaper) {
            ItemConstellationPaper.setConstellation(stack, constellation);
        } else if (stack.getItem() instanceof ItemMantle mantle
                && ConstellationRegistry.getConstellation(constellation) instanceof IWeakConstellation weak) {
            mantle.setConstellation(stack, weak);
        }
    }
}
