/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Bridges taught machine recipes ({@link TaughtRecipe}) and the planner's {@code CraftRecipe}
 * (machine type, kept tools, self-consuming net gain).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Conversion and small NBT helpers for machine recipes. */
public final class MachineRecipes {

    private MachineRecipes() {}

    /** Converts a taught recipe into a planner machine recipe (tools kept, counts as slots). */
    public static CraftRecipe toCraftRecipe(TaughtRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        List<Ingredient> tools = new ArrayList<Ingredient>();
        for (ItemKey tool : recipe.toolKeys()) {
            tools.add(Ingredient.of(tool.toStack(1)));
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            if (ingredient.isTool()) {
                continue;
            }
            int count = Math.max(1, Math.min(64 * 4, ingredient.count()));
            for (int i = 0; i < count; i++) {
                ingredients.add(
                    Ingredient.of(
                        ingredient.item()
                            .toStack(1)));
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        String machineType = recipe.machineType() == null || recipe.machineType()
            .isEmpty() ? TaughtRecipe.ANY_MACHINE : recipe.machineType();
        ItemStack output = recipe.output()
            .toStack(Math.max(1, recipe.outputCount()));
        return CraftRecipe.machine(output, machineType, tools, ingredients);
    }

    /**
     * Rebuilds the taught recipe used by the processing engine for one plan step. Counts are
     * merged back into {@link RecipeIngredient} entries; tools stay tools.
     */
    public static TaughtRecipe fromCraftRecipe(CraftRecipe recipe) {
        if (recipe == null || !recipe.isMachineRecipe()) {
            return null;
        }
        Map<ItemKey, Long> consumed = new LinkedHashMap<ItemKey, Long>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            List<ItemStack> accepted = ingredient.getAccepted();
            if (accepted.isEmpty()) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted.get(0));
            if (key == null) {
                continue;
            }
            Long current = consumed.get(key);
            consumed.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + 1L));
        }
        List<RecipeIngredient> list = new ArrayList<RecipeIngredient>();
        for (Map.Entry<ItemKey, Long> entry : consumed.entrySet()) {
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (count > 0L) {
                int chunk = (int) Math.min(Integer.MAX_VALUE, count);
                list.add(new RecipeIngredient(entry.getKey(), chunk, false));
                count -= chunk;
            }
        }
        List<ItemKey> toolKeys = new ArrayList<ItemKey>();
        for (Ingredient tool : recipe.getTools()) {
            List<ItemStack> accepted = tool.getAccepted();
            if (accepted.isEmpty()) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted.get(0));
            if (key != null && !toolKeys.contains(key)) {
                toolKeys.add(key);
                list.add(RecipeIngredient.tool(key));
            }
        }
        if (list.isEmpty()) {
            return null;
        }
        ItemStack output = recipe.getOutput();
        ItemKey outputKey = ItemKey.of(output);
        if (outputKey == null) {
            return null;
        }
        String id = "machine:" + recipe.getMachineType() + ":" + outputKey;
        return new TaughtRecipe(id, recipe.getMachineType(), outputKey, output.stackSize, list);
    }

}
