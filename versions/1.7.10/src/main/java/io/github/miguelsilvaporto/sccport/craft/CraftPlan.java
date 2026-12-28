package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable result of {@link CraftPlanner}: steps and exact storage/fluid deltas. */
public final class CraftPlan {

    private final ItemKey targetKey;
    private final FluidKey targetFluid;
    private final long targetAmount;
    private final boolean possible;
    private final PlanProblem problem;
    private final String problemMessage;
    private final List<CraftStep> steps;
    private final Map<ItemKey, Long> itemsTaken;
    private final Map<ItemKey, Long> itemsLeft;
    private final Map<ItemKey, Long> leftovers;
    private final Map<FluidKey, Long> fluidUsed;
    private final Map<FluidKey, Long> fluidsLeft;
    private final Map<ItemKey, Long> missingItems;
    private final Map<FluidKey, Long> missingFluids;
    private final List<ToolSummary> tools;
    private final List<ToolDetail> toolDetails;
    private final double materialCost;

    CraftPlan(ItemKey targetKey, long targetAmount, boolean possible, PlanProblem problem, List<CraftStep> steps,
        Map<ItemKey, Long> itemsTaken, Map<ItemKey, Long> itemsLeft, Map<FluidKey, Long> fluidUsed,
        Map<ItemKey, Long> missingItems, Map<FluidKey, Long> missingFluids, List<ToolSummary> tools) {
        this(
            targetKey,
            targetAmount,
            possible,
            problem,
            null,
            steps,
            itemsTaken,
            itemsLeft,
            fluidUsed,
            missingItems,
            missingFluids,
            tools,
            0.0D);
    }

    CraftPlan(ItemKey targetKey, long targetAmount, boolean possible, PlanProblem problem, String problemMessage,
        List<CraftStep> steps, Map<ItemKey, Long> itemsTaken, Map<ItemKey, Long> itemsLeft,
        Map<FluidKey, Long> fluidUsed, Map<ItemKey, Long> missingItems, Map<FluidKey, Long> missingFluids,
        List<ToolSummary> tools) {
        this(
            targetKey,
            targetAmount,
            possible,
            problem,
            problemMessage,
            steps,
            itemsTaken,
            itemsLeft,
            fluidUsed,
            missingItems,
            missingFluids,
            tools,
            0.0D);
    }

    CraftPlan(ItemKey targetKey, long targetAmount, boolean possible, PlanProblem problem, String problemMessage,
        List<CraftStep> steps, Map<ItemKey, Long> itemsTaken, Map<ItemKey, Long> itemsLeft,
        Map<FluidKey, Long> fluidUsed, Map<ItemKey, Long> missingItems, Map<FluidKey, Long> missingFluids,
        List<ToolSummary> tools, double materialCost) {
        this(
            targetKey,
            targetAmount,
            possible,
            problem,
            problemMessage,
            steps,
            itemsTaken,
            itemsLeft,
            fluidUsed,
            missingItems,
            missingFluids,
            tools,
            Collections.<ToolDetail>emptyList(),
            materialCost);
    }

    CraftPlan(ItemKey targetKey, long targetAmount, boolean possible, PlanProblem problem, String problemMessage,
        List<CraftStep> steps, Map<ItemKey, Long> itemsTaken, Map<ItemKey, Long> itemsLeft,
        Map<FluidKey, Long> fluidUsed, Map<ItemKey, Long> missingItems, Map<FluidKey, Long> missingFluids,
        List<ToolSummary> tools, List<ToolDetail> toolDetails, double materialCost) {
        this(
            targetKey,
            null,
            targetAmount,
            possible,
            problem,
            problemMessage,
            steps,
            itemsTaken,
            itemsLeft,
            fluidUsed,
            Collections.<FluidKey, Long>emptyMap(),
            missingItems,
            missingFluids,
            tools,
            toolDetails,
            materialCost);
    }

