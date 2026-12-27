package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Plans how to obtain an item amount from stock, crafting missing pieces recursively. Planning
 * only reads its inputs; nothing in the stock maps is changed.
 *
 * <p>
 * Preferred-material ordering follows the choice idea in SCC 1.7.3 {@code ItemGraph.pickFrom}
 * and {@code CalcSettings.preferredKeys}. Step coalescing and dependency ordering are adapted from
 * SCC 1.7.3 {@code CraftSim.compact}; original work by XxRonaldxX (MIT).
 */
public final class CraftPlanner {

    public static final int MAX_DEPTH = 64;
    public static final int MAX_STEPS = 4096;
    public static final int MAX_VISITED_NODES = 100000;
    private static final int SHALLOW_VISITED_NODES = 20000;
    private static final int[] SHALLOW_LEVELS = { 6, 4, 2, 1 };

    private final RecipeSource source;
    private final FluidStore fluidStore;
    private final FluidOption fluidOption;
    private final List<ItemKey> preferred;
    private final Map<ItemKey, Long> seedStock;
    private final Set<ItemKey> machineTools;
    private final RecipeChoices choices;
    private long visited;
    private long visitLimit = MAX_VISITED_NODES;
    /** Ingredients deeper than this are not crafted any more, only reported as missing. */
    private int horizon = Integer.MAX_VALUE;
    private boolean circleIsMissing;

