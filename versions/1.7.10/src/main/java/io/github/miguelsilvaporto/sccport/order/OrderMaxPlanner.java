/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Largest craftable amount search adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/CraftSim.java (partly binary search).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Finds the largest amount of new items an order could craft from the live stock. */
public final class OrderMaxPlanner {

    public static final class Result {

        private final int maxAmount;
        private final String reasonKey;

        public Result(int maxAmount, String reasonKey) {
            this.maxAmount = maxAmount;
            this.reasonKey = reasonKey;
        }

        public int getMaxAmount() {
            return maxAmount;
        }

        public String getReasonKey() {
            return reasonKey;
        }
    }

    private OrderMaxPlanner() {}

    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            (BooleanSupplier) null);
    }

    /** Largest amount with seeds, held machine tools and free ghost-circuit machine types. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            RecipeChoices.NONE,
            (BooleanSupplier) null);
    }

    /** Largest craftable amount with the player's fixed recipe and ingredient choices. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, RecipeChoices choices) {
        return evaluate(target, liveStock, source, fluids, option, choices, null);
    }

    /** Largest craftable amount using the machines and crafters on the network. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, PlanEnvironment environment) {
        return evaluate(target, liveStock, source, fluids, option, environment, null);
    }

    /** Largest craftable amount with a cancellation check inside the probe and binary search. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, BooleanSupplier cancellation) {
        return evaluate(target, liveStock, source, fluids, option, RecipeChoices.NONE, cancellation);
    }

    /** Largest craftable amount using the machines and crafters on the network. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, PlanEnvironment environment, BooleanSupplier cancellation) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            environment,
            cancellation);
    }

    /** Largest craftable amount obeying fixed choices and checking cancellation between probes. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, RecipeChoices choices, BooleanSupplier cancellation) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            choices,
            cancellation);
    }

    /** Largest amount with seeds, held tools, free ghost-circuit machine types and fixed choices. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            (BooleanSupplier) null);
    }

    /**
     * Largest amount with seeds, held tools, free ghost-circuit machine types, fixed choices
     * and a cancellation check inside the probe and binary search.
     */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, BooleanSupplier cancellation) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Largest amount obeying fixed choices and network rules. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            rules,
            null,
            null);
    }

    /** Largest amount obeying fixed choices, network rules and cancellation. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules, BooleanSupplier cancellation) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            rules,
            null,
            cancellation);
    }

    /** Full search with held tools, free-circuit types, choices, environment and cancellation. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
        BooleanSupplier cancellation) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            RecipeRules.EMPTY,
            null,
            cancellation);
    }

    /** Largest amount obeying fixed choices, network rules and tag rules. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
        return evaluate(
            target,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            rules,
            tags,
            null);
    }

    /** Full search with held tools, free-circuit types, choices, environment, rules, tag rules and cancellation. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags, BooleanSupplier cancellation) {
        checkCancelled(cancellation);
        if (target == null) {
            return new Result(0, OrderKeys.REASON_FAILED);
        }
        ItemKey key = ItemKey.of(target);
        if (key == null) {
            return new Result(0, OrderKeys.REASON_FAILED);
        }
        Map<ItemKey, Long> planning = OrderPlanning.planningStock(liveStock, key);
        ItemStack single = target.copy();
        single.stackSize = 1;
        FluidStore store = fluids == null ? FluidStore.empty() : fluids;
        FluidOption safeOption = option == null ? FluidOption.AUTO : option;
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
        Map<ItemKey, Long> seeds = seedStock == null ? Collections.<ItemKey, Long>emptyMap() : seedStock;
        Set<ItemKey> tools = machineTools == null ? Collections.<ItemKey>emptySet() : machineTools;
        Set<String> freeCircuits = freeCircuitTypes == null ? Collections.<String>emptySet() : freeCircuitTypes;
        RecipeRules safeRules = rules == null ? RecipeRules.EMPTY : rules;
        io.github.miguelsilvaporto.sccport.tag.NetworkTags safeTags = tags;
        CraftPlan probe = plan(
            single,
            1L,
            planning,
            source,
            store,
            safeOption,
            seeds,
            tools,
            freeCircuits,
            safeChoices,
            environment,
            safeRules,
            safeTags,
            cancellation);
        if (!probe.isPossible()) {
            return new Result(0, OrderPlanData.reasonKeyFor(probe));
        }
        int low = 1;
        int high = OrderLimits.MAX_AMOUNT;
        while (low < OrderLimits.MAX_AMOUNT) {
            checkCancelled(cancellation);
            int next = Math.min(OrderLimits.MAX_AMOUNT, low * 2);
            CraftPlan plan = plan(
                single,
                next,
                planning,
                source,
                store,
                safeOption,
                seeds,
                tools,
                freeCircuits,
                safeChoices,
                environment,
                safeRules,
                safeTags,
                cancellation);
            if (plan.isPossible()) {
                low = next;
                if (low >= OrderLimits.MAX_AMOUNT) {
                    return new Result(OrderLimits.MAX_AMOUNT, null);
                }
            } else {
                high = next - 1;
                break;
            }
        }
        while (low < high) {
            checkCancelled(cancellation);
            int mid = low + (high - low + 1) / 2;
            CraftPlan plan = plan(
                single,
                mid,
                planning,
                source,
                store,
                safeOption,
                seeds,
                tools,
                freeCircuits,
                safeChoices,
                environment,
                safeRules,
                safeTags,
                cancellation);
            if (plan.isPossible()) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return new Result(low, null);
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags, BooleanSupplier cancellation) {
        return CraftPlanner.plan(
            target,
            amount,
            stock,
            source,
            fluids,
            option,
            Collections.<ItemKey>emptyList(),
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            rules,
            tags,
            cancellation);
    }

    private static void checkCancelled(BooleanSupplier cancellation) {
        if (cancellation != null && cancellation.getAsBoolean()) {
            throw new CancellationException("order max search cancelled");
        }
    }
}
