package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Builds one bounded, validated recipe page for one item from the server recipe source. */
public final class OrderRecipeBuilder {

    private OrderRecipeBuilder() {}

    public static OrderRecipeData build(int nonce, ItemStack itemStack, int page, int pageSize, RecipeSource source,
        RecipeChoices choices, Map<ItemKey, Long> stock) {
        return build(
            nonce,
            itemStack,
            page,
            pageSize,
            source,
            choices,
            stock,
            RecipeRules.EMPTY,
            Collections.<String>emptySet());
    }

    public static OrderRecipeData build(int nonce, ItemStack itemStack, int page, int pageSize, RecipeSource source,
        RecipeChoices choices, Map<ItemKey, Long> stock, RecipeRules rules, Set<String> networkMachineTypes) {
        ItemKey item = ItemKey.of(itemStack);
        if (item == null || source == null) {
            return OrderRecipeData.failed(nonce, item, page, pageSize, OrderKeys.REASON_FAILED);
        }
        if (page < 0 || pageSize < 1 || pageSize > OrderLimits.MAX_RECIPE_PAGE) {
            return OrderRecipeData.failed(nonce, item, page, Math.max(1, pageSize), OrderKeys.REASON_FAILED);
        }
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
        RecipeRules safeRules = rules == null ? RecipeRules.EMPTY : rules;
        Set<String> machines = networkMachineTypes == null ? Collections.<String>emptySet() : networkMachineTypes;
        List<CraftRecipe> recipes = source.recipesFor(item);
        if (recipes == null) {
            recipes = Collections.<CraftRecipe>emptyList();
        }
        recipes = nearestFirst(recipes, source, stock);
        int total = recipes.size();
        int totalPages = total == 0 ? 0 : (total + pageSize - 1) / pageSize;
        if (total > 0 && page >= totalPages) {
            return OrderRecipeData.failed(nonce, item, page, pageSize, OrderKeys.REASON_FAILED);
        }
        String playerFixed = safeChoices.fixedRecipe(item);
        String networkPreferred = safeRules.preferredRecipe(item);
        String effectiveNetworkFixed = networkPreferred != null
            && hasAllowedRecipe(recipes, item, networkPreferred, safeRules) ? networkPreferred : null;
        int start = page * pageSize;
        int end = Math.min(total, start + pageSize);
        List<OrderRecipeData.Card> cards = new ArrayList<OrderRecipeData.Card>(Math.max(0, end - start));
        for (int index = start; index < end; index++) {
            CraftRecipe recipe = recipes.get(index);
            if (recipe == null) {
                continue;
            }
            String recipeId = recipe.getId();
            if (recipeId == null || recipeId.isEmpty()) {
                continue;
            }
            String typeId = RecipeRules.recipeType(recipe);
            String machineType = recipe.getMachineType();
            boolean fixed = effectiveNetworkFixed != null ? effectiveNetworkFixed.equals(recipeId)
                : playerFixed != null && playerFixed.equals(recipeId);
            boolean forbiddenType = safeRules.forbidsRecipe(item, typeId);
            boolean forbiddenRecipe = safeRules.forbidsRecipeId(item, recipeId);
            int rank = 0;
            int categoryRank = safeRules.categoryRank(item, typeId);
            if (categoryRank >= 0 && categoryRank < RecipeRules.MAX_ENTRIES) {
                rank = categoryRank + 1;
            }
            boolean choosable = machineType != null && !machineType.isEmpty()
                && !RecipeRules.CRAFTING_TYPE.equals(machineType);
            boolean machineForbidden = machineType != null && safeRules.forbidsMachine(machineType, machineType);
            boolean runnable = machineType == null || RecipeRules.CRAFTING_TYPE.equals(machineType)
                || machines.contains(machineType) && !machineForbidden;
            String machinePick = machineType == null ? null : safeRules.machinePick(machineType);
            List<String> machineChoices = choosable ? machineChoices(machineType, machines)
                : Collections.<String>emptyList();
            List<OrderRecipeData.Slot> slots = slots(recipe, safeChoices, stock);
            cards.add(
                new OrderRecipeData.Card(
                    recipeId,
                    recipe.getOutputCount(),
                    machineType,
                    fixed,
                    slots,
                    forbiddenType,
                    forbiddenRecipe,
                    rank,
                    choosable,
                    runnable,
                    machinePick,
                    machineChoices));
        }
        return OrderRecipeData.page(nonce, item, page, pageSize, total, cards, safeRules.forItem(item));
    }

