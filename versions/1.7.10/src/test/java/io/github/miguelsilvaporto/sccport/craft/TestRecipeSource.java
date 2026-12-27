package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Simple map-backed recipe source for planner tests. */
final class TestRecipeSource implements RecipeSource {

    private final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();

    TestRecipeSource add(CraftRecipe recipe) {
        ItemKey key = recipe.getOutputKey();
        List<CraftRecipe> list = recipes.get(key);
        if (list == null) {
            list = new ArrayList<CraftRecipe>();
            recipes.put(key, list);
        }
        list.add(recipe);
        return this;
    }

    @Override
    public java.util.Set<ItemKey> outputKeys() {
        return recipes.keySet();
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        List<CraftRecipe> list = recipes.get(output);
        return list == null ? Collections.<CraftRecipe>emptyList() : Collections.unmodifiableList(list);
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(net.minecraft.item.ItemStack pattern) {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        if (pattern == null || pattern.getItem() == null) {
            return result;
        }
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : recipes.entrySet()) {
            if (RecipeSource.patternMatches(pattern, entry.getKey())) {
                result.addAll(entry.getValue());
            }
        }
        return result;
    }
}
