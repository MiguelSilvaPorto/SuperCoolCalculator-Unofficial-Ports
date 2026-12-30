/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Checks whether the network can hold every fluid output of a machine order before it starts
 * (report 387).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;

/** Pure check of the fluid storage room demanded by the machine steps of a plan. */
public final class FluidOutputStorage {

    private FluidOutputStorage() {}

    /**
     * Room each fluid needs beyond what is stored now: the most there is at one time when the steps run one
     * after the other. What a step uses is taken before its outputs come, so it frees room.
     */
    public static Map<FluidKey, Long> requiredFluidStorage(CraftPlan plan) {
        Map<FluidKey, Long> stored = new LinkedHashMap<FluidKey, Long>();
        Map<FluidKey, Long> most = new LinkedHashMap<FluidKey, Long>();
        if (plan == null) {
            return Collections.unmodifiableMap(most);
        }
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null) {
                continue;
            }
            for (Map.Entry<FluidKey, Long> used : step.getFluidUsed()
                .entrySet()) {
                change(stored, used.getKey(), -used.getValue());
            }
            if (!step.getRecipe()
                .isMachineRecipe()) {
                continue;
            }
            for (Map.Entry<FluidKey, Long> output : step.getRecipe()
                .getFluidOutputs()
                .entrySet()) {
                long now = change(stored, output.getKey(), times(output.getValue(), step.getTimes()));
                Long before = most.get(output.getKey());
                if (now > 0L && (before == null || before < now)) {
                    most.put(output.getKey(), now);
                }
            }
        }
        return Collections.unmodifiableMap(most);
    }

    private static long change(Map<FluidKey, Long> stored, FluidKey fluid, long amount) {
        Long before = stored.get(fluid);
        long now = before == null ? amount
            : amount > 0L && before > Long.MAX_VALUE - amount ? Long.MAX_VALUE : before + amount;
        stored.put(fluid, now);
        return now;
    }

    private static long times(long amount, long times) {
        if (amount <= 0L || times <= 0L) {
            return 0L;
        }
        return amount > Long.MAX_VALUE / times ? Long.MAX_VALUE : amount * times;
    }

    /** First fluid the storage cannot accept completely, or null when every output fits. */
    public static FluidKey missingFluidStorage(CraftPlan plan, FluidStore store) {
        FluidStore target = store == null ? FluidStore.empty() : store;
        for (Map.Entry<FluidKey, Long> entry : requiredFluidStorage(plan).entrySet()) {
            long required = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (required <= 0L) {
                continue;
            }
            long accepted;
            try {
                accepted = target.fill(entry.getKey(), required, true);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Fluid output storage operation failed",
                    ignored);
                accepted = 0L;
            }
            if (accepted < required) {
                return entry.getKey();
            }
        }
        return null;
    }

    /** True when every machine step's fluid output has room in the storage. */
    public static boolean hasEnoughFluidStorage(CraftPlan plan, FluidStore store) {
        return missingFluidStorage(plan, store) == null;
    }
}
