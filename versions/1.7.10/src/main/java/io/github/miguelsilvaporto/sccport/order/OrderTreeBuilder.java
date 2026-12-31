/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Craft tree construction adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) CraftTree:
 * recursive nodes with target/craft/storage/missing kinds, ingredient choices, parts, repeats and
 * a bounded wish tree when the planner reports missing materials. The port builds it on the
 * server from the immutable plan and the recipe source so fixed choices are always honoured.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Builds {@link OrderTreeData.Node} trees for preview, wish trees and fixed choices. */
public final class OrderTreeBuilder {

    public static final int MAX_DEPTH = 12;
    public static final String NOTE_WISH = "scc.gui.tree.wish";
    public static final String NOTE_PINNED = "scc.gui.order.missing.pinned";

    private final RecipeSource source;
    private final RecipeChoices choices;
    private final RecipeRules rules;
    private final CraftPlan plan;
    private final Map<ItemKey, Long> stock;
    private final Map<ItemKey, Long> missing;
    private final Map<ItemKey, List<CraftStep>> stepsByOutput = new LinkedHashMap<ItemKey, List<CraftStep>>();
    private final Map<CraftStep, Long> remainingStepRuns = new IdentityHashMap<CraftStep, Long>();
    private final Set<ItemKey> expanded = new LinkedHashSet<ItemKey>();
    private final boolean planPossible;
    private final boolean includeFluids;
    private final boolean scopedExpansion;
    private final Map<FluidKey, Long> missingFluids;
    private int nodes;

    private OrderTreeBuilder(RecipeSource source, RecipeChoices choices, CraftPlan plan, Map<ItemKey, Long> stock) {
        this(source, choices, RecipeRules.EMPTY, plan, stock, false);
    }

    private OrderTreeBuilder(RecipeSource source, RecipeChoices choices, RecipeRules rules, CraftPlan plan,
        Map<ItemKey, Long> stock, boolean includeFluids) {
        this.source = source;
        this.choices = choices == null ? RecipeChoices.NONE : choices;
        this.rules = rules == null ? RecipeRules.EMPTY : rules;
        this.plan = plan;
        this.stock = stock == null ? Collections.<ItemKey, Long>emptyMap() : stock;
        this.missing = plan == null ? Collections.<ItemKey, Long>emptyMap() : plan.getMissingItems();
        this.planPossible = plan != null && plan.isPossible();
        this.includeFluids = includeFluids;
        this.scopedExpansion = includeFluids;
        this.missingFluids = plan == null ? Collections.<FluidKey, Long>emptyMap() : plan.getMissingFluids();
        if (plan != null) {
            for (CraftStep step : plan.getSteps()) {
                if (step == null || step.getRecipe() == null) {
                    continue;
                }
                ItemKey output = step.getRecipe()
                    .getOutputKey();
                if (output == null) {
                    continue;
                }
                List<CraftStep> list = stepsByOutput.get(output);
                if (list == null) {
                    list = new ArrayList<CraftStep>(2);
                    stepsByOutput.put(output, list);
                }
                list.add(step);
                remainingStepRuns.put(step, Long.valueOf(Math.max(0L, step.getTimes())));
            }
        }
    }

    public static OrderTreeData build(int nonce, ItemStack targetStack, int amount, CraftPlan plan,
        Map<ItemKey, Long> planningStock, RecipeSource source, RecipeChoices choices) {
        return build(nonce, targetStack, amount, plan, planningStock, source, choices, RecipeRules.EMPTY);
    }

    public static OrderTreeData build(int nonce, ItemStack targetStack, int amount, CraftPlan plan,
        Map<ItemKey, Long> planningStock, RecipeSource source, RecipeChoices choices, RecipeRules rules) {
        return build(nonce, targetStack, amount, plan, planningStock, source, choices, rules, false);
    }

