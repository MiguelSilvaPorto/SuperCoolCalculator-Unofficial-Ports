/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side cost calculator planning: uses the existing CraftPlanner with an empty stock so
 * every leaf becomes a base resource, and the existing OrderTreeBuilder craft tree. Runs on
 * calculator worker threads, never on the server thread.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderTreeBuilder;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure server planning of one cost calculator answer. */
public final class CalculatorPlanner {

    private CalculatorPlanner() {}

    public static CalculatorAnswerData plan(int nonce, ItemStack targetStack, long amount, RecipeSource source,
        RecipeChoices choices) {
        if (targetStack == null || targetStack.getItem() == null || source == null) {
            return CalculatorAnswerData.failed(nonce, ItemKey.of(targetStack), amount, "scc.msg.error");
        }
        if (!CalculatorLimits.validAmount(amount)) {
            throw new IllegalArgumentException("amount");
        }
        ItemKey targetKey = ItemKey.of(targetStack);
        if (targetKey == null) {
            return CalculatorAnswerData.failed(nonce, null, amount, "scc.msg.error");
        }
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
        ItemStack target = targetStack.copy();
        target.stackSize = 1;
        Map<ItemKey, Long> emptyStock = Collections.emptyMap();
        CraftPlan plan = CraftPlanner.plan(
            target,
            amount,
            emptyStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            safeChoices,
            (java.util.function.BooleanSupplier) null);

        Map<ItemKey, Long> baseItems = new LinkedHashMap<ItemKey, Long>(plan.getMissingItems());
        if (baseItems.isEmpty() && plan.getProblem() == PlanProblem.RECIPE_LOOP) {
            // A pure recipe cycle is treated as a base resource, as the original marks cycle items.
            baseItems.put(targetKey, Long.valueOf(amount));
        }
        List<CalculatorAnswerData.Entry> base = sortedEntries(baseItems);
        List<CalculatorAnswerData.FluidEntry> fluids = sortedFluids(plan.getMissingFluids());
        List<CalculatorAnswerData.Entry> leftovers = sortedEntries(plan.getLeftovers());
        List<CalculatorAnswerData.Step> steps = buildSteps(plan, targetKey, amount);
        OrderTreeData treeData = OrderTreeBuilder.build(
            nonce,
            target,
            (int) amount,
            plan,
            emptyStock,
            source,
            safeChoices,
            io.github.miguelsilvaporto.sccport.craft.RecipeRules.EMPTY,
            true);
        boolean truncated = plan.isLimitReached() || treeData.isTruncated();
        return CalculatorAnswerData
            .result(nonce, targetKey, amount, base, fluids, leftovers, steps, treeData.getRoot(), truncated);
    }

    private static List<CalculatorAnswerData.Step> buildSteps(CraftPlan plan, ItemKey targetKey, long targetAmount) {
        Map<ItemKey, Long> demand = new LinkedHashMap<ItemKey, Long>();
        demand.put(targetKey, Long.valueOf(targetAmount));
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe == null) {
                continue;
            }
            for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                .entrySet()) {
                ItemKey used = entry.getKey();
                if (used == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                if (recipe.isSelfConsuming() && used.equals(recipe.getOutputKey())) {
                    continue;
                }
                addCapped(
                    demand,
                    used,
                    entry.getValue()
                        .longValue());
            }
        }
        List<CalculatorAnswerData.Step> steps = new ArrayList<CalculatorAnswerData.Step>(
            plan.getSteps()
                .size());
        int depth = 0;
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe == null || recipe.getOutputKey() == null) {
                continue;
            }
            long runs = Math.max(0L, step.getTimes());
            long perRun = Math.max(1L, recipe.getOutputCount());
            long produced = saturatedMultiply(runs, perRun);
            long needed = demand.containsKey(recipe.getOutputKey()) ? demand.get(recipe.getOutputKey())
                .longValue() : produced;
            steps.add(
                new CalculatorAnswerData.Step(
                    recipe.getOutputKey(),
                    produced,
                    needed,
                    runs,
                    recipe.getId(),
                    recipe.getMachineType(),
                    depth));
            depth++;
        }
        steps.sort(
            Comparator.comparingInt(CalculatorAnswerData.Step::getDepth)
                .thenComparing(step -> sortKey(step.getItem())));
        return steps;
    }

    private static List<CalculatorAnswerData.Entry> sortedEntries(Map<ItemKey, Long> map) {
        List<CalculatorAnswerData.Entry> list = new ArrayList<CalculatorAnswerData.Entry>();
        if (map != null) {
            for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    list.add(new CalculatorAnswerData.Entry(entry.getKey(), entry.getValue()));
                }
            }
        }
        list.sort((first, second) -> {
            int byAmount = Long.compare(second.getAmount(), first.getAmount());
            return byAmount != 0 ? byAmount : sortKey(first.getItem()).compareTo(sortKey(second.getItem()));
        });
        return list;
    }

    private static List<CalculatorAnswerData.FluidEntry> sortedFluids(Map<FluidKey, Long> map) {
        List<CalculatorAnswerData.FluidEntry> list = new ArrayList<CalculatorAnswerData.FluidEntry>();
        if (map != null) {
            for (Map.Entry<FluidKey, Long> entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    list.add(new CalculatorAnswerData.FluidEntry(entry.getKey(), entry.getValue()));
                }
            }
        }
        list.sort((first, second) -> {
            int byAmount = Long.compare(second.getAmount(), first.getAmount());
            if (byAmount != 0) {
                return byAmount;
            }
            return fluidSortKey(first.getFluid()).compareTo(fluidSortKey(second.getFluid()));
        });
        return list;
    }

    private static String sortKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return "";
        }
        String name;
        try {
            name = key.getItem()
                .getUnlocalizedName();
        } catch (RuntimeException e) {
            name = "";
        }
        return name + ":"
            + key.getDamage()
            + ":"
            + (key.getTag() == null ? ""
                : key.getTag()
                    .toString());
    }

    private static String fluidSortKey(FluidKey key) {
        if (key == null || key.getFluid() == null) {
            return "";
        }
        return key.getFluid()
            .getName() + ":"
            + (key.getTag() == null ? ""
                : key.getTag()
                    .toString());
    }

    private static void addCapped(Map<ItemKey, Long> map, ItemKey key, long amount) {
        long current = map.containsKey(key) ? map.get(key)
            .longValue() : 0L;
        long sum = Long.MAX_VALUE - current < amount ? Long.MAX_VALUE : current + amount;
        map.put(key, Long.valueOf(sum));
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
}
