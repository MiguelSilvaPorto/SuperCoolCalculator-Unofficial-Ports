/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure rules that drop fixed choices whose recipe no longer exists after a recipe cache change.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure validation of stored fixed choices against the current recipe index. */
public final class OrderChoiceRules {

    public static final class Dropped {

        private final ItemKey item;
        private final String recipeId;

        public Dropped(ItemKey item, String recipeId) {
            this.item = item;
            this.recipeId = recipeId;
        }

        public ItemKey getItem() {
            return item;
        }

        public String getRecipeId() {
            return recipeId;
        }
    }

    public static final class Pruned {

        public final RecipeChoices kept;
        public final List<Dropped> dropped;

        public Pruned(RecipeChoices kept, List<Dropped> dropped) {
            this.kept = kept == null ? RecipeChoices.NONE : kept;
            this.dropped = dropped == null ? Collections.<Dropped>emptyList()
                : Collections.unmodifiableList(new ArrayList<Dropped>(dropped));
        }
    }

    private OrderChoiceRules() {}

    /**
     * Keeps every fixed recipe still present in {@code source} for its output item. Ingredient
     * choices are keyed by the stable option-set identity and stay; the planner reports a fixed
     * ingredient as missing if its item is no longer accepted by any recipe instead of switching.
     */
    public static Pruned prune(RecipeChoices choices, RecipeSource source) {
        if (choices == null || !choices.hasFixedRecipes()) {
            return new Pruned(choices == null ? RecipeChoices.NONE : choices, Collections.<Dropped>emptyList());
        }
        Map<ItemKey, String> keptRecipes = new LinkedHashMap<ItemKey, String>();
        List<Dropped> dropped = new ArrayList<Dropped>();
        for (Map.Entry<ItemKey, String> entry : choices.fixedRecipes()
            .entrySet()) {
            ItemKey item = entry.getKey();
            String id = entry.getValue();
            if (item == null || id == null) {
                continue;
            }
            if (source != null && hasRecipe(source, item, id)) {
                keptRecipes.put(item, id);
            } else {
                dropped.add(new Dropped(item, id));
            }
        }
        if (dropped.isEmpty()) {
            return new Pruned(choices, Collections.<Dropped>emptyList());
        }
        RecipeChoices kept = new RecipeChoices(keptRecipes, choices.fixedIngredients(), choices.baseItems())
            .withEnchanted(choices.usesEnchanted());
        return new Pruned(kept, dropped);
    }

    private static boolean hasRecipe(RecipeSource source, ItemKey item, String id) {
        return findRecipe(source, item, id) != null;
    }

    /** Finds the recipe with this id only when it really belongs to this output item. */
    static CraftRecipe findRecipe(RecipeSource source, ItemKey item, String id) {
        if (source == null || item == null || id == null) {
            return null;
        }
        List<CraftRecipe> recipes;
        try {
            recipes = source.recipesFor(item);
        } catch (RuntimeException e) {
            return null;
        }
        if (recipes == null) {
            return null;
        }
        for (CraftRecipe recipe : recipes) {
            if (recipe != null && item.equals(recipe.getOutputKey()) && id.equals(recipe.getId())) {
                return recipe;
            }
        }
        return null;
    }
}
