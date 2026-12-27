package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Reads the Forge {@link CraftingManager} once, lazily, and indexes its recipes by output. Recipes
 * are confirmed with their own matches/getCraftingResult so subclasses with extra rules cannot
 * silently produce a wrong result.
 */
public final class CraftingRecipeSource implements RecipeSource {

    private static final Container DUMMY_CONTAINER = new Container() {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }
    };

    private static final Field SHAPED_ORE_WIDTH = findField(ShapedOreRecipe.class, "width");
    private static final Field SHAPED_ORE_HEIGHT = findField(ShapedOreRecipe.class, "height");

    private final List<IRecipe> fixedRecipes;
    private volatile Map<ItemKey, List<CraftRecipe>> index;

    /** Reads {@link CraftingManager#getInstance()}'s recipe list on the first query. */
    public CraftingRecipeSource() {
        this.fixedRecipes = null;
    }

    /** Reads the given recipe list instead of the CraftingManager; useful for tests. */
    public CraftingRecipeSource(List<IRecipe> recipes) {
        this.fixedRecipes = Collections.unmodifiableList(new ArrayList<IRecipe>(recipes));
    }

    public static CraftingRecipeSource fromCraftingManager() {
        return new CraftingRecipeSource();
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        Map<ItemKey, List<CraftRecipe>> built = index;
        if (built == null) {
            built = buildIndex();
            index = built;
        }
        List<CraftRecipe> recipes = built.get(output);
        return recipes == null ? Collections.<CraftRecipe>emptyList() : recipes;
    }

    private synchronized Map<ItemKey, List<CraftRecipe>> buildIndex() {
        if (index != null) {
            return index;
        }
        List<IRecipe> recipes = fixedRecipes != null ? fixedRecipes
            : CraftingManager.getInstance()
                .getRecipeList();
        Map<ItemKey, List<CraftRecipe>> built = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        for (IRecipe recipe : recipes) {
            if (recipe == null) {
                continue;
            }
            CraftRecipe converted;
            try {
                converted = convert(recipe);
            } catch (RuntimeException e) {
                converted = null;
            } catch (LinkageError e) {
                converted = null;
            }
            if (converted == null) {
                continue;
            }
            ItemKey key = converted.getOutputKey();
            if (key == null) {
                continue;
            }
            List<CraftRecipe> list = built.get(key);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                built.put(key, list);
            }
            list.add(converted);
        }
        Map<ItemKey, List<CraftRecipe>> immutable = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : built.entrySet()) {
            immutable.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        return Collections.unmodifiableMap(immutable);
    }

    private static CraftRecipe convert(IRecipe recipe) {
        if (recipe instanceof ShapedOreRecipe) {
            return convertShapedOre((ShapedOreRecipe) recipe);
        }
        if (recipe instanceof ShapelessOreRecipe) {
            return convertShapelessOre((ShapelessOreRecipe) recipe);
        }
        if (recipe instanceof ShapedRecipes) {
            return convertShapedVanilla((ShapedRecipes) recipe);
        }
        if (recipe instanceof ShapelessRecipes) {
            return convertShapelessVanilla((ShapelessRecipes) recipe);
        }
        return null;
    }

    private static CraftRecipe convertShapedVanilla(ShapedRecipes recipe) {
        int width = recipe.recipeWidth;
        int height = recipe.recipeHeight;
        ItemStack[] items = recipe.recipeItems;
        if (width <= 0 || height <= 0 || width > 3 || height > 3 || items == null || items.length < width * height) {
            return null;
        }
        Ingredient[][] layout = new Ingredient[3][3];
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                ItemStack stack = items[x + y * width];
                if (!ToolLogic.isValid(stack)) {
                    continue;
                }
                Ingredient ingredient = Ingredient.of(stack);
                layout[y][x] = ingredient;
                ingredients.add(ingredient);
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        return confirm(recipe, ingredients, layout);
    }

    private static CraftRecipe convertShapedOre(ShapedOreRecipe recipe) {
        Object[] input = recipe.getInput();
        if (input == null || input.length == 0) {
            return null;
        }
        int[] dimensions = shapedOreDimensions(recipe, input);
        if (dimensions == null) {
            return null;
        }
        int width = dimensions[0];
        int height = dimensions[1];
        if (width <= 0 || height <= 0 || width > 3 || height > 3 || input.length < width * height) {
            return null;
        }
        Ingredient[][] layout = new Ingredient[3][3];
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Ingredient ingredient = ingredientFromObject(input[x + y * width]);
                if (ingredient == null) {
                    continue;
                }
                layout[y][x] = ingredient;
                ingredients.add(ingredient);
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        return confirm(recipe, ingredients, layout);
    }

    private static int[] shapedOreDimensions(ShapedOreRecipe recipe, Object[] input) {
        if (SHAPED_ORE_WIDTH != null && SHAPED_ORE_HEIGHT != null) {
            try {
                int width = SHAPED_ORE_WIDTH.getInt(recipe);
                int height = SHAPED_ORE_HEIGHT.getInt(recipe);
                if (width > 0 && height > 0 && width <= 3 && height <= 3 && width * height == input.length) {
                    return new int[] { width, height };
                }
            } catch (Exception e) {
                // Fall through to infer the shape by trying candidate dimensions.
            }
        }
        for (int width = 1; width <= 3; width++) {
            if (input.length % width != 0) {
                continue;
            }
            int height = input.length / width;
            if (height < 1 || height > 3) {
                continue;
            }
            List<Ingredient> ingredients = new ArrayList<Ingredient>();
            Ingredient[][] layout = new Ingredient[3][3];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    Ingredient ingredient = ingredientFromObject(input[x + y * width]);
                    if (ingredient == null) {
                        continue;
                    }
                    layout[y][x] = ingredient;
                    ingredients.add(ingredient);
                }
            }
            if (ingredients.isEmpty()) {
                continue;
            }
            if (confirm(recipe, ingredients, layout) != null) {
                return new int[] { width, height };
            }
        }
        return null;
    }

    private static CraftRecipe convertShapelessVanilla(ShapelessRecipes recipe) {
        List<ItemStack> items = recipe.recipeItems;
        if (items == null || items.isEmpty()) {
            return null;
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (ItemStack stack : items) {
            if (!ToolLogic.isValid(stack)) {
                return null;
            }
            ingredients.add(Ingredient.of(stack));
        }
        return confirm(recipe, ingredients, null);
    }

    private static CraftRecipe convertShapelessOre(ShapelessOreRecipe recipe) {
        List<Object> input = recipe.getInput();
        if (input == null || input.isEmpty()) {
            return null;
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (Object entry : input) {
            Ingredient ingredient = ingredientFromObject(entry);
            if (ingredient == null) {
                return null;
            }
            ingredients.add(ingredient);
        }
        return confirm(recipe, ingredients, null);
    }

    private static Ingredient ingredientFromObject(Object entry) {
        if (entry == null) {
            return null;
        }
        if (entry instanceof ItemStack) {
            ItemStack stack = (ItemStack) entry;
            if (!ToolLogic.isValid(stack)) {
                return null;
            }
            return Ingredient.of(stack);
        }
        if (entry instanceof List) {
            List<?> list = (List<?>) entry;
            List<ItemStack> accepted = new ArrayList<ItemStack>();
            for (Object element : list) {
                if (element instanceof ItemStack && ToolLogic.isValid((ItemStack) element)) {
                    accepted.add(((ItemStack) element).copy());
                }
            }
            if (accepted.isEmpty()) {
                return null;
            }
            return Ingredient.of(accepted);
        }
        return null;
    }

    private static CraftRecipe confirm(IRecipe recipe, List<Ingredient> ingredients, Ingredient[][] layout) {
        try {
            InventoryCrafting probe = new InventoryCrafting(DUMMY_CONTAINER, 3, 3);
            if (layout != null) {
                for (int y = 0; y < 3; y++) {
                    for (int x = 0; x < 3; x++) {
                        Ingredient ingredient = layout[y][x];
                        if (ingredient != null) {
                            probe.setInventorySlotContents(
                                x + y * 3,
                                ingredient.getAccepted()
                                    .get(0));
                        }
                    }
                }
            } else {
                for (int i = 0; i < ingredients.size() && i < 9; i++) {
                    probe.setInventorySlotContents(
                        i,
                        ingredients.get(i)
                            .getAccepted()
                            .get(0));
                }
            }
            if (!recipe.matches(probe, null)) {
                return null;
            }
            ItemStack result = recipe.getCraftingResult(probe);
            if (!ToolLogic.isValid(result)) {
                return null;
            }
            return CraftRecipe.of(result.copy(), ingredients);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }
}
