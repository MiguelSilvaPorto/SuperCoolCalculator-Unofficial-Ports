package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Builds one validated ingredient option answer from the server recipe source. */
public final class OrderIngredientBuilder {

    private OrderIngredientBuilder() {}

    public static OrderIngredientData build(int nonce, ItemStack itemStack, String ingredientKey, RecipeSource source,
        RecipeChoices choices, Map<ItemKey, Long> stock) {
        ItemKey item = ItemKey.of(itemStack);
        if (item == null || source == null || ingredientKey == null) {
            return OrderIngredientData.failed(nonce, item, ingredientKey, OrderKeys.REASON_FAILED);
        }
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
        Ingredient found = findIngredient(item, ingredientKey, source);
        if (found == null) {
            return OrderIngredientData
                .options(nonce, item, ingredientKey, 0, Collections.<OrderIngredientData.Option>emptyList(), 0);
        }
        int[] total = new int[1];
        List<OrderIngredientData.Option> options = OrderIngredientOptions.build(
            found,
            safeChoices.fixedIngredientKey(ingredientKey),
            stock,
            OrderLimits.MAX_INGREDIENT_OPTIONS,
            total);
        int omitted = Math.max(0, total[0] - options.size());
        return OrderIngredientData.options(nonce, item, ingredientKey, total[0], options, omitted);
    }

    static Ingredient findIngredient(ItemKey item, String ingredientKey, RecipeSource source) {
        if (item == null || ingredientKey == null || source == null) {
            return null;
        }
        List<CraftRecipe> recipes = source.recipesFor(item);
        if (recipes == null) {
            return null;
        }
        for (CraftRecipe recipe : recipes) {
            if (recipe == null) {
                continue;
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredientKey.equals(RecipeIdentity.ingredientKey(ingredient))) {
                    return ingredient;
                }
            }
            for (Ingredient tool : recipe.getTools()) {
                if (ingredientKey.equals(RecipeIdentity.ingredientKey(tool))) {
                    return tool;
                }
            }
        }
        return null;
    }

    static boolean accepts(Ingredient ingredient, ItemKey chosen) {
        if (ingredient == null || chosen == null) {
            return false;
        }
        for (ItemStack accepted : ingredient.getAccepted()) {
            if (chosen.equals(ItemKey.of(accepted))) {
                return true;
            }
        }
        return false;
    }

    static List<Ingredient> ingredientsOf(CraftRecipe recipe) {
        List<Ingredient> all = new ArrayList<Ingredient>();
        if (recipe != null) {
            all.addAll(recipe.getIngredients());
            all.addAll(recipe.getTools());
        }
        return all;
    }
}
