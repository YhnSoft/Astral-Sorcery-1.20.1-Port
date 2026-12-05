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
 * Combination of {@link ConstellationBaseItemRecipe} and {@link NBTCopyRecipe}:
 * produces a constellation-attuned item while copying NBT from a source slot.
 */
public class ConstellationBaseNBTCopyRecipe extends ConstellationBaseItemRecipe {

    public ConstellationBaseNBTCopyRecipe(@Nonnull ResourceLocation id,
                                          @Nonnull BlockAltar.AltarType altarType,
                                          int craftDuration, double starlightRequired,
                                          @Nonnull ItemStack output,
                                          @Nonnull NonNullList<Ingredient> inputs,
                                          @Nullable ResourceLocation focusConstellation) {
        super(id, altarType, craftDuration, starlightRequired, output, inputs, focusConstellation);
    }

    public static ConstellationBaseNBTCopyRecipe convertToThis(@Nonnull SimpleAltarRecipe other) {
        return new ConstellationBaseNBTCopyRecipe(
                other.getId(), other.getAltarType(), other.getCraftDuration(),
                other.getStarlightRequired(), other.getOutput(),
                other.getIngredients(), other.getFocusConstellation());
    }

    @Nonnull
    @Override
    public List<ItemStack> getOutputs(@Nonnull BlockEntityAltar altar) {
        List<ItemStack> outputs = super.getOutputs(altar);
        for (int slot = 0; slot < getExpectedSlotCount(); slot++) {
            ItemStack input = altar.getInventory().getStackInSlot(slot);
            if (!(input.getItem() instanceof ItemMantle)) continue;
            for (ItemStack output : outputs) {
                if (input.hasTag()) {
                    output.setTag(input.getTag().copy());
                }
                applyOutputConstellation(output);
            }
            break;
        }
        return outputs;
    }
}