    private CraftPlanner(RecipeSource source, FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferred,
        Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, RecipeChoices choices) {
        this.source = source;
        this.fluidStore = fluidStore;
        this.fluidOption = fluidOption;
        this.preferred = preferred;
        this.seedStock = seedStock;
        this.machineTools = machineTools;
        this.choices = choices == null ? RecipeChoices.NONE : choices;
    }

    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source) {
        return plan(target, amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
    }

    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption) {
        return plan(target, amount, stock, source, fluidStore, fluidOption, Collections.<ItemKey>emptyList());
    }

    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems) {
        return plan(
            target,
            amount,
            stock,
            source,
            fluidStore,
            fluidOption,
            preferredItems,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet());
    }

    /**
     * Plans with seeds and tools that machines already hold. {@code seedStock} supplies the
     * reserved seed of self-consuming machine recipes without counting toward the ordered amount;
     * {@code machineTools} are the kept tools already in machines (rule 6 / report 422).
     */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools) {
        return plan(
            target,
            amount,
            stock,
            source,
            fluidStore,
            fluidOption,
            preferredItems,
            seedStock,
            machineTools,
            RecipeChoices.NONE);
    }

    /**
     * Plans with fixed player choices. A fixed recipe is the only recipe tried for its output and
     * a fixed ingredient only accepts its chosen item; neither ever falls back silently when it
     * cannot be used.
     */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices recipeChoices) {
        if (!ToolLogic.isValid(target)) {
            throw new IllegalArgumentException("target must be a non-empty item stack");
        }
        if (amount < 0L) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        if (source == null) {
            throw new IllegalArgumentException("recipe source must not be null");
        }
        ItemKey targetKey = ItemKey.of(target);
        if (targetKey == null) {
            throw new IllegalArgumentException("target has no item key");
        }
        if (!source.isReady()) {
            return impossible(
                targetKey,
                amount,
                PlanProblem.RECIPES_NOT_READY,
                source.getNotReadyReason(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap());
        }
        List<ItemKey> preferred = new ArrayList<ItemKey>();
        if (preferredItems != null) {
            for (ItemKey key : preferredItems) {
                if (key != null) {
                    preferred.add(key);
                }
            }
        }
        Map<ItemKey, Long> stored = stock == null ? Collections.<ItemKey, Long>emptyMap() : stock;
        Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>();
        if (seedStock != null) {
            for (Map.Entry<ItemKey, Long> entry : seedStock.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    seeds.put(
                        entry.getKey(),
                        Long.valueOf(
                            entry.getValue()
                                .longValue()));
                }
            }
        }
        Set<ItemKey> heldTools = new LinkedHashSet<ItemKey>();
        if (machineTools != null) {
            for (ItemKey key : machineTools) {
                if (key != null) {
                    heldTools.add(key);
                }
            }
        }
        CraftPlanner planner = new CraftPlanner(
            source,
            fluidStore == null ? FluidStore.empty() : fluidStore,
            fluidOption == null ? FluidOption.AUTO : fluidOption,
            Collections.unmodifiableList(preferred),
            Collections.unmodifiableMap(seeds),
            Collections.unmodifiableSet(heldTools),
            recipeChoices);
        CraftPlan plan = planner.run(targetKey, amount, stored);
        if (plan.getProblem() != PlanProblem.RECIPE_LOOP) {
            return plan;
        }
        // Diamonds come from diamond blocks, which come from diamonds: say what is missing instead of "no recipe".
        planner.visited = 0L;
        planner.circleIsMissing = true;
        CraftPlan explained = planner.run(targetKey, amount, stored);
        return !explained.isPossible() && explained.hasMissing() ? explained : plan;
    }

    /**
     * In a large pack the full search can give up before it knows the answer. A shallow search then still finds a
     * short way, or tells the player what is missing instead of only "too complex".
     */
    private CraftPlan run(ItemKey targetKey, long amount, Map<ItemKey, Long> stockInput) {
        CraftPlan full = search(targetKey, amount, stockInput);
        if (full.getProblem() != PlanProblem.VISITED_LIMIT && full.getProblem() != PlanProblem.DEPTH_LIMIT) {
            return full;
        }
        for (int levels : SHALLOW_LEVELS) {
            visited = 0L;
            visitLimit = SHALLOW_VISITED_NODES;
            horizon = levels;
            CraftPlan shallow = search(targetKey, amount, stockInput);
            if (shallow.isPossible() || shallow.hasMissing()) {
                return shallow;
            }
        }
        return full;
    }

    private CraftPlan search(ItemKey targetKey, long amount, Map<ItemKey, Long> stockInput) {
        if (amount == 0L) {
            return new CraftPlan(
                targetKey,
                amount,
                true,
                PlanProblem.NONE,
                Collections.<CraftStep>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap(),
                Collections.<ToolSummary>emptyList());
        }
        State state = new State();
        for (Map.Entry<ItemKey, Long> entry : stockInput.entrySet()) {
            ItemKey key = entry.getKey();
            Long value = entry.getValue();
            if (key != null && value != null && value.longValue() > 0L) {
                state.stock.put(key, Long.valueOf(value.longValue()));
            }
        }
        Map<ItemKey, Long> initialStock = new LinkedHashMap<ItemKey, Long>(state.stock);
        try {
            long need = amount;
            long taken = consumeFromPool(state, targetKey, need);
            if (taken > 0L) {
                addMap(state.delivered, targetKey, taken);
                need -= taken;
            }
            if (need > 0L) {
                Outcome outcome = ensureAvailable(state, targetKey, need, 0);
                if (!outcome.isSuccess()) {
                    PlanProblem problem = outcome.failure.problem == null ? PlanProblem.RECIPE_LOOP
                        : outcome.failure.problem;
                    return impossible(
                        targetKey,
                        amount,
                        problem,
                        Collections.<ItemKey, Long>emptyMap(),
                        Collections.<FluidKey, Long>emptyMap());
                }
                state = outcome.state;
                long received = consumeFromPool(state, targetKey, need);
                if (received != need) {
                    return impossible(
                        targetKey,
                        amount,
                        PlanProblem.RECIPE_LOOP,
                        Collections.<ItemKey, Long>emptyMap(),
                        Collections.<FluidKey, Long>emptyMap());
                }
                addMap(state.delivered, targetKey, received);
            }
            if (state.hasMissing()) {
                return impossible(targetKey, amount, PlanProblem.NONE, state.missingItems, state.missingFluids);
            }
            for (ActiveTool tool : state.activeTools) {
                ItemKey wornKey = ItemKey.of(tool.state);
                if (wornKey != null) {
                    addProduced(state, wornKey, 1L);
                    ToolCounter counter = toolCounter(state, tool.kind);
                    counter.toolsReturned = Math.addExact(counter.toolsReturned, 1L);
                }
            }
            for (Map.Entry<ItemKey, Long> entry : state.delivered.entrySet()) {
                addProduced(
                    state,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            Map<ItemKey, Long> itemsTaken = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : initialStock.entrySet()) {
                long remaining = countOf(state.stock, entry.getKey());
                long consumed = entry.getValue()
                    .longValue() - remaining;
                if (consumed > 0L) {
                    itemsTaken.put(entry.getKey(), Long.valueOf(consumed));
                }
            }
            Map<ItemKey, Long> itemsLeft = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
                if (entry.getValue()
                    .longValue() > 0L) {
                    itemsLeft.put(entry.getKey(), entry.getValue());
                }
            }
            Map<FluidKey, Long> fluidUsed = new LinkedHashMap<FluidKey, Long>();
            for (Map.Entry<FluidKey, Long> entry : state.fluidConsumed.entrySet()) {
                if (entry.getValue()
                    .longValue() > 0L) {
                    fluidUsed.put(entry.getKey(), entry.getValue());
                }
            }
            List<ToolSummary> tools = new ArrayList<ToolSummary>();
            for (Map.Entry<ToolKind, ToolCounter> entry : state.toolCounters.entrySet()) {
                ToolCounter counter = entry.getValue();
                tools.add(
                    new ToolSummary(
                        entry.getKey(),
                        counter.usesNeeded,
                        counter.toolsTaken,
                        counter.toolsCrafted,
                        counter.toolsBroken,
                        counter.toolsReturned));
            }
            return new CraftPlan(
                targetKey,
                amount,
                true,
                PlanProblem.NONE,
                compactSteps(state.steps),
                itemsTaken,
                itemsLeft,
                fluidUsed,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap(),
                tools);
        } catch (ArithmeticException e) {
            return impossible(
                targetKey,
                amount,
                PlanProblem.ARITHMETIC_OVERFLOW,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap());
        }
    }

    private static CraftPlan impossible(ItemKey targetKey, long amount, PlanProblem problem,
        Map<ItemKey, Long> missingItems, Map<FluidKey, Long> missingFluids) {
        return impossible(targetKey, amount, problem, null, missingItems, missingFluids);
    }

    private static CraftPlan impossible(ItemKey targetKey, long amount, PlanProblem problem, String problemMessage,
        Map<ItemKey, Long> missingItems, Map<FluidKey, Long> missingFluids) {
        return new CraftPlan(
            targetKey,
            amount,
            false,
            problem,
            problemMessage,
            Collections.<CraftStep>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<FluidKey, Long>emptyMap(),
            missingItems,
            missingFluids,
            Collections.<ToolSummary>emptyList());
    }

    private Outcome ensureAvailable(State state, ItemKey key, long needed, int depth) {
        if (needed <= 0L) {
            return Outcome.success(state, new Contribution());
        }
        if (depth > MAX_DEPTH) {
            return Outcome.failure(Failure.limit(PlanProblem.DEPTH_LIMIT));
        }
        if (++visited > visitLimit) {
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        long available = available(state, key);
        if (available >= needed) {
            return Outcome.success(state, new Contribution());
        }
        long shortage = needed - available;
        if (state.path.contains(key)) {
            return Outcome.failure(Failure.cycle());
        }
        if (depth >= horizon) {
            State next = state.copy();
            addMissingItem(next, key, shortage);
            addProduced(next, key, shortage);
            return Outcome.success(next, new Contribution());
        }
        List<CraftRecipe> recipes = source.recipesFor(key);
        String fixedRecipeId = choices.fixedRecipe(key);
        if (fixedRecipeId != null) {
            CraftRecipe fixedRecipe = recipeWithId(recipes, fixedRecipeId);
            if (fixedRecipe == null) {
                // The fixed recipe is gone or cannot be built: say the item is missing and never
                // quietly take another route.
                State next = state.copy();
                addMissingItem(next, key, shortage);
                addProduced(next, key, shortage);
                return Outcome.success(next, new Contribution());
            }
            recipes = Collections.singletonList(fixedRecipe);
        }
        State bestState = null;
        long bestScore = Long.MAX_VALUE;
        boolean attempted = false;
        boolean sawLimit = false;
        PlanProblem limitProblem = null;
        boolean sawCycle = false;
        ItemKey missingTool = null;
        ItemKey noSeedKey = null;
        long noSeedNeed = 0L;
        if (recipes != null) {
            for (CraftRecipe recipe : recipes) {
                if (recipe == null) {
                    continue;
                }
                if (!key.equals(recipe.getOutputKey())) {
                    continue;
                }
                int outCount = recipe.getOutputCount();
                if (outCount <= 0) {
                    continue;
                }
                boolean machine = recipe.isMachineRecipe();
                long selfPerRun = machine && recipe.isSelfConsuming() ? recipe.selfConsumedPerRun() : 0L;
                long netGain = (long) outCount - selfPerRun;
                if (selfPerRun > 0L && netGain <= 0L) {
                    continue; // rule 7: a machine recipe with no net gain is never used
                }
                if (machine && !recipe.getTools()
                    .isEmpty()) {
                    ItemKey absent = null;
                    for (Ingredient tool : recipe.getTools()) {
                        if (!toolAvailable(state, tool)) {
                            absent = firstToolKey(tool);
                            break;
                        }
                    }
                    if (absent != null) {
                        attempted = true;
                        missingTool = absent;
                        continue;
                    }
                }
                attempted = true;
                if (state.steps.size() >= MAX_STEPS) {
                    sawLimit = true;
                    if (limitProblem == null) {
                        limitProblem = PlanProblem.STEP_LIMIT;
                    }
                    break;
                }
                try {
                    boolean selfMachine = machine && selfPerRun > 0L;
                    long times = selfMachine ? ceilDiv(shortage, netGain) : ceilDiv(shortage, outCount);
                    long outTotal = selfMachine ? Math.multiplyExact(times, netGain)
                        : Math.multiplyExact(times, (long) outCount);
                    State trial = state.copy();
                    trial.path.add(key);
                    Contribution stepContribution = new Contribution();
                    boolean failed = false;
                    if (selfMachine) {
                        long seeds = available(trial, key) + seedStockCount(key);
                        if (seeds < selfPerRun) {
                            noSeedKey = key;
                            noSeedNeed = selfPerRun;
                            failed = true;
                        }
                    }
                    if (!failed) {
                        for (Ingredient ingredient : recipe.getIngredients()) {
                            if (selfMachine && ingredientIsOutput(ingredient, recipe)) {
                                continue; // the reserved seed is checked once; it is not consumed per run
                            }
                            Outcome ingredientOutcome = supplyIngredient(trial, ingredient, times, depth + 1);
                            if (!ingredientOutcome.isSuccess()) {
                                if (ingredientOutcome.failure.problem != null) {
                                    sawLimit = true;
                                    if (limitProblem == null) {
                                        limitProblem = ingredientOutcome.failure.problem;
                                    }
                                } else {
                                    sawCycle = true;
                                }
                                failed = true;
                                break;
                            }
                            trial = ingredientOutcome.state;
                            stepContribution.merge(ingredientOutcome.contribution);
                        }
                    }
                    if (!failed) {
                        for (Map.Entry<FluidKey, Long> fluidEntry : recipe.getFluidInputs()
                            .entrySet()) {
                            FluidKey fluidKey = fluidEntry.getKey();
                            long perRun = fluidEntry.getValue() == null ? 0L
                                : fluidEntry.getValue()
                                    .longValue();
                            long need = Math.multiplyExact(perRun, times);
                            long availableFluid = fluidAvailable(trial, fluidKey);
                            long used = consumeFluid(trial, fluidKey, Math.min(need, availableFluid));
                            stepContribution.addFluid(fluidKey, used);
                            if (used < need) {
                                addMissingFluid(trial, fluidKey, need - used);
                            }
                        }
                    }
                    if (failed) {
                        continue;
                    }
                    addProduced(trial, key, outTotal);
                    CraftStep step = new CraftStep(
                        recipe,
                        times,
                        stepContribution.itemsUsed,
                        stepContribution.fluidUsed,
                        stepContribution.toolUses);
                    trial.steps.add(step);
                    trial.path.remove(key);
                    long score = missingScore(trial);
                    if (bestState == null || score < bestScore) {
                        bestState = trial;
                        bestScore = score;
                    }
                    if (score == 0L) {
                        break;
                    }
                } catch (ArithmeticException e) {
                    sawLimit = true;
                    if (limitProblem == null) {
                        limitProblem = PlanProblem.ARITHMETIC_OVERFLOW;
                    }
                }
            }
        }
        if (bestState != null) {
            return Outcome.success(bestState, new Contribution());
        }
        if (sawLimit) {
            return Outcome.failure(Failure.limit(limitProblem == null ? PlanProblem.VISITED_LIMIT : limitProblem));
        }
        if (noSeedKey != null) {
            State next = state.copy();
            addMissingItem(next, noSeedKey, noSeedNeed);
            addProduced(next, key, shortage);
            return Outcome.success(next, new Contribution());
        }
        if (missingTool != null) {
            State next = state.copy();
            addMissingItem(next, missingTool, 1L);
            addProduced(next, key, shortage);
            return Outcome.success(next, new Contribution());
        }
        boolean stuck = sawCycle && circleIsMissing && !state.path.isEmpty();
        if (sawCycle && !stuck) {
            return Outcome.failure(Failure.cycle());
        }
        if (!attempted || stuck) {
            State next = state.copy();
            addMissingItem(next, key, shortage);
            addProduced(next, key, shortage);
            return Outcome.success(next, new Contribution());
        }
        return Outcome.failure(Failure.cycle());
    }

    private static CraftRecipe recipeWithId(List<CraftRecipe> recipes, String id) {
        if (recipes == null || id == null) {
            return null;
        }
        for (CraftRecipe recipe : recipes) {
            if (recipe != null && id.equals(recipe.getId())) {
                return recipe;
            }
        }
        return null;
    }

    private Outcome supplyIngredient(State state, Ingredient ingredient, long uses, int depth) {
        if (uses <= 0L) {
            return Outcome.success(state, new Contribution());
        }
        if (depth > MAX_DEPTH) {
            return Outcome.failure(Failure.limit(PlanProblem.DEPTH_LIMIT));
        }
        if (++visited > visitLimit) {
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        List<ItemStack> templates = ingredient.getAccepted();
        RecipeChoices.IngredientChoice fixedIngredient = choices.fixedIngredient(ingredient);
        if (fixedIngredient != null && fixedIngredient.isItem()) {
            ItemStack matching = null;
            for (ItemStack accepted : templates) {
                if (fixedIngredient.getItem()
                    .equals(ItemKey.of(accepted))) {
                    matching = accepted;
                    break;
                }
            }
            if (matching == null) {
                State next = state.copy();
                addMissingItem(next, fixedIngredient.getItem(), uses);
                return Outcome.success(next, new Contribution());
            }
            templates = Collections.singletonList(
                fixedIngredient.getItem()
                    .toStack(1));
        }
        List<AnalyzedTemplate> analyzed = new ArrayList<AnalyzedTemplate>(templates.size());
        LinkedHashMap<ToolKind, List<ItemStack>> toolKinds = new LinkedHashMap<ToolKind, List<ItemStack>>();
        List<FilledTemplate> filled = new ArrayList<FilledTemplate>();
        for (ItemStack template : templates) {
            FluidContainerInfo fluidInfo = FluidContainerInfo.of(template);
            ToolKind kind = fluidInfo == null ? ToolLogic.describe(template) : null;
            analyzed.add(new AnalyzedTemplate(template, kind, fluidInfo));
            if (kind != null) {
                List<ItemStack> list = toolKinds.get(kind);
                if (list == null) {
                    list = new ArrayList<ItemStack>();
                    toolKinds.put(kind, list);
                }
                list.add(template);
            } else if (fluidInfo != null) {
                filled.add(new FilledTemplate(template, fluidInfo));
            }
        }
        if (toolKinds.isEmpty()) {
            for (AnalyzedTemplate entry : analyzed) {
                if (entry.template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    for (Map.Entry<ItemKey, Long> poolEntry : allPoolKeys(state)) {
                        ItemStack stack = poolEntry.getKey()
                            .toStack(1);
                        if (ToolLogic.regularMatch(entry.template, stack) && ToolLogic.isToolStack(stack)) {
                            ToolKind kind = ToolLogic.describe(stack);
                            if (kind != null && kind.accepts(stack)) {
                                List<ItemStack> list = toolKinds.get(kind);
                                if (list == null) {
                                    list = new ArrayList<ItemStack>();
                                    toolKinds.put(kind, list);
                                }
                                list.add(entry.template);
                                break;
                            }
                        }
                    }
                    if (toolKinds.isEmpty()) {
                        ItemStack probe = entry.template.copy();
                        probe.stackSize = 1;
                        probe.setItemDamage(0);
                        if (ToolLogic.isToolStack(probe)) {
                            ToolKind kind = ToolLogic.describe(probe);
                            if (kind != null) {
                                List<ItemStack> list = new ArrayList<ItemStack>();
                                list.add(entry.template);
                                toolKinds.put(kind, list);
                            }
                        }
                    }
                }
            }
        }

        Choice choice = new Choice();
        for (Map.Entry<ToolKind, List<ItemStack>> entry : toolKinds.entrySet()) {
            Outcome outcome = supplyToolKind(state.copy(), entry.getKey(), templates, uses, depth);
            choice.consider(outcome);
        }
        if (fluidOption != FluidOption.CONTAINER_ONLY && !filled.isEmpty()) {
            for (FilledTemplate filledTemplate : filled) {
                Outcome outcome = supplyFilledTemplate(state.copy(), filledTemplate, uses, depth);
                choice.consider(outcome);
            }
        }
        List<ItemStack> plainTemplates = new ArrayList<ItemStack>();
        for (AnalyzedTemplate entry : analyzed) {
            if (entry.kind != null) {
                continue;
            }
            if (fluidOption == FluidOption.FLUID_ONLY && entry.fluidInfo != null) {
                continue;
            }
            plainTemplates.add(entry.template);
        }
        if (!plainTemplates.isEmpty()) {
            Outcome outcome = supplyPlainItems(state.copy(), plainTemplates, uses, depth, true, false);
            choice.consider(outcome);
        }
        return choice.result();
    }

    private Outcome supplyPlainItems(State state, List<ItemStack> templates, long uses, int depth, boolean addRemainder,
        boolean strictNbt) {
        List<ItemStack> orderedTemplates = orderByPreference(templates);
        State work = state.copy();
        Contribution contribution = new Contribution();
        long remaining = uses;
        for (ItemStack template : orderedTemplates) {
            if (remaining <= 0L) {
                break;
            }
            List<ItemKey> keys = matchingKeys(work, template, strictNbt);
            sortByPreference(keys);
            for (ItemKey key : keys) {
                if (remaining <= 0L) {
                    break;
                }
                ItemStack prototype = key.toStack(1);
                if (ToolLogic.isToolStack(prototype)) {
                    continue;
                }
                long available = available(work, key);
                if (available <= 0L) {
                    continue;
                }
                long take = Math.min(available, remaining);
                long got = takeFromPool(work, key, take);
                if (got <= 0L) {
                    continue;
                }
                contribution.addItem(key, got);
                remaining -= got;
                if (addRemainder) {
                    addContainerRemainder(work, key, got);
                }
            }
        }
        if (remaining <= 0L) {
            return Outcome.success(work, contribution);
        }
        LinkedHashSet<ItemKey> candidates = new LinkedHashSet<ItemKey>();
        for (ItemStack template : orderedTemplates) {
            ItemStack copy = template.copy();
            copy.stackSize = 1;
            if (copy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                copy.setItemDamage(0);
            }
            ItemKey key = ItemKey.of(copy);
            if (key != null) {
                candidates.add(key);
            }
        }
        State bestState = null;
        Contribution bestContribution = null;
        long bestScore = Long.MAX_VALUE;
        boolean sawLimit = false;
        PlanProblem limitProblem = null;
        Failure firstFailure = null;
        for (ItemKey candidate : candidates) {
            State trial = work.copy();
            try {
                Outcome ensured = ensureAvailable(trial, candidate, remaining, depth + 1);
                if (!ensured.isSuccess()) {
                    if (ensured.failure.problem != null) {
                        sawLimit = true;
                        if (limitProblem == null) {
                            limitProblem = ensured.failure.problem;
                        }
                    } else if (firstFailure == null) {
                        firstFailure = ensured.failure;
                    }
                    continue;
                }
                trial = ensured.state;
                long available = available(trial, candidate);
                if (available < remaining) {
                    if (firstFailure == null) {
                        firstFailure = Failure.cycle();
                    }
                    continue;
                }
                long got = takeFromPool(trial, candidate, remaining);
                if (got < remaining) {
                    if (firstFailure == null) {
                        firstFailure = Failure.cycle();
                    }
                    continue;
                }
                Contribution trialContribution = new Contribution();
                trialContribution.merge(contribution);
                trialContribution.addItem(candidate, got);
                if (addRemainder) {
                    addContainerRemainder(trial, candidate, got);
                }
                long score = missingScore(trial);
                if (bestState == null || score < bestScore) {
                    bestState = trial;
                    bestContribution = trialContribution;
                    bestScore = score;
                }
                if (score == 0L) {
                    break;
                }
            } catch (ArithmeticException e) {
                sawLimit = true;
                if (limitProblem == null) {
                    limitProblem = PlanProblem.ARITHMETIC_OVERFLOW;
                }
            }
        }
        if (bestState != null) {
            return Outcome.success(bestState, bestContribution);
        }
        if (sawLimit) {
            return Outcome.failure(Failure.limit(limitProblem == null ? PlanProblem.VISITED_LIMIT : limitProblem));
        }
        if (firstFailure != null) {
            return Outcome.failure(firstFailure);
        }
        return Outcome.failure(Failure.cycle());
    }

    private Outcome supplyFilledTemplate(State state, FilledTemplate filled, long uses, int depth) {
        FluidContainerInfo info = filled.info;
        if (fluidOption == FluidOption.CONTAINER_ONLY) {
            return supplyPlainItems(state, Collections.singletonList(filled.template), uses, depth, true, false);
        }
        if (info.recipeReturnsEmpty()) {
            return supplyFluidWithReturnedContainer(state, filled, uses, depth);
        }
        return supplyFluidWithConsumedContainer(state, filled, uses, depth);
    }

    private Outcome supplyFluidWithReturnedContainer(State state, FilledTemplate filled, long uses, int depth) {
        FluidKey fluid = filled.info.getFluid();
        long perUse = filled.info.getAmount();
        State work = state.copy();
        Contribution contribution = new Contribution();
        if (fluidOption == FluidOption.FLUID_ONLY) {
            long total = Math.multiplyExact(uses, perUse);
            long available = fluidAvailable(work, fluid);
            long actual = Math.min(available, total);
            if (actual > 0L) {
                contribution.addFluid(fluid, consumeFluid(work, fluid, actual));
            }
            long missing = total - actual;
            if (missing > 0L) {
                addMissingFluid(work, fluid, missing);
            }
            return Outcome.success(work, contribution);
        }
        long available = fluidAvailable(work, fluid);
        long fluidUses = Math.min(uses, available / perUse);
        long fluidAmount = Math.multiplyExact(fluidUses, perUse);
        if (fluidAmount > 0L) {
            contribution.addFluid(fluid, consumeFluid(work, fluid, fluidAmount));
        }
        long remaining = uses - fluidUses;
        if (remaining > 0L) {
            Outcome plain = supplyPlainItems(
                work,
                Collections.singletonList(filled.template),
                remaining,
                depth,
                true,
                false);
            if (!plain.isSuccess()) {
                return plain;
            }
            work = plain.state;
            contribution.merge(plain.contribution);
        }
        return Outcome.success(work, contribution);
    }

    private Outcome supplyFluidWithConsumedContainer(State state, FilledTemplate filled, long uses, int depth) {
        FluidContainerInfo info = filled.info;
        FluidKey fluid = info.getFluid();
        long perUse = info.getAmount();
        if (fluidOption == FluidOption.FLUID_ONLY) {
            return supplyConsumedFluidOnly(state, filled, uses, depth);
        }
        Choice candidates = new Choice();
        long availableFluid = fluidAvailable(state, fluid);
        State fluidWork = state.copy();
        long maxFluidUses = Math.min(uses, availableFluid / perUse);
        if (maxFluidUses > 0L && info.getEmptyContainer() != null) {
            Contribution fluidContribution = new Contribution();
            Outcome emptyOutcome = supplyPlainItems(
                fluidWork,
                Collections.singletonList(info.getEmptyContainer()),
                maxFluidUses,
                depth,
                false,
                true);
            if (emptyOutcome.isSuccess()) {
                fluidWork = emptyOutcome.state;
                fluidContribution.merge(emptyOutcome.contribution);
                long remaining = uses - maxFluidUses;
                boolean ok = true;
                if (remaining > 0L) {
                    Outcome filledOutcome = supplyPlainItems(
                        fluidWork,
                        Collections.singletonList(filled.template),
                        remaining,
                        depth,
                        true,
                        false);
                    if (filledOutcome.isSuccess()) {
                        fluidWork = filledOutcome.state;
                        fluidContribution.merge(filledOutcome.contribution);
                    } else {
                        ok = false;
                        candidates.consider(filledOutcome);
                    }
                }
                if (ok) {
                    long fluidAmount = Math.multiplyExact(maxFluidUses, perUse);
                    long drained = consumeFluid(fluidWork, fluid, fluidAmount);
                    fluidContribution.addFluid(fluid, drained);
                    candidates.consider(Outcome.success(fluidWork, fluidContribution));
                }
            } else {
                candidates.consider(emptyOutcome);
            }
        }
        if (maxFluidUses > 0L && info.getEmptyContainer() != null) {
            ItemStack emptyTemplate = info.getEmptyContainer();
            long stockEmptyUses = Math.min(maxFluidUses, exactAvailableCount(state, emptyTemplate));
            if (stockEmptyUses > 0L && stockEmptyUses < maxFluidUses) {
                State mixedWork = state.copy();
                Contribution mixedContribution = new Contribution();
                Outcome emptyOutcome = supplyPlainItems(
                    mixedWork,
                    Collections.singletonList(emptyTemplate),
                    stockEmptyUses,
                    depth,
                    false,
                    true);
                if (emptyOutcome.isSuccess()) {
                    mixedWork = emptyOutcome.state;
                    mixedContribution.merge(emptyOutcome.contribution);
                    long remaining = uses - stockEmptyUses;
                    boolean ok = true;
                    if (remaining > 0L) {
                        Outcome filledOutcome = supplyPlainItems(
                            mixedWork,
                            Collections.singletonList(filled.template),
                            remaining,
                            depth,
                            true,
                            false);
                        if (filledOutcome.isSuccess()) {
                            mixedWork = filledOutcome.state;
                            mixedContribution.merge(filledOutcome.contribution);
                        } else {
                            ok = false;
                            candidates.consider(filledOutcome);
                        }
                    }
                    if (ok) {
                        long fluidAmount = Math.multiplyExact(stockEmptyUses, perUse);
                        long drained = consumeFluid(mixedWork, fluid, fluidAmount);
                        mixedContribution.addFluid(fluid, drained);
                        candidates.consider(Outcome.success(mixedWork, mixedContribution));
                    }
                } else {
                    candidates.consider(emptyOutcome);
                }
            }
        }
        State containerWork = state.copy();
        Outcome containerOutcome = supplyPlainItems(
            containerWork,
            Collections.singletonList(filled.template),
            uses,
            depth,
            true,
            false);
        candidates.consider(containerOutcome);
        return candidates.result();
    }

    private long exactAvailableCount(State state, ItemStack template) {
        long total = 0L;
        for (ItemKey key : matchingKeys(state, template, true)) {
            total = Math.addExact(total, available(state, key));
        }
        return total;
    }

    private Outcome supplyConsumedFluidOnly(State state, FilledTemplate filled, long uses, int depth) {
        FluidContainerInfo info = filled.info;
        FluidKey fluid = info.getFluid();
        long perUse = info.getAmount();
        State work = state.copy();
        Contribution contribution = new Contribution();
        ItemStack empty = info.getEmptyContainer();
        if (empty == null) {
            ItemKey templateKey = ItemKey.of(filled.template);
            if (templateKey != null) {
                addMissingItem(work, templateKey, uses);
            }
            return Outcome.success(work, contribution);
        }
        Outcome emptyOutcome = supplyPlainItems(work, Collections.singletonList(empty), uses, depth, false, true);
        if (!emptyOutcome.isSuccess()) {
            return emptyOutcome;
        }
        work = emptyOutcome.state;
        contribution.merge(emptyOutcome.contribution);
        long total = Math.multiplyExact(uses, perUse);
        long available = fluidAvailable(work, fluid);
        long actual = Math.min(available, total);
        if (actual > 0L) {
            contribution.addFluid(fluid, consumeFluid(work, fluid, actual));
        }
        long missing = total - actual;
        if (missing > 0L) {
            addMissingFluid(work, fluid, missing);
        }
        return Outcome.success(work, contribution);
    }

    private Outcome supplyToolKind(State state, ToolKind kind, List<ItemStack> templates, long uses, int depth) {
        State work = state.copy();
        Contribution contribution = new Contribution();
        ToolCounter counter = toolCounter(work, kind);
        counter.usesNeeded = Math.addExact(counter.usesNeeded, uses);
        long remaining = uses;
        while (remaining > 0L) {
            ActiveTool active = findActiveTool(work, kind);
            if (active == null) {
                Selection selected = selectToolCandidate(work, kind, templates);
                if (selected == null) {
                    ItemStack freshTemplate = kind.getTemplate();
                    freshTemplate.stackSize = 1;
                    ItemKey freshKey = ItemKey.of(freshTemplate);
                    if (freshKey == null) {
                        return Outcome.failure(Failure.cycle());
                    }
                    Outcome ensured = ensureAvailable(work, freshKey, 1L, depth + 1);
                    if (!ensured.isSuccess()) {
                        return ensured;
                    }
                    work = ensured.state;
                    counter = toolCounter(work, kind);
                    if (available(work, freshKey) < 1L) {
                        return Outcome.failure(Failure.cycle());
                    }
                    boolean fromProduced = takeOneProducedFirst(work, freshKey);
                    active = new ActiveTool(kind, freshKey.toStack(1));
                    work.activeTools.add(active);
                    if (fromProduced) {
                        counter.toolsCrafted = Math.addExact(counter.toolsCrafted, 1L);
                    } else {
                        counter.toolsTaken = Math.addExact(counter.toolsTaken, 1L);
                    }
                } else {
                    boolean fromProduced = takeSelected(work, selected);
                    active = new ActiveTool(kind, selected.key.toStack(1));
                    work.activeTools.add(active);
                    if (fromProduced) {
                        counter.toolsCrafted = Math.addExact(counter.toolsCrafted, 1L);
                    } else {
                        counter.toolsTaken = Math.addExact(counter.toolsTaken, 1L);
                    }
                }
            }
            ItemKey currentKey = ItemKey.of(active.state);
            if (currentKey != null) {
                work.usedToolStates.add(currentKey);
            }
            ItemStack next = ToolLogic.useTool(active.state, kind);
            if (next == null) {
                counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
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
        contribution.addTool(kind, uses);
        return Outcome.success(work, contribution);
    }

    private static ActiveTool findActiveTool(State state, ToolKind kind) {
        for (ActiveTool tool : state.activeTools) {
            if (tool.kind.equals(kind)) {
                return tool;
            }
        }
        return null;
    }

    private Selection selectToolCandidate(State state, ToolKind kind, List<ItemStack> templates) {
        List<Selection> candidates = new ArrayList<Selection>();
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                addToolCandidate(candidates, entry.getKey(), true, state, kind, templates);
            }
        }
        for (Map.Entry<ItemKey, Long> entry : state.stock.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                addToolCandidate(candidates, entry.getKey(), false, state, kind, templates);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        boolean allKnown = true;
        for (Selection candidate : candidates) {
            if (candidate.remaining < 0L) {
                allKnown = false;
            }
        }
        Selection best = null;
        for (Selection candidate : candidates) {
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
                } else if (candidate.remaining >= 0L && best.remaining >= 0L && candidate.remaining != best.remaining) {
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

    private static void addToolCandidate(List<Selection> candidates, ItemKey key, boolean fromProduced, State state,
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
        long remaining = ToolLogic.remainingUses(stack, kind);
        candidates.add(new Selection(key, fromProduced, stack, remaining, rank));
    }

    private static int compareFallback(Selection first, Selection second) {
        if (first.rank != second.rank) {
            return first.rank < second.rank ? -1 : 1;
        }
        return 0;
    }

    private static boolean takeSelected(State state, Selection selection) {
        if (selection.fromProduced) {
            decrement(state.produced, selection.key, 1L);
            return true;
        }
        decrement(state.stock, selection.key, 1L);
        return false;
    }

    private static boolean takeOneProducedFirst(State state, ItemKey key) {
        Long produced = state.produced.get(key);
        if (produced != null && produced.longValue() > 0L) {
            decrement(state.produced, key, 1L);
            return true;
        }
        Long stock = state.stock.get(key);
        if (stock != null && stock.longValue() > 0L) {
            decrement(state.stock, key, 1L);
            return false;
        }
        return false;
    }

    private static void addContainerRemainder(State state, ItemKey key, long count) {
        ItemStack prototype = key.toStack(1);
        if (ToolLogic.isToolStack(prototype)) {
            return;
        }
        ItemStack remainder = ToolLogic.containerItem(prototype);
        if (remainder == null) {
            return;
        }
        ItemKey remainderKey = ItemKey.of(remainder);
        if (remainderKey == null) {
            return;
        }
        addProduced(state, remainderKey, Math.multiplyExact(count, (long) remainder.stackSize));
    }

    private boolean templateAvailable(State state, ItemStack template) {
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return false;
        }
        if (machineTools.contains(key) || available(state, key) > 0L) {
            return true;
        }
        for (Map.Entry<ItemKey, Long> entry : state.stock.entrySet()) {
            if (entry.getValue() != null && entry.getValue()
                .longValue() > 0L
                && templateMatches(
                    template,
                    entry.getKey()
                        .toStack(1))) {
                return true;
            }
        }
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getValue() != null && entry.getValue()
                .longValue() > 0L
                && templateMatches(
                    template,
                    entry.getKey()
                        .toStack(1))) {
                return true;
            }
        }
        for (ItemKey held : machineTools) {
            if (held != null && templateMatches(template, held.toStack(1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean templateMatches(ItemStack template, ItemStack candidate) {
        if (template == null || candidate == null) {
            return false;
        }
        ItemKey first = ItemKey.of(template);
        ItemKey second = ItemKey.of(candidate);
        if (first != null && first.equals(second)) {
            return true;
        }
        return Ingredient.of(template)
            .matches(candidate);
    }

    private boolean toolAvailable(State state, Ingredient tool) {
        for (ItemStack accepted : tool.getAccepted()) {
            if (templateAvailable(state, accepted)) {
                return true;
            }
        }
        return false;
    }

    private static ItemKey firstToolKey(Ingredient tool) {
        for (ItemStack accepted : tool.getAccepted()) {
            ItemKey key = ItemKey.of(accepted);
            if (key != null) {
                return key;
            }
        }
        return null;
    }

    private static boolean ingredientIsOutput(Ingredient ingredient, CraftRecipe recipe) {
        ItemKey output = recipe.getOutputKey();
        if (output == null) {
            return false;
        }
        for (ItemStack accepted : ingredient.getAccepted()) {
            if (output.equals(ItemKey.of(accepted))) {
                return true;
            }
        }
        return false;
    }

    private long seedStockCount(ItemKey key) {
        Long value = seedStock.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    private List<ItemKey> matchingKeys(State state, ItemStack template, boolean strictNbt) {
        LinkedHashSet<ItemKey> keys = new LinkedHashSet<ItemKey>();
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            ItemStack candidate = entry.getKey()
                .toStack(1);
            if (entry.getValue()
                .longValue() > 0L
                && (strictNbt ? ToolLogic.exactMatch(template, candidate)
                    : ToolLogic.templateMatches(template, candidate))) {
                keys.add(entry.getKey());
            }
        }
        for (Map.Entry<ItemKey, Long> entry : state.stock.entrySet()) {
            ItemStack candidate = entry.getKey()
                .toStack(1);
            if (entry.getValue()
                .longValue() > 0L
                && (strictNbt ? ToolLogic.exactMatch(template, candidate)
                    : ToolLogic.templateMatches(template, candidate))) {
                keys.add(entry.getKey());
            }
        }
        return new ArrayList<ItemKey>(keys);
    }

    private static List<Map.Entry<ItemKey, Long>> allPoolKeys(State state) {
        List<Map.Entry<ItemKey, Long>> keys = new ArrayList<Map.Entry<ItemKey, Long>>();
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                keys.add(entry);
            }
        }
        for (Map.Entry<ItemKey, Long> entry : state.stock.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                keys.add(entry);
            }
        }
        return keys;
    }

    private List<ItemStack> orderByPreference(List<ItemStack> templates) {
        if (preferred.isEmpty() || templates.size() < 2) {
            return templates;
        }
        List<ItemStack> ordered = new ArrayList<ItemStack>(templates);
        // Collections.sort is stable, so ties keep the recipe's original order.
        Collections.sort(ordered, (first, second) -> Integer.compare(preferenceRank(first), preferenceRank(second)));
        return ordered;
    }

    private int preferenceRank(ItemStack template) {
        for (int i = 0; i < preferred.size(); i++) {
            if (ToolLogic.templateMatches(
                template,
                preferred.get(i)
                    .toStack(1))) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    private void sortByPreference(List<ItemKey> keys) {
        if (preferred.isEmpty() || keys.size() < 2) {
            return;
        }
        // Collections.sort is stable, so unlisted keys keep their produced/stock order.
        Collections.sort(keys, (first, second) -> {
            int firstRank = preferred.indexOf(first);
            int secondRank = preferred.indexOf(second);
            if (firstRank < 0 && secondRank < 0) {
                return 0;
            }
            if (firstRank < 0) {
                return 1;
            }
            if (secondRank < 0) {
                return -1;
            }
            return Integer.compare(firstRank, secondRank);
        });
    }

    private static List<CraftStep> compactSteps(List<CraftStep> steps) {
        if (steps.size() < 2) {
            return steps;
        }
        List<CraftStep> merged = new ArrayList<CraftStep>(steps.size());
        Map<StepKey, Integer> byKey = new LinkedHashMap<StepKey, Integer>();
        for (CraftStep step : steps) {
            if (ToolLogic.describe(
                step.getRecipe()
                    .getOutput())
                != null) {
                // Tool crafts are separate events: each tool is worn between steps.
                merged.add(step);
                continue;
            }
            StepKey key = new StepKey(step);
            Integer existing = byKey.get(key);
            if (existing == null) {
                byKey.put(key, Integer.valueOf(merged.size()));
                merged.add(step);
            } else {
                merged.set(existing.intValue(), mergeSteps(merged.get(existing.intValue()), step));
            }
        }
        if (merged.size() == steps.size()) {
            return steps;
        }
        return orderSteps(merged);
    }

    private static CraftStep mergeSteps(CraftStep first, CraftStep second) {
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>(first.getItemsUsed());
        for (Map.Entry<ItemKey, Long> entry : second.getItemsUsed()
            .entrySet()) {
            addMap(
                items,
                entry.getKey(),
                entry.getValue()
                    .longValue());
        }
        Map<FluidKey, Long> fluids = new LinkedHashMap<FluidKey, Long>(first.getFluidUsed());
        for (Map.Entry<FluidKey, Long> entry : second.getFluidUsed()
            .entrySet()) {
            addMapFluid(
                fluids,
                entry.getKey(),
                entry.getValue()
                    .longValue());
        }
        Map<ToolKind, Long> tools = new LinkedHashMap<ToolKind, Long>(first.getToolUses());
        for (Map.Entry<ToolKind, Long> entry : second.getToolUses()
            .entrySet()) {
            long current = tools.containsKey(entry.getKey()) ? tools.get(entry.getKey())
                .longValue() : 0L;
            tools.put(
                entry.getKey(),
                Long.valueOf(
                    Math.addExact(
                        current,
                        entry.getValue()
                            .longValue())));
        }
        return new CraftStep(
            first.getRecipe(),
            Math.addExact(first.getTimes(), second.getTimes()),
            items,
            fluids,
            tools);
    }

    private static List<CraftStep> orderSteps(List<CraftStep> steps) {
        int size = steps.size();
        Map<ItemKey, List<Integer>> producers = new LinkedHashMap<ItemKey, List<Integer>>();
        for (int i = 0; i < size; i++) {
            ItemKey output = steps.get(i)
                .getRecipe()
                .getOutputKey();
            if (output != null) {
                List<Integer> list = producers.get(output);
                if (list == null) {
                    list = new ArrayList<Integer>();
                    producers.put(output, list);
                }
                list.add(Integer.valueOf(i));
            }
        }
        int[] waiting = new int[size];
        List<List<Integer>> dependents = new ArrayList<List<Integer>>(size);
        for (int i = 0; i < size; i++) {
            dependents.add(new ArrayList<Integer>());
        }
        for (int i = 0; i < size; i++) {
            Set<Integer> seen = new LinkedHashSet<Integer>();
            for (ItemKey used : steps.get(i)
                .getItemsUsed()
                .keySet()) {
                List<Integer> list = producers.get(used);
                if (list == null) {
                    continue;
                }
                for (Integer producer : list) {
                    int p = producer.intValue();
                    if (p != i && seen.add(producer)) {
                        dependents.get(p)
                            .add(Integer.valueOf(i));
                    }
                }
            }
            waiting[i] = seen.size();
        }
        PriorityQueue<Integer> ready = new PriorityQueue<Integer>();
        for (int i = 0; i < size; i++) {
            if (waiting[i] == 0) {
                ready.add(Integer.valueOf(i));
            }
        }
        List<CraftStep> ordered = new ArrayList<CraftStep>(size);
        while (!ready.isEmpty()) {
            int index = ready.poll()
                .intValue();
            ordered.add(steps.get(index));
            for (Integer dependent : dependents.get(index)) {
                int d = dependent.intValue();
                if (--waiting[d] == 0) {
                    ready.add(dependent);
                }
            }
        }
        return ordered.size() == size ? ordered : steps;
    }

    private static final class StepKey {

        final CraftRecipe recipe;
        final List<ItemKey> itemKeys;
        final List<FluidKey> fluidKeys;
        final List<ToolKind> toolKeys;

        StepKey(CraftStep step) {
            this.recipe = step.getRecipe();
            this.itemKeys = new ArrayList<ItemKey>(
                step.getItemsUsed()
                    .keySet());
            this.fluidKeys = new ArrayList<FluidKey>(
                step.getFluidUsed()
                    .keySet());
            this.toolKeys = new ArrayList<ToolKind>(
                step.getToolUses()
                    .keySet());
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof StepKey)) {
                return false;
            }
            StepKey other = (StepKey) obj;
            return recipe == other.recipe && itemKeys.equals(other.itemKeys)
                && fluidKeys.equals(other.fluidKeys)
                && toolKeys.equals(other.toolKeys);
        }

        @Override
        public int hashCode() {
            int result = System.identityHashCode(recipe);
            result = 31 * result + itemKeys.hashCode();
            result = 31 * result + fluidKeys.hashCode();
            result = 31 * result + toolKeys.hashCode();
            return result;
        }
    }

    private long fluidAvailable(State state, FluidKey fluid) {
        if (!state.fluidLoaded.contains(fluid)) {
            long amount = fluidStore.getAmount(fluid);
            if (amount < 0L) {
                amount = 0L;
            }
            state.fluidLoaded.add(fluid);
            state.fluidRemaining.put(fluid, Long.valueOf(amount));
        }
        return countOf(state.fluidRemaining, fluid);
    }

    private static long consumeFluid(State state, FluidKey fluid, long amount) {
        long available = countOf(state.fluidRemaining, fluid);
        long actual = Math.min(available, amount);
        if (actual > 0L) {
            decrementFluid(state.fluidRemaining, fluid, actual);
            addMapFluid(state.fluidConsumed, fluid, actual);
        }
        return actual;
    }

    private static long available(State state, ItemKey key) {
        return Math.addExact(countOf(state.stock, key), countOf(state.produced, key));
    }

    private static long consumeFromPool(State state, ItemKey key, long amount) {
        long remaining = amount;
        long fromProduced = Math.min(countOf(state.produced, key), remaining);
        if (fromProduced > 0L) {
            decrement(state.produced, key, fromProduced);
            remaining -= fromProduced;
        }
        long fromStock = Math.min(countOf(state.stock, key), remaining);
        if (fromStock > 0L) {
            decrement(state.stock, key, fromStock);
            remaining -= fromStock;
        }
        return amount - remaining;
    }

    private static long takeFromPool(State state, ItemKey key, long amount) {
        long remaining = amount;
        long fromProduced = Math.min(countOf(state.produced, key), remaining);
        if (fromProduced > 0L) {
            decrement(state.produced, key, fromProduced);
            remaining -= fromProduced;
        }
        long fromStock = Math.min(countOf(state.stock, key), remaining);
        if (fromStock > 0L) {
            decrement(state.stock, key, fromStock);
            remaining -= fromStock;
        }
        return amount - remaining;
    }

    private static void addProduced(State state, ItemKey key, long amount) {
        if (amount > 0L) {
            addMap(state.produced, key, amount);
        }
    }

    private static void addMissingItem(State state, ItemKey key, long amount) {
        if (amount > 0L) {
            addMap(state.missingItems, key, amount);
        }
    }

    private static void addMissingFluid(State state, FluidKey fluid, long amount) {
        if (amount > 0L) {
            addMapFluid(state.missingFluids, fluid, amount);
        }
    }

    private static void addMap(Map<ItemKey, Long> map, ItemKey key, long amount) {
        long current = countOf(map, key);
        map.put(key, Long.valueOf(Math.addExact(current, amount)));
    }

    private static void addMapFluid(Map<FluidKey, Long> map, FluidKey key, long amount) {
        long current = countOf(map, key);
        map.put(key, Long.valueOf(Math.addExact(current, amount)));
    }

    private static void decrement(Map<ItemKey, Long> map, ItemKey key, long amount) {
        long current = countOf(map, key);
        long updated = current - amount;
        if (updated > 0L) {
            map.put(key, Long.valueOf(updated));
        } else {
            map.remove(key);
        }
    }

    private static void decrementFluid(Map<FluidKey, Long> map, FluidKey key, long amount) {
        long current = countOf(map, key);
        long updated = current - amount;
        if (updated > 0L) {
            map.put(key, Long.valueOf(updated));
        } else {
            map.remove(key);
        }
    }

    private static long countOf(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static long countOf(Map<FluidKey, Long> map, FluidKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static long missingScore(State state) {
        long total = 0L;
        for (Long value : state.missingItems.values()) {
            total = saturatedAdd(total, value.longValue());
        }
        for (Long value : state.missingFluids.values()) {
            total = saturatedAdd(total, value.longValue());
        }
        return total;
    }

    private static long saturatedAdd(long first, long second) {
        if (first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }

    private static long ceilDiv(long amount, long unit) {
        if (amount <= 0L) {
            return 0L;
        }
        return (amount - 1L) / unit + 1L;
    }

    private static ToolCounter toolCounter(State state, ToolKind kind) {
        ToolCounter counter = state.toolCounters.get(kind);
        if (counter == null) {
            counter = new ToolCounter();
            state.toolCounters.put(kind, counter);
        }
        return counter;
    }

    private static final class State {

        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Long> produced = new LinkedHashMap<ItemKey, Long>();
        final Map<FluidKey, Long> fluidRemaining = new LinkedHashMap<FluidKey, Long>();
        final Set<FluidKey> fluidLoaded = new LinkedHashSet<FluidKey>();
        final Map<FluidKey, Long> fluidConsumed = new LinkedHashMap<FluidKey, Long>();
        final Map<ItemKey, Long> missingItems = new LinkedHashMap<ItemKey, Long>();
        final Map<FluidKey, Long> missingFluids = new LinkedHashMap<FluidKey, Long>();
        final List<CraftStep> steps = new ArrayList<CraftStep>();
        final List<ActiveTool> activeTools = new ArrayList<ActiveTool>();
        final Map<ToolKind, ToolCounter> toolCounters = new LinkedHashMap<ToolKind, ToolCounter>();
        final Set<ItemKey> path = new LinkedHashSet<ItemKey>();
        final Set<ItemKey> usedToolStates = new LinkedHashSet<ItemKey>();
        final Map<ItemKey, Long> delivered = new LinkedHashMap<ItemKey, Long>();

        boolean hasMissing() {
            return !missingItems.isEmpty() || !missingFluids.isEmpty();
        }

        State copy() {
            State copy = new State();
            copy.stock.putAll(stock);
            copy.produced.putAll(produced);
            copy.fluidRemaining.putAll(fluidRemaining);
            copy.fluidLoaded.addAll(fluidLoaded);
            copy.fluidConsumed.putAll(fluidConsumed);
            copy.missingItems.putAll(missingItems);
            copy.missingFluids.putAll(missingFluids);
            copy.steps.addAll(steps);
            for (ActiveTool tool : activeTools) {
                copy.activeTools.add(new ActiveTool(tool.kind, tool.state.copy()));
            }
            for (Map.Entry<ToolKind, ToolCounter> entry : toolCounters.entrySet()) {
                copy.toolCounters.put(
                    entry.getKey(),
                    entry.getValue()
                        .copy());
            }
            copy.path.addAll(path);
            copy.usedToolStates.addAll(usedToolStates);
            copy.delivered.putAll(delivered);
            return copy;
        }
    }

    private static final class ToolCounter {

        long usesNeeded;
        long toolsTaken;
        long toolsCrafted;
        long toolsBroken;
        long toolsReturned;

        ToolCounter copy() {
            ToolCounter copy = new ToolCounter();
            copy.usesNeeded = usesNeeded;
            copy.toolsTaken = toolsTaken;
            copy.toolsCrafted = toolsCrafted;
            copy.toolsBroken = toolsBroken;
            copy.toolsReturned = toolsReturned;
            return copy;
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

    private static final class Contribution {

        final Map<ItemKey, Long> itemsUsed = new LinkedHashMap<ItemKey, Long>();
        final Map<FluidKey, Long> fluidUsed = new LinkedHashMap<FluidKey, Long>();
        final Map<ToolKind, Long> toolUses = new LinkedHashMap<ToolKind, Long>();

        void addItem(ItemKey key, long amount) {
            if (amount > 0L) {
                addMap(itemsUsed, key, amount);
            }
        }

        void addFluid(FluidKey key, long amount) {
            if (amount > 0L) {
                addMapFluid(fluidUsed, key, amount);
            }
        }

        void addTool(ToolKind kind, long amount) {
            if (amount > 0L) {
                long current = toolUses.containsKey(kind) ? toolUses.get(kind)
                    .longValue() : 0L;
                toolUses.put(kind, Long.valueOf(Math.addExact(current, amount)));
            }
        }

        void merge(Contribution other) {
            for (Map.Entry<ItemKey, Long> entry : other.itemsUsed.entrySet()) {
                addItem(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<FluidKey, Long> entry : other.fluidUsed.entrySet()) {
                addFluid(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<ToolKind, Long> entry : other.toolUses.entrySet()) {
                addTool(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
    }

    private static final class Outcome {

        final State state;
        final Contribution contribution;
        final Failure failure;

        private Outcome(State state, Contribution contribution, Failure failure) {
            this.state = state;
            this.contribution = contribution;
            this.failure = failure;
        }

        static Outcome success(State state, Contribution contribution) {
            return new Outcome(state, contribution, null);
        }

        static Outcome failure(Failure failure) {
            return new Outcome(null, null, failure);
        }

        boolean isSuccess() {
            return state != null;
        }
    }

    private static final class Failure {

        final PlanProblem problem;
        final boolean cycle;

        private Failure(PlanProblem problem, boolean cycle) {
            this.problem = problem;
            this.cycle = cycle;
        }

        static Failure limit(PlanProblem problem) {
            return new Failure(problem, false);
        }

        static Failure cycle() {
            return new Failure(null, true);
        }
    }

    private static final class Choice {

        State state;
        Contribution contribution;
        long score = Long.MAX_VALUE;
        boolean sawLimit;
        PlanProblem limitProblem;
        Failure cycleFailure;

        void consider(Outcome outcome) {
            if (outcome == null) {
                return;
            }
            if (outcome.isSuccess()) {
                long outcomeScore = missingScore(outcome.state);
                if (state == null || outcomeScore < score) {
                    state = outcome.state;
                    contribution = outcome.contribution;
                    score = outcomeScore;
                }
            } else if (outcome.failure.problem != null) {
                sawLimit = true;
                if (limitProblem == null) {
                    limitProblem = outcome.failure.problem;
                }
            } else if (cycleFailure == null) {
                cycleFailure = outcome.failure;
            }
        }

        Outcome result() {
            if (state != null) {
                return Outcome.success(state, contribution);
            }
            if (sawLimit) {
                return Outcome.failure(Failure.limit(limitProblem == null ? PlanProblem.VISITED_LIMIT : limitProblem));
            }
            if (cycleFailure != null) {
                return Outcome.failure(cycleFailure);
            }
            return Outcome.failure(Failure.cycle());
        }
    }

    private static final class AnalyzedTemplate {

        final ItemStack template;
        final ToolKind kind;
        final FluidContainerInfo fluidInfo;

        AnalyzedTemplate(ItemStack template, ToolKind kind, FluidContainerInfo fluidInfo) {
            this.template = template;
            this.kind = kind;
            this.fluidInfo = fluidInfo;
        }
    }

    private static final class FilledTemplate {

        final ItemStack template;
        final FluidContainerInfo info;

        FilledTemplate(ItemStack template, FluidContainerInfo info) {
            this.template = template;
            this.info = info;
        }
    }

    private static final class Selection {

        final ItemKey key;
        final boolean fromProduced;
        final ItemStack stack;
        final long remaining;
        final int rank;

        Selection(ItemKey key, boolean fromProduced, ItemStack stack, long remaining, int rank) {
            this.key = key;
            this.fromProduced = fromProduced;
            this.stack = stack;
            this.remaining = remaining;
            this.rank = rank;
        }
    }
}
