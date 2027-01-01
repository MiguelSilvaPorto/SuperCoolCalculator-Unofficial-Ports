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
import java.util.Set;
import java.util.function.BooleanSupplier;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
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

    /** The stock to plan with: the live map itself when clean and without the target, otherwise a copy without it. */
    public static Map<ItemKey, Long> planningStock(Map<ItemKey, Long> liveStock, ItemKey target) {
        if (liveStock == null) {
            return Collections.emptyMap();
        }
        boolean clean = target == null || !liveStock.containsKey(target);
        if (clean) {
            for (Map.Entry<ItemKey, Long> entry : liveStock.entrySet()) {
                ItemKey key = entry.getKey();
                Long value = entry.getValue();
                if (key == null || value == null || value.longValue() <= 0L) {
                    clean = false;
                    break;
                }
            }
        }
        if (clean) {
            return liveStock;
        }
        Map<ItemKey, Long> planning = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : liveStock.entrySet()) {
            ItemKey key = entry.getKey();
            Long value = entry.getValue();
            if (key != null && value != null && value.longValue() > 0L) {
                planning.put(key, Long.valueOf(value.longValue()));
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
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            (BooleanSupplier) null);
    }

    /** Plans with held tools and machine types whose selectable circuit slot is free. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes) {
        return planCraft(
            target,
            amount,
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

    /** Plans with the player's fixed recipe and ingredient choices. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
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
            (BooleanSupplier) null);
    }

    /** Same plan with a cancellation check; a cancelled search throws CancellationException. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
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
            cancellation);
    }

    /** Same plan with fixed choices and a cancellation check. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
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
            Collections.<String>emptySet(),
            choices,
            cancellation);
    }

    /** Plans with free ghost-circuit machine types and fixed player choices. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices) {
        return planCraft(
            target,
            amount,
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

    /** Plans with free ghost-circuit machine types and a cancellation check. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            RecipeChoices.NONE,
            cancellation);
    }

    /** Plans with the machines, power and crafters on the network. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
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
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            environment,
            null);
    }

    /** Environment with a cancellation check. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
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
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            environment,
            cancellation);
    }

    /** Fixed choices with the machines, power and crafters on the network. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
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
            Collections.<String>emptySet(),
            choices,
            environment,
            null);
    }

    /** Fixed choices, environment and optional cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        RecipeChoices choices, PlanEnvironment environment, BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            choices,
            environment,
            cancellation);
    }

    /** Full plan with held tools, free ghost-circuit machine types, fixed choices and cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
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

    /** Plan with player choices, network recipe rules and fixed tools. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        RecipeChoices choices, RecipeRules rules) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            choices,
            rules,
            null);
    }

    /** Plan with held tools, free ghost-circuit types, player choices and network rules. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules) {
        return planCraft(
            target,
            amount,
            liveStock,
            source,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            rules,
            null);
    }

    /** Full plan with held tools, free ghost-circuit types, player choices, network rules and cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules, BooleanSupplier cancellation) {
        return planCraft(
            target,
            amount,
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
            cancellation);
    }

    /** Full plan with held tools, free ghost-circuit types, choices, environment and cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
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
            freeCircuitTypes,
            choices,
            environment,
            RecipeRules.EMPTY,
            cancellation);
    }

    /** Full plan with environment, network recipe rules and cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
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
            freeCircuitTypes,
            choices,
            environment,
            rules,
            null,
            cancellation);
    }

    /** Full plan with environment, network recipe rules, tag rules and cancellation. */
    public static CraftPlan planCraft(ItemStack target, int amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags, BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            choices == null ? RecipeChoices.NONE : choices,
            environment,
            rules == null ? RecipeRules.EMPTY : rules,
            tags,
            cancellation);
    }

    /** Plans a new fluid amount with network recipe rules. */
    public static CraftPlan planFluid(FluidKey fluid, long amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore liveFluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
        BooleanSupplier cancellation) {
        return planFluid(
            fluid,
            amount,
            liveStock,
            source,
            liveFluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            RecipeRules.EMPTY,
            cancellation);
    }

    /** Plans a new fluid amount obeying the network's recipe rules. */
    public static CraftPlan planFluid(FluidKey fluid, long amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore liveFluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
        BooleanSupplier cancellation) {
        return planFluid(
            fluid,
            amount,
            liveStock,
            source,
            liveFluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            rules,
            null,
            cancellation);
    }

    /** Plans a new fluid amount obeying the network's recipe rules and tag rules. */
    public static CraftPlan planFluid(FluidKey fluid, long amount, Map<ItemKey, Long> liveStock, RecipeSource source,
        FluidStore liveFluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags, BooleanSupplier cancellation) {
        if (fluid == null) {
            throw new IllegalArgumentException("fluid");
        }
        Map<ItemKey, Long> planning = planningStock(liveStock, null);
        FluidStore fluids = planningFluids(liveFluids, fluid);
        return CraftPlanner.planFluid(
            fluid,
            amount,
            planning,
            source,
            fluids,
            option,
            Collections.<ItemKey>emptyList(),
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices == null ? RecipeChoices.NONE : choices,
            environment,
            rules == null ? RecipeRules.EMPTY : rules,
            tags,
            cancellation);
    }

    /** Fluid snapshot for planning where the target fluid is removed like a target item. */
    public static FluidStore planningFluids(final FluidStore live, final FluidKey target) {
        if (live == null || target == null) {
            return live == null ? FluidStore.empty() : live;
        }
        return new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                return target.equals(fluid) ? 0L : live.getAmount(fluid);
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                return target.equals(fluid) ? 0L : live.drain(fluid, amount, simulate);
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                return live.fill(fluid, amount, simulate);
            }
        };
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
            Collections.<ItemKey>emptySet());
    }

    /** Plan answer with seed stock and machine-held tools for taught machine recipes. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools) {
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
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            (BooleanSupplier) null);
    }

    /** Plan answer with held tools and machine types whose selectable circuit slot is free. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes) {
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
            freeCircuitTypes,
            RecipeChoices.NONE,
            (BooleanSupplier) null);
    }

    /** Plan answer that obeys the player's fixed choices and marks pinned missing plans. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices choices) {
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
            (BooleanSupplier) null);
    }

    /** Same plan answer with a cancellation check; a cancelled search throws CancellationException. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, BooleanSupplier cancellation) {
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
            cancellation);
    }

    /** Full plan answer with fixed choices and a cancellation check. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices choices, BooleanSupplier cancellation) {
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
            Collections.<String>emptySet(),
            choices,
            cancellation);
    }

    /** Plan answer with free ghost-circuit machine types and fixed choices. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices) {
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
            freeCircuitTypes,
            choices,
            (BooleanSupplier) null);
    }

    /** Plan answer with free ghost-circuit machine types and a cancellation check. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            RecipeChoices.NONE,
            cancellation);
    }

    /** Plan answer with the machines, power and crafters on the network. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, PlanEnvironment environment) {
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
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            environment,
            null);
    }

    /** Plan answer with environment and a cancellation check. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, PlanEnvironment environment, BooleanSupplier cancellation) {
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
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            environment,
            cancellation);
    }

    /** Plan answer with fixed choices and the machines, power and crafters on the network. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices choices, PlanEnvironment environment) {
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
            Collections.<String>emptySet(),
            choices,
            environment,
            null);
    }

    /** Plan answer with fixed choices, environment and optional cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices choices, PlanEnvironment environment, BooleanSupplier cancellation) {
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
            Collections.<String>emptySet(),
            choices,
            environment,
            cancellation);
    }

    /** Full plan answer with held tools, free ghost-circuit machine types, choices and cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Plan answer obeying the network's recipe rules. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules) {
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
            freeCircuitTypes,
            choices,
            rules,
            null);
    }

    /** Full plan answer with network rules and cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules,
        BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            rules,
            cancellation);
    }

    /** Full plan answer with free-circuit types, choices, environment and cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
        BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            choices,
            environment,
            RecipeRules.EMPTY,
            cancellation);
    }

    /** Full plan answer with free-circuit types, choices, environment, rules and cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
        RecipeRules rules, BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            choices,
            environment,
            rules,
            null,
            cancellation);
    }

    /** Full plan answer with free-circuit types, choices, environment, rules, tag rules and cancellation. */
    public static OrderPlanData planAnswer(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
        RecipeRules rules, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags, BooleanSupplier cancellation) {
        ItemKey targetKey = target == null ? null : ItemKey.of(target);
        Map<ItemKey, Long> live = liveStock == null ? Collections.<ItemKey, Long>emptyMap() : liveStock;
        if (target == null || targetKey == null) {
            return OrderPlanData.failed(nonce, null, amount, OrderKeys.REASON_FAILED);
        }
        Map<ItemKey, Long> planning = planningStock(live, targetKey);
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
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
            freeCircuitTypes,
            safeChoices,
            environment,
            rules == null ? RecipeRules.EMPTY : rules,
            tags,
            cancellation);
        boolean pinned = plan != null && !plan.isPossible()
            && (safeChoices.hasChoices() || rules != null && !rules.isEmpty());
        return OrderPlanData.fromPlan(plan, live, planning, targetKey, amount, nonce, pinned)
            .explained(source);
    }
}
