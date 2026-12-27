/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Largest craftable amount search adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/CraftSim.java (partly binary search).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Map;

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
        return evaluate(target, liveStock, source, fluids, option, RecipeChoices.NONE);
    }

    /** Largest craftable amount with the player's fixed recipe and ingredient choices. */
    public static Result evaluate(ItemStack target, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, RecipeChoices choices) {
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
        FluidStore safeFluids = fluids == null ? FluidStore.empty() : fluids;
        CraftPlan probe = CraftPlanner.plan(
            single,
            1L,
            planning,
            source,
            safeFluids,
            option,
            java.util.Collections.<ItemKey>emptyList(),
            java.util.Collections.<ItemKey, Long>emptyMap(),
            java.util.Collections.<ItemKey>emptySet(),
            choices);
        if (!probe.isPossible()) {
            return new Result(0, OrderPlanData.reasonKeyFor(probe));
        }
        int low = 1;
        int high = OrderLimits.MAX_AMOUNT;
        while (low < OrderLimits.MAX_AMOUNT) {
            int next = Math.min(OrderLimits.MAX_AMOUNT, low * 2);
            CraftPlan plan = CraftPlanner.plan(
                single,
                next,
                planning,
                source,
                safeFluids,
                option,
                java.util.Collections.<ItemKey>emptyList(),
                java.util.Collections.<ItemKey, Long>emptyMap(),
                java.util.Collections.<ItemKey>emptySet(),
                choices);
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
            int mid = low + (high - low + 1) / 2;
            CraftPlan plan = CraftPlanner.plan(
                single,
                mid,
                planning,
                source,
                safeFluids,
                option,
                java.util.Collections.<ItemKey>emptyList(),
                java.util.Collections.<ItemKey, Long>emptyMap(),
                java.util.Collections.<ItemKey>emptySet(),
                choices);
            if (plan.isPossible()) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return new Result(low, null);
    }
}