    public static OrderTreeData build(int nonce, ItemStack targetStack, int amount, CraftPlan plan,
        Map<ItemKey, Long> planningStock, RecipeSource source, RecipeChoices choices, RecipeRules rules,
        boolean includeFluids) {
        ItemKey target = ItemKey.of(targetStack);
        if (target == null || source == null) {
            return OrderTreeData.failed(nonce, target, amount, OrderKeys.REASON_FAILED);
        }
        OrderTreeBuilder builder = new OrderTreeBuilder(source, choices, rules, plan, planningStock, includeFluids);
        OrderTreeData.Node root = builder.buildNode(target, Math.max(1, amount), true, false, null, false, false, 0);
        if (root == null) {
            return OrderTreeData.failed(nonce, target, amount, OrderKeys.REASON_FAILED);
        }
        root = builder.withRecipeCounts(root);
        String note = null;
        if (!builder.planPossible) {
            boolean fixed = containsFixed(root) || builder.choices.fixedRecipe(target) != null
                || builder.rules.preferredRecipe(target) != null;
            note = fixed ? NOTE_PINNED : NOTE_WISH;
        }
        return OrderTreeData.tree(nonce, target, amount, root, note);
    }

    private OrderTreeData.Node withRecipeCounts(OrderTreeData.Node node) {
        List<OrderTreeData.Node> children = new ArrayList<OrderTreeData.Node>(
            node.getChildren()
                .size());
        for (OrderTreeData.Node child : node.getChildren()) {
            children.add(withRecipeCounts(child));
        }
        int count = node.getItem() == null ? 0 : recipesFor(node.getItem()).size();
        return new OrderTreeData.Node(
            node.getItem(),
            node.getFluid(),
            node.getAmount(),
            node.getKind(),
            node.getRecipeId(),
            node.getMachineType(),
            node.getRuns(),
            count,
            node.isTool(),
            node.isFixedRecipe(),
            node.isFixedIngredient(),
            node.isFixedAny(),
            node.getIngredientKey(),
            node.getAcceptedCount(),
            node.isRepeat(),
            node.getPart(),
            node.getParts(),
            children,
            node.getOmittedChildren());
    }

    private static boolean containsFixed(OrderTreeData.Node node) {
        if (node == null) {
            return false;
        }
        if (node.isFixed()) {
            return true;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            if (containsFixed(child)) {
                return true;
            }
        }
        return false;
    }

    private OrderTreeData.Node buildNode(ItemKey item, long amount, boolean root, boolean tool, String ingredientKey,
        boolean fixedIngredient, boolean fixedAny, int depth) {
        long safeAmount = Math.max(1L, amount);
        if (item == null) {
            return null;
        }
        if (nodes >= OrderLimits.MAX_TREE_NODES || choices.isBase(item)) {
            return leaf(
                item,
                safeAmount,
                OrderTreeData.NodeKind.MISSING,
                tool,
                ingredientKey,
                fixedIngredient,
                fixedAny,
                0,
                0,
                0,
                0);
        }
        nodes++;
        List<CraftStep> steps = stepsByOutput.get(item);
        if (steps != null && !steps.isEmpty()) {
            return craftFromPlan(item, safeAmount, root, tool, ingredientKey, fixedIngredient, fixedAny, depth, steps);
        }
        if (planPossible) {
            OrderTreeData.NodeKind kind;
            if (missing.containsKey(item) && value(missing, item) > 0L) {
                kind = OrderTreeData.NodeKind.MISSING;
            } else {
                kind = OrderTreeData.NodeKind.STORAGE;
            }
            String fixedId = choices.fixedRecipe(item);
            boolean fixedRecipe = fixedId != null || rules.preferredRecipe(item) != null;
            return new OrderTreeData.Node(
                item,
                safeAmount,
                root ? (kind == OrderTreeData.NodeKind.MISSING ? OrderTreeData.NodeKind.MISSING
                    : OrderTreeData.NodeKind.TARGET) : kind,
                null,
                null,
                0L,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                0,
                false,
                0,
                0,
                Collections.<OrderTreeData.Node>emptyList(),
                0);
        }
        return wishNode(item, safeAmount, root, tool, ingredientKey, fixedIngredient, fixedAny, depth);
    }