    /** Weights of the original: an ingredient that can be made counts 4, one that cannot counts 40. */
    private static final int MADE = 4;
    private static final int NOT_MADE = 40;
    private static final int ABSENT_TOOL = 6;

    /** What can be made from the stock comes first; otherwise the order of the game stays. */
    static List<CraftRecipe> nearestFirst(List<CraftRecipe> recipes, RecipeSource source, Map<ItemKey, Long> stock) {
        if (recipes.size() < 2) {
            return recipes;
        }
        Map<Item, Set<Integer>> stored = new HashMap<Item, Set<Integer>>();
        if (stock != null) {
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    Set<Integer> damages = stored.get(
                        entry.getKey()
                            .getItem());
                    if (damages == null) {
                        damages = new HashSet<Integer>();
                        stored.put(
                            entry.getKey()
                                .getItem(),
                            damages);
                    }
                    damages.add(
                        Integer.valueOf(
                            entry.getKey()
                                .getDamage()));
                }
            }
        }
        final Map<CraftRecipe, Integer> gaps = new IdentityHashMap<CraftRecipe, Integer>();
        Map<String, Integer> known = new HashMap<String, Integer>();
        List<CraftRecipe> result = new ArrayList<CraftRecipe>(recipes.size());
        for (CraftRecipe recipe : recipes) {
            if (recipe == null) {
                continue;
            }
            Set<String> counted = new HashSet<String>();
            int gap = 0;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (counted.add(RecipeIdentity.ingredientKey(ingredient))) {
                    gap += gap(ingredient, source, stored, known);
                }
            }
            for (Ingredient tool : recipe.getTools()) {
                if (counted.add(RecipeIdentity.ingredientKey(tool))) {
                    int missing = gap(tool, source, stored, known);
                    gap += missing == 0 ? 0 : missing + ABSENT_TOOL;
                }
            }
            gaps.put(recipe, Integer.valueOf(gap));
            result.add(recipe);
        }
        Collections.sort(
            result,
            (first, second) -> gaps.get(first)
                .compareTo(gaps.get(second)));
        return result;
    }

    private static int gap(Ingredient ingredient, RecipeSource source, Map<Item, Set<Integer>> stored,
        Map<String, Integer> known) {
        String key = RecipeIdentity.ingredientKey(ingredient);
        Integer before = known.get(key);
        if (before != null) {
            return before.intValue();
        }
        int gap = NOT_MADE;
        for (ItemStack accepted : ingredient.getAccepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            Set<Integer> damages = stored.get(accepted.getItem());
            if (damages != null
                && (accepted.getItemDamage() == OreDictionary.WILDCARD_VALUE || accepted.isItemStackDamageable()
                    || damages.contains(Integer.valueOf(accepted.getItemDamage())))) {
                gap = 0;
                break;
            }
            if (gap == NOT_MADE) {
                ItemKey made = ItemKey.of(accepted);
                List<CraftRecipe> ways = made == null ? null : source.recipesFor(made);
                if (ways != null && !ways.isEmpty()) {
                    gap = MADE;
                }
            }
        }
        known.put(key, Integer.valueOf(gap));
        return gap;
    }

    private static boolean hasAllowedRecipe(List<CraftRecipe> recipes, ItemKey item, String recipeId,
        RecipeRules rules) {
        for (CraftRecipe recipe : recipes) {
            if (recipe == null || !recipeId.equals(recipe.getId())) {
                continue;
            }
            String typeId = RecipeRules.recipeType(recipe);
            String machineType = recipe.getMachineType();
            return !rules.forbidsRecipe(item, typeId) && !rules.forbidsRecipeId(item, recipeId)
                && (machineType == null || !rules.forbidsMachine(machineType, machineType));
        }
        return false;
    }

    private static List<String> machineChoices(String machineType, Set<String> networkMachineTypes) {
        Set<String> result = new LinkedHashSet<String>();
        if ("*".equals(machineType)) {
            result.addAll(networkMachineTypes);
        } else if (machineType != null && !machineType.isEmpty()) {
            result.add(machineType);
        }
        return new ArrayList<String>(result);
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
