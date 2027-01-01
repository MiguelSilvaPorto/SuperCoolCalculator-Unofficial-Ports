/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Availability rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/CraftSim.java and calc/RecipeBook.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.craft.AvailabilityIndex.FluidNeed;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityIndex.RecipeNode;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityIndex.Slot;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Server side availability pass: a cheap forward closure from the stored items over the reverse
 * ingredient index finds a small candidate set. A compact boolean pass may answer YES quickly on
 * its own; every NO for a candidate that survived the closure is confirmed by the planner's own
 * rules ({@link CraftPlanner#plan}) through the index-backed recipe source. This keeps the filter
 * from drifting from order planning without touching the planner's files.
 *
 * <p>
 * Search limits are the same as {@link CraftPlanner}: depth 64, 4096 steps and 100000 visited
 * nodes per check. What runs into such a limit is not listed. The pass additionally has a wall-clock
 * budget and a cancellation check; candidates left over by an expired budget are given back as
 * unconfirmed. Cancelled passes never report false positives.
 */
public final class AvailabilityChecker {

    public enum Verdict {
        YES,
        NO,
        LIMIT
    }

    public interface CancelCheck {

        boolean isCancelled();
    }

    public static final long DEFAULT_BUDGET_NANOS = 750_000_000L;
    private static final int PACE_MASK = 511;
    private static final long FIRST_QUESTION = 6L;

    private AvailabilityChecker() {}

    public static final class Result {

        private final Set<ItemKey> available;
        private final Set<ItemKey> unconfirmed;
        private final int candidateCount;
        private final int checkedCount;
        private final int confirmedNoCount;
        private final int plannerCheckCount;
        private final int cacheHitCount;
        private final int searchLimitedCount;
        private final long cheapNanos;
        private final long exactNanos;
        private final long totalNanos;
        private final boolean cancelled;
        private final boolean budgetExceeded;
        private final boolean answersOwed;

        Result(Set<ItemKey> available, Set<ItemKey> unconfirmed, int candidateCount, int checkedCount,
            int confirmedNoCount, int plannerCheckCount, int cacheHitCount, int searchLimitedCount, long cheapNanos,
            long exactNanos, long totalNanos, boolean cancelled, boolean budgetExceeded, boolean answersOwed) {
            this.available = Collections.unmodifiableSet(new LinkedHashSet<ItemKey>(available));
            this.unconfirmed = Collections.unmodifiableSet(new LinkedHashSet<ItemKey>(unconfirmed));
            this.candidateCount = candidateCount;
            this.checkedCount = checkedCount;
            this.confirmedNoCount = confirmedNoCount;
            this.plannerCheckCount = plannerCheckCount;
            this.cacheHitCount = cacheHitCount;
            this.searchLimitedCount = searchLimitedCount;
            this.cheapNanos = cheapNanos;
            this.exactNanos = exactNanos;
            this.totalNanos = totalNanos;
            this.cancelled = cancelled;
            this.budgetExceeded = budgetExceeded;
            this.answersOwed = answersOwed;
        }

        public Set<ItemKey> getAvailable() {
            return available;
        }

        /** Candidates for which the time was not enough; the next pass goes on with them. */
        public Set<ItemKey> getUnconfirmed() {
            return unconfirmed;
        }

        public int getCandidateCount() {
            return candidateCount;
        }

        /** Candidates that survived the cheap pass and were handed to the exact check. */
        public int getCheckedCount() {
            return checkedCount;
        }

        /** Candidates ruled out by the planner's rules (not just by the quick pass). */
        public int getConfirmedNoCount() {
            return confirmedNoCount;
        }

        /** Candidates handed to the full planner confirmation in this pass. */
        public int getPlannerCheckCount() {
            return plannerCheckCount;
        }

        /** Candidate verdicts reused from a prior pass with the same snapshot. */
        public int getCacheHitCount() {
            return cacheHitCount;
        }

        public int getSearchLimitedCount() {
            return searchLimitedCount;
        }

        public long getCheapNanos() {
            return cheapNanos;
        }

        public long getExactNanos() {
            return exactNanos;
        }

        public long getTotalNanos() {
            return totalNanos;
        }

        public boolean isCancelled() {
            return cancelled;
        }

        public boolean isBudgetExceeded() {
            return budgetExceeded;
        }

        /** Some refusals are older than the stock and wait for {@link Cache#SWEEP_NANOS}. */
        public boolean isAnswersOwed() {
            return answersOwed;
        }
    }

    /**
     * Computes the available subset of {@code craftableKeys} for one network snapshot.
     *
     * @param graph         recipe graph (base cache index plus optional network machine index)
     * @param stock         snapshot of stored items, counts ignored if zero
     * @param fluids        fluid snapshot (read only)
     * @param option        fluid container option used by the order path ({@link FluidOption#AUTO})
     * @param seedStock     reserved seed stock, as the order path passes live stock
     * @param machineTools  kept tools already in machines
     * @param craftableKeys the existing craftable set; available keys are a subset of it
     * @param budgetNanos   wall-clock budget, zero or negative means immediate timeout
     * @param cancel        checked periodically; null when nothing can cancel
     */
    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<ItemKey> craftableKeys,
        long budgetNanos, CancelCheck cancel) {
        AvailabilityRecipes resolved = graph == null ? AvailabilityRecipes.of(AvailabilityIndex.empty()) : graph;
        return compute(
            resolved,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            craftableKeys,
            RecipeRules.EMPTY,
            null,
            budgetNanos,
            cancel,
            resolved.passCache());
    }

    /** Same pass with the network's free ghost-circuit machine types. */
    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes,
        Set<ItemKey> craftableKeys, long budgetNanos, CancelCheck cancel) {
        AvailabilityRecipes resolved = graph == null ? AvailabilityRecipes.of(AvailabilityIndex.empty()) : graph;
        return compute(
            resolved,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            craftableKeys,
            RecipeRules.EMPTY,
            null,
            budgetNanos,
            cancel,
            resolved.passCache());
    }

    /** Same pass obeying the network's recipe rules. */
    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes,
        Set<ItemKey> craftableKeys, RecipeRules rules, long budgetNanos, CancelCheck cancel) {
        AvailabilityRecipes resolved = graph == null ? AvailabilityRecipes.of(AvailabilityIndex.empty()) : graph;
        return compute(
            resolved,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            craftableKeys,
            rules,
            null,
            budgetNanos,
            cancel,
            resolved.passCache());
    }

    /**
     * Same pass with an optional persistent cache of exact candidate verdicts. Entries are
     * reused only when the recipe graph, stock, fluids, option, seeds and machine tools are
     * equal to the snapshot that produced them; anything else starts a fresh cache generation.
     */
    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<ItemKey> craftableKeys,
        long budgetNanos, CancelCheck cancel, Cache cache) {
        return compute(
            graph,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            craftableKeys,
            budgetNanos,
            cancel,
            cache);
    }

    /** Same cached pass with the network's free ghost-circuit machine types. */
    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes,
        Set<ItemKey> craftableKeys, long budgetNanos, CancelCheck cancel, Cache cache) {
        return compute(
            graph,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            craftableKeys,
            RecipeRules.EMPTY,
            null,
            budgetNanos,
            cancel,
            cache);
    }

    /** Same cached pass obeying the network's recipe rules. */
    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes,
        Set<ItemKey> craftableKeys, RecipeRules rules, long budgetNanos, CancelCheck cancel, Cache cache) {
        return compute(
            graph,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            craftableKeys,
            rules,
            null,
            budgetNanos,
            cancel,
            cache);
    }

    public static Result compute(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes,
        Set<ItemKey> craftableKeys, RecipeRules rules, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags,
        long budgetNanos, CancelCheck cancel, Cache cache) {
        long started = System.nanoTime();
        long deadline = deadline(started, budgetNanos);
        AvailabilityRecipes recipes = graph == null ? AvailabilityRecipes.of(AvailabilityIndex.empty()) : graph;
        RunContext ctx = new RunContext(
            recipes,
            stock,
            fluids == null ? FluidStore.empty() : fluids,
            option == null ? FluidOption.AUTO : option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            rules,
            tags);
        Set<ItemKey> allowed = craftableKeys == null ? Collections.<ItemKey>emptySet() : craftableKeys;
        Cheap cheap = cheapClosure(ctx, deadline, cancel);
        long cheapDone = System.nanoTime();
        LinkedHashSet<ItemKey> available = new LinkedHashSet<ItemKey>();
        LinkedHashSet<ItemKey> unconfirmed = new LinkedHashSet<ItemKey>();
        int allowedCandidates = 0;
        for (ItemKey key : cheap.reachable) {
            if (allowed.contains(key)) {
                allowedCandidates++;
            }
        }
        int checked = 0;
        int confirmedNo = 0;
        int plannerChecks = 0;
        int cacheHits = 0;
        int searchLimited = 0;
        boolean cancelled = cheap.cancelled;
        boolean budgetExceeded = cheap.budgetExceeded;
        Set<ItemKey> denied = new HashSet<ItemKey>();
        if (!cancelled) {
            PassCancel passCancel = new PassCancel(cancel, deadline);
            Map<ItemKey, Known> cachedVerdicts = null;
            if (cache != null && !budgetExceeded
                && !isCancelled(cancel)
                && !Thread.currentThread()
                    .isInterrupted()) {
                cachedVerdicts = cache.prepare(
                    recipes,
                    ctx.option,
                    ctx.baseStock,
                    ctx.seedStock,
                    ctx.machineTools,
                    ctx.freeCircuitTypes,
                    ctx.rulesSignature,
                    ctx.fluids);
            }
            // A plus that may be wrong by now comes first, then what was never asked, and old refusals last. Whether
            // one
            // more of a stored item can be made is asked like an order for it, which does not use up what is there.
            List<ItemKey> settled = new ArrayList<ItemKey>();
            List<ItemKey> doubtful = new ArrayList<ItemKey>();
            List<ItemKey> missing = new ArrayList<ItemKey>();
            List<ItemKey> stored = new ArrayList<ItemKey>();
            List<ItemKey> refused = new ArrayList<ItemKey>();
            for (ItemKey key : cheap.reachable) {
                if (allowed.contains(key)) {
                    Known old = cachedVerdicts == null ? null : cachedVerdicts.get(key);
                    (old != null ? !old.stale ? settled : old.yes ? doubtful : refused
                        : ctx.baseStockCount(key) >= 1L ? stored : missing).add(key);
                }
            }
            List<ItemKey> candidates = settled;
            candidates.addAll(doubtful);
            for (int i = 0; i < missing.size() || i < stored.size(); i++) {
                if (i < stored.size()) {
                    candidates.add(stored.get(i));
                }
                if (i < missing.size()) {
                    candidates.add(missing.get(i));
                }
            }
            candidates.addAll(refused);
            boolean planOnly = ctx.graph.recipeSource() instanceof ReachabilitySource;
            for (ItemKey key : candidates) {
                if (budgetExceeded || isCancelled(cancel)
                    || Thread.currentThread()
                        .isInterrupted()
                    || deadline != 0L && checked > 0 && System.nanoTime() > deadline) {
                    if (isCancelled(cancel) || Thread.currentThread()
                        .isInterrupted()) {
                        cancelled = true;
                    } else {
                        budgetExceeded = true;
                    }
                    break;
                }
                Known cached = cachedVerdicts == null ? null : cachedVerdicts.get(key);
                if (cached != null && !cached.stale) {
                    cacheHits++;
                    if (cached.yes) {
                        available.add(key);
                    } else {
                        denied.add(key);
                    }
                    continue;
                }
                // The first open question of a pass may take longer, so that every pass answers at least one.
                long until = checked == 0 && deadline != 0L ? deadline + budgetNanos * FIRST_QUESTION : deadline;
                passCancel = new PassCancel(cancel, until);
                Search search = new Search(ctx, until, cancel, CraftPlanner.MAX_VISITED_NODES);
                checked++;
                State fresh = new State(ctx);
                fresh.decrementStock(key, ctx.baseStockCount(key));
                // With the finished graph the planner itself is the quicker of the two.
                Verdict verdict = planOnly ? Verdict.NO : search.check(key, 1L, fresh);
                if (search.aborted) {
                    if (isCancelled(cancel) || Thread.currentThread()
                        .isInterrupted()) {
                        cancelled = true;
                    } else {
                        budgetExceeded = true;
                        giveUpWhenAlone(key, checked, cachedVerdicts, denied);
                    }
                    break;
                }
                if (verdict == Verdict.YES && isTrivialPlan(ctx, key)) {
                    available.add(key);
                    if (cachedVerdicts != null) {
                        cachedVerdicts.put(key, Known.YES);
                    }
                    continue;
                }
                if (verdict == Verdict.LIMIT) {
                    searchLimited++;
                    // As in the original: what cannot be worked out is not offered; the order window decides.
                    denied.add(key);
                    if (cachedVerdicts != null) {
                        cachedVerdicts.put(key, Known.GIVEN_UP);
                    }
                    continue;
                }
                plannerChecks++;
                Known[] found = new Known[1];
                PlannerAnswer confirmed = confirmWithPlanner(ctx, key.toStack(1), 1L, true, passCancel, found);
                if (confirmed == PlannerAnswer.CANCELLED) {
                    if (passCancel.cancelHit || isCancelled(cancel)
                        || Thread.currentThread()
                            .isInterrupted()) {
                        cancelled = true;
                    } else {
                        budgetExceeded = true;
                        giveUpWhenAlone(key, checked, cachedVerdicts, denied);
                    }
                    break;
                }
                if (confirmed == PlannerAnswer.LIMIT) {
                    searchLimited++;
                    denied.add(key);
                    if (cachedVerdicts != null) {
                        cachedVerdicts.put(key, Known.GIVEN_UP);
                    }
                } else if (confirmed == PlannerAnswer.YES) {
                    available.add(key);
                    if (cachedVerdicts != null) {
                        cachedVerdicts.put(key, found[0]);
                    }
                } else {
                    denied.add(key);
                    confirmedNo++;
                    if (cachedVerdicts != null) {
                        cachedVerdicts.put(key, found[0]);
                    }
                }
            }
            if (!cancelled && budgetExceeded) {
                // An exhausted budget is neither a yes nor a no: these wait for the next pass.
                for (ItemKey key : cheap.reachable) {
                    if (allowed.contains(key) && !denied.contains(key) && !available.contains(key)) {
                        unconfirmed.add(key);
                    }
                }
            }
        }
        long ended = System.nanoTime();
        return new Result(
            available,
            unconfirmed,
            allowedCandidates,
            checked,
            confirmedNo,
            plannerChecks,
            cacheHits,
            searchLimited,
            cheapDone - started,
            ended - cheapDone,
            ended - started,
            cancelled,
            budgetExceeded,
            cache != null && cache.isOwed());
    }

    /** An item that used up the time of a whole pass by itself would do so in every pass. */
    private static void giveUpWhenAlone(ItemKey key, int checked, Map<ItemKey, Known> verdicts, Set<ItemKey> denied) {
        if (checked == 1 && verdicts != null) {
            verdicts.put(key, Known.GIVEN_UP);
            denied.add(key);
        }
    }

    /**
     * Direct boolean check for one target. The fast boolean pass may answer YES; a NO is
     * confirmed by {@link CraftPlanner#plan} with the same index-backed recipe source.
     */
    public static Verdict canMake(AvailabilityRecipes graph, ItemStack target, long amount, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
        return canMake(
            graph,
            target,
            amount,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet());
    }

    /** Direct check with the network's free ghost-circuit machine types. */
    public static Verdict canMake(AvailabilityRecipes graph, ItemStack target, long amount, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes) {
        return canMake(
            graph,
            target,
            amount,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            RecipeRules.EMPTY);
    }

    /** Direct check obeying the network's recipe rules. */
    public static Verdict canMake(AvailabilityRecipes graph, ItemStack target, long amount, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeRules rules) {
        return canMake(
            graph,
            target,
            amount,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            rules,
            CraftPlanner.MAX_VISITED_NODES,
            0L,
            null);
    }

    public static Verdict canMake(AvailabilityRecipes graph, ItemStack target, long amount, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, long visitLimit,
        long deadlineNanos, CancelCheck cancel) {
        return canMake(
            graph,
            target,
            amount,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            visitLimit,
            deadlineNanos,
            cancel);
    }

    /** Direct check with the network's free ghost-circuit machine types and search limits. */
    public static Verdict canMake(AvailabilityRecipes graph, ItemStack target, long amount, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, long visitLimit, long deadlineNanos, CancelCheck cancel) {
        return canMake(
            graph,
            target,
            amount,
            stock,
            fluids,
            option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            RecipeRules.EMPTY,
            visitLimit,
            deadlineNanos,
            cancel);
    }

    /** Direct check with network rules and search limits. */
    public static Verdict canMake(AvailabilityRecipes graph, ItemStack target, long amount, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeRules rules, long visitLimit, long deadlineNanos, CancelCheck cancel) {
        if (!ToolLogic.isValid(target)) {
            throw new IllegalArgumentException("target must be a non-empty item stack");
        }
        if (amount < 0L) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        ItemKey key = ItemKey.of(target);
        if (key == null) {
            throw new IllegalArgumentException("target has no item key");
        }
        RunContext ctx = new RunContext(
            graph == null ? AvailabilityRecipes.of(AvailabilityIndex.empty()) : graph,
            stock,
            fluids == null ? FluidStore.empty() : fluids,
            option == null ? FluidOption.AUTO : option,
            seedStock,
            machineTools,
            freeCircuitTypes,
            rules,
            null);
        Search search = new Search(
            ctx,
            deadlineNanos,
            cancel,
            visitLimit <= 0L ? CraftPlanner.MAX_VISITED_NODES : visitLimit);
        Verdict verdict = search.check(key, amount, new State(ctx));
        if (search.aborted || verdict == Verdict.LIMIT) {
            return Verdict.LIMIT;
        }
        if (verdict == Verdict.YES && (ctx.baseStockCount(key) >= amount || isTrivialPlan(ctx, key))) {
            return Verdict.YES;
        }
        PlannerAnswer confirmed = confirmWithPlanner(
            ctx,
            target,
            amount,
            false,
            new PassCancel(cancel, deadlineNanos),
            new Known[1]);
        return confirmed == PlannerAnswer.YES ? Verdict.YES
            : confirmed == PlannerAnswer.NO ? Verdict.NO : Verdict.LIMIT;
    }

    private enum PlannerAnswer {
        YES,
        NO,
        LIMIT,
        CANCELLED
    }

    /**
     * True when the reachable recipe graph has one plain recipe per key, one plain template per
     * slot, no tools, fluids or container choices. For that deterministic shape the compact pass
     * and the planner evaluate the same recursive choices, so a quick YES is already the
     * planner's answer without a second full plan.
     */
    private static boolean isTrivialPlan(RunContext ctx, ItemKey targetKey) {
        if (targetKey == null) {
            return true;
        }
        Set<ItemKey> seen = new HashSet<ItemKey>();
        ArrayDeque<ItemKey> queue = new ArrayDeque<ItemKey>();
        queue.add(targetKey);
        while (!queue.isEmpty()) {
            ItemKey key = queue.poll();
            if (!seen.add(key)) {
                continue;
            }
            AvailabilityIndex.RecipeNode only = null;
            int count = 0;
            for (int p = 0; p < ctx.graph.parts()
                .size(); p++) {
                for (AvailabilityIndex.RecipeNode node : ctx.graph.parts()
                    .get(p)
                    .recipesFor(key)) {
                    if (!ctx.recipeAllowed(node)) {
                        continue;
                    }
                    count++;
                    only = node;
                    if (count > 1) {
                        return false;
                    }
                }
            }
            if (count == 0) {
                continue;
            }
            if (only.outputCount <= 0 || only.selfPerRun > 0L
                || only.hasFluidContainer
                || !only.fluidInputs.isEmpty()
                || !only.toolSlots.isEmpty()) {
                return false;
            }
            for (int i = 0; i < only.slots.size(); i++) {
                AvailabilityIndex.Slot slot = only.slots.get(i);
                if (slot.templates.size() != 1) {
                    return false;
                }
                AvailabilityIndex.StackInfo info = slot.templates.get(0);
                if (info.fluidInfo != null || info.empty != null
                    || info.toolKind != null
                    || info.matchKind != null
                    || info.toolStack
                    || info.stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    return false;
                }
                ItemKey next = ItemKey.of(info.stack);
                if (next != null && !seen.contains(next)) {
                    queue.add(next);
                }
            }
        }
        return true;
    }

    private static PlannerAnswer confirmWithPlanner(RunContext ctx, ItemStack target, long amount, boolean oneMore,
        PassCancel cancellation, Known[] found) {
        try {
            // With the finished graph the whole stock is as good as its useful part, and finding that part costs far
            // more.
            boolean whole = ctx.graph.recipeSource() instanceof ReachabilitySource;
            Set<Item> relevant = whole ? null : relevantItems(ctx, ItemKey.of(target));
            Map<ItemKey, Long> stock = whole ? new LinkedHashMap<ItemKey, Long>(ctx.baseStock)
                : stockFor(ctx, relevant);
            if (oneMore) {
                stock.remove(ItemKey.of(target));
            }
            CraftPlan plan = CraftPlanner.plan(
                target,
                amount,
                stock,
                ctx.graph.recipeSource(),
                ctx.fluids,
                ctx.option,
                Collections.<ItemKey>emptyList(),
                whole ? ctx.seedStock : seedFor(ctx, relevant),
                whole ? ctx.machineTools : toolsFor(ctx, relevant),
                ctx.freeCircuitTypes,
                RecipeChoices.NONE,
                ctx.rules,
                cancellation);
            if (plan.isLimitReached()) {
                return PlannerAnswer.LIMIT;
            }
            boolean yes = plan.isPossible() && !plan.hasMissing();
            found[0] = Known.of(plan, yes);
            return yes ? PlannerAnswer.YES : PlannerAnswer.NO;
        } catch (CancellationException e) {
            return PlannerAnswer.CANCELLED;
        } catch (ArithmeticException e) {
            return PlannerAnswer.LIMIT;
        }
    }

    /**
     * Items that can take part in a plan for one target: every reachable recipe, tool pattern
     * and container remainder contributes its item. Unrelated stock, seed and held-tool entries
     * are omitted so the planner does not copy thousands of irrelevant entries per confirmation.
     */
    private static Set<Item> relevantItems(RunContext ctx, ItemKey targetKey) {
        Set<Item> items = new LinkedHashSet<Item>();
        Set<ItemKey> seenKeys = new HashSet<ItemKey>();
        Set<CraftRecipe> seenRecipes = Collections.newSetFromMap(new IdentityHashMap<CraftRecipe, Boolean>());
        ArrayDeque<ItemKey> queue = new ArrayDeque<ItemKey>();
        enqueueRelevantKey(targetKey, queue, seenKeys, items);
        while (!queue.isEmpty()) {
            ItemKey key = queue.poll();
            for (int p = 0; p < ctx.graph.parts()
                .size(); p++) {
                AvailabilityIndex part = ctx.graph.parts()
                    .get(p);
                for (AvailabilityIndex.RecipeNode node : part.recipesFor(key)) {
                    if (!ctx.recipeAllowed(node)) {
                        continue;
                    }
                    visitRelevantNode(ctx, node, queue, seenKeys, seenRecipes, items);
                }
            }
        }
        return items;
    }

    private static Map<ItemKey, Long> stockFor(RunContext ctx, Set<Item> items) {
        Map<ItemKey, Long> filtered = new LinkedHashMap<ItemKey, Long>();
        for (Item item : items) {
            List<ItemKey> keys = ctx.stockKeysForItem(item);
            for (int i = 0; i < keys.size(); i++) {
                ItemKey key = keys.get(i);
                Long value = ctx.baseStock.get(key);
                if (value != null) {
                    filtered.put(key, value);
                }
            }
        }
        return filtered;
    }

    private static Map<ItemKey, Long> seedFor(RunContext ctx, Set<Item> items) {
        Map<ItemKey, Long> filtered = new LinkedHashMap<ItemKey, Long>();
        for (Item item : items) {
            List<ItemKey> keys = ctx.seedKeysForItem(item);
            for (int i = 0; i < keys.size(); i++) {
                ItemKey key = keys.get(i);
                Long value = ctx.seedStock.get(key);
                if (value != null) {
                    filtered.put(key, value);
                }
            }
        }
        return filtered;
    }

    private static Set<ItemKey> toolsFor(RunContext ctx, Set<Item> items) {
        Set<ItemKey> filtered = new LinkedHashSet<ItemKey>();
        for (ItemKey key : ctx.machineTools) {
            if (key != null && key.getItem() != null && items.contains(key.getItem())) {
                filtered.add(key);
            }
        }
        return filtered;
    }

    private static void visitRelevantNode(RunContext ctx, RecipeNode node, Deque<ItemKey> queue, Set<ItemKey> seenKeys,
        Set<CraftRecipe> seenRecipes, Set<Item> items) {
        if (node == null || node.recipe == null || !seenRecipes.add(node.recipe)) {
            return;
        }
        if (node.output != null) {
            enqueueRelevantKey(node.output, queue, seenKeys, items);
        }
        for (int i = 0; i < node.slots.size(); i++) {
            visitRelevantSlot(ctx, node.slots.get(i), false, queue, seenKeys, seenRecipes, items);
        }
        for (int i = 0; i < node.toolSlots.size(); i++) {
            AvailabilityIndex.Slot toolSlot = node.toolSlots.get(i);
            if (toolSlot.circuit && ctx.isFreeCircuit(node)) {
                continue;
            }
            visitRelevantSlot(ctx, toolSlot, true, queue, seenKeys, seenRecipes, items);
        }
    }

    private static void visitRelevantSlot(RunContext ctx, Slot slot, boolean machineTool, Deque<ItemKey> queue,
        Set<ItemKey> seenKeys, Set<CraftRecipe> seenRecipes, Set<Item> items) {
        for (int i = 0; i < slot.templates.size(); i++) {
            visitRelevantStack(ctx, slot.templates.get(i), machineTool, queue, seenKeys, seenRecipes, items);
        }
    }

    private static void visitRelevantStack(RunContext ctx, AvailabilityIndex.StackInfo info, boolean machineTool,
        Deque<ItemKey> queue, Set<ItemKey> seenKeys, Set<CraftRecipe> seenRecipes, Set<Item> items) {
        if (info == null) {
            return;
        }
        Item item = info.stack.getItem();
        if (item != null) {
            items.add(item);
        }
        ItemKey key = ItemKey.of(info.stack);
        if (key != null) {
            enqueueRelevantKey(key, queue, seenKeys, items);
        }
        if (info.stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            ItemStack fallback = info.stack.copy();
            fallback.stackSize = 1;
            fallback.setItemDamage(0);
            enqueueRelevantKey(ItemKey.of(fallback), queue, seenKeys, items);
        }
        if (info.empty != null) {
            visitRelevantStack(ctx, info.empty, false, queue, seenKeys, seenRecipes, items);
        }
        boolean toolLike = info.toolKind != null || info.matchKind != null;
        if (machineTool || info.toolStack || toolLike) {
            for (int p = 0; p < ctx.graph.parts()
                .size(); p++) {
                AvailabilityIndex part = ctx.graph.parts()
                    .get(p);
                for (AvailabilityIndex.RecipeNode matched : part.recipesMatchingOutput(info.stack)) {
                    visitRelevantNode(ctx, matched, queue, seenKeys, seenRecipes, items);
                }
            }
        }
        if (toolLike && item != null) {
            ToolKind kind = info.matchKind != null ? info.matchKind : info.toolKind;
            for (ItemKey stockKey : ctx.stockKeysForItem(item)) {
                if (!ToolLogic.compatible(kind, stockKey.toStack(1))) {
                    continue;
                }
                for (int p = 0; p < ctx.graph.parts()
                    .size(); p++) {
                    AvailabilityIndex part = ctx.graph.parts()
                        .get(p);
                    for (AvailabilityIndex.RecipeNode matched : part.recipesMatchingOutput(stockKey.toStack(1))) {
                        visitRelevantNode(ctx, matched, queue, seenKeys, seenRecipes, items);
                    }
                }
            }
        }
    }

    private static void enqueueRelevantKey(ItemKey key, Deque<ItemKey> queue, Set<ItemKey> seenKeys, Set<Item> items) {
        if (key == null) {
            return;
        }
        if (key.getItem() != null) {
            items.add(key.getItem());
        }
        if (seenKeys.add(key)) {
            queue.add(key);
        }
    }

    /** Cancellation/deadline supplier passed into the planner confirmation search. */
    private static final class PassCancel implements BooleanSupplier {

        private final CancelCheck cancel;
        private final long deadlineNanos;
        private long checks;
        boolean cancelHit;
        boolean timeoutHit;

        PassCancel(CancelCheck cancel, long deadlineNanos) {
            this.cancel = cancel;
            this.deadlineNanos = deadlineNanos;
        }

        @Override
        public boolean getAsBoolean() {
            if (isCancelled(cancel) || Thread.currentThread()
                .isInterrupted()) {
                cancelHit = true;
                return true;
            }
            checks++;
            if (deadlineNanos != 0L && (checks == 1L || (checks & 255L) == 0L) && System.nanoTime() > deadlineNanos) {
                timeoutHit = true;
                return true;
            }
            return false;
        }
    }

    /** One remembered answer and what it rests on, so that a changed stock only reopens what it can have changed. */
    static final class Known {

        /** Found without a plan: any loss of stock reopens it. */
        static final Known YES = new Known(true, null, null, true, false);
        /** Too much work to find out; looked at again with the other refusals. */
        static final Known GIVEN_UP = new Known(false, null, Collections.<ItemKey>emptySet(), false, false);

        final boolean yes;
        /** What the plan takes out of the stock, or null when that is not known exactly. */
        final Map<ItemKey, Long> needs;
        /** What the best try was short of. */
        final Set<ItemKey> lacks;
        final boolean usesFluids;
        final boolean stale;

        private Known(boolean yes, Map<ItemKey, Long> needs, Set<ItemKey> lacks, boolean usesFluids, boolean stale) {
            this.yes = yes;
            this.needs = needs;
            this.lacks = lacks;
            this.usesFluids = usesFluids;
            this.stale = stale;
        }

        static Known of(CraftPlan plan, boolean yes) {
            if (!yes) {
                return new Known(
                    false,
                    null,
                    new HashSet<ItemKey>(
                        plan.getMissingItems()
                            .keySet()),
                    false,
                    false);
            }
            boolean tools = !plan.getTools()
                .isEmpty();
            return new Known(
                true,
                tools ? null : new HashMap<ItemKey, Long>(plan.getItemsTaken()),
                null,
                !plan.getFluidUsed()
                    .isEmpty(),
                false);
        }

        Known reopened() {
            return stale ? this : new Known(yes, needs, lacks, usesFluids, true);
        }

        /** True while the same plan can still be carried out. */
        private boolean covered(Map<ItemKey, Long> stock) {
            for (Map.Entry<ItemKey, Long> need : needs.entrySet()) {
                Long there = stock.get(need.getKey());
                if (there == null || there.longValue() < need.getValue()
                    .longValue()) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * Remembered answers for repeated passes, as in the original. Another recipe set, option, tool set or rule starts
     * again. A changed stock keeps every answer that it cannot have changed: a yes while its own plan is still covered,
     * a no while nothing was added. What was only added to is asked again at most every {@link #SWEEP_NANOS}, unless it
     * is a new kind or just what was short.
     */
    public static final class Cache {

        public static final long SWEEP_NANOS = 10_000_000_000L;

        private List<AvailabilityIndex> parts = Collections.emptyList();
        private FluidOption option;
        private Map<ItemKey, Long> stock = Collections.emptyMap();
        private Map<ItemKey, Long> seedStock = Collections.emptyMap();
        private Set<ItemKey> machineTools = Collections.emptySet();
        private Set<String> freeCircuitTypes = Collections.emptySet();
        private List<FluidKey> fluidKeys = Collections.emptyList();
        private long[] fluidAmounts = new long[0];
        private Map<ItemKey, Known> verdicts = new ConcurrentHashMap<ItemKey, Known>();
        private String rulesSignature = "";
        private boolean owed;
        private long lastSweep = System.nanoTime();

        synchronized boolean isOwed() {
            return owed;
        }

        synchronized Map<ItemKey, Known> prepare(AvailabilityRecipes recipes, FluidOption passOption,
            Map<ItemKey, Long> passStock, Map<ItemKey, Long> passSeedStock, Set<ItemKey> passMachineTools,
            Set<String> passFreeCircuitTypes, String passRulesSignature, FluidStore fluids) {
            return prepare(
                recipes,
                passOption,
                passStock,
                passSeedStock,
                passMachineTools,
                passFreeCircuitTypes,
                passRulesSignature,
                fluids,
                System.nanoTime());
        }

        synchronized Map<ItemKey, Known> prepare(AvailabilityRecipes recipes, FluidOption passOption,
            Map<ItemKey, Long> passStock, Map<ItemKey, Long> passSeedStock, Set<ItemKey> passMachineTools,
            Set<String> passFreeCircuitTypes, String passRulesSignature, FluidStore fluids, long now) {
            List<FluidKey> keys = recipes.fluidKeys();
            String signature = passRulesSignature == null ? "" : passRulesSignature;
            long[] amounts = new long[keys.size()];
            for (int i = 0; i < amounts.length; i++) {
                amounts[i] = fluids.getAmount(keys.get(i));
            }
            boolean sameNetwork = parts.equals(recipes.parts()) && option == passOption
                && machineTools.equals(passMachineTools)
                && freeCircuitTypes.equals(passFreeCircuitTypes)
                && rulesSignature.equals(signature)
                && fluidKeys.equals(keys);
            Map<ItemKey, Known> kept = new ConcurrentHashMap<ItemKey, Known>();
            if (sameNetwork) {
                boolean sweep = now - lastSweep >= SWEEP_NANOS;
                Set<ItemKey> more = new HashSet<ItemKey>();
                boolean newKind = false;
                boolean less = false;
                for (Map<ItemKey, Long>[] pair : pairs(passStock, passSeedStock)) {
                    for (Map.Entry<ItemKey, Long> entry : pair[1].entrySet()) {
                        Long before = pair[0].get(entry.getKey());
                        newKind |= before == null || before.longValue() <= 0L;
                        if (before == null || before.longValue() < entry.getValue()
                            .longValue()) {
                            more.add(entry.getKey());
                        }
                    }
                    for (Map.Entry<ItemKey, Long> entry : pair[0].entrySet()) {
                        Long after = pair[1].get(entry.getKey());
                        less |= after == null || after.longValue() < entry.getValue()
                            .longValue();
                    }
                }
                boolean moreFluid = false;
                boolean lessFluid = false;
                for (int i = 0; i < amounts.length; i++) {
                    newKind |= fluidAmounts[i] <= 0L && amounts[i] > 0L;
                    moreFluid |= amounts[i] > fluidAmounts[i];
                    lessFluid |= amounts[i] < fluidAmounts[i];
                }
                boolean added = moreFluid || !more.isEmpty();
                boolean late = false;
                for (Map.Entry<ItemKey, Known> entry : verdicts.entrySet()) {
                    Known known = entry.getValue();
                    boolean reopen;
                    if (known.yes) {
                        reopen = known.usesFluids && lessFluid
                            || (known.needs == null ? less : less && !known.covered(passStock));
                    } else {
                        reopen = newKind || (added || owed) && sweep || !Collections.disjoint(more, known.lacks);
                        late |= !reopen && !known.stale && (added || owed);
                    }
                    kept.put(entry.getKey(), reopen ? known.reopened() : known);
                }
                if (newKind || sweep && (added || owed)) {
                    lastSweep = now;
                }
                owed = late;
            } else {
                owed = false;
                lastSweep = now;
            }
            parts = new ArrayList<AvailabilityIndex>(recipes.parts());
            option = passOption;
            stock = new LinkedHashMap<ItemKey, Long>(passStock);
            seedStock = new LinkedHashMap<ItemKey, Long>(passSeedStock);
            machineTools = new LinkedHashSet<ItemKey>(passMachineTools);
            freeCircuitTypes = new LinkedHashSet<String>(passFreeCircuitTypes);
            rulesSignature = signature;
            fluidKeys = new ArrayList<FluidKey>(keys);
            fluidAmounts = amounts;
            // A new map each time: a pass that was called off may still write into its own.
            verdicts = kept;
            return verdicts;
        }

        private List<Map<ItemKey, Long>[]> pairs(Map<ItemKey, Long> passStock, Map<ItemKey, Long> passSeedStock) {
            List<Map<ItemKey, Long>[]> result = new ArrayList<Map<ItemKey, Long>[]>(2);
            result.add(pair(stock, passStock));
            if (passSeedStock != passStock || !seedStock.equals(stock)) {
                result.add(pair(seedStock, passSeedStock));
            }
            return result;
        }

        @SuppressWarnings("unchecked")
        private static Map<ItemKey, Long>[] pair(Map<ItemKey, Long> before, Map<ItemKey, Long> after) {
            return new Map[] { before, after };
        }
    }

    private static long deadline(long started, long budgetNanos) {
        if (budgetNanos >= Long.MAX_VALUE / 2L) {
            return 0L;
        }
        if (budgetNanos <= 0L) {
            return started;
        }
        return started + budgetNanos;
    }

    private static boolean isCancelled(CancelCheck cancel) {
        return cancel != null && cancel.isCancelled();
    }

    private static long seedStockCount(RunContext ctx, ItemKey key) {
        Long value = ctx.seedStock.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    private static boolean fluidsReady(RecipeNode node, FluidStore fluids) {
        if (node.fluidInputs.isEmpty()) {
            return true;
        }
        if (fluids == null) {
            return false;
        }
        for (FluidNeed need : node.fluidInputs) {
            if (fluids.getAmount(need.fluid) < need.perRun) {
                return false;
            }
        }
        return true;
    }

    private static final class Cheap {

        final LinkedHashSet<ItemKey> reachable;
        final boolean cancelled;
        final boolean budgetExceeded;

        Cheap(LinkedHashSet<ItemKey> reachable, boolean cancelled, boolean budgetExceeded) {
            this.reachable = reachable;
            this.cancelled = cancelled;
            this.budgetExceeded = budgetExceeded;
        }
    }

    private static final class CheapGuard {

        final CancelCheck cancel;
        final long deadlineNanos;
        long ops;
        boolean cancelled;
        boolean budgetExceeded;

        CheapGuard(CancelCheck cancel, long deadlineNanos) {
            this.cancel = cancel;
            this.deadlineNanos = deadlineNanos;
        }

        void check() {
            if (cancelled || budgetExceeded) {
                return;
            }
            if (isCancelled(cancel) || Thread.currentThread()
                .isInterrupted()) {
                cancelled = true;
            } else if (deadlineNanos != 0L && System.nanoTime() > deadlineNanos) {
                budgetExceeded = true;
            }
        }

        boolean tick() {
            if (cancelled || budgetExceeded) {
                return false;
            }
            if ((++ops & PACE_MASK) == 0L) {
                check();
            }
            return !cancelled && !budgetExceeded;
        }

        boolean stopped() {
            return cancelled || budgetExceeded;
        }
    }

    private static final class ClosureRun {

        final RecipeNode node;
        final boolean[] satisfied;
        int remaining;
        final boolean fluidsReady;
        boolean fired;

        ClosureRun(RecipeNode node, boolean fluidsReady, RunContext ctx, CheapGuard guard) {
            this.node = node;
            this.satisfied = new boolean[node.slots.size() + node.toolSlots.size()];
            this.remaining = node.closureSlots;
            this.fluidsReady = fluidsReady;
            if (node.circuitSlot != null && ctx.isFreeCircuit(node)) {
                satisfied[node.circuitSlot.index] = true;
                if (remaining > 0) {
                    remaining--;
                }
            }
            if (ctx.option != FluidOption.CONTAINER_ONLY) {
                for (int i = 0; i < node.slots.size(); i++) {
                    if (!guard.tick()) {
                        return;
                    }
                    Slot slot = node.slots.get(i);
                    if (node.selfPerRun > 0L && node.ingredientIsOutput[i]) {
                        continue;
                    }
                    for (int t = 0; t < slot.templates.size(); t++) {
                        if (!guard.tick()) {
                            return;
                        }
                        FluidContainerInfo info = slot.templates.get(t).fluidInfo;
                        if (info != null && ctx.fluids.getAmount(info.getFluid()) >= info.getAmount()) {
                            satisfied[slot.index] = true;
                            remaining--;
                            break;
                        }
                    }
                }
            }
        }
    }

    private static Cheap cheapClosure(RunContext ctx, long deadlineNanos, CancelCheck cancel) {
        LinkedHashSet<ItemKey> reachable = new LinkedHashSet<ItemKey>();
        ArrayDeque<ItemKey> queue = new ArrayDeque<ItemKey>();
        CheapGuard guard = new CheapGuard(cancel, deadlineNanos);
        guard.check();
        if (guard.stopped()) {
            return new Cheap(reachable, guard.cancelled, guard.budgetExceeded);
        }
        for (Map.Entry<ItemKey, Long> entry : ctx.baseStock.entrySet()) {
            if (!guard.tick()) {
                return new Cheap(reachable, guard.cancelled, guard.budgetExceeded);
            }
            if (entry.getValue() != null && entry.getValue()
                .longValue() > 0L && reachable.add(entry.getKey())) {
                queue.add(entry.getKey());
            }
        }
        Map<RecipeNode, ClosureRun> runs = new IdentityHashMap<RecipeNode, ClosureRun>();
        Set<RecipeNode> fired = new HashSet<RecipeNode>();
        // Machine-held tools can satisfy machine tool slots, never ordinary ingredients.
        for (ItemKey held : ctx.machineTools) {
            if (held == null) {
                continue;
            }
            if (!guard.tick()) {
                break;
            }
            if (!processCheapKey(ctx, held, true, reachable, queue, runs, fired, guard)) {
                break;
            }
        }
        if (!guard.stopped()) {
            // Recipes that need no item slot at all (fluid-only recipes, or machine self recipes
            // whose only item slots are the seed): check them before processing the queue.
            for (AvailabilityIndex part : ctx.graph.parts()) {
                for (RecipeNode node : part.nodes()) {
                    if (!guard.tick()) {
                        break;
                    }
                    if (!ctx.recipeAllowed(node)) {
                        continue;
                    }
                    if (node.selfPerRun > 0L && node.netGain <= 0L) {
                        continue;
                    }
                    if (node.closureSlots == 0) {
                        if (fluidsReady(node, ctx.fluids) && (node.selfPerRun <= 0L || reachable.contains(node.output)
                            || seedStockCount(ctx, node.output) >= node.selfPerRun)) {
                            fireCheap(ctx, node, reachable, queue, fires(fired, node));
                        }
                    } else if (node.hasFluidContainer || ctx.isFreeCircuit(node)) {
                        ClosureRun run = new ClosureRun(node, fluidsReady(node, ctx.fluids), ctx, guard);
                        if (guard.stopped()) {
                            break;
                        }
                        runs.put(node, run);
                        if (run.remaining <= 0) {
                            maybeFireCheap(ctx, run, reachable, queue, fired);
                        }
                    }
                }
                if (guard.stopped()) {
                    break;
                }
            }
        }
        while (!guard.stopped() && !queue.isEmpty()) {
            if (!guard.tick()) {
                break;
            }
            ItemKey key = queue.poll();
            if (!processCheapKey(ctx, key, false, reachable, queue, runs, fired, guard)) {
                break;
            }
            ItemKey remainder = ctx.containerRemainder(key);
            if (remainder != null && reachable.add(remainder)) {
                queue.add(remainder);
            }
        }
        return new Cheap(reachable, guard.cancelled, guard.budgetExceeded);
    }

    private static Boolean fires(Set<RecipeNode> fired, RecipeNode node) {
        return Boolean.valueOf(fired.add(node));
    }

    private static boolean processCheapKey(RunContext ctx, ItemKey key, boolean toolsOnly,
        LinkedHashSet<ItemKey> reachable, Deque<ItemKey> queue, final Map<RecipeNode, ClosureRun> runs,
        final Set<RecipeNode> fired, final CheapGuard guard) {
        ItemStack stack = key.toStack(1);
        for (AvailabilityIndex part : ctx.graph.parts()) {
            boolean finished = part.visitSlots(key, stack, toolsOnly, new AvailabilityIndex.SlotVisitor() {

                @Override
                public boolean visit(AvailabilityIndex.SlotRef ref) {
                    if (!guard.tick()) {
                        return false;
                    }
                    RecipeNode node = ref.slot.recipe;
                    if (!ctx.recipeAllowed(node)) {
                        return true;
                    }
                    if (node.selfPerRun > 0L && node.netGain <= 0L) {
                        return true;
                    }
                    ClosureRun run = runs.get(node);
                    if (run == null) {
                        if (fired.contains(node)) {
                            return true;
                        }
                        run = new ClosureRun(node, fluidsReady(node, ctx.fluids), ctx, guard);
                        if (guard.stopped()) {
                            return false;
                        }
                        runs.put(node, run);
                    }
                    if (run.fired || run.satisfied[ref.slot.index]) {
                        return true;
                    }
                    run.satisfied[ref.slot.index] = true;
                    run.remaining--;
                    maybeFireCheap(ctx, run, reachable, queue, fired);
                    return true;
                }
            });
            if (!finished) {
                return false;
            }
        }
        return true;
    }

    private static void maybeFireCheap(RunContext ctx, ClosureRun run, LinkedHashSet<ItemKey> reachable,
        Deque<ItemKey> queue, Set<RecipeNode> fired) {
        if (run.fired || run.remaining > 0 || !run.fluidsReady) {
            return;
        }
        RecipeNode node = run.node;
        if (node.selfPerRun > 0L && !reachable.contains(node.output)
            && seedStockCount(ctx, node.output) < node.selfPerRun) {
            return;
        }
        run.fired = true;
        fireCheap(ctx, node, reachable, queue, fires(fired, node));
    }

    private static void fireCheap(RunContext ctx, RecipeNode node, LinkedHashSet<ItemKey> reachable,
        Deque<ItemKey> queue, Boolean claimed) {
        if (claimed == null || !claimed.booleanValue()) {
            return;
        }
        if (ctx.baseStock.containsKey(node.output)) {
            return;
        }
        if (reachable.add(node.output)) {
            queue.add(node.output);
        }
    }

    private static final class RunContext {

        final AvailabilityRecipes graph;
        final Map<ItemKey, Long> baseStock;
        final Map<Item, List<ItemKey>> stockByItem = new IdentityHashMap<Item, List<ItemKey>>();
        final Map<Item, List<ItemKey>> seedByItem = new IdentityHashMap<Item, List<ItemKey>>();
        final FluidStore fluids;
        final FluidOption option;
        final Map<ItemKey, Long> seedStock;
        final Set<ItemKey> machineTools;
        final Set<String> freeCircuitTypes;
        final RecipeRules rules;
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;
        final String rulesSignature;
        final Map<ItemKey, Boolean> preferredAvailableCache = new HashMap<ItemKey, Boolean>();
        final Map<ItemKey, Optional<ItemKey>> containerCache = new HashMap<ItemKey, Optional<ItemKey>>();
        final Map<ItemKey, Boolean> toolStackCache = new HashMap<ItemKey, Boolean>();
        final Map<ItemKey, Map<ToolKind, Long>> remainingUsesCache = new HashMap<ItemKey, Map<ToolKind, Long>>();

        RunContext(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids, FluidOption option,
            Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
            this(graph, stock, fluids, option, seedStock, machineTools, Collections.<String>emptySet());
        }

        RunContext(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids, FluidOption option,
            Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes) {
            this(graph, stock, fluids, option, seedStock, machineTools, freeCircuitTypes, RecipeRules.EMPTY, null);
        }

        RunContext(AvailabilityRecipes graph, Map<ItemKey, Long> stock, FluidStore fluids, FluidOption option,
            Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeRules rules,
            io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
            this.graph = graph;
            Map<ItemKey, Long> stockCopy = new LinkedHashMap<ItemKey, Long>();
            if (stock != null) {
                for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        stockCopy.put(entry.getKey(), entry.getValue());
                    }
                }
            }
            this.baseStock = Collections.unmodifiableMap(stockCopy);
            for (Map.Entry<ItemKey, Long> entry : stockCopy.entrySet()) {
                Item item = entry.getKey()
                    .getItem();
                if (item == null) {
                    continue;
                }
                List<ItemKey> list = stockByItem.get(item);
                if (list == null) {
                    list = new ArrayList<ItemKey>(4);
                    stockByItem.put(item, list);
                }
                list.add(entry.getKey());
            }
            this.fluids = fluids;
            this.option = option;
            Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>();
            if (seedStock != null) {
                for (Map.Entry<ItemKey, Long> entry : seedStock.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        seeds.put(entry.getKey(), entry.getValue());
                    }
                }
            }
            this.seedStock = Collections.unmodifiableMap(seeds);
            for (Map.Entry<ItemKey, Long> entry : seeds.entrySet()) {
                Item item = entry.getKey()
                    .getItem();
                if (item == null) {
                    continue;
                }
                List<ItemKey> list = seedByItem.get(item);
                if (list == null) {
                    list = new ArrayList<ItemKey>(4);
                    seedByItem.put(item, list);
                }
                list.add(entry.getKey());
            }
            Set<ItemKey> tools = new LinkedHashSet<ItemKey>();
            if (machineTools != null) {
                for (ItemKey key : machineTools) {
                    if (key != null) {
                        tools.add(key);
                    }
                }
            }
            this.machineTools = Collections.unmodifiableSet(tools);
            Set<String> freeCircuits = new LinkedHashSet<String>();
            if (freeCircuitTypes != null) {
                for (String type : freeCircuitTypes) {
                    if (type != null && !type.isEmpty()) {
                        freeCircuits.add(type);
                    }
                }
            }
            this.freeCircuitTypes = Collections.unmodifiableSet(freeCircuits);
            this.rules = rules == null ? RecipeRules.EMPTY : rules;
            this.tags = tags;
            this.rulesSignature = this.rules.isEmpty() ? "" : this.rules.encode();
        }

        boolean recipeAllowed(RecipeNode node) {
            if (node == null || node.recipe == null || rules.isEmpty()) {
                return true;
            }
            ItemKey output = node.output;
            String type = node.recipe.getMachineType();
            String typeName = type == null || type.isEmpty() ? RecipeRules.CRAFTING_TYPE : type;
            if (rules.forbidsRecipe(output, typeName) || rules.forbidsRecipeId(output, node.recipe.getId())) {
                return false;
            }
            if (type != null && rules.forbidsMachine(type, type)) {
                return false;
            }
            String pick = rules.preferredRecipe(output);
            if (pick != null && !pick.equals(node.recipe.getId()) && hasAllowedPick(output, pick)) {
                return false;
            }
            return true;
        }

        private boolean hasAllowedPick(ItemKey output, String pick) {
            Boolean cached = preferredAvailableCache.get(output);
            if (cached != null) {
                return cached.booleanValue();
            }
            boolean found = false;
            for (AvailabilityIndex part : graph.parts()) {
                for (RecipeNode candidate : part.recipesFor(output)) {
                    if (candidate == null || candidate.recipe == null || !pick.equals(candidate.recipe.getId())) {
                        continue;
                    }
                    String type = candidate.recipe.getMachineType();
                    String typeName = type == null || type.isEmpty() ? RecipeRules.CRAFTING_TYPE : type;
                    if (rules.forbidsRecipe(output, typeName)
                        || rules.forbidsRecipeId(output, candidate.recipe.getId())) {
                        continue;
                    }
                    if (type != null && rules.forbidsMachine(type, type)) {
                        continue;
                    }
                    found = true;
                    break;
                }
                if (found) {
                    break;
                }
            }
            preferredAvailableCache.put(output, Boolean.valueOf(found));
            return found;
        }

        boolean isFreeCircuit(RecipeNode node) {
            if (node == null || node.circuitSlot == null
                || node.recipe == null
                || !node.recipe.isMachineRecipe()
                || !node.recipe.isCircuitFree()) {
                return false;
            }
            String type = node.recipe.getMachineType();
            return type != null && freeCircuitTypes.contains(type);
        }

        long baseStockCount(ItemKey key) {
            Long value = baseStock.get(key);
            return value == null ? 0L : value.longValue();
        }

        List<ItemKey> stockKeysForItem(Item item) {
            List<ItemKey> list = stockByItem.get(item);
            return list == null ? Collections.<ItemKey>emptyList() : list;
        }

        List<ItemKey> seedKeysForItem(Item item) {
            List<ItemKey> list = seedByItem.get(item);
            return list == null ? Collections.<ItemKey>emptyList() : list;
        }

        boolean isToolStack(ItemKey key) {
            Boolean cached = toolStackCache.get(key);
            if (cached == null) {
                boolean value = ToolLogic.isToolStack(key.toStack(1));
                cached = Boolean.valueOf(value);
                toolStackCache.put(key, cached);
            }
            return cached.booleanValue();
        }

        ItemKey containerRemainder(ItemKey key) {
            Optional<ItemKey> cached = containerCache.get(key);
            if (cached == null) {
                ItemKey remainder = null;
                if (!isToolStack(key)) {
                    ItemStack result = ToolLogic.containerItem(key.toStack(1));
                    if (result != null) {
                        remainder = ItemKey.of(result);
                    }
                }
                cached = Optional.ofNullable(remainder);
                containerCache.put(key, cached);
            }
            return cached.orElse(null);
        }

        long remainingUses(ItemKey key, ToolKind kind) {
            Map<ToolKind, Long> byKind = remainingUsesCache.get(key);
            if (byKind == null) {
                byKind = new HashMap<ToolKind, Long>();
                remainingUsesCache.put(key, byKind);
            }
            Long value = byKind.get(kind);
            if (value == null) {
                value = Long.valueOf(ToolLogic.remainingUses(key.toStack(1), kind));
                byKind.put(kind, value);
            }
            return value.longValue();
        }
    }

    private static final class State {

        final RunContext ctx;
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Long> produced = new LinkedHashMap<ItemKey, Long>();
        final Map<FluidKey, Long> fluidRemaining = new LinkedHashMap<FluidKey, Long>();
        final List<ActiveTool> activeTools = new ArrayList<ActiveTool>();
        final Set<ItemKey> path = new LinkedHashSet<ItemKey>();
        final Set<ItemKey> usedToolStates = new LinkedHashSet<ItemKey>();
        int steps;

        State(RunContext ctx) {
            this.ctx = ctx;
        }

        State copy() {
            State copy = new State(ctx);
            copy.stock.putAll(stock);
            copy.produced.putAll(produced);
            copy.fluidRemaining.putAll(fluidRemaining);
            for (ActiveTool tool : activeTools) {
                copy.activeTools.add(new ActiveTool(tool.kind, tool.state.copy()));
            }
            copy.path.addAll(path);
            copy.usedToolStates.addAll(usedToolStates);
            copy.steps = steps;
            return copy;
        }

        long stockCount(ItemKey key) {
            Long delta = stock.get(key);
            if (delta != null) {
                return delta.longValue();
            }
            return ctx.baseStockCount(key);
        }

        long producedCount(ItemKey key) {
            Long value = produced.get(key);
            return value == null ? 0L : value.longValue();
        }

        long available(ItemKey key) {
            return Math.addExact(stockCount(key), producedCount(key));
        }

        void decrementStock(ItemKey key, long amount) {
            long updated = stockCount(key) - amount;
            stock.put(key, Long.valueOf(updated <= 0L ? 0L : updated));
        }

        void addProduced(ItemKey key, long amount) {
            if (amount <= 0L) {
                return;
            }
            long updated = Math.addExact(producedCount(key), amount);
            produced.put(key, Long.valueOf(updated));
        }

        void decrementProduced(ItemKey key, long amount) {
            long updated = producedCount(key) - amount;
            if (updated <= 0L) {
                produced.remove(key);
            } else {
                produced.put(key, Long.valueOf(updated));
            }
        }

        long fluidAvailable(FluidKey fluid) {
            Long loaded = fluidRemaining.get(fluid);
            if (loaded == null) {
                long amount = ctx.fluids.getAmount(fluid);
                if (amount < 0L) {
                    amount = 0L;
                }
                fluidRemaining.put(fluid, Long.valueOf(amount));
                return amount;
            }
            return loaded.longValue();
        }

        void setFluid(FluidKey fluid, long amount) {
            fluidRemaining.put(fluid, Long.valueOf(Math.max(0L, amount)));
        }
    }

    private static final class ActiveTool {

        final ToolKind kind;
        ItemStack state;

        ActiveTool(ToolKind kind, ItemStack state) {
            this.kind = kind;
            this.state = state;
        }
    }

    private static final class Selection {

        final ItemKey key;
        final boolean fromProduced;
        final long remaining;
        final int rank;

        Selection(ItemKey key, boolean fromProduced, long remaining, int rank) {
            this.key = key;
            this.fromProduced = fromProduced;
            this.remaining = remaining;
            this.rank = rank;
        }
    }

    private static final class Abort extends RuntimeException {

        static final Abort INSTANCE = new Abort();

        private Abort() {
            super(null, null, false, false);
        }
    }

    private static final class Search {

        final RunContext ctx;
        final long deadlineNanos;
        final CancelCheck cancel;
        final long visitLimit;
        long visited;
        boolean limitHit;
        boolean aborted;
        long ops;

        Search(RunContext ctx, long deadlineNanos, CancelCheck cancel, long visitLimit) {
            this.ctx = ctx;
            this.deadlineNanos = deadlineNanos;
            this.cancel = cancel;
            this.visitLimit = visitLimit;
        }

        void pace() {
            if ((++ops & PACE_MASK) == 0L) {
                if (cancel != null && cancel.isCancelled() || Thread.currentThread()
                    .isInterrupted()) {
                    aborted = true;
                    throw Abort.INSTANCE;
                }
                if (deadlineNanos != 0L && System.nanoTime() > deadlineNanos) {
                    aborted = true;
                    throw Abort.INSTANCE;
                }
            }
        }

        Verdict check(ItemKey targetKey, long amount, State state) {
            try {
                long taken = takeFromPool(state, targetKey, amount);
                long need = amount - taken;
                if (need > 0L) {
                    State next = ensureAvailable(state, targetKey, need, 0);
                    if (next == null) {
                        return limitHit ? Verdict.LIMIT : Verdict.NO;
                    }
                    state = next;
                    long received = takeFromPool(state, targetKey, need);
                    if (received != need) {
                        return limitHit ? Verdict.LIMIT : Verdict.NO;
                    }
                }
                return Verdict.YES;
            } catch (ArithmeticException e) {
                limitHit = true;
                return Verdict.LIMIT;
            } catch (Abort e) {
                return Verdict.LIMIT;
            }
        }

        State ensureAvailable(State state, ItemKey key, long needed, int depth) {
            pace();
            if (needed <= 0L) {
                return state;
            }
            if (depth > CraftPlanner.MAX_DEPTH) {
                limitHit = true;
                return null;
            }
            if (++visited > visitLimit) {
                limitHit = true;
                return null;
            }
            long available = state.available(key);
            if (available >= needed) {
                return state;
            }
            long shortage = needed - available;
            if (state.path.contains(key)) {
                return null;
            }
            for (AvailabilityIndex part : ctx.graph.parts()) {
                List<AvailabilityIndex.RecipeNode> nodes = part.recipesFor(key);
                if (nodes.isEmpty()) {
                    continue;
                }
                for (int n = 0; n < nodes.size(); n++) {
                    AvailabilityIndex.RecipeNode node = nodes.get(n);
                    if (!ctx.recipeAllowed(node)) {
                        continue;
                    }
                    if (!key.equals(node.output) || node.outputCount <= 0) {
                        continue;
                    }
                    long selfPerRun = node.selfPerRun;
                    long netGain = (long) node.outputCount - selfPerRun;
                    if (selfPerRun > 0L && netGain <= 0L) {
                        continue;
                    }
                    if (state.steps >= CraftPlanner.MAX_STEPS) {
                        limitHit = true;
                        break;
                    }
                    try {
                        long times;
                        long outTotal;
                        if (selfPerRun > 0L) {
                            times = ceilDiv(shortage, netGain);
                            outTotal = Math.multiplyExact(times, netGain);
                        } else {
                            times = ceilDiv(shortage, (long) node.outputCount);
                            outTotal = Math.multiplyExact(times, (long) node.outputCount);
                        }
                        State trial = state.copy();
                        trial.path.add(key);
                        boolean failed = false;
                        if (selfPerRun > 0L) {
                            long seeds = Math.addExact(state.available(key), seedStockCount(ctx, key));
                            if (seeds < selfPerRun) {
                                failed = true;
                            }
                        }
                        if (!failed) {
                            for (int t = 0; t < node.toolSlots.size(); t++) {
                                AvailabilityIndex.Slot toolSlot = node.toolSlots.get(t);
                                if (toolSlot.circuit && ctx.isFreeCircuit(node)) {
                                    continue;
                                }
                                if (toolAvailable(trial, toolSlot)) {
                                    continue;
                                }
                                ItemKey toolKey = representativeToolKey(toolSlot);
                                if (toolKey == null) {
                                    failed = true;
                                    break;
                                }
                                State toolState = ensureAvailable(trial, toolKey, 1L, depth + 1);
                                if (toolState == null) {
                                    failed = true;
                                    break;
                                }
                                trial = toolState;
                            }
                        }
                        if (!failed) {
                            for (int i = 0; i < node.slots.size(); i++) {
                                if (selfPerRun > 0L && node.ingredientIsOutput[i]) {
                                    continue;
                                }
                                State next = supplyIngredient(trial, node.slots.get(i), times, depth + 1);
                                if (next == null) {
                                    failed = true;
                                    break;
                                }
                                trial = next;
                            }
                        }
                        if (!failed) {
                            for (int f = 0; f < node.fluidInputs.size(); f++) {
                                AvailabilityIndex.FluidNeed fluidNeed = node.fluidInputs.get(f);
                                long need = Math.multiplyExact(fluidNeed.perRun, times);
                                long fluidAvailable = trial.fluidAvailable(fluidNeed.fluid);
                                long used = Math.min(need, fluidAvailable);
                                if (used > 0L) {
                                    trial.setFluid(fluidNeed.fluid, fluidAvailable - used);
                                }
                                if (used < need) {
                                    failed = true;
                                    break;
                                }
                            }
                        }
                        if (failed) {
                            continue;
                        }
                        trial.addProduced(key, outTotal);
                        trial.steps++;
                        trial.path.remove(key);
                        return trial;
                    } catch (ArithmeticException e) {
                        limitHit = true;
                    }
                }
            }
            return null;
        }

        State supplyIngredient(State state, AvailabilityIndex.Slot slot, long uses, int depth) {
            if (uses <= 0L) {
                return state;
            }
            pace();
            if (depth > CraftPlanner.MAX_DEPTH) {
                limitHit = true;
                return null;
            }
            if (++visited > visitLimit) {
                limitHit = true;
                return null;
            }
            List<AvailabilityIndex.StackInfo> templates = slot.templates;
            LinkedHashMap<ToolKind, List<ItemStack>> toolKinds = new LinkedHashMap<ToolKind, List<ItemStack>>();
            List<AvailabilityIndex.StackInfo> filled = new ArrayList<AvailabilityIndex.StackInfo>();
            for (int i = 0; i < templates.size(); i++) {
                AvailabilityIndex.StackInfo info = templates.get(i);
                if (info.toolKind != null) {
                    List<ItemStack> list = toolKinds.get(info.toolKind);
                    if (list == null) {
                        list = new ArrayList<ItemStack>();
                        toolKinds.put(info.toolKind, list);
                    }
                    list.add(info.stack);
                } else if (info.fluidInfo != null) {
                    filled.add(info);
                }
            }
            if (toolKinds.isEmpty()) {
                for (int i = 0; i < templates.size(); i++) {
                    AvailabilityIndex.StackInfo info = templates.get(i);
                    if (info.stack.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
                        continue;
                    }
                    List<ItemKey> pool = poolKeysForItem(state, info.stack.getItem());
                    for (int p = 0; p < pool.size(); p++) {
                        ItemStack candidate = pool.get(p)
                            .toStack(1);
                        if (ToolLogic.regularMatch(info.stack, candidate) && ToolLogic.isToolStack(candidate)) {
                            ToolKind kind = ToolLogic.describe(candidate);
                            if (kind != null && kind.accepts(candidate)) {
                                List<ItemStack> list = toolKinds.get(kind);
                                if (list == null) {
                                    list = new ArrayList<ItemStack>();
                                    toolKinds.put(kind, list);
                                }
                                list.add(info.stack);
                                break;
                            }
                        }
                    }
                    if (toolKinds.isEmpty()) {
                        ItemStack probe = info.stack.copy();
                        probe.stackSize = 1;
                        probe.setItemDamage(0);
                        if (ToolLogic.isToolStack(probe)) {
                            ToolKind kind = ToolLogic.describe(probe);
                            if (kind != null) {
                                List<ItemStack> list = new ArrayList<ItemStack>();
                                list.add(info.stack);
                                toolKinds.put(kind, list);
                            }
                        }
                    }
                }
            }
            for (Map.Entry<ToolKind, List<ItemStack>> entry : toolKinds.entrySet()) {
                State outcome = supplyToolKind(state, entry.getKey(), slot.acceptedStacks, uses, depth);
                if (outcome != null) {
                    return outcome;
                }
            }
            if (ctx.option != FluidOption.CONTAINER_ONLY) {
                for (int i = 0; i < filled.size(); i++) {
                    State outcome = supplyFilledTemplate(state, filled.get(i), uses, depth);
                    if (outcome != null) {
                        return outcome;
                    }
                }
            }
            List<AvailabilityIndex.StackInfo> plain = new ArrayList<AvailabilityIndex.StackInfo>();
            for (int i = 0; i < templates.size(); i++) {
                AvailabilityIndex.StackInfo info = templates.get(i);
                if (info.toolKind != null) {
                    continue;
                }
                if (ctx.option == FluidOption.FLUID_ONLY && info.fluidInfo != null) {
                    continue;
                }
                plain.add(info);
            }
            if (!plain.isEmpty()) {
                return supplyPlainItems(state, plain, uses, depth, true, false);
            }
            return null;
        }

        private List<ItemKey> poolKeysForItem(State state, Item item) {
            List<ItemKey> keys = new ArrayList<ItemKey>();
            for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .longValue() > 0L
                    && entry.getKey()
                        .getItem() == item) {
                    keys.add(entry.getKey());
                }
            }
            List<ItemKey> stock = ctx.stockKeysForItem(item);
            for (int i = 0; i < stock.size(); i++) {
                ItemKey key = stock.get(i);
                if (state.stockCount(key) > 0L) {
                    keys.add(key);
                }
            }
            return keys;
        }

        private State supplyPlainItems(State state, List<AvailabilityIndex.StackInfo> templates, long uses, int depth,
            boolean addRemainder, boolean strictNbt) {
            State work = state.copy();
            long remaining = uses;
            for (int t = 0; t < templates.size() && remaining > 0L; t++) {
                AvailabilityIndex.StackInfo template = templates.get(t);
                LinkedHashSet<ItemKey> keys = matchingKeys(work, template, strictNbt);
                for (ItemKey key : keys) {
                    if (remaining <= 0L) {
                        break;
                    }
                    if (ctx.isToolStack(key)) {
                        continue;
                    }
                    long available = work.available(key);
                    if (available <= 0L) {
                        continue;
                    }
                    long take = Math.min(available, remaining);
                    long got = takeFromPool(work, key, take);
                    if (got <= 0L) {
                        continue;
                    }
                    remaining -= got;
                    if (addRemainder) {
                        addContainerRemainder(work, key, got);
                    }
                }
            }
            if (remaining <= 0L) {
                return work;
            }
            LinkedHashSet<ItemKey> candidates = new LinkedHashSet<ItemKey>();
            for (int t = 0; t < templates.size(); t++) {
                ItemStack copy = templates.get(t).stack.copy();
                copy.stackSize = 1;
                if (copy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    copy.setItemDamage(0);
                }
                ItemKey key = ItemKey.of(copy);
                if (key != null) {
                    candidates.add(key);
                }
            }
            for (ItemKey candidate : candidates) {
                pace();
                State trial = work.copy();
                State ensured = ensureAvailable(trial, candidate, remaining, depth + 1);
                if (ensured == null) {
                    continue;
                }
                trial = ensured;
                long available = trial.available(candidate);
                if (available < remaining) {
                    continue;
                }
                long got = takeFromPool(trial, candidate, remaining);
                if (got < remaining) {
                    continue;
                }
                if (addRemainder) {
                    addContainerRemainder(trial, candidate, got);
                }
                return trial;
            }
            return null;
        }

        private LinkedHashSet<ItemKey> matchingKeys(State state, AvailabilityIndex.StackInfo template,
            boolean strictNbt) {
            LinkedHashSet<ItemKey> keys = new LinkedHashSet<ItemKey>();
            for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .longValue() > 0L && keyMatches(template, entry.getKey(), strictNbt)) {
                    keys.add(entry.getKey());
                }
            }
            List<ItemKey> stock = ctx.stockKeysForItem(template.stack.getItem());
            for (int i = 0; i < stock.size(); i++) {
                ItemKey key = stock.get(i);
                if (state.stockCount(key) > 0L && !ToolLogic.precious(template.stack, key.toStack(1).stackTagCompound)
                    && keyMatches(template, key, strictNbt)) {
                    keys.add(key);
                }
            }
            return keys;
        }

        private boolean keyMatches(AvailabilityIndex.StackInfo template, ItemKey key, boolean strictNbt) {
            ItemStack candidate = key.toStack(1);
            if (strictNbt) {
                return ToolLogic.exactMatch(template.stack, candidate);
            }
            return template.matches(candidate);
        }

        private State supplyFilledTemplate(State state, AvailabilityIndex.StackInfo filled, long uses, int depth) {
            FluidContainerInfo info = filled.fluidInfo;
            if (ctx.option == FluidOption.CONTAINER_ONLY) {
                return supplyPlainItems(state, Collections.singletonList(filled), uses, depth, true, false);
            }
            if (info.recipeReturnsEmpty()) {
                return supplyFluidWithReturnedContainer(state, filled, uses, depth);
            }
            return supplyFluidWithConsumedContainer(state, filled, uses, depth);
        }

        private State supplyFluidWithReturnedContainer(State state, AvailabilityIndex.StackInfo filled, long uses,
            int depth) {
            FluidContainerInfo info = filled.fluidInfo;
            FluidKey fluid = info.getFluid();
            long perUse = info.getAmount();
            State work = state.copy();
            if (ctx.option == FluidOption.FLUID_ONLY) {
                long total = Math.multiplyExact(uses, perUse);
                long available = work.fluidAvailable(fluid);
                if (available < total) {
                    return null;
                }
                work.setFluid(fluid, available - total);
                return work;
            }
            long available = work.fluidAvailable(fluid);
            long fluidUses = Math.min(uses, available / perUse);
            long fluidAmount = Math.multiplyExact(fluidUses, perUse);
            if (fluidAmount > 0L) {
                work.setFluid(fluid, available - fluidAmount);
            }
            long remaining = uses - fluidUses;
            if (remaining > 0L) {
                State plain = supplyPlainItems(work, Collections.singletonList(filled), remaining, depth, true, false);
                if (plain == null) {
                    return null;
                }
                work = plain;
            }
            return work;
        }

        private State supplyFluidWithConsumedContainer(State state, AvailabilityIndex.StackInfo filled, long uses,
            int depth) {
            FluidContainerInfo info = filled.fluidInfo;
            FluidKey fluid = info.getFluid();
            long perUse = info.getAmount();
            if (ctx.option == FluidOption.FLUID_ONLY) {
                return supplyConsumedFluidOnly(state, filled, uses, depth);
            }
            long availableFluid = state.fluidAvailable(fluid);
            long maxFluidUses = Math.min(uses, availableFluid / perUse);
            if (maxFluidUses > 0L && filled.empty != null) {
                State fluidWork = state.copy();
                State emptyOutcome = supplyPlainItems(
                    fluidWork,
                    Collections.singletonList(filled.empty),
                    maxFluidUses,
                    depth,
                    false,
                    true);
                if (emptyOutcome != null) {
                    fluidWork = emptyOutcome;
                    long remaining = uses - maxFluidUses;
                    boolean ok = true;
                    if (remaining > 0L) {
                        State filledOutcome = supplyPlainItems(
                            fluidWork,
                            Collections.singletonList(filled),
                            remaining,
                            depth,
                            true,
                            false);
                        if (filledOutcome != null) {
                            fluidWork = filledOutcome;
                        } else {
                            ok = false;
                        }
                    }
                    if (ok) {
                        long fluidAmount = Math.multiplyExact(maxFluidUses, perUse);
                        long have = fluidWork.fluidAvailable(fluid);
                        if (have >= fluidAmount) {
                            fluidWork.setFluid(fluid, have - fluidAmount);
                            return fluidWork;
                        }
                    }
                }
            }
            if (maxFluidUses > 0L && filled.empty != null) {
                long stockEmptyUses = Math.min(maxFluidUses, exactAvailableCount(state, filled.empty));
                if (stockEmptyUses > 0L && stockEmptyUses < maxFluidUses) {
                    State mixedWork = state.copy();
                    State emptyOutcome = supplyPlainItems(
                        mixedWork,
                        Collections.singletonList(filled.empty),
                        stockEmptyUses,
                        depth,
                        false,
                        true);
                    if (emptyOutcome != null) {
                        mixedWork = emptyOutcome;
                        long remaining = uses - stockEmptyUses;
                        boolean ok = true;
                        if (remaining > 0L) {
                            State filledOutcome = supplyPlainItems(
                                mixedWork,
                                Collections.singletonList(filled),
                                remaining,
                                depth,
                                true,
                                false);
                            if (filledOutcome != null) {
                                mixedWork = filledOutcome;
                            } else {
                                ok = false;
                            }
                        }
                        if (ok) {
                            long fluidAmount = Math.multiplyExact(stockEmptyUses, perUse);
                            long have = mixedWork.fluidAvailable(fluid);
                            if (have >= fluidAmount) {
                                mixedWork.setFluid(fluid, have - fluidAmount);
                                return mixedWork;
                            }
                        }
                    }
                }
            }
            State containerWork = state.copy();
            State containerOutcome = supplyPlainItems(
                containerWork,
                Collections.singletonList(filled),
                uses,
                depth,
                true,
                false);
            if (containerOutcome != null) {
                return containerOutcome;
            }
            return null;
        }

        private State supplyConsumedFluidOnly(State state, AvailabilityIndex.StackInfo filled, long uses, int depth) {
            FluidContainerInfo info = filled.fluidInfo;
            State work = state.copy();
            if (filled.empty == null) {
                return null;
            }
            State emptyOutcome = supplyPlainItems(
                work,
                Collections.singletonList(filled.empty),
                uses,
                depth,
                false,
                true);
            if (emptyOutcome == null) {
                return null;
            }
            work = emptyOutcome;
            long total = Math.multiplyExact(uses, info.getAmount());
            long available = work.fluidAvailable(info.getFluid());
            if (available < total) {
                return null;
            }
            work.setFluid(info.getFluid(), available - total);
            return work;
        }

        private long exactAvailableCount(State state, AvailabilityIndex.StackInfo template) {
            long total = 0L;
            LinkedHashSet<ItemKey> keys = matchingKeys(state, template, true);
            for (ItemKey key : keys) {
                total = Math.addExact(total, state.available(key));
            }
            return total;
        }

        private long takeFromPool(State state, ItemKey key, long amount) {
            long remaining = amount;
            long fromProduced = Math.min(state.producedCount(key), remaining);
            if (fromProduced > 0L) {
                state.decrementProduced(key, fromProduced);
                remaining -= fromProduced;
            }
            long fromStock = Math.min(state.stockCount(key), remaining);
            if (fromStock > 0L) {
                state.decrementStock(key, fromStock);
                remaining -= fromStock;
            }
            return amount - remaining;
        }

        private void addContainerRemainder(State state, ItemKey key, long count) {
            if (ctx.isToolStack(key)) {
                return;
            }
            ItemKey remainder = ctx.containerRemainder(key);
            if (remainder == null) {
                return;
            }
            state.addProduced(remainder, Math.multiplyExact(count, 1L));
        }

        private ItemKey representativeToolKey(AvailabilityIndex.Slot toolSlot) {
            if (toolSlot == null) {
                return null;
            }
            if (toolSlot.circuit) {
                return toolSlot.templates.isEmpty() ? null : ItemKey.of(toolSlot.templates.get(0).stack);
            }
            for (int i = 0; i < toolSlot.templates.size(); i++) {
                AvailabilityIndex.StackInfo template = toolSlot.templates.get(i);
                ItemKey key = ItemKey.of(template.stack);
                if (ToolLogic.describe(template.stack) != null && key != null) {
                    return key;
                }
                for (AvailabilityIndex part : ctx.graph.parts()) {
                    for (AvailabilityIndex.RecipeNode node : part.nodes()) {
                        if (node == null || node.recipe == null || !ctx.recipeAllowed(node)) {
                            continue;
                        }
                        ItemStack output = node.recipe.getOutput();
                        if (ToolLogic.regularMatch(template.stack, output) && ToolLogic.describeKnown(output) != null) {
                            if (node.output != null) {
                                return node.output;
                            }
                        }
                    }
                }
                if ((template.stack.stackTagCompound != null && !template.stack.stackTagCompound.hasNoTags()
                    || template.stack.isItemStackDamageable()) && key != null) {
                    return key;
                }
            }
            return toolSlot.templates.isEmpty() ? null : ItemKey.of(toolSlot.templates.get(0).stack);
        }

        private boolean toolAvailable(State state, AvailabilityIndex.Slot toolSlot) {
            for (int t = 0; t < toolSlot.templates.size(); t++) {
                AvailabilityIndex.StackInfo template = toolSlot.templates.get(t);
                ItemKey key = ItemKey.of(template.stack);
                if (key == null) {
                    continue;
                }
                if (ctx.machineTools.contains(key) || state.available(key) > 0L) {
                    return true;
                }
                List<ItemKey> stock = ctx.stockKeysForItem(template.stack.getItem());
                for (int i = 0; i < stock.size(); i++) {
                    ItemKey stockKey = stock.get(i);
                    if (state.stockCount(stockKey) > 0L && template.matches(stockKey.toStack(1))) {
                        return true;
                    }
                }
                for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
                    if (entry.getValue() != null && entry.getValue()
                        .longValue() > 0L
                        && template.matches(
                            entry.getKey()
                                .toStack(1))) {
                        return true;
                    }
                }
                for (ItemKey held : ctx.machineTools) {
                    if (held != null && template.matches(held.toStack(1))) {
                        return true;
                    }
                }
            }
            return false;
        }

        private State supplyToolKind(State state, ToolKind kind, List<ItemStack> templates, long uses, int depth) {
            State work = state.copy();
            long remaining = uses;
            while (remaining > 0L) {
                pace();
                ActiveTool active = findActiveTool(work, kind);
                if (active == null) {
                    Selection selected = selectToolCandidate(work, kind, templates);
                    if (selected == null) {
                        ItemStack freshTemplate = kind.getTemplate();
                        freshTemplate.stackSize = 1;
                        ItemKey freshKey = ItemKey.of(freshTemplate);
                        if (freshKey == null) {
                            return null;
                        }
                        State ensured = ensureAvailable(work, freshKey, 1L, depth + 1);
                        if (ensured == null) {
                            return null;
                        }
                        work = ensured;
                        if (work.available(freshKey) < 1L) {
                            return null;
                        }
                        takeOneProducedFirst(work, freshKey);
                        active = new ActiveTool(kind, freshKey.toStack(1));
                        work.activeTools.add(active);
                    } else {
                        takeSelected(work, selected);
                        active = new ActiveTool(kind, selected.key.toStack(1));
                        work.activeTools.add(active);
                    }
                }
                ItemKey currentKey = ItemKey.of(active.state);
                if (currentKey != null) {
                    work.usedToolStates.add(currentKey);
                }
                ItemStack next = ToolLogic.useTool(active.state, kind);
                if (next == null) {
                    work.activeTools.remove(active);
                } else {
                    active.state = next;
                    ItemKey nextKey = ItemKey.of(next);
                    if (nextKey != null) {
                        work.usedToolStates.add(nextKey);
                    }
                }
                remaining--;
            }
            return work;
        }

        private static ActiveTool findActiveTool(State state, ToolKind kind) {
            for (int i = 0; i < state.activeTools.size(); i++) {
                ActiveTool tool = state.activeTools.get(i);
                if (tool.kind.equals(kind)) {
                    return tool;
                }
            }
            return null;
        }

        private void takeOneProducedFirst(State state, ItemKey key) {
            if (state.producedCount(key) > 0L) {
                state.decrementProduced(key, 1L);
            } else if (state.stockCount(key) > 0L) {
                state.decrementStock(key, 1L);
            }
        }

        private void takeSelected(State state, Selection selection) {
            if (selection.fromProduced) {
                state.decrementProduced(selection.key, 1L);
            } else {
                state.decrementStock(selection.key, 1L);
            }
        }

        private Selection selectToolCandidate(State state, ToolKind kind, List<ItemStack> templates) {
            List<Selection> candidates = new ArrayList<Selection>();
            for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .longValue() > 0L) {
                    addToolCandidate(candidates, entry.getKey(), true, state, kind, templates);
                }
            }
            List<ItemKey> stock = ctx.stockKeysForItem(kind.getItem());
            for (int i = 0; i < stock.size(); i++) {
                ItemKey key = stock.get(i);
                if (state.stockCount(key) > 0L) {
                    addToolCandidate(candidates, key, false, state, kind, templates);
                }
            }
            if (candidates.isEmpty()) {
                return null;
            }
            boolean allKnown = true;
            for (int i = 0; i < candidates.size(); i++) {
                if (candidates.get(i).remaining < 0L) {
                    allKnown = false;
                    break;
                }
            }
            Selection best = null;
            for (int i = 0; i < candidates.size(); i++) {
                Selection candidate = candidates.get(i);
                if (best == null) {
                    best = candidate;
                    continue;
                }
                boolean better;
                if (allKnown) {
                    if (candidate.remaining != best.remaining) {
                        better = candidate.remaining < best.remaining;
                    } else {
                        better = compareFallback(candidate, best) < 0;
                    }
                } else {
                    int fallback = compareFallback(candidate, best);
                    if (fallback != 0) {
                        better = fallback < 0;
                    } else if (candidate.remaining >= 0L && best.remaining >= 0L
                        && candidate.remaining != best.remaining) {
                            better = candidate.remaining < best.remaining;
                        } else {
                            better = false;
                        }
                }
                if (better) {
                    best = candidate;
                }
            }
            return best;
        }

        private void addToolCandidate(List<Selection> candidates, ItemKey key, boolean fromProduced, State state,
            ToolKind kind, List<ItemStack> templates) {
            ItemStack stack = key.toStack(1);
            if (!kind.accepts(stack)) {
                return;
            }
            int rank;
            if (state.usedToolStates.contains(key)) {
                rank = 0;
            } else if (!ToolLogic.isPristine(stack, templates)) {
                rank = 1;
            } else {
                rank = 2;
            }
            long remaining = ctx.remainingUses(key, kind);
            candidates.add(new Selection(key, fromProduced, remaining, rank));
        }

        private static int compareFallback(Selection first, Selection second) {
            if (first.rank != second.rank) {
                return first.rank < second.rank ? -1 : 1;
            }
            return 0;
        }
    }

    private static long ceilDiv(long amount, long unit) {
        if (amount <= 0L) {
            return 0L;
        }
        return (amount - 1L) / unit + 1L;
    }
}
