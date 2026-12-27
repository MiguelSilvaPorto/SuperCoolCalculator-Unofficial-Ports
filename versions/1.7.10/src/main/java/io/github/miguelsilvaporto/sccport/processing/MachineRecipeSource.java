/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe source for machine orders: table recipes plus taught recipes, furnace recipes and
 * GregTech single-block recipes already translated to {@link TaughtRecipe}.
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

/** Combines crafting-table recipes with taught machine recipes, furnace and GT recipes. */
public final class MachineRecipeSource implements RecipeSource {

    private final RecipeSource base;
    private final List<TaughtRecipe> machineRecipes;

    public MachineRecipeSource(RecipeSource base, List<TaughtRecipe> machineRecipes) {
        this.base = base;
        List<TaughtRecipe> copy = new ArrayList<TaughtRecipe>();
        if (machineRecipes != null) {
            for (TaughtRecipe recipe : machineRecipes) {
                if (recipe != null) {
                    copy.add(recipe);
                }
            }
        }
        this.machineRecipes = Collections.unmodifiableList(copy);
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        if (base != null && base.isReady()) {
            List<CraftRecipe> table = base.recipesFor(output);
            if (table != null) {
                result.addAll(table);
            }
        }
        for (TaughtRecipe taught : machineRecipes) {
            if (teachMatches(taught, output)) {
                CraftRecipe converted = MachineRecipes.toCraftRecipe(taught);
                if (converted != null) {
                    result.add(converted);
                }
            }
        }
        return result;
    }

    private static boolean teachMatches(TaughtRecipe recipe, ItemKey output) {
        return recipe != null && recipe.usable() && output != null && output.equals(recipe.output());
    }

    @Override
    public boolean isReady() {
        return base == null || base.isReady();
    }

    @Override
    public String getNotReadyReason() {
        return base == null ? null : base.getNotReadyReason();
    }

    public List<TaughtRecipe> machineRecipes() {
        return machineRecipes;
    }

    public static List<TaughtRecipe> furnaceRecipes() {
        try {
            return fromFurnaceMap(
                net.minecraft.item.crafting.FurnaceRecipes.smelting()
                    .getSmeltingList());
        } catch (Throwable ignored) {
            // server not bootstrapped in unit tests or furnace list unavailable
            return new ArrayList<TaughtRecipe>();
        }
    }

    static List<TaughtRecipe> fromFurnaceMap(Map<?, ?> map) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        if (map == null) {
            return result;
        }
        int index = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof ItemStack) || !(entry.getValue() instanceof ItemStack)) {
                continue;
            }
            ItemStack input = ((ItemStack) entry.getKey()).copy();
            ItemStack output = ((ItemStack) entry.getValue()).copy();
            if (input.getItem() == null || output.getItem() == null || output.stackSize <= 0) {
                continue;
            }
            input.stackSize = 1;
            ItemKey inputKey = ItemKey.of(input);
            ItemKey outputKey = ItemKey.of(output);
            if (inputKey == null || outputKey == null) {
                continue;
            }
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
            ingredients.add(new RecipeIngredient(inputKey, 1, false));
            result.add(
                new TaughtRecipe(
                    "furnace:" + (index++),
                    FurnaceMachineTarget.TYPE,
                    outputKey,
                    output.stackSize,
                    ingredients));
        }
        return result;
    }

    /** All deterministic item-only GregTech recipes for the given machine types. */
    public static List<TaughtRecipe> gregTechRecipes(java.util.Set<String> machineTypes) {
        if (machineTypes == null || machineTypes.isEmpty()) {
            return Collections.emptyList();
        }
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        try {
            Class<?> maps = Class.forName("gregtech.api.recipe.RecipeMaps");
            for (java.lang.reflect.Field field : maps.getFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                Class<?> type = field.getType();
                if (type == null || !type.getName()
                    .equals("gregtech.api.recipe.RecipeMap")) {
                    continue;
                }
                Object map = field.get(null);
                if (map == null) {
                    continue;
                }
                String machineType = GregTechRecipes.machineType(map);
                if (machineType.isEmpty() || !machineTypes.contains(machineType)) {
                    continue;
                }
                for (TaughtRecipe recipe : GregTechRecipes.recipes(map)) {
                    if (recipe != null && recipe.usable() && machineTypes.contains(recipe.machineType())) {
                        result.add(recipe);
                    }
                }
            }
        } catch (Throwable ignored) {
            // GregTech is optional; no recipes if it is absent
        }
        return result;
    }

    /** Deduplicates machine recipes by id and output while preserving order. */
    public static List<TaughtRecipe> merge(List<TaughtRecipe>... lists) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        Map<String, Boolean> seen = new LinkedHashMap<String, Boolean>();
        if (lists != null) {
            for (List<TaughtRecipe> list : lists) {
                if (list == null) {
                    continue;
                }
                for (TaughtRecipe recipe : list) {
                    if (recipe == null) {
                        continue;
                    }
                    String key = recipe.id() + "\u0000" + recipe.machineType() + "\u0000" + recipe.output();
                    if (!seen.containsKey(key)) {
                        seen.put(key, Boolean.TRUE);
                        result.add(recipe);
                    }
                }
            }
        }
        return result;
    }
}
