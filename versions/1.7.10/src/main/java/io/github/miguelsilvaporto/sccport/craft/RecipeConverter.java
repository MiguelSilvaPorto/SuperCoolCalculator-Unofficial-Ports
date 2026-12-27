package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.ShapedOreRecipe;

/**
 * Phase b for one recipe: resolves ingredients, builds probes and confirms the recipe with its own
 * matches/getCraftingResult. The raw recipe data was captured earlier on the main thread.
 */
final class RecipeConverter {

    private static final Container DUMMY_CONTAINER = new Container() {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }
    };

    // ShapedOreRecipe is a Forge class, so these field names are not SRG-obfuscated in
    // production (unlike vanilla fields, which must be looked up by both names).
    private static final Field SHAPED_ORE_WIDTH = findField(ShapedOreRecipe.class, "width");
    private static final Field SHAPED_ORE_HEIGHT = findField(ShapedOreRecipe.class, "height");

    private RecipeConverter() {}

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Exception e) {
            return null;
        }
    }

    static int shapedOreWidth(ShapedOreRecipe recipe) {
        if (SHAPED_ORE_WIDTH == null) {
            return -1;
        }
        try {
            return SHAPED_ORE_WIDTH.getInt(recipe);
        } catch (Exception e) {
            return -1;
        }
    }

    static int shapedOreHeight(ShapedOreRecipe recipe) {
        if (SHAPED_ORE_HEIGHT == null) {
            return -1;
        }
        try {
            return SHAPED_ORE_HEIGHT.getInt(recipe);
        } catch (Exception e) {
            return -1;
        }
    }

    static PreparedRecipe prepare(RawRecipe raw) {
        if (raw == null || raw.kind == RawRecipe.Kind.UNSUPPORTED) {
            return PreparedRecipe.SKIPPED;
        }
        if (raw.captureFailed) {
            return PreparedRecipe.failed(raw.failure);
        }
        if (raw.recipe == null) {
            return PreparedRecipe.failed(new IllegalArgumentException("recipe instance is missing"));
        }
        try {
            CraftRecipe converted;
            switch (raw.kind) {
                case SHAPED_VANILLA:
                    converted = convertShapedVanilla(raw);
                    break;
                case SHAPED_ORE:
                    converted = convertShapedOre(raw);
                    break;
                case SHAPELESS_VANILLA:
                    converted = convertShapelessVanilla(raw);
                    break;
                case SHAPELESS_ORE:
                    converted = convertShapelessOre(raw);
                    break;
                default:
                    converted = null;
                    break;
            }
            return converted == null ? PreparedRecipe.SKIPPED : new PreparedRecipe(converted);
        } catch (Throwable e) {
            // One bad recipe must never take the others with it. Its own error is kept so the
            // preparation can log the cause if every recipe ends up failing.
            return PreparedRecipe.failed(e);
        }
    }

    private static CraftRecipe convertShapedVanilla(RawRecipe raw) {
        int width = raw.width;
        int height = raw.height;
        if (width <= 0 || height <= 0 || width > 3 || height > 3 || raw.inputs.size() < width * height) {
            return null;
        }
        Ingredient[][] layout = new Ingredient[3][3];
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                RawInput input = raw.inputs.get(x + y * width);
                if (input == null) {
                    continue;
                }
                Ingredient ingredient = ingredientFrom(input);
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
        return confirm(raw, ingredients, layout);
    }

    private static CraftRecipe convertShapedOre(RawRecipe raw) {
        if (raw.inputs.isEmpty()) {
            return null;
        }
        int[] dimensions = shapedOreDimensions(raw);
        if (dimensions == null) {
            return null;
        }
        int width = dimensions[0];
        int height = dimensions[1];
        if (width <= 0 || height <= 0 || width > 3 || height > 3 || raw.inputs.size() < width * height) {
            return null;
        }
        Ingredient[][] layout = new Ingredient[3][3];
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Ingredient ingredient = ingredientFrom(raw.inputs.get(x + y * width));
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
        return confirm(raw, ingredients, layout);
    }

    private static int[] shapedOreDimensions(RawRecipe raw) {
        int width = raw.width;
        int height = raw.height;
        if (width > 0 && height > 0 && width <= 3 && height <= 3 && width * height == raw.inputs.size()) {
            return new int[] { width, height };
        }
        for (int candidateWidth = 1; candidateWidth <= 3; candidateWidth++) {
            if (raw.inputs.size() % candidateWidth != 0) {
                continue;
            }
            int candidateHeight = raw.inputs.size() / candidateWidth;
            if (candidateHeight < 1 || candidateHeight > 3) {
                continue;
            }
            List<Ingredient> ingredients = new ArrayList<Ingredient>();
            Ingredient[][] layout = new Ingredient[3][3];
            for (int y = 0; y < candidateHeight; y++) {
                for (int x = 0; x < candidateWidth; x++) {
                    Ingredient ingredient = ingredientFrom(raw.inputs.get(x + y * candidateWidth));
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
            if (confirm(raw, ingredients, layout) != null) {
                return new int[] { candidateWidth, candidateHeight };
            }
        }
        return null;
    }

    private static CraftRecipe convertShapelessVanilla(RawRecipe raw) {
        if (raw.inputs.isEmpty()) {
            return null;
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (RawInput input : raw.inputs) {
            if (input == null || input.kind != RawInput.Kind.STACK || input.stack == null || !input.stack.isValid()) {
                return null;
            }
            ingredients.add(Ingredient.of(input.stack.toStack()));
        }
        return confirm(raw, ingredients, null);
    }

    private static CraftRecipe convertShapelessOre(RawRecipe raw) {
        if (raw.inputs.isEmpty()) {
            return null;
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (RawInput input : raw.inputs) {
            Ingredient ingredient = ingredientFrom(input);
            if (ingredient == null) {
                return null;
            }
            ingredients.add(ingredient);
        }
        return confirm(raw, ingredients, null);
    }

    private static Ingredient ingredientFrom(RawInput input) {
        if (input == null) {
            return null;
        }
        if (input.kind == RawInput.Kind.STACK) {
            if (input.stack == null || !input.stack.isValid()) {
                return null;
            }
            return Ingredient.of(input.stack.toStack());
        }
        if (input.kind == RawInput.Kind.LIST) {
            List<ItemStack> accepted = new ArrayList<ItemStack>();
            for (RawInput element : input.elements) {
                if (element != null && element.kind == RawInput.Kind.STACK
                    && element.stack != null
                    && element.stack.isValid()) {
                    accepted.add(element.stack.toStack());
                }
            }
            if (accepted.isEmpty()) {
                return null;
            }
            return Ingredient.of(accepted);
        }
        return null;
    }

    private static CraftRecipe confirm(RawRecipe raw, List<Ingredient> ingredients, Ingredient[][] layout) {
        IRecipe recipe = raw.recipe;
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
        return CraftRecipe.of(result.copy(), ingredients, recipeId(raw));
    }

    private static String recipeId(RawRecipe raw) {
        return raw == null || raw.fingerprint == null ? null : RecipeSnapshot.hex(raw.fingerprint);
    }
}
