/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.integration.jei.category;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.block.tile.BlockAltar;
import hellfirepvp.astralsorcery.common.crafting.recipe.SimpleAltarRecipe;
import hellfirepvp.astralsorcery.common.container.AltarSlotLayout;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * JEI recipe category for Astral Sorcery altar crafting.
 * Supports all 4 altar tiers (Discovery, Attunement, Constellation, Radiance).
 *
 * <p>1.16 → 1.20: Uses {@link RecipeType} instead of string UID.
 * Layout built via {@link IRecipeLayoutBuilder} instead of the old
 * init/set pattern. {@code IRecipeCategoryRegistration} builder pattern.</p>
 */
public class AltarRecipeCategory implements IRecipeCategory<SimpleAltarRecipe> {

    public static final RecipeType<SimpleAltarRecipe> DISCOVERY_RECIPE_TYPE =
            createRecipeType("altar_discovery");
    public static final RecipeType<SimpleAltarRecipe> ATTUNEMENT_RECIPE_TYPE =
            createRecipeType("altar_attunement");
    public static final RecipeType<SimpleAltarRecipe> CONSTELLATION_RECIPE_TYPE =
            createRecipeType("altar_constellation");
    public static final RecipeType<SimpleAltarRecipe> RADIANCE_RECIPE_TYPE =
            createRecipeType("altar_trait");

    private static final int BG_WIDTH = 116;
    private static final int BG_HEIGHT = 162;

    private final IDrawable background;
    private final IDrawable icon;
    private final BlockAltar.AltarType altarType;
    private final RecipeType<SimpleAltarRecipe> recipeType;

    public AltarRecipeCategory(@Nonnull IGuiHelper guiHelper,
                               @Nonnull BlockAltar.AltarType altarType) {
        this.altarType = altarType;
        this.recipeType = recipeType(altarType);
        String category = altarType == BlockAltar.AltarType.RADIANCE ? "trait"
                : altarType.getSerializedName();
        ResourceLocation texture = new ResourceLocation(AstralSorcery.MODID,
                "textures/gui/jei/altar_" + category + ".png");
        this.background = guiHelper.createDrawable(texture, 0, 0, BG_WIDTH, BG_HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(BlocksAS.ALTAR.get()));
    }

    private static RecipeType<SimpleAltarRecipe> createRecipeType(String id) {
        return RecipeType.create(AstralSorcery.MODID, id, SimpleAltarRecipe.class);
    }

    public static RecipeType<SimpleAltarRecipe> recipeType(BlockAltar.AltarType type) {
        return switch (type) {
            case DISCOVERY -> DISCOVERY_RECIPE_TYPE;
            case ATTUNEMENT -> ATTUNEMENT_RECIPE_TYPE;
            case CONSTELLATION -> CONSTELLATION_RECIPE_TYPE;
            case RADIANCE -> RADIANCE_RECIPE_TYPE;
        };
    }

    public static List<AltarRecipeCategory> createCategories(@Nonnull IGuiHelper guiHelper) {
        return java.util.Arrays.stream(BlockAltar.AltarType.values())
                .map(type -> new AltarRecipeCategory(guiHelper, type))
                .toList();
    }

    @Override
    @Nonnull
    public RecipeType<SimpleAltarRecipe> getRecipeType() {
        return recipeType;
    }

    @Override
    @Nonnull
    public Component getTitle() {
        String category = altarType == BlockAltar.AltarType.RADIANCE ? "trait"
                : altarType.getSerializedName();
        return Component.translatable("jei.category.astralsorcery.altar_" + category);
    }

    @Override
    @Nonnull
    public IDrawable getBackground() {
        return background;
    }

    @Override
    @Nonnull
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(@Nonnull IRecipeLayoutBuilder builder,
                           @Nonnull SimpleAltarRecipe recipe,
                           @Nonnull IFocusGroup focuses) {
        List<Ingredient> inputs = recipe.getIngredients();

        // Match the 5x5 positions used by the altar container; each tier only
        // activates the positions it actually provides.
        for (int index = 0; index < Math.min(inputs.size(), recipe.getExpectedSlotCount()); index++) {
            int x = 11 + AltarSlotLayout.column(index) * 19;
            int y = 57 + AltarSlotLayout.row(index) * 19;
            builder.addSlot(RecipeIngredientRole.INPUT, x, y)
                    .addIngredients(inputs.get(index));
        }

        List<Ingredient> relayInputs = recipe.getRelayInputs();
        int centerX = 49;
        int centerY = 95;
        for (int i = 0; i < relayInputs.size(); i++) {
            double angle = Math.PI + (double) i / relayInputs.size() * Math.PI * 2;
            int x = (int) Math.floor(centerX + Math.sin(angle) * 60);
            int y = (int) Math.floor(centerY + Math.cos(angle) * 60);
            builder.addSlot(RecipeIngredientRole.INPUT, x, y)
                    .addIngredients(relayInputs.get(i));
        }

        builder.addSlot(RecipeIngredientRole.OUTPUT, 48, 18)
                .addItemStack(recipe.getOutput());
    }

    public static void registerCatalysts(@Nonnull IRecipeCatalystRegistration registration) {
        ItemStack altar = new ItemStack(BlocksAS.ALTAR.get());
        for (BlockAltar.AltarType type : BlockAltar.AltarType.values()) {
            registration.addRecipeCatalyst(altar.copy(), recipeType(type));
        }
    }
}
