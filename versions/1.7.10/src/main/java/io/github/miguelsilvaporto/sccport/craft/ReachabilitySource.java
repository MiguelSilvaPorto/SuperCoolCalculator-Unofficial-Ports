package io.github.miguelsilvaporto.sccport.craft;

import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Optional fast forward-closure view of a recipe source for the planner: which items, templates
 * and fluids can possibly be made from a stock and the available machines, ignoring counts and
 * craft costs. Sources that can build this cheaply implement it; the planner uses it only to skip
 * branches that can never lead to a possible plan.
 */
public interface ReachabilitySource {

    /** What can possibly be made from a stock; all queries are over-approximations. */
    interface Reachable {

        boolean contains(ItemKey key);

        boolean containsTemplate(ItemStack template);

        boolean containsFluid(FluidKey fluid);
    }

    /**
     * Computes the forward closure for this stock and environment. Callers must not mutate the
     * maps or sets while it runs.
     */
    Reachable computeReachable(Map<ItemKey, Long> stock, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, FluidStore fluids, PlanEnvironment environment, BooleanSupplier cancelled);
}