    CraftPlan(ItemKey targetKey, FluidKey targetFluid, long targetAmount, boolean possible, PlanProblem problem,
        String problemMessage, List<CraftStep> steps, Map<ItemKey, Long> itemsTaken, Map<ItemKey, Long> itemsLeft,
        Map<FluidKey, Long> fluidUsed, Map<FluidKey, Long> fluidsLeft, Map<ItemKey, Long> missingItems,
        Map<FluidKey, Long> missingFluids, List<ToolSummary> tools, List<ToolDetail> toolDetails,
        double materialCost) {
        this.targetKey = targetKey;
        this.targetFluid = targetFluid;
        this.targetAmount = targetAmount;
        this.possible = possible;
        this.problem = problem == null ? PlanProblem.NONE : problem;
        this.problemMessage = problemMessage;
        this.materialCost = materialCost;
        this.steps = Collections.unmodifiableList(new ArrayList<CraftStep>(steps));
        this.itemsTaken = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(itemsTaken));
        this.itemsLeft = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(itemsLeft));
        this.fluidUsed = Collections.unmodifiableMap(new LinkedHashMap<FluidKey, Long>(fluidUsed));
        this.fluidsLeft = Collections.unmodifiableMap(new LinkedHashMap<FluidKey, Long>(fluidsLeft));
        Map<ItemKey, Long> extra = new LinkedHashMap<ItemKey, Long>(itemsLeft);
        if (targetKey != null && targetAmount > 0) {
            Long current = extra.get(targetKey);
            if (current != null) {
                long remaining = current.longValue() - targetAmount;
                if (remaining > 0) {
                    extra.put(targetKey, Long.valueOf(remaining));
                } else {
                    extra.remove(targetKey);
                }
            }
        }
        this.leftovers = Collections.unmodifiableMap(extra);
        this.missingItems = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(missingItems));
        this.missingFluids = Collections.unmodifiableMap(new LinkedHashMap<FluidKey, Long>(missingFluids));
        this.tools = Collections.unmodifiableList(new ArrayList<ToolSummary>(tools));
        this.toolDetails = Collections
            .unmodifiableList(new ArrayList<ToolDetail>(toolDetails == null ? Collections.<ToolDetail>emptyList() : toolDetails));
    }

    /**
     * A possible plan carrying only the net deltas stored in a crafter job; used when a job
     * finishes on the server thread. Step progress lives in the job, not in this plan.
     */
    public static CraftPlan deltas(ItemKey targetKey, long targetAmount, Map<ItemKey, Long> itemsTaken,
        Map<ItemKey, Long> itemsLeft, Map<FluidKey, Long> fluidUsed) {
        return new CraftPlan(
            targetKey,
            targetAmount,
            true,
            PlanProblem.NONE,
            Collections.<CraftStep>emptyList(),
            itemsTaken == null ? Collections.<ItemKey, Long>emptyMap() : itemsTaken,
            itemsLeft == null ? Collections.<ItemKey, Long>emptyMap() : itemsLeft,
            fluidUsed == null ? Collections.<FluidKey, Long>emptyMap() : fluidUsed,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<FluidKey, Long>emptyMap(),
            Collections.<ToolSummary>emptyList());
    }

    public ItemKey getTargetKey() {
        return targetKey;
    }

    /** The fluid asked for when this is a fluid order plan, else null. */
    public FluidKey getTargetFluid() {
        return targetFluid;
    }

    public boolean isFluidTarget() {
        return targetFluid != null;
    }

    public long getTargetAmount() {
        return targetAmount;
    }

    public boolean isPossible() {
        return possible;
    }

    public PlanProblem getProblem() {
        return problem;
    }

    /** Optional human-readable reason for a failed problem, such as why recipes are not ready. */
    public String getProblemMessage() {
        return problemMessage;
    }

    public boolean isLimitReached() {
        return problem == PlanProblem.DEPTH_LIMIT || problem == PlanProblem.STEP_LIMIT
            || problem == PlanProblem.VISITED_LIMIT
            || problem == PlanProblem.ARITHMETIC_OVERFLOW;
    }

    public boolean hasMissing() {
        return !missingItems.isEmpty() || !missingFluids.isEmpty();
    }

    public List<CraftStep> getSteps() {
        return steps;
    }

    /** Items that must leave the stock when the plan is executed. */
    public Map<ItemKey, Long> getItemsTaken() {
        return itemsTaken;
    }

    public Map<ItemKey, Long> getItemsTakenFromStock() {
        return itemsTaken;
    }

    /** Every item that enters the storage at the end, including the requested target. */
    public Map<ItemKey, Long> getItemsLeft() {
        return itemsLeft;
    }

    /** Items entering the storage beyond the requested target amount. */
    public Map<ItemKey, Long> getLeftovers() {
        return leftovers;
    }

    /** Fluid that must be drained from the store, in mB. */
    public Map<FluidKey, Long> getFluidUsed() {
        return fluidUsed;
    }

    /** Fluids produced by the plan and still left in the network, in mB. */
    public Map<FluidKey, Long> getFluidsLeft() {
        return fluidsLeft;
    }

    /** Base item materials still missing, with exact counts. */
    public Map<ItemKey, Long> getMissingItems() {
        return missingItems;
    }

    /** Missing fluids in mB, keyed by fluid and NBT. */
    public Map<FluidKey, Long> getMissingFluids() {
        return missingFluids;
    }

    public List<ToolSummary> getTools() {
        return tools;
    }

    /** Concrete tools of the plan with their material and material cost. */
    public List<ToolDetail> getToolDetails() {
        return toolDetails;
    }

    /** Weighted raw-stock cost selected by the planner (stock fractions plus tool wear). */
    public double getMaterialCost() {
        return materialCost;
    }

    public ToolSummary getToolSummary(ToolKind kind) {
        for (ToolSummary summary : tools) {
            if (summary.getKind()
                .equals(kind)) {
                return summary;
            }
        }
        return null;
    }
}
