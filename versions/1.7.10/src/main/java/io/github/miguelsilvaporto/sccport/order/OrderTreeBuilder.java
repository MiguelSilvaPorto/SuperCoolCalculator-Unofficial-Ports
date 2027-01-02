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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.craft.ToolDetail;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Builds {@link OrderTreeData.Node} trees for preview, wish trees and fixed choices. */
public final class OrderTreeBuilder {

    public static final int MAX_DEPTH = 12;
    public static final String NOTE_WISH = "scc.gui.tree.wish";
    /** Our own: the recipes of the Star Forge are shown although the network has none. */
    public static final String NOTE_FORGE = "scc.gui.tree.noforge";
    public static final String NOTE_PINNED = "scc.gui.order.missing.pinned";

    private final RecipeSource source;
    private final RecipeChoices choices;
    private final RecipeRules rules;
    private final CraftPlan plan;
    private final Map<ItemKey, Long> stock;
    private final Map<ItemKey, Long> missing;
    private final Map<ItemKey, List<CraftStep>> stepsByOutput = new LinkedHashMap<ItemKey, List<CraftStep>>();
    private final Map<FluidKey, List<CraftStep>> stepsByFluidOutput = new LinkedHashMap<FluidKey, List<CraftStep>>();
    private final Map<CraftStep, Long> remainingStepRuns = new IdentityHashMap<CraftStep, Long>();
    private final Set<ItemKey> expanded = new LinkedHashSet<ItemKey>();
    private final List<ToolDetail> toolDetails;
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
        this.toolDetails = plan == null ? Collections.<ToolDetail>emptyList() : plan.getToolDetails();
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
                    FluidKey fluid = step.getRecipe()
                        .getFluidOutputKey();
                    if (fluid == null) {
                        continue;
                    }
                    List<CraftStep> fluidList = stepsByFluidOutput.get(fluid);
                    if (fluidList == null) {
                        fluidList = new ArrayList<CraftStep>(2);
                        stepsByFluidOutput.put(fluid, fluidList);
                    }
                    fluidList.add(step);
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
        // A missing thing has no machine of its own; there the field says why it is missing.
        String machine = node.getKind() == OrderTreeData.NodeKind.MISSING && node.getRecipeId() == null
            && node.getMachineType() == null
            && node.getItem() != null ? source.whyMissing(node.getItem()) : node.getMachineType();
        return new OrderTreeData.Node(
            node.getItem(),
            node.getFluid(),
            node.getAmount(),
            node.getKind(),
            node.getRecipeId(),
            machine,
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
        if (tool) {
            ToolDetail detail = toolDetailFor(item);
            if (detail != null && detail.getToolsTaken() > 0L && detail.getToolsCrafted() == 0L) {
                return leaf(
                    item,
                    safeAmount,
                    OrderTreeData.NodeKind.STORAGE,
                    true,
                    ingredientKey,
                    fixedIngredient,
                    fixedAny,
                    0,
                    0,
                    0,
                    0);
            }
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
        // Eight slots of planks are one row "8x planks", as in the original.
        Map<String, Ingredient> slots = new LinkedHashMap<String, Ingredient>();
        Map<String, Long> slotCounts = new HashMap<String, Long>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (recipe.isSelfConsuming() && ingredient.takesOnly(recipe.getOutputKey())) {
                continue;
            }
            String slot = RecipeIdentity.ingredientKey(ingredient);
            Long before = slotCounts.get(slot);
            slotCounts.put(slot, Long.valueOf(before == null ? 1L : before.longValue() + 1L));
            if (before == null) {
                slots.put(slot, ingredient);
            }
        }
        Map<ItemKey, Long> planned = step == null ? Collections.<ItemKey, Long>emptyMap()
            : new LinkedHashMap<ItemKey, Long>(step.getItemsUsed());
        for (Map.Entry<String, Ingredient> slot : slots.entrySet()) {
            Ingredient ingredient = slot.getValue();
            boolean toolSlot = isToolIngredient(ingredient);
            long open = toolSlot ? 1L
                : saturatedMultiply(
                    runs,
                    slotCounts.get(slot.getKey())
                        .longValue());
            if (!toolSlot && choices.fixedIngredientKey(slot.getKey()) == null) {
                // The plan may take oak and birch for the same slots; then each kind has its row.
                for (ItemKey kind : variants(ingredient)) {
                    long used = Math.min(open, value(planned, kind));
                    if (used <= 0L || nodes >= OrderLimits.MAX_TREE_NODES) {
                        continue;
                    }
                    planned.put(kind, Long.valueOf(value(planned, kind) - used));
                    open -= used;
                    children.add(ingredientNode(ingredient, false, used, kind, depth));
                }
            }
            if (open <= 0L) {
                continue;
            }
            if (nodes >= OrderLimits.MAX_TREE_NODES) {
                omitted++;
                continue;
            }
            OrderTreeData.Node child = ingredientNode(ingredient, toolSlot, open, step, depth);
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
        for (Map.Entry<FluidKey, Long> fluidInput : recipe.getFluidInputs()
            .entrySet()) {
            if (nodes >= OrderLimits.MAX_TREE_NODES) {
                omitted++;
                continue;
            }
            long amount = fluidInput.getValue() == null ? 0L
                : fluidInput.getValue()
                    .longValue();
            OrderTreeData.Node child = fluidNode(fluidInput.getKey(), saturatedMultiply(amount, runs), depth + 1);
            if (child != null) {
                children.add(child);
            }
        }
        return children;
    }

    private boolean isToolIngredient(Ingredient ingredient) {
        for (ToolDetail detail : toolDetails) {
            if (detail != null && detail.getTool() != null
                && ingredient.matches(
                    detail.getTool()
                        .toStack(1))) {
                return true;
            }
        }
        return false;
    }

    private OrderTreeData.Node fluidNode(FluidKey fluid, long amount, int depth) {
        if (fluid == null || amount <= 0L) {
            return null;
        }
        long safeAmount = Math.max(1L, amount);
        if (nodes >= OrderLimits.MAX_TREE_NODES) {
            return new OrderTreeData.Node(
                null,
                fluid,
                safeAmount,
                OrderTreeData.NodeKind.MISSING,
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
                0);
        }
        nodes++;
        List<CraftStep> steps = stepsByFluidOutput.get(fluid);
        if (steps != null && !steps.isEmpty() && depth <= MAX_DEPTH) {
            CraftStep first = steps.get(0);
            long runs = Math.max(1L, first.getTimes());
            List<OrderTreeData.Node> children = buildRecipeChildren(first.getRecipe(), runs, first, depth);
            return new OrderTreeData.Node(
                null,
                fluid,
                safeAmount,
                OrderTreeData.NodeKind.CRAFT,
                first.getRecipe()
                    .getId(),
                first.getRecipe()
                    .getMachineType(),
                runs,
                1,
                false,
                false,
                false,
                false,
                null,
                0,
                false,
                0,
                0,
                children,
                0);
        }
        boolean missing = plan != null && plan.getMissingFluids()
            .containsKey(fluid);
        return new OrderTreeData.Node(
            null,
            fluid,
            safeAmount,
            missing ? OrderTreeData.NodeKind.MISSING : OrderTreeData.NodeKind.STORAGE,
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
            0);
    }

    private OrderTreeData.Node ingredientNode(Ingredient ingredient, boolean tool, long runs, CraftStep step,
        int depth) {
        return ingredientNode(
            ingredient,
            tool,
            runs,
            tool ? pickToolItem(ingredient, step) : pickIngredientItem(ingredient, step),
            depth);
    }

    /** What this plan makes and what is stored: the kinds of an "any kind" slot worth asking for. */
    private Set<ItemKey> known;

    private Set<ItemKey> variants(Ingredient ingredient) {
        if (known == null) {
            known = new LinkedHashSet<ItemKey>(stepsByOutput.keySet());
            known.addAll(stock.keySet());
        }
        return OrderIngredientOptions.variants(ingredient, known);
    }

    private OrderTreeData.Node ingredientNode(Ingredient ingredient, boolean tool, long runs, ItemKey picked,
        int depth) {
        String ingredientKey = RecipeIdentity.ingredientKey(ingredient);
        RecipeChoices.IngredientChoice fixed = choices.fixedIngredientKey(ingredientKey);
        boolean fixedIngredient = fixed != null;
        boolean fixedAny = fixed != null && fixed.isAny();
        ItemKey chosen = fixed != null && fixed.isItem() ? fixed.getItem() : picked;
        if (chosen == null) {
            return null;
        }
        int acceptedCount = variants(ingredient).size();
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

    private ItemKey pickToolItem(Ingredient ingredient, CraftStep step) {
        ItemKey best = null;
        long bestScore = -1L;
        for (ToolDetail detail : toolDetails) {
            if (detail == null || detail.getTool() == null) {
                continue;
            }
            if (!ingredient.matches(
                detail.getTool()
                    .toStack(1))) {
                continue;
            }
            long score = detail.getToolsCrafted() * 2L + detail.getToolsTaken();
            if (score > bestScore) {
                bestScore = score;
                best = detail.getTool();
            }
        }
        if (best != null) {
            return best;
        }
        return pickIngredientItem(ingredient, step);
    }

    private ToolDetail toolDetailFor(ItemKey key) {
        for (ToolDetail detail : toolDetails) {
            if (detail != null && key != null && key.equals(detail.getTool())) {
                return detail;
            }
        }
        return null;
    }

    private ItemKey pickIngredientItem(Ingredient ingredient, CraftStep step) {
        Set<ItemKey> accepted = variants(ingredient);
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
        for (ItemStack stack : ingredient.getAccepted()) {
            // The planner may name what is missing as "any kind" too.
            ItemKey key = ItemKey.of(stack);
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
                for (ItemKey key : variants(ingredient)) {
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