    private OrderTreeData.Node craftFromPlan(ItemKey item, long amount, boolean root, boolean tool,
        String ingredientKey, boolean fixedIngredient, boolean fixedAny, int depth, List<CraftStep> steps) {
        CraftStep first = steps.get(0);
        CraftRecipe recipe = first.getRecipe();
        if (recipe == null) {
            return leaf(
                item,
                amount,
                OrderTreeData.NodeKind.MISSING,
                tool,
                ingredientKey,
                fixedIngredient,
                fixedAny,
                0,
                0,
                0,
                0);
        }
        long totalRuns = runsForSteps(steps, amount);
        boolean repeat = scopedExpansion ? expanded.contains(item) : !expanded.add(item);
        boolean opened = scopedExpansion && !repeat && depth < MAX_DEPTH;
        if (opened) {
            expanded.add(item);
        }
        String fixedId = choices.fixedRecipe(item);
        String networkPick = rules.preferredRecipe(item);
        boolean fixedRecipe = fixedId != null && fixedId.equals(recipe.getId())
            || networkPick != null && networkPick.equals(recipe.getId());
        OrderTreeData.NodeKind kind = root ? OrderTreeData.NodeKind.TARGET : OrderTreeData.NodeKind.CRAFT;
        if (repeat || depth >= MAX_DEPTH) {
            return new OrderTreeData.Node(
                item,
                amount,
                kind,
                recipe.getId(),
                recipe.getMachineType(),
                totalRuns,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                recipe.getIngredients()
                    .size(),
                repeat,
                0,
                0,
                Collections.<OrderTreeData.Node>emptyList(),
                recipe.getIngredients()
                    .isEmpty() ? 0 : 1);
        }
        if (steps.size() > 1) {
            List<OrderTreeData.Node> parts = new ArrayList<OrderTreeData.Node>(steps.size());
            int partIndex = 0;
            long remaining = amount;
            long allocatedRuns = 0L;
            for (CraftStep step : steps) {
                partIndex++;
                CraftRecipe partRecipe = step.getRecipe();
                if (partRecipe == null || remaining <= 0L) {
                    continue;
                }
                long budget = remainingRuns(step);
                if (budget <= 0L) {
                    continue;
                }
                long capacity = saturatedMultiply(perRun(partRecipe), budget);
                long partAmount = Math.min(remaining, Math.max(1L, capacity));
                long partRuns = Math.min(runsForAmount(partRecipe, partAmount), budget);
                remainingStepRuns.put(step, Long.valueOf(budget - partRuns));
                List<OrderTreeData.Node> partChildren = buildRecipeChildren(partRecipe, partRuns, step, depth + 1);
                boolean partFixed = fixedId != null && fixedId.equals(partRecipe.getId())
                    || networkPick != null && networkPick.equals(partRecipe.getId());
                allocatedRuns = saturatedAdd(allocatedRuns, partRuns);
                remaining -= partAmount;
                parts.add(
                    new OrderTreeData.Node(
                        item,
                        Math.max(1L, partAmount),
                        OrderTreeData.NodeKind.CRAFT,
                        partRecipe.getId(),
                        partRecipe.getMachineType(),
                        partRuns,
                        tool,
                        partFixed,
                        false,
                        false,
                        null,
                        partRecipe.getIngredients()
                            .size(),
                        false,
                        partIndex,
                        steps.size(),
                        partChildren,
                        0));
            }
            totalRuns = allocatedRuns;
            if (opened) {
                expanded.remove(item);
            }
            return new OrderTreeData.Node(
                item,
                amount,
                kind,
                recipe.getId(),
                recipe.getMachineType(),
                totalRuns,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                recipe.getIngredients()
                    .size(),
                false,
                0,
                0,
                parts,
                0);
        }
        long budget = remainingRuns(first);
        long runs = Math.min(runsForAmount(recipe, amount), budget);
        if (runs <= 0L) {
            if (opened) {
                expanded.remove(item);
            }
            return null;
        }
        remainingStepRuns.put(first, Long.valueOf(budget - runs));
        List<OrderTreeData.Node> children = buildRecipeChildren(recipe, runs, first, depth + 1);
        if (opened) {
            expanded.remove(item);
        }
        return new OrderTreeData.Node(
            item,
            amount,
            kind,
            recipe.getId(),
            recipe.getMachineType(),
            totalRuns,
            tool,
            fixedRecipe,
            fixedIngredient,
            fixedAny,
            ingredientKey,
            recipe.getIngredients()
                .size(),
            false,
            0,
            0,
            children,
            0);
    }

