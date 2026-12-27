/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Immutable output index of machine recipes: every machine type is indexed once instead of
 * walking all recipes for every item of a plan (SCC 1.7.3 RecipeBook stores recipes by output).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Recipes of one or more machine types indexed by output key. Immutable and thread-safe. */
public final class MachineRecipeIndex implements RecipeSource {

    private final Map<ItemKey, List<CraftRecipe>> byOutput;
    private final int size;

    private MachineRecipeIndex(Map<ItemKey, List<CraftRecipe>> byOutput, int size) {
        this.byOutput = byOutput;
        this.size = size;
    }

    public static MachineRecipeIndex of(List<TaughtRecipe> recipes) {
        Map<ItemKey, List<CraftRecipe>> map = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        int count = 0;
        if (recipes != null) {
            for (TaughtRecipe recipe : recipes) {
                CraftRecipe converted = MachineRecipes.toCraftRecipe(recipe);
                if (converted == null) {
                    continue;
                }
                ItemKey output = converted.getOutputKey();
                if (output == null) {
                    continue;
                }
                List<CraftRecipe> list = map.get(output);
                if (list == null) {
                    list = new ArrayList<CraftRecipe>(2);
                    map.put(output, list);
                }
                list.add(converted);
                count++;
            }
        }
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : map.entrySet()) {
            entry.setValue(Collections.unmodifiableList(entry.getValue()));
        }
        return new MachineRecipeIndex(Collections.unmodifiableMap(map), count);
    }

    public static MachineRecipeIndex empty() {
        return new MachineRecipeIndex(Collections.<ItemKey, List<CraftRecipe>>emptyMap(), 0);
    }

    @Override
    public java.util.Set<ItemKey> outputKeys() {
        return byOutput.keySet();
    }

    /** Every recipe of this index, grouped by output in map order. */
    public List<CraftRecipe> allRecipes() {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>(size);
        for (List<CraftRecipe> list : byOutput.values()) {
            result.addAll(list);
        }
        return result;
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> found = byOutput.get(output);
        if (found == null || found.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<CraftRecipe>(found);
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        if (pattern == null || pattern.getItem() == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : byOutput.entrySet()) {
            ItemKey key = entry.getKey();
            if (RecipeSource.patternMatches(pattern, key)) {
                result.addAll(entry.getValue());
            }
        }
        return result;
    }

    @Override
    public boolean isReady() {
        return true;
    }

    public int recipeCount() {
        return size;
    }

    public int outputCount() {
        return byOutput.size();
    }
}
