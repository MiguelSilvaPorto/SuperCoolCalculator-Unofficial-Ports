/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-checked recipe cycling and base marking for the cost calculator, using the same stable
 * recipe identities and per-player choices as the order craft tree.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure choice rules of the cost calculator screen: right click cycles recipes, Shift toggles base. */
public final class CalculatorChoices {

    private CalculatorChoices() {}

    /**
     * Moves to the next recipe the recipe source really has for this output item, as the original
     * {@code CalcSettings.cycleRecipe}. A missing source or an unknown item leaves the choice alone.
     */
    public static RecipeChoices cycleRecipe(RecipeSource source, RecipeChoices current, ItemKey item) {
        RecipeChoices safe = current == null ? RecipeChoices.NONE : current;
        if (source == null || item == null) {
            return safe;
        }
        List<CraftRecipe> recipes = source.recipesFor(item);
        if (recipes == null || recipes.isEmpty()) {
            return safe;
        }
        CraftRecipe[] valid = new CraftRecipe[recipes.size()];
        int count = 0;
        for (CraftRecipe recipe : recipes) {
            if (recipe != null && item.equals(recipe.getOutputKey()) && recipe.getId() != null) {
                valid[count++] = recipe;
            }
        }
        if (count == 0) {
            return safe;
        }
        String fixed = safe.fixedRecipe(item);
        int index = 0;
        if (fixed != null) {
            for (int i = 0; i < count; i++) {
                if (fixed.equals(valid[i].getId())) {
                    index = (i + 1) % count;
                    break;
                }
            }
        }
        return safe.withRecipe(item, valid[index].getId())
            .withBase(item, false);
    }

    /** Toggles an item being treated as a base resource instead of crafted. */
    public static RecipeChoices toggleBase(RecipeChoices current, ItemKey item) {
        RecipeChoices safe = current == null ? RecipeChoices.NONE : current;
        if (item == null) {
            return safe;
        }
        return safe.withBase(item, !safe.isBase(item));
    }
}
