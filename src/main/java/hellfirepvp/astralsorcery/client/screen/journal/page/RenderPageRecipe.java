package hellfirepvp.astralsorcery.client.screen.journal.page;

import hellfirepvp.astralsorcery.client.lib.TexturesAS;
import hellfirepvp.astralsorcery.common.data.research.ResearchNode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.common.crafting.IShapedRecipe;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Journal page renderer for vanilla crafting recipes (3×3 grid).
 *
 * <p>1.16 → 1.20: IRecipe → Recipe; getRecipeOutput → getResultItem with RegistryAccess.</p>
 */
@OnlyIn(Dist.CLIENT)
public class RenderPageRecipe extends RenderPageRecipeTemplate {

    private final Map<Integer, Ingredient> inputs;
    private final ItemStack output;
    private final ResourceLocation recipeId;

    private RenderPageRecipe(@Nullable ResearchNode node, int nodePage,
                              Map<Integer, Ingredient> inputs, ItemStack output, ResourceLocation recipeId) {
        super(node, nodePage);
        this.inputs = inputs;
        this.output = output;
        this.recipeId = recipeId;
    }

    public static RenderPageRecipe fromRecipe(@Nullable ResearchNode node, int nodePage, Recipe<?> recipe) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        Map<Integer, Ingredient> inputs = new HashMap<>();
        if (recipe instanceof IShapedRecipe<?> shaped) {
            int width = shaped.getRecipeWidth();
            int height = shaped.getRecipeHeight();
            if (width > 0 && width <= 3 && height > 0 && height <= 3) {
                int offsetX = (3 - width) / 2;
                int offsetY = (3 - height) / 2;
                for (int i = 0; i < Math.min(ingredients.size(), width * height); i++) {
                    int column = offsetX + i % width;
                    int row = offsetY + i / width;
                    inputs.put(column + row * 3, ingredients.get(i));
                }
            }
        } else {
            for (int i = 0; i < Math.min(ingredients.size(), 9); i++) {
                int slot = ingredients.size() == 1 ? 4 : i;
                inputs.put(slot, ingredients.get(i));
            }
        }
        // Use getResultItem with empty RegistryAccess for display purposes
        ItemStack output = recipe.getResultItem(net.minecraft.core.RegistryAccess.EMPTY);
        return new RenderPageRecipe(node, nodePage, inputs, output, recipe.getId());
    }

    @Override
    public void render(GuiGraphics graphics, int ox, int oy, float partialTick, int mouseX, int mouseY) {
        clearFrameRectangles();
        renderRecipeGrid(graphics, ox, oy, TexturesAS.TEX_GUI_BOOK_GRID_T1);
        renderOutput(graphics, ox + 78, oy + 25, 1.4f, output);

        float recipeX = ox + 55;
        float recipeY = oy + 103;
        for (int xx = 0; xx < 3; xx++) {
            for (int yy = 0; yy < 3; yy++) {
                int slot = xx + yy * 3;
                Ingredient ing = inputs.get(slot);
                if (ing != null && !ing.isEmpty()) {
                    renderIngredientAt(graphics, recipeX + 25 * xx, recipeY + 25 * yy, 1.1f, slot * 20L, ing);
                }
            }
        }
    }

    @Override
    public boolean propagateMouseClick(double mouseX, double mouseY) {
        return handleBookLookupClick(mouseX, mouseY);
    }

    @Override
    public void postRender(GuiGraphics graphics, int ox, int oy, float partialTick, int mouseX, int mouseY) {
        renderHoverTooltips(graphics, mouseX, mouseY, recipeId);
    }
}