    private OrderTreeData.Node wishNode(ItemKey item, long amount, boolean root, boolean tool, String ingredientKey,
        boolean fixedIngredient, boolean fixedAny, int depth) {
        long have = value(stock, item);
        String fixedId = choices.fixedRecipe(item);
        List<CraftRecipe> allowed = rules.isEmpty() ? recipesFor(item) : rules.applyTo(item, recipesFor(item));
        CraftRecipe chosen = null;
        boolean fixedRecipe = false;
        String networkPick = rules.preferredRecipe(item);
        CraftRecipe preferred = networkPick == null ? null : recipeWithId(allowed, item, networkPick);
        if (preferred != null) {
            chosen = preferred;
            fixedRecipe = true;
        } else if (fixedId != null) {
            CraftRecipe playerFixed = recipeWithId(item, fixedId);
            if (playerFixed == null) {
                // Fixed recipe gone: red missing line, never another recipe.
                return new OrderTreeData.Node(
                    item,
                    amount,
                    OrderTreeData.NodeKind.MISSING,
                    null,
                    null,
                    0L,
                    tool,
                    true,
                    fixedIngredient,
                    fixedAny,
                    ingredientKey,
                    0,
                    false,
                    0,
                    0,
                    Collections.<OrderTreeData.Node>emptyList(),
                    0);
            }
            if (!rules.isEmpty() && (rules.forbidsRecipe(playerFixed) || !containsRecipe(allowed, playerFixed))) {
                chosen = pickWishRecipe(item, allowed);
                if (chosen == null) {
                    return new OrderTreeData.Node(
                        item,
                        amount,
                        OrderTreeData.NodeKind.MISSING,
                        null,
                        null,
                        0L,
                        tool,
                        false,
                        fixedIngredient,
                        fixedAny,
                        ingredientKey,
                        0,
                        false,
                        0,
                        0,
                        Collections.<OrderTreeData.Node>emptyList(),
                        0);
                }
            } else {
                chosen = playerFixed;
                fixedRecipe = true;
            }
        } else if (have >= amount) {
            return new OrderTreeData.Node(
                item,
                amount,
                root ? OrderTreeData.NodeKind.TARGET : OrderTreeData.NodeKind.STORAGE,
                null,
                null,
                0L,
                tool,
                false,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                0,
                false,
                0,
                0,
                Collections.<OrderTreeData.Node>emptyList(),
                0);
        } else {
            chosen = pickWishRecipe(item, allowed);
            if (chosen == null) {
                return new OrderTreeData.Node(
                    item,
                    amount,
                    root ? OrderTreeData.NodeKind.MISSING : OrderTreeData.NodeKind.MISSING,
                    null,
                    null,
                    0L,
                    tool,
                    false,
                    fixedIngredient,
                    fixedAny,
                    ingredientKey,
                    0,
                    false,
                    0,
                    0,
                    Collections.<OrderTreeData.Node>emptyList(),
                    0);
            }
        }
        long perRun = chosen.isSelfConsuming() && chosen.netGainPerRun() > 0L ? chosen.netGainPerRun()
            : Math.max(1, chosen.getOutputCount());
        long runs = Math.max(1L, ceilDiv(amount, perRun));
        boolean repeat = scopedExpansion ? expanded.contains(item) : !expanded.add(item);
        OrderTreeData.NodeKind kind = root ? OrderTreeData.NodeKind.TARGET : OrderTreeData.NodeKind.CRAFT;
        if (repeat || depth >= MAX_DEPTH) {
            return new OrderTreeData.Node(
                item,
                amount,
                kind,
                chosen.getId(),
                chosen.getMachineType(),
                runs,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                chosen.getIngredients()
                    .size(),
                repeat,
                0,
                0,
                Collections.<OrderTreeData.Node>emptyList(),
                0);
        }
        boolean opened = scopedExpansion && !repeat && depth < MAX_DEPTH;
        if (opened) {
            expanded.add(item);
        }
        List<OrderTreeData.Node> children = buildRecipeChildren(chosen, runs, null, depth + 1);
        if (opened) {
            expanded.remove(item);
        }
        return new OrderTreeData.Node(
            item,
            amount,
            kind,
            chosen.getId(),
            chosen.getMachineType(),
            runs,
            tool,
            fixedRecipe,
            fixedIngredient,
            fixedAny,
            ingredientKey,
            chosen.getIngredients()
                .size(),
            false,
            0,
            0,
            children,
            0);
    }

