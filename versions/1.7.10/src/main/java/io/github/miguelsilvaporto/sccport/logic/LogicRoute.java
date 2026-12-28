/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Forced recipe routes for Logic Calculator Order nodes, adapted from the route idea of Super
 * Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/screen/CraftSim.java (withRoutes) and
 * network/LogicPlan.RouteEntry. Known recipes are restricted to the recipe id; own entries
 * become synthetic machine recipes with the route's inputs, output count and category.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Wraps a recipe source with the forced recipes of one Recipe Route node. */
public final class LogicRoute {

    private LogicRoute() {}

    /**
     * Returns a source that answers the route's output items only with the route's recipes.
     * Other items fall through to {@code base}. An entry whose recipe cannot exist on this
     * network (unknown recipe id, category not in {@code machineTypes}, fluid input) maps to
     * an empty list, so the planner cannot silently use a different recipe for that step.
     */
    public static RecipeSource source(RecipeSource base, Set<String> machineTypes, List<LogicPlan.RouteEntry> entries) {
        if (base == null || entries == null || entries.isEmpty()) {
            return base;
        }
        final Map<ItemKey, List<CraftRecipe>> forced = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        for (LogicPlan.RouteEntry entry : entries) {
            if (entry == null || entry.item() == null
                || !entry.item()
                    .isItem()) {
                continue;
            }
            ItemKey output = entry.item()
                .item();
            if (output == null) {
                continue;
            }
            List<CraftRecipe> accepted = new ArrayList<CraftRecipe>();
            if (entry.own()) {
                CraftRecipe own = ownRecipe(entry, machineTypes);
                if (own != null) {
                    accepted.add(own);
                }
            } else {
                List<CraftRecipe> all = base.recipesFor(output);
                if (all != null) {
                    for (CraftRecipe recipe : all) {
                        if (recipe != null && entry.recipeId()
                            .equals(recipe.getId())) {
                            accepted.add(recipe);
                            break;
                        }
                    }
                }
            }
            forced.put(output, accepted);
        }
        if (forced.isEmpty()) {
            return base;
        }
        final RecipeSource delegate = base;
        return new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (output != null && forced.containsKey(output)) {
                    return forced.get(output);
                }
                return delegate.recipesFor(output);
            }

            @Override
            public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
                if (pattern != null) {
                    ItemKey key = ItemKey.of(pattern);
                    if (key != null && forced.containsKey(key)) {
                        return forced.get(key);
                    }
                }
                return delegate.recipesMatchingOutput(pattern);
            }

            @Override
            public Set<ItemKey> outputKeys() {
                Set<ItemKey> keys = new java.util.LinkedHashSet<ItemKey>(delegate.outputKeys());
                keys.addAll(forced.keySet());
                return keys;
            }

            @Override
            public boolean isReady() {
                return delegate.isReady();
            }

            @Override
            public String getNotReadyReason() {
                return delegate.getNotReadyReason();
            }
        };
    }

    public static RecipeSource source(RecipeSource base, Set<String> machineTypes, LogicPlan.Node routeNode) {
        return source(base, machineTypes, LogicPlan.routeEntries(routeNode));
    }

    /** Builds the synthetic recipe of an own route entry, or null when it cannot run here. */
    public static CraftRecipe ownRecipe(LogicPlan.RouteEntry entry, Set<String> machineTypes) {
        if (entry == null || !entry.own()
            || entry.item() == null
            || !entry.item()
                .isItem()) {
            return null;
        }
        String category = entry.category();
        if (!LogicPlan.ownCategoryAllowed(category)) {
            return null;
        }
        if (machineTypes != null && !machineTypes.contains(category)) {
            return null;
        }
        ItemKey output = entry.item()
            .item();
        int outputCount = entry.count();
        if (output == null || outputCount < 1 || outputCount > 4096) {
            return null;
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        List<LogicItemKey> inputs = entry.inputs();
        List<Integer> counts = entry.counts();
        for (int i = 0; i < inputs.size() && i < counts.size() && i < LogicPlan.MAX_OWN_INPUTS; i++) {
            LogicItemKey input = inputs.get(i);
            if (input == null || !input.isItem() || input.item() == null) {
                return null;
            }
            Integer countValue = counts.get(i);
            int count = countValue == null ? 1 : countValue.intValue();
            if (count < 1 || count > 4096) {
                return null;
            }
            ItemStack stack = input.item()
                .toStack(1);
            for (int c = 0; c < count; c++) {
                ingredients.add(Ingredient.of(stack));
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        try {
            ItemStack out = output.toStack(outputCount);
            return CraftRecipe.machine(out, category, Collections.<Ingredient>emptyList(), ingredients);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    /**
     * First route step that cannot be built on this network (category for an own step, recipe id
     * for a known step), or null when every entry is runnable or not a route.
     */
    public static String firstUnrunnable(RecipeSource base, Set<String> machineTypes,
        List<LogicPlan.RouteEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return null;
        }
        for (LogicPlan.RouteEntry entry : entries) {
            if (entry == null || entry.item() == null
                || !entry.item()
                    .isItem()) {
                return "?";
            }
            if (entry.own()) {
                String category = entry.category();
                if (!LogicPlan.ownCategoryAllowed(category)
                    || (machineTypes != null && !machineTypes.contains(category))) {
                    return category == null ? "?" : category;
                }
                if (ownRecipe(entry, machineTypes) == null) {
                    return category == null ? "?" : category;
                }
            } else if (base != null) {
                ItemKey output = entry.item()
                    .item();
                boolean found = false;
                List<CraftRecipe> recipes = output == null ? null : base.recipesFor(output);
                if (recipes != null) {
                    for (CraftRecipe recipe : recipes) {
                        if (recipe != null && entry.recipeId()
                            .equals(recipe.getId())) {
                            found = true;
                            break;
                        }
                    }
                }
                if (!found) {
                    String id = entry.recipeId();
                    return id == null || id.isEmpty() ? "?" : id;
                }
            }
        }
        return null;
    }
}
