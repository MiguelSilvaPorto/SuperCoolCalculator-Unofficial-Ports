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

/** Builds one bounded, validated recipe page for one item from the server recipe source. */
public final class OrderRecipeBuilder {

    private OrderRecipeBuilder() {}

    public static OrderRecipeData build(int nonce, ItemStack itemStack, int page, int pageSize, RecipeSource source,
        RecipeChoices choices, Map<ItemKey, Long> stock) {
        ItemKey item = ItemKey.of(itemStack);
        if (item == null || source == null) {
            return OrderRecipeData.failed(nonce, item, page, pageSize, OrderKeys.REASON_FAILED);
        }
        if (page < 0 || pageSize < 1 || pageSize > OrderLimits.MAX_RECIPE_PAGE) {
            return OrderRecipeData.failed(nonce, item, page, Math.max(1, pageSize), OrderKeys.REASON_FAILED);
        }
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
        List<CraftRecipe> recipes = source.recipesFor(item);
        if (recipes == null) {
            recipes = Collections.<CraftRecipe>emptyList();
        }
        int total = recipes.size();
        int totalPages = total == 0 ? 0 : (total + pageSize - 1) / pageSize;
        if (total > 0 && page >= totalPages) {
            return OrderRecipeData.failed(nonce, item, page, pageSize, OrderKeys.REASON_FAILED);
        }
        int start = page * pageSize;
        int end = Math.min(total, start + pageSize);
        List<OrderRecipeData.Card> cards = new ArrayList<OrderRecipeData.Card>(Math.max(0, end - start));
        String fixedId = safeChoices.fixedRecipe(item);
        for (int index = start; index < end; index++) {
            CraftRecipe recipe = recipes.get(index);
            if (recipe == null) {
                continue;
            }
            String recipeId = recipe.getId();
            if (recipeId == null || recipeId.isEmpty()) {
                continue;
            }
            boolean fixed = fixedId != null && fixedId.equals(recipeId);
            List<OrderRecipeData.Slot> slots = slots(recipe, safeChoices, stock);
            cards.add(
                new OrderRecipeData.Card(recipeId, recipe.getOutputCount(), recipe.getMachineType(), fixed, slots));
        }
        return OrderRecipeData.page(nonce, item, page, pageSize, total, cards);
    }

    private static List<OrderRecipeData.Slot> slots(CraftRecipe recipe, RecipeChoices choices,
        Map<ItemKey, Long> stock) {
        List<OrderRecipeData.Slot> slots = new ArrayList<OrderRecipeData.Slot>();
        List<Ingredient> ingredients = recipe.getIngredients();
        for (Ingredient ingredient : ingredients) {
            if (slots.size() >= OrderLimits.MAX_RECIPE_INGREDIENTS) {
                break;
            }
            slots.add(slot(ingredient, false, choices, stock));
        }
        for (Ingredient tool : recipe.getTools()) {
            if (slots.size() >= OrderLimits.MAX_RECIPE_INGREDIENTS) {
                break;
            }
            slots.add(slot(tool, true, choices, stock));
        }
        return slots;
    }

    private static OrderRecipeData.Slot slot(Ingredient ingredient, boolean tool, RecipeChoices choices,
        Map<ItemKey, Long> stock) {
        String key = RecipeIdentity.ingredientKey(ingredient);
        int[] total = new int[1];
        List<OrderIngredientData.Option> options = OrderIngredientOptions
            .build(ingredient, choices.fixedIngredientKey(key), stock, OrderLimits.MAX_ACCEPTED_ITEMS, total);
        int omitted = Math.max(0, total[0] - options.size());
        return new OrderRecipeData.Slot(key, tool, options, omitted);
    }
}
