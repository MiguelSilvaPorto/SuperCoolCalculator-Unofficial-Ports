/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Largest craftable amount search adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/CraftSim.java (partly binary search).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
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
        return evaluate(target, liveStock, source, fluids, option, RecipeChoices.NONE, null);
    }

    /** Largest craftable amount with the player's fixed recipe and ingredient choices. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, RecipeChoices choices) {
        return evaluate(target, liveStock, source, fluids, option, choices, null);
    }

    /** Largest craftable amount with a cancellation check inside the probe and binary search. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, BooleanSupplier cancellation) {
        return evaluate(target, liveStock, source, fluids, option, RecipeChoices.NONE, cancellation);
    }

    /** Largest craftable amount obeying fixed choices and checking cancellation between probes. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, RecipeChoices choices, BooleanSupplier cancellation) {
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
        CraftPlan probe = plan(single, 1L, planning, source, store, safeOption, safeChoices, cancellation);
        if (!probe.isPossible()) {
            return new Result(0, OrderPlanData.reasonKeyFor(probe));
        }
        int low = 1;
        int high = OrderLimits.MAX_AMOUNT;
        while (low < OrderLimits.MAX_AMOUNT) {
            checkCancelled(cancellation);
            int next = Math.min(OrderLimits.MAX_AMOUNT, low * 2);
            CraftPlan plan = plan(single, next, planning, source, store, safeOption, safeChoices, cancellation);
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
            CraftPlan plan = plan(single, mid, planning, source, store, safeOption, safeChoices, cancellation);
            if (plan.isPossible()) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return new Result(low, null);
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, FluidOption option, RecipeChoices choices, BooleanSupplier cancellation) {
        return CraftPlanner.plan(
            target,
            amount,
            stock,
            source,
            fluids,
            option,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            choices,
            cancellation);
    }

    private static void checkCancelled(BooleanSupplier cancellation) {
        if (cancellation != null && cancellation.getAsBoolean()) {
            throw new CancellationException("order max search cancelled");
        }
    }
}
