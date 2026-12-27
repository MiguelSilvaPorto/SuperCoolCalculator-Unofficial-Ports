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
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;

/** Pure check of the fluid storage room demanded by the machine steps of a plan. */
public final class FluidOutputStorage {

    private FluidOutputStorage() {}

    /** Total fluid output per fluid key over all machine steps of {@code plan}. */
    public static Map<FluidKey, Long> requiredFluidStorage(CraftPlan plan) {
        Map<FluidKey, Long> totals = new LinkedHashMap<FluidKey, Long>();
        if (plan == null) {
            return Collections.unmodifiableMap(totals);
        }
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null
                || !step.getRecipe()
                    .isMachineRecipe()) {
                continue;
            }
            CraftRecipe recipe = step.getRecipe();
            Map<FluidKey, Long> outputs = recipe.getFluidOutputs();
            long times = Math.max(0L, step.getTimes());
            if (outputs == null || outputs.isEmpty() || times <= 0L) {
                continue;
            }
            for (Map.Entry<FluidKey, Long> entry : outputs.entrySet()) {
                FluidKey fluid = entry.getKey();
                Long perRun = entry.getValue();
                if (fluid == null || perRun == null || perRun.longValue() <= 0L) {
                    continue;
                }
                long total;
                try {
                    total = Math.multiplyExact(perRun.longValue(), times);
                } catch (ArithmeticException overflow) {
                    total = Long.MAX_VALUE;
                }
                Long current = totals.get(fluid);
                long base = current == null ? 0L : current.longValue();
                long sum = base > Long.MAX_VALUE - total ? Long.MAX_VALUE : base + total;
                totals.put(fluid, Long.valueOf(sum));
            }
        }
        return Collections.unmodifiableMap(totals);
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