    private List<OrderTreeData.Node> buildRecipeChildren(CraftRecipe recipe, long runs, CraftStep step, int depth) {
        List<OrderTreeData.Node> children = new ArrayList<OrderTreeData.Node>();
        int omitted = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (recipe.isSelfConsuming() && ingredient.takesOnly(recipe.getOutputKey())) {
                continue;
            }
            if (nodes >= OrderLimits.MAX_TREE_NODES) {
                omitted++;
                continue;
            }
            OrderTreeData.Node child = ingredientNode(ingredient, false, runs, step, depth);
            if (child != null) {
                children.add(child);
            }
        }
        for (Ingredient toolIngredient : recipe.getTools()) {
            if (nodes >= OrderLimits.MAX_TREE_NODES) {
                omitted++;
                continue;
            }
            OrderTreeData.Node child = ingredientNode(toolIngredient, true, 1L, step, depth);
            if (child != null) {
                children.add(child);
            }
        }
        if (includeFluids) {
            for (Map.Entry<FluidKey, Long> fluidEntry : recipe.getFluidInputs()
                .entrySet()) {
                FluidKey fluidKey = fluidEntry.getKey();
                long perRun = fluidEntry.getValue() == null ? 0L
                    : fluidEntry.getValue()
                        .longValue();
                if (fluidKey == null || perRun <= 0L) {
                    continue;
                }
                if (nodes >= OrderLimits.MAX_TREE_NODES) {
                    omitted++;
                    continue;
                }
                long need = saturatedMultiply(runs, perRun);
                if (need <= 0L) {
                    continue;
                }
                nodes++;
                OrderTreeData.NodeKind fluidKind = valueFluid(missingFluids, fluidKey) > 0L
                    ? OrderTreeData.NodeKind.MISSING
                    : OrderTreeData.NodeKind.STORAGE;
                children.add(
                    new OrderTreeData.Node(
                        null,
                        fluidKey,
                        need,
                        fluidKind,
                        null,
                        null,
                        0L,
                        0,
                        false,
                        false,
                        false,
                        false,
                        null,
                        0,
                        false,
                        0,
                        0,
                        Collections.<OrderTreeData.Node>emptyList(),
                        0));
            }
        }
        return children;
    }

    private OrderTreeData.Node ingredientNode(Ingredient ingredient, boolean tool, long runs, CraftStep step,
        int depth) {
        String ingredientKey = RecipeIdentity.ingredientKey(ingredient);
        RecipeChoices.IngredientChoice fixed = choices.fixedIngredientKey(ingredientKey);
        boolean fixedIngredient = fixed != null;
        boolean fixedAny = fixed != null && fixed.isAny();
        ItemKey chosen;
        if (fixed != null && fixed.isItem()) {
            chosen = fixed.getItem();
        } else {
            chosen = pickIngredientItem(ingredient, step);
        }
        if (chosen == null) {
            return null;
        }
        int acceptedCount = ingredient.getAccepted()
            .size();
        long amount = Math.max(1L, runs);
        if (fixedIngredient && !fixedAny && !containsItem(ingredient, chosen)) {
            return new OrderTreeData.Node(
                chosen,
                amount,
                OrderTreeData.NodeKind.MISSING,
                null,
                null,
                0L,
                tool,
                false,
                true,
                false,
                ingredientKey,
                acceptedCount,
                false,
                0,
                0,
                Collections.<OrderTreeData.Node>emptyList(),
                0);
        }
        OrderTreeData.Node node = buildNode(
            chosen,
            amount,
            false,
            tool,
            ingredientKey,
            fixedIngredient,
            fixedAny,
            depth);
        if (node == null) {
            return null;
        }
        // Keep the ingredient metadata on the node itself (leaf nodes do not know their parent).
        return new OrderTreeData.Node(
            node.getItem(),
            node.getAmount(),
            node.getKind(),
            node.getRecipeId(),
            node.getMachineType(),
            node.getRuns(),
            node.isTool(),
            node.isFixedRecipe(),
            fixedIngredient,
            fixedAny,
            ingredientKey,
            acceptedCount,
            node.isRepeat(),
            node.getPart(),
            node.getParts(),
            node.getChildren(),
            node.getOmittedChildren());
    }

    private ItemKey pickIngredientItem(Ingredient ingredient, CraftStep step) {
        Set<ItemKey> accepted = new LinkedHashSet<ItemKey>();
        for (ItemStack stack : ingredient.getAccepted()) {
            ItemStack normalized = stack;
            if (normalized != null && normalized.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                normalized = normalized.copy();
                normalized.setItemDamage(0);
            }
            ItemKey key = ItemKey.of(normalized);
            if (key != null) {
                accepted.add(key);
            }
        }
        if (accepted.isEmpty()) {
            return null;
        }
        if (step != null) {
            ItemKey planned = null;
            long bestUsed = 0L;
            for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                .entrySet()) {
                if (entry.getKey() != null && ingredient.matches(
                    entry.getKey()
                        .toStack(1))
                    && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > bestUsed) {
                    bestUsed = entry.getValue()
                        .longValue();
                    planned = entry.getKey();
                }
            }
            if (planned != null) {
                return planned;
            }
        }
        for (ItemKey key : accepted) {
            if (value(missing, key) > 0L) {
                return key;
            }
        }
        ItemKey best = null;
        long bestHave = -1L;
        for (ItemKey key : accepted) {
            long have = value(stock, key);
            if (have > bestHave) {
                bestHave = have;
                best = key;
            }
        }
        return best;
    }

    private CraftRecipe recipeWithId(ItemKey item, String id) {
        return recipeWithId(recipesFor(item), item, id);
    }

    private CraftRecipe recipeWithId(List<CraftRecipe> recipes, ItemKey item, String id) {
        for (CraftRecipe recipe : recipes) {
            if (recipe != null && item.equals(recipe.getOutputKey()) && id.equals(recipe.getId())) {
                return recipe;
            }
        }
        return null;
    }

    private static boolean containsRecipe(List<CraftRecipe> recipes, CraftRecipe wanted) {
        if (recipes == null || wanted == null) {
            return false;
        }
        for (CraftRecipe recipe : recipes) {
            if (recipe == wanted || recipe != null && wanted.getId()
                .equals(recipe.getId())) {
                return true;
            }
        }
        return false;
    }

    private CraftRecipe pickWishRecipe(ItemKey item) {
        return pickWishRecipe(item, recipesFor(item));
    }

    private CraftRecipe pickWishRecipe(ItemKey item, List<CraftRecipe> list) {
        CraftRecipe best = null;
        long bestScore = Long.MIN_VALUE;
        for (CraftRecipe recipe : list) {
            if (recipe == null || !item.equals(recipe.getOutputKey())) {
                continue;
            }
            long score = 0L;
            for (Ingredient ingredient : recipe.getIngredients()) {
                for (ItemStack accepted : ingredient.getAccepted()) {
                    ItemKey key = ItemKey.of(accepted);
                    if (key != null && value(stock, key) > 0L) {
                        score++;
                        break;
                    }
                }
                if (ingredient.getAccepted()
                    .size() > 1) {
                    score += 2L;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = recipe;
            }
        }
        return best;
    }

    private List<CraftRecipe> recipesFor(ItemKey item) {
        if (item == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> recipes = source.recipesFor(item);
        return recipes == null ? Collections.<CraftRecipe>emptyList() : recipes;
    }

    private long remainingRuns(CraftStep step) {
        Long left = remainingStepRuns.get(step);
        return left == null ? 0L : Math.max(0L, left.longValue());
    }

    private long runsForSteps(List<CraftStep> steps, long amount) {
        long runs = 0L;
        long remaining = amount;
        for (CraftStep step : steps) {
            if (step == null || step.getRecipe() == null || remaining <= 0L) {
                continue;
            }
            long capacity = saturatedMultiply(perRun(step.getRecipe()), step.getTimes());
            long partAmount = Math.min(remaining, Math.max(1L, capacity));
            runs = saturatedAdd(runs, runsForAmount(step.getRecipe(), partAmount));
            remaining -= partAmount;
        }
        return runs <= 0L ? 1L : runs;
    }

    private static long perRun(CraftRecipe recipe) {
        return recipe.isSelfConsuming() && recipe.netGainPerRun() > 0L ? recipe.netGainPerRun()
            : Math.max(1L, recipe.getOutputCount());
    }

    private static long runsForAmount(CraftRecipe recipe, long amount) {
        return Math.max(1L, ceilDiv(Math.max(1L, amount), perRun(recipe)));
    }

    private static long valueFluid(Map<FluidKey, Long> map, FluidKey key) {
        if (map == null || key == null) {
            return 0L;
        }
        Long value = map.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    private OrderTreeData.Node leaf(ItemKey item, long amount, OrderTreeData.NodeKind kind, boolean tool,
        String ingredientKey, boolean fixedIngredient, boolean fixedAny, long runs, int part, int parts, int omitted) {
        return new OrderTreeData.Node(
            item,
            amount,
            kind,
            null,
            null,
            runs,
            tool,
            false,
            fixedIngredient,
            fixedAny,
            ingredientKey,
            0,
            false,
            part,
            parts,
            Collections.<OrderTreeData.Node>emptyList(),
            omitted);
    }

    private static boolean containsItem(Ingredient ingredient, ItemKey key) {
        return ingredient != null && key != null && ingredient.matches(key.toStack(1));
    }

    private static long value(Map<ItemKey, Long> map, ItemKey key) {
        if (map == null || key == null) {
            return 0L;
        }
        Long value = map.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    private static long ceilDiv(long amount, long unit) {
        return (amount + unit - 1L) / unit;
    }

    private static long saturatedMultiply(long first, long second) {
        if (first <= 0L || second <= 0L) {
            return 0L;
        }
        if (first > Long.MAX_VALUE / second) {
            return Long.MAX_VALUE;
        }
        return first * second;
    }

    private static long saturatedAdd(long first, long second) {
        if (Long.MAX_VALUE - first < second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }
}
