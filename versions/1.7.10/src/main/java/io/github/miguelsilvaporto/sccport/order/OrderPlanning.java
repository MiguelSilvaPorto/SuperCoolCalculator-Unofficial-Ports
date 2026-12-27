/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Plan preparation rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/screen/CraftSim.java and network/CraftOrders.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Pure server planning helper for orders. An order always makes new items: the target key is
 * removed from the stock copy given to the planner, as SCC 1.7.3 CraftSim.check removes the target
 * from its stock map into the seed (line {@code CraftSim.check}: {@code var10.stock.remove(var0)}).
 * The live stock map itself is never changed.
 */
public final class OrderPlanning {

    private OrderPlanning() {}

    /** Copy of the live stock with the ordered target key removed. */
    public static Map<ItemKey, Long> planningStock(Map<ItemKey, Long> liveStock, ItemKey target) {
        Map<ItemKey, Long> planning = new LinkedHashMap<ItemKey, Long>();
        if (liveStock != null) {
            for (Map.Entry<ItemKey, Long> entry : liveStock.entrySet()) {
                ItemKey key = entry.getKey();
                Long value = entry.getValue();
                if (key != null && value != null && value.longValue() > 0L) {
                    planning.put(key, Long.valueOf(value.longValue()));
                }
            }
        }
        if (target != null) {
            planning.remove(target);
        }
        return Collections.unmodifiableMap(planning);
    }

    /** Plans new items for the target amount on a copy of the stock without the target key. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet());
    }

    /** Plans with seeds and held machine tools for taught machine recipes (rules 6 and 7). */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Plans with the player's fixed recipe and ingredient choices. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        RecipeChoices choices) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            choices,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Same plan with a cancellation check; a cancelled search throws CancellationException. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Same plan with fixed choices and a cancellation check. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        RecipeChoices choices, BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            choices,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Plans with the machines, power and crafters on the network. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        PlanEnvironment environment) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            environment,
            null);
    }

    /** Environment with a cancellation check. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        PlanEnvironment environment, BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            environment,
            cancellation);
    }

    /** Fixed choices with the machines, power and crafters on the network. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        RecipeChoices choices, PlanEnvironment environment) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            choices,
            environment,
            null);
    }

    /** Full plan with fixed choices, environment and optional cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, java.util.Set<ItemKey> machineTools,
        RecipeChoices choices, PlanEnvironment environment, BooleanSupplier cancellation) {
        if (target == null) {
            throw new IllegalArgumentException("target");
        }
        ItemKey targetKey = ItemKey.of(target);
        Map<ItemKey, Long> planning = planningStock(liveStock, targetKey);
        return CraftPlanner.plan(
            target,
            amount,
            planning,
            source,
            fluids,
            option,
            Collections.<ItemKey>emptyList(),
            seedStock,
            machineTools,
            choices == null ? RecipeChoices.NONE : choices,
            environment,
            cancellation);
    }

    /** Builds the full plan answer (with live stock amounts) for a plan request. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Plan answer with seed stock and machine-held tools for taught machine recipes. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Plan answer that obeys the player's fixed choices. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, RecipeChoices choices) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            choices,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Same plan answer with a cancellation check; a cancelled search throws CancellationException. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, BooleanSupplier cancellation) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Full plan answer with fixed choices and a cancellation check. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, RecipeChoices choices, BooleanSupplier cancellation) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            choices,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Plan answer with the machines, power and crafters on the network. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, PlanEnvironment environment) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            environment,
            null);
    }

    /** Environment with a cancellation check. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, PlanEnvironment environment, BooleanSupplier cancellation) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            RecipeChoices.NONE,
            environment,
            cancellation);
    }

    /** Plan answer with fixed choices and the machines, power and crafters on the network. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, RecipeChoices choices, PlanEnvironment environment) {
        return planAnswer(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            choices,
            environment,
            null);
    }

    /** Full plan answer with fixed choices, environment and optional cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        java.util.Set<ItemKey> machineTools, RecipeChoices choices, PlanEnvironment environment,
        BooleanSupplier cancellation) {
        ItemKey targetKey = target == null ? null : ItemKey.of(target);
        Map<ItemKey, Long> live = liveStock == null ? Collections.<ItemKey, Long>emptyMap() : liveStock;
        if (target == null || targetKey == null) {
            return OrderPlanData.failed(nonce, null, amount, OrderKeys.REASON_FAILED);
        }
        Map<ItemKey, Long> planning = planningStock(live, targetKey);
        CraftPlan plan = CraftPlanner.plan(
            target,
            amount,
            planning,
            source,
            fluids,
            option,
            Collections.<ItemKey>emptyList(),
            seedStock,
            machineTools,
            choices == null ? RecipeChoices.NONE : choices,
            environment,
            cancellation);
        return OrderPlanData.fromPlan(plan, live, planning, targetKey, amount, nonce);
    }
}
