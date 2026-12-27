package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

import net.minecraft.item.Item;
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

    private static final Map<RecipeSource, Map<ItemKey, List<ToolTemplateRaw>>> SHARED_TOOL_TEMPLATES = Collections
        .synchronizedMap(new WeakHashMap<RecipeSource, Map<ItemKey, List<ToolTemplateRaw>>>());

    public static final int MAX_DEPTH = 64;
    public static final int MAX_STEPS = 4096;
    public static final int MAX_VISITED_NODES = 100000;
    private static final int EXACT_MAX_KEYS = 16;
    private static final int EXACT_MAX_RECIPES = 48;
    private static final int EXACT_MAX_SLOTS = 6;
    private static final int EXACT_MAX_AMOUNT = 16;
    private static final int EXACT_MAX_STOCK = 64;
    private static final int EXACT_MAX_PRODUCED = 64;
    private static final int EXACT_MAX_TIMES = 16;
    private static final int EXACT_MAX_STATES = 8000;

    private final RecipeSource source;
    private final FluidStore fluidStore;
    private final FluidOption fluidOption;
    private final List<ItemKey> preferred;
    private final Map<ItemKey, Long> seedStock;
    private final Set<ItemKey> machineTools;
    private final Set<String> freeCircuitMachineTypes;
    private final RecipeChoices choices;
    private final PlanEnvironment environment;
    private final BooleanSupplier cancelled;
    private final Map<ItemKey, List<CraftRecipe>> recipeCache = new HashMap<ItemKey, List<CraftRecipe>>();
    private final Map<ItemKey, List<CraftRecipe>> choiceRecipeCache = new HashMap<ItemKey, List<CraftRecipe>>();
    private final Map<Ingredient, RecipeChoices.IngredientChoice> ingredientChoiceCache = new IdentityHashMap<Ingredient, RecipeChoices.IngredientChoice>();
    private final Map<ItemKey, List<CraftRecipe>> outputMatchCache = new HashMap<ItemKey, List<CraftRecipe>>();
    private final Map<ItemKey, ToolKind> toolKindCache = new HashMap<ItemKey, ToolKind>();
    private final Map<ItemKey, TemplateInfo> templateCache = new HashMap<ItemKey, TemplateInfo>();
    private final Map<CraftRecipe, ItemKey> soleInputCache = new IdentityHashMap<CraftRecipe, ItemKey>();
    private final Map<CraftRecipe, Boolean> detourCache = new IdentityHashMap<CraftRecipe, Boolean>();
    private final Map<CraftRecipe, String> recipeSignatureCache = new IdentityHashMap<CraftRecipe, String>();
    private final ToolWear toolWear = new ToolWear();
    private final Map<MemoKey, CachedOutcome> memo = new HashMap<MemoKey, CachedOutcome>();
    private final Map<ItemKey, Boolean> toolItemCache = new HashMap<ItemKey, Boolean>();
    private final Map<ItemKey, Double> materialValueCache = new HashMap<ItemKey, Double>();
    private final Map<FluidKey, Double> fluidWeightCache = new HashMap<FluidKey, Double>();
    private final Set<ItemKey> materialValueActive = new HashSet<ItemKey>();
    private final Map<CraftRecipe, Double> recipeEstimateCache = new IdentityHashMap<CraftRecipe, Double>();
    private final Map<CraftRecipe, Double> recipeLowerBoundCache = new IdentityHashMap<CraftRecipe, Double>();
    private final Map<ItemKey, List<CraftRecipe>> orderedRecipeCache = new HashMap<ItemKey, List<CraftRecipe>>();
    private final Map<ItemKey, List<ToolGroupTemplate>> toolTemplateCache = new HashMap<ItemKey, List<ToolGroupTemplate>>();
    private final Map<ItemKey, Boolean> concreteProducibleCache = new HashMap<ItemKey, Boolean>();
    private final Map<Ingredient, Boolean> ingredientToolCache = new IdentityHashMap<Ingredient, Boolean>();
    private final Map<Ingredient, Boolean> ingredientStockCache = new IdentityHashMap<Ingredient, Boolean>();
    private final Map<CraftRecipe, Integer> recipeOrderScoreCache = new IdentityHashMap<CraftRecipe, Integer>();
    private final Map<ItemKey, Integer> optionOrderScoreCache = new HashMap<ItemKey, Integer>();
    private ReachabilitySource.Reachable reachable;
    private Map<ItemKey, Long> initialStock = Collections.emptyMap();
    private Map<Item, List<ItemKey>> stockKeysByItem = Collections.emptyMap();
    private long visited;
    private long visitLimit = MAX_VISITED_NODES;
    private int missingExpandBudget;

    private CraftPlanner(RecipeSource source, FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferred,
        Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitMachineTypes,
        RecipeChoices choices, PlanEnvironment environment, BooleanSupplier cancelled) {
        this.source = source;
        this.fluidStore = fluidStore;
        this.fluidOption = fluidOption;
        this.preferred = preferred;
        this.seedStock = seedStock;
        this.machineTools = machineTools;
        this.freeCircuitMachineTypes = freeCircuitMachineTypes == null ? Collections.<String>emptySet()
            : freeCircuitMachineTypes;
        this.choices = choices == null ? RecipeChoices.NONE : choices;
        this.environment = environment == null ? PlanEnvironment.DEFAULT : environment;
        this.cancelled = cancelled;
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
            PlanEnvironment.DEFAULT);
    }

    /** Same planning with a cancellation check; a cancelled search throws CancellationException. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, BooleanSupplier cancellation) {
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
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Planning with fixed player recipe and ingredient choices. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices recipeChoices) {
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
            recipeChoices,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Fixed choices with a cancellation check. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices recipeChoices, BooleanSupplier cancellation) {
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
            recipeChoices,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Same planning with machine/crafter availability and costing; uses no cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, PlanEnvironment environment) {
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
            RecipeChoices.NONE,
            environment,
            null);
    }

    /** Environment with a cancellation check. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, PlanEnvironment environment, BooleanSupplier cancellation) {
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
            RecipeChoices.NONE,
            environment,
            cancellation);
    }

    /** Environment together with fixed choices, without cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices recipeChoices, PlanEnvironment environment) {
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
            recipeChoices,
            environment,
            null);
    }

    /** Plans with machines that can provide a free ghost circuit; those machine types need no circuit item. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes) {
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
            freeCircuitTypes,
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Free ghost circuits with a cancellation check. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Free ghost circuits with fixed player choices. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices) {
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
            freeCircuitTypes,
            recipeChoices,
            PlanEnvironment.DEFAULT,
            null);
    }

    /** Free ghost circuits with fixed choices and a cancellation check. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        BooleanSupplier cancellation) {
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
            freeCircuitTypes,
            recipeChoices,
            PlanEnvironment.DEFAULT,
            cancellation);
    }

    /** Full planning call with fixed choices, environment and cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, RecipeChoices recipeChoices, PlanEnvironment environment,
        BooleanSupplier cancellation) {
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
            Collections.<String>emptySet(),
            recipeChoices,
            environment,
            cancellation);
    }

    /** Full planning call with free-circuit types, fixed choices, environment and cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        PlanEnvironment environment, BooleanSupplier cancellation) {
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
        Set<String> freeCircuits = new LinkedHashSet<String>();
        if (freeCircuitTypes != null) {
            for (String type : freeCircuitTypes) {
                if (type != null && !type.isEmpty()) {
                    freeCircuits.add(type);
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
            Collections.unmodifiableSet(freeCircuits),
            recipeChoices,
            environment,
            cancellation);
        return planner.run(targetKey, amount, stock);
    }

    private CraftPlan run(ItemKey targetKey, long amount, Map<ItemKey, Long> stockInput) {
        loadStock(stockInput);
        if (source instanceof ReachabilitySource) {
            reachable = ((ReachabilitySource) source).computeReachable(
                initialStock,
                seedStock,
                machineTools,
                fluidStore,
                environment,
                cancelled);
        }
        return search(targetKey, amount);
    }

    private void loadStock(Map<ItemKey, Long> stockInput) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        Map<Item, List<ItemKey>> byItem = new LinkedHashMap<Item, List<ItemKey>>();
        if (stockInput != null) {
            for (Map.Entry<ItemKey, Long> entry : stockInput.entrySet()) {
                ItemKey key = entry.getKey();
                Long value = entry.getValue();
                if (key == null || key.getItem() == null || value == null || value.longValue() <= 0L) {
                    continue;
                }
                stock.put(key, Long.valueOf(value.longValue()));
                List<ItemKey> keys = byItem.get(key.getItem());
                if (keys == null) {
                    keys = new ArrayList<ItemKey>();
                    byItem.put(key.getItem(), keys);
                }
                keys.add(key);
            }
        }
        this.initialStock = Collections.unmodifiableMap(stock);
        this.stockKeysByItem = byItem;
    }

    private CraftPlan search(ItemKey targetKey, long amount) {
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
        memo.clear();
        visited = 0L;
        visitLimit = MAX_VISITED_NODES;
        missingExpandBudget = 160;
        State state = new State();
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
            boolean possible = !state.hasMissing();
            for (ActiveTool tool : state.activeTools) {
                ItemKey wornKey = ItemKey.of(tool.state);
                if (wornKey != null) {
                    addProduced(state, wornKey, 1L);
                    ToolCounter counter = toolCounter(state, tool.kind);
                    counter.toolsReturned = Math.addExact(counter.toolsReturned, 1L);
                }
            }
            for (Map.Entry<ItemKey, Long> entry : state.delivered.entrySet()) {
                addProduced(state, entry.getKey(), entry.getValue());
            }
            Map<ItemKey, Long> itemsTaken = positiveItems(state.taken);
            Map<ItemKey, Long> itemsLeft = positiveItems(state.produced);
            Map<FluidKey, Long> fluidUsed = positiveFluids(state.fluidConsumed);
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
            CraftPlan normal = new CraftPlan(
                targetKey,
                amount,
                possible,
                PlanProblem.NONE,
                null,
                compactSteps(state.steps),
                itemsTaken,
                itemsLeft,
                fluidUsed,
                positiveItems(state.missingItems),
                positiveFluids(state.missingFluids),
                tools,
                materialCost(state));
            CraftPlan exact = improveWithExactSearch(targetKey, amount, normal);
            return exact == null ? normal : exact;
        } catch (ArithmeticException e) {
            return impossible(
                targetKey,
                amount,
                PlanProblem.ARITHMETIC_OVERFLOW,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap());
        }
    }

    private CraftPlan improveWithExactSearch(ItemKey targetKey, long amount, CraftPlan normal) {
        checkCancelled();
        if (reachable != null || targetKey == null || amount <= 0L || amount > EXACT_MAX_AMOUNT
            || normal.isLimitReached()) {
            return null;
        }
        if (normal.getProblem() != PlanProblem.NONE) {
            return null;
        }
        if (normal.isPossible() && (normal.getSteps()
            .isEmpty()
            || !normal.getTools()
                .isEmpty()
            || !normal.getFluidUsed()
                .isEmpty())) {
            return null;
        }
        if (!normal.isPossible() && (!normal.getMissingFluids()
            .isEmpty()
            || !normal.getTools()
                .isEmpty())) {
            return null;
        }
        for (CraftStep normalStep : normal.getSteps()) {
            CraftRecipe normalRecipe = normalStep.getRecipe();
            if (normalRecipe == null || !normalRecipe.getChanceOutputs()
                .isEmpty()
                || !normalRecipe.getChanceFluidOutputs()
                    .isEmpty()
                || !normalRecipe.getLeftovers()
                    .isEmpty()) {
                return null;
            }
        }
        Map<ItemKey, Integer> indexes = new LinkedHashMap<ItemKey, Integer>();
        List<ItemKey> keys = new ArrayList<ItemKey>();
        indexes.put(targetKey, Integer.valueOf(0));
        keys.add(targetKey);
        List<ExactRecipeDraft> drafts = new ArrayList<ExactRecipeDraft>();
        int cursor = 0;
        while (cursor < keys.size()) {
            checkCancelled();
            ItemKey key = keys.get(cursor++);
            List<CraftRecipe> recipes = recipesForChoice(key);
            if (recipes == null) {
                continue;
            }
            for (CraftRecipe recipe : recipes) {
                checkCancelled();
                if (recipe == null || !key.equals(recipe.getOutputKey())
                    || recipe.getOutputCount() <= 0
                    || recipe.getSpecialItem() != null
                    || needsCircuitTool(recipe)
                    || hasRequiredTools(recipe)
                    || !recipe.getFluidInputs()
                        .isEmpty()
                    || !recipe.getFluidOutputs()
                        .isEmpty()
                    || !recipe.getChanceOutputs()
                        .isEmpty()
                    || !recipe.getChanceFluidOutputs()
                        .isEmpty()
                    || !recipe.getLeftovers()
                        .isEmpty()
                    || recipe.isSelfConsuming()
                    || recipe.getIngredients()
                        .isEmpty()
                    || recipe.getIngredients()
                        .size() > EXACT_MAX_SLOTS) {
                    continue;
                }
                if (recipe.isMachineRecipe() && environment
                    .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick()) == null) {
                    continue;
                }
                Map<ItemKey, Integer> needs = new LinkedHashMap<ItemKey, Integer>();
                boolean supported = true;
                for (Ingredient ingredient : recipe.getIngredients()) {
                    ItemKey ingredientKey = exactIngredientKey(ingredient);
                    if (ingredientKey == null) {
                        supported = false;
                        break;
                    }
                    Integer index = indexes.get(ingredientKey);
                    if (index == null) {
                        if (keys.size() >= EXACT_MAX_KEYS) {
                            return null;
                        }
                        index = Integer.valueOf(keys.size());
                        indexes.put(ingredientKey, index);
                        keys.add(ingredientKey);
                    }
                    Integer current = needs.get(ingredientKey);
                    needs.put(ingredientKey, Integer.valueOf((current == null ? 0 : current.intValue()) + 1));
                }
                if (!supported) {
                    continue;
                }
                if (drafts.size() >= EXACT_MAX_RECIPES) {
                    return null;
                }
                ExactRecipeDraft draft = new ExactRecipeDraft();
                draft.recipe = recipe;
                draft.outputIndex = indexes.get(key)
                    .intValue();
                draft.outputCount = recipe.getOutputCount();
                draft.needs = needs;
                drafts.add(draft);
            }
        }
        if (drafts.isEmpty()) {
            return null;
        }
        int keyCount = keys.size();
        int[] recipeCounts = new int[keyCount];
        for (ExactRecipeDraft draft : drafts) {
            recipeCounts[draft.outputIndex]++;
        }
        boolean alternative = false;
        for (int count : recipeCounts) {
            if (count > 1) {
                alternative = true;
                break;
            }
        }
        if (!alternative) {
            return null;
        }
        List<ExactRecipe> recipes = new ArrayList<ExactRecipe>(drafts.size());
        for (ExactRecipeDraft draft : drafts) {
            ExactRecipe exact = new ExactRecipe();
            exact.recipe = draft.recipe;
            exact.outputIndex = draft.outputIndex;
            exact.outputCount = draft.outputCount;
            if (draft.recipe.isMachineRecipe()) {
                exact.machineTiming = environment.machineTiming(
                    draft.recipe.getMachineType(),
                    draft.recipe.getDurationTicks(),
                    draft.recipe.getEuPerTick());
            }
            exact.needs = new int[keyCount];
            for (Map.Entry<ItemKey, Integer> entry : draft.needs.entrySet()) {
                exact.needs[indexes.get(entry.getKey())
                    .intValue()] = entry.getValue()
                        .intValue();
            }
            recipes.add(exact);
        }
        int[] initial = new int[keyCount];
        long stockTotal = 0L;
        for (int i = 0; i < keyCount; i++) {
            long value = countOf(initialStock, keys.get(i));
            if (value < 0L || value > EXACT_MAX_STOCK) {
                return null;
            }
            initial[i] = (int) value;
            stockTotal += value;
        }
        if (stockTotal > EXACT_MAX_STOCK) {
            return null;
        }
        int amountInt = (int) amount;
        int reserved = Math.min(initial[0], amountInt);
        int need = amountInt - reserved;
        if (need <= 0) {
            return null;
        }
        int[] startStock = initial.clone();
        startStock[0] -= reserved;
        int[] startProduced = new int[keyCount];
        PriorityQueue<ExactNode> queue = new PriorityQueue<ExactNode>();
        Set<String> visited = new HashSet<String>();
        int serial = 0;
        double reservedMaterial = (double) reserved * itemWeight(keys.get(0));
        ExactNode start = new ExactNode(
            startStock,
            startProduced,
            reservedMaterial,
            reserved,
            0.0D,
            0.0D,
            0L,
            0,
            null,
            -1,
            0,
            serial++);
        queue.add(start);
        visited.add(exactStateKey(startStock, startProduced));
        ExactNode goal = null;
        int expanded = 0;
        int seen = 1;
        while (!queue.isEmpty()) {
            checkCancelled();
            ExactNode node = queue.poll();
            if (++expanded > EXACT_MAX_STATES) {
                return null;
            }
            if (node.produced[0] >= need) {
                goal = node;
                break;
            }
            for (int recipeIndex = 0; recipeIndex < recipes.size(); recipeIndex++) {
                ExactRecipe recipe = recipes.get(recipeIndex);
                int maxTimes = EXACT_MAX_TIMES;
                for (int k = 0; k < keyCount; k++) {
                    if (recipe.needs[k] > 0) {
                        int available = node.stock[k] + node.produced[k];
                        maxTimes = Math.min(maxTimes, available / recipe.needs[k]);
                    }
                }
                if (maxTimes <= 0) {
                    continue;
                }
                for (int times = 1; times <= maxTimes; times++) {
                    int[] stock = node.stock.clone();
                    int[] produced = node.produced.clone();
                    double material = node.material;
                    long materialItems = node.materialItems;
                    boolean enough = true;
                    for (int k = 0; k < keyCount; k++) {
                        int needCount = recipe.needs[k] * times;
                        if (needCount <= 0) {
                            continue;
                        }
                        int fromProduced = Math.min(produced[k], needCount);
                        produced[k] -= fromProduced;
                        needCount -= fromProduced;
                        int fromStock = Math.min(stock[k], needCount);
                        stock[k] -= fromStock;
                        material += (double) fromStock * itemWeight(keys.get(k));
                        materialItems += fromStock;
                        if (fromStock < needCount) {
                            enough = false;
                            break;
                        }
                    }
                    if (!enough) {
                        continue;
                    }
                    int outputTotal = recipe.outputCount * times;
                    if (produced[recipe.outputIndex] > EXACT_MAX_PRODUCED - outputTotal) {
                        continue;
                    }
                    produced[recipe.outputIndex] += outputTotal;
                    String stateKey = exactStateKey(stock, produced);
                    if (!visited.add(stateKey)) {
                        continue;
                    }
                    if (++seen > EXACT_MAX_STATES * 4) {
                        return null;
                    }
                    double addedTime;
                    double addedEnergy;
                    if (recipe.machineTiming != null) {
                        addedTime = recipe.machineTiming.getTicksPerRun() * (double) times;
                        addedEnergy = recipe.machineTiming.getEnergyPerRun() * (double) times;
                    } else {
                        addedTime = environment.tableTicks((long) times);
                        addedEnergy = 0.0D;
                    }
                    queue.add(
                        new ExactNode(
                            stock,
                            produced,
                            material,
                            materialItems,
                            node.timeTicks + addedTime,
                            node.energyEu + addedEnergy,
                            node.crafts + times,
                            node.steps + 1,
                            node,
                            recipeIndex,
                            times,
                            serial++));
                }
            }
        }
        if (goal == null) {
            return null;
        }
        List<ExactNode> actions = new ArrayList<ExactNode>();
        for (ExactNode node = goal; node != null && node.prev != null; node = node.prev) {
            actions.add(node);
        }
        Collections.reverse(actions);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < keyCount; i++) {
            if (initial[i] > 0) {
                stock.put(keys.get(i), Long.valueOf(initial[i]));
            }
        }
        Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> produced = new LinkedHashMap<ItemKey, Long>();
        if (reserved > 0) {
            decrement(stock, targetKey, reserved);
            addMap(taken, targetKey, reserved);
        }
        List<CraftStep> steps = new ArrayList<CraftStep>();
        long crafts = 0L;
        for (ExactNode action : actions) {
            ExactRecipe recipe = recipes.get(action.recipeIndex);
            int times = action.times;
            Map<ItemKey, Long> itemsUsed = new LinkedHashMap<ItemKey, Long>();
            for (int k = 0; k < keyCount; k++) {
                int perCraft = recipe.needs[k];
                if (perCraft > 0) {
                    ItemKey ingredientKey = keys.get(k);
                    addMap(itemsUsed, ingredientKey, (long) perCraft * times);
                    long required = (long) perCraft * times;
                    long fromProduced = Math.min(required, countOf(produced, ingredientKey));
                    if (fromProduced > 0L) {
                        decrement(produced, ingredientKey, fromProduced);
                        required -= fromProduced;
                    }
                    if (required > 0L) {
                        if (countOf(stock, ingredientKey) < required) {
                            return null;
                        }
                        decrement(stock, ingredientKey, required);
                        addMap(taken, ingredientKey, required);
                    }
                }
            }
            ItemKey outputKey = keys.get(recipe.outputIndex);
            addMap(produced, outputKey, (long) recipe.outputCount * times);
            steps.add(
                new CraftStep(
                    recipe.recipe,
                    times,
                    itemsUsed,
                    Collections.<FluidKey, Long>emptyMap(),
                    Collections.<ToolKind, Long>emptyMap()));
            crafts += times;
        }
        if (countOf(produced, targetKey) < need) {
            return null;
        }
        decrement(produced, targetKey, need);
        addMap(produced, targetKey, amount);
        double exactMaterial = 0.0D;
        for (Map.Entry<ItemKey, Long> entry : taken.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !isToolItem(entry.getKey())) {
                exactMaterial += (double) entry.getValue()
                    .longValue() * itemWeight(entry.getKey());
            }
        }
        if (Math.abs(exactMaterial - goal.material) > 1e-9D * Math.max(1.0D, Math.abs(goal.material))) {
            return null;
        }
        CraftPlan exactPlan = new CraftPlan(
            targetKey,
            amount,
            true,
            PlanProblem.NONE,
            steps,
            positiveItems(taken),
            positiveItems(produced),
            Collections.<FluidKey, Long>emptyMap(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<FluidKey, Long>emptyMap(),
            Collections.<ToolSummary>emptyList());
        if (!normal.isPossible()) {
            return exactPlan;
        }
        double normalMaterial = 0.0D;
        for (Map.Entry<ItemKey, Long> entry : normal.getItemsTaken()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !isToolItem(entry.getKey())) {
                normalMaterial += (double) entry.getValue()
                    .longValue() * itemWeight(entry.getKey());
            }
        }
        double normalTime = 0.0D;
        double normalEnergy = 0.0D;
        long normalCrafts = 0L;
        for (CraftStep step : normal.getSteps()) {
            normalCrafts += step.getTimes();
            CraftRecipe recipe = step.getRecipe();
            if (recipe.isMachineRecipe()) {
                PlanEnvironment.MachineTiming timing = environment
                    .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick());
                if (timing == null) {
                    return null;
                }
                normalTime += timing.getTicksPerRun() * (double) step.getTimes();
                normalEnergy += timing.getEnergyPerRun() * (double) step.getTimes();
            } else {
                normalTime += environment.tableTicks(step.getTimes());
            }
        }
        int normalSteps = normal.getSteps()
            .size();
        if (!closeCost(exactMaterial, normalMaterial)) {
            return exactMaterial < normalMaterial ? exactPlan : null;
        }
        long exactTakenItems = 0L;
        for (Long value : taken.values()) {
            exactTakenItems += value == null ? 0L : value.longValue();
        }
        long normalTakenItems = 0L;
        for (Long value : normal.getItemsTaken()
            .values()) {
            normalTakenItems += value == null ? 0L : value.longValue();
        }
        if (exactTakenItems != normalTakenItems) {
            return exactTakenItems < normalTakenItems ? exactPlan : null;
        }
        if (!closeCost(goal.timeTicks, normalTime)) {
            return goal.timeTicks < normalTime ? exactPlan : null;
        }
        if (!closeCost(goal.energyEu, normalEnergy)) {
            return goal.energyEu < normalEnergy ? exactPlan : null;
        }
        if (crafts != normalCrafts) {
            return crafts < normalCrafts ? exactPlan : null;
        }
        if (steps.size() != normalSteps) {
            return steps.size() < normalSteps ? exactPlan : null;
        }
        return null;
    }

    private ItemKey exactIngredientKey(Ingredient ingredient) {
        if (ingredient == null) {
            return null;
        }
        RecipeChoices.IngredientChoice fixed = fixedIngredientChoice(ingredient);
        if (fixed != null && fixed.isItem()) {
            ItemKey chosen = fixed.getItem();
            if (!ingredientAccepts(ingredient, chosen)) {
                return null;
            }
            TemplateInfo info = templateInfo(chosen.toStack(1));
            if (info.fluidInfo != null || info.kind != null || info.toolStack) {
                return null;
            }
            return chosen;
        }
        List<ItemStack> templates = ingredient.accepted();
        if (templates.isEmpty()) {
            return null;
        }
        ItemKey found = null;
        for (ItemStack template : templates) {
            if (template == null || template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                return null;
            }
            TemplateInfo info = templateInfo(template);
            if (info.fluidInfo != null || info.kind != null || info.toolStack) {
                return null;
            }
            ItemKey key = ItemKey.of(template);
            if (key == null) {
                return null;
            }
            if (found == null) {
                found = key;
            } else if (!found.equals(key)) {
                return null;
            }
        }
        return found;
    }

    private static String exactStateKey(int[] stock, int[] produced) {
        StringBuilder builder = new StringBuilder((stock.length + produced.length) * 4);
        for (int value : stock) {
            builder.append(value)
                .append(',');
        }
        builder.append('|');
        for (int value : produced) {
            builder.append(value)
                .append(',');
        }
        return builder.toString();
    }

    private static final class ExactRecipeDraft {

        CraftRecipe recipe;
        int outputIndex;
        int outputCount;
        Map<ItemKey, Integer> needs;
    }

    private static final class ExactRecipe {

        CraftRecipe recipe;
        int outputIndex;
        int outputCount;
        int[] needs;
        PlanEnvironment.MachineTiming machineTiming;
    }

    private static boolean closeCost(double first, double second) {
        if (first == second) {
            return true;
        }
        double scale = Math.max(1.0D, Math.max(Math.abs(first), Math.abs(second)));
        return Math.abs(first - second) <= 1e-12D * scale;
    }

    private static final class ExactNode implements Comparable<ExactNode> {

        final int[] stock;
        final int[] produced;
        final double material;
        final long materialItems;
        final double timeTicks;
        final double energyEu;
        final long crafts;
        final int steps;
        final ExactNode prev;
        final int recipeIndex;
        final int times;
        final int serial;

        ExactNode(int[] stock, int[] produced, double material, long materialItems, double timeTicks, double energyEu,
            long crafts, int steps, ExactNode prev, int recipeIndex, int times, int serial) {
            this.stock = stock;
            this.produced = produced;
            this.material = material;
            this.materialItems = materialItems;
            this.timeTicks = timeTicks;
            this.energyEu = energyEu;
            this.crafts = crafts;
            this.steps = steps;
            this.prev = prev;
            this.recipeIndex = recipeIndex;
            this.times = times;
            this.serial = serial;
        }

        @Override
        public int compareTo(ExactNode other) {
            if (!closeCost(material, other.material)) {
                return material < other.material ? -1 : 1;
            }
            if (materialItems != other.materialItems) {
                return materialItems < other.materialItems ? -1 : 1;
            }
            if (!closeCost(timeTicks, other.timeTicks)) {
                return timeTicks < other.timeTicks ? -1 : 1;
            }
            if (!closeCost(energyEu, other.energyEu)) {
                return energyEu < other.energyEu ? -1 : 1;
            }
            if (crafts != other.crafts) {
                return crafts < other.crafts ? -1 : 1;
            }
            if (steps != other.steps) {
                return steps < other.steps ? -1 : 1;
            }
            return Integer.compare(serial, other.serial);
        }
    }

    private static boolean isLimitProblem(PlanProblem problem) {
        return problem == PlanProblem.DEPTH_LIMIT || problem == PlanProblem.STEP_LIMIT
            || problem == PlanProblem.VISITED_LIMIT
            || problem == PlanProblem.ARITHMETIC_OVERFLOW;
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

    private void checkCancelled() {
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new CancellationException("order plan cancelled");
        }
    }

    /**
     * True when the machine of this recipe selects the recipe circuit in its ghost slot, so the
     * circuit is neither an ingredient, a missing item nor something to craft. A non-ghostable
     * circuit still needs a real item, and a machine type without a selectable circuit slot
     * needs the real item too.
     */
    private boolean isFreeCircuit(CraftRecipe recipe) {
        if (recipe == null || !recipe.isMachineRecipe()) {
            return false;
        }
        ItemStack circuit = recipe.getCircuit();
        if (circuit == null || !recipe.isCircuitFree()) {
            return false;
        }
        String type = recipe.getMachineType();
        if (type != null && freeCircuitMachineTypes.contains(type)) {
            return true;
        }
        return MachineCircuit.isFreeInMachine(circuit);
    }

    /** True when a machine recipe still requires a real circuit item after the free ghost slot. */
    private boolean needsCircuitTool(CraftRecipe recipe) {
        return recipe != null && recipe.isMachineRecipe() && recipe.getCircuit() != null && !isFreeCircuit(recipe);
    }

    /** True when a machine recipe has a tool other than the free ghost circuit itself. */
    private boolean hasRequiredTools(CraftRecipe recipe) {
        if (recipe == null || recipe.getTools()
            .isEmpty()) {
            return false;
        }
        boolean freeCircuit = isFreeCircuit(recipe);
        ItemStack circuit = freeCircuit ? recipe.getCircuit() : null;
        for (Ingredient tool : recipe.getTools()) {
            if (MachineCircuit.isFreeInMachine(tool)) {
                continue;
            }
            if (freeCircuit && circuit != null && tool.matches(circuit)) {
                continue;
            }
            return true;
        }
        return false;
    }

    private Outcome ensureAvailable(State state, ItemKey key, long needed, int depth) {
        checkCancelled();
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
        if (state.path.contains(key)) {
            state.pathHits++;
            return Outcome.failure(Failure.cycle(key));
        }
        long shortage = needed - available;
        boolean memoEligible = memoEligible(state);
        MemoKey memoKey = null;
        if (memoEligible) {
            memoKey = new MemoKey(key, shortage, depth);
            CachedOutcome cached = memo.get(memoKey);
            if (cached != null) {
                State next = state.copy();
                cached.apply(next);
                return Outcome.success(next, new Contribution());
            }
        }
        long baseTaken = state.takenTotal;
        long baseStockSeen = state.stockSeen;
        long baseFluidTouches = state.fluidTouches;
        long basePathHits = state.pathHits;
        long baseCrafts = state.crafts;
        int baseSteps = state.steps.size();
        Map<ItemKey, Long> baseMissing = state.missingItems;
        Map<FluidKey, Long> baseMissingFluids = state.missingFluids;
        double baseMaterialCost = materialCost(state);
        boolean keyProducible = reachable == null || reachable.contains(key);
        List<CraftRecipe> recipes = orderedRecipesFor(key);
        State bestState = null;
        Quality bestQuality = null;
        boolean attempted = false;
        boolean sawLimit = false;
        boolean sawCycle = false;
        PlanProblem limitProblem = null;
        ItemKey ancestorCycle = null;
        ItemKey selfCycle = null;
        Failure cycleFailure = null;
        ItemKey noSeedKey = null;
        long noSeedNeed = 0L;
        ItemKey missingMachineTool = null;
        if (recipes != null) {
            for (CraftRecipe recipe : recipes) {
                checkCancelled();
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
                    continue;
                }
                PlanEnvironment.MachineTiming machineTiming = null;
                if (machine) {
                    machineTiming = environment
                        .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick());
                    if (machineTiming == null) {
                        continue;
                    }
                }
                if (reachable != null && keyProducible && !recipeCanBePossible(recipe)) {
                    continue;
                }
                attempted = true;
                long branchVisited = visited;
                if (state.steps.size() >= MAX_STEPS) {
                    sawLimit = true;
                    if (limitProblem == null) {
                        limitProblem = PlanProblem.STEP_LIMIT;
                    }
                    break;
                }
                try {
                    boolean selfMachine = machine && selfPerRun > 0L;
                    long times = selfMachine ? ceilDiv(shortage, netGain) : ceilDiv(shortage, (long) outCount);
                    if (reachable != null && bestQuality != null && bestQuality.possible) {
                        double lower = baseMaterialCost + recipeLowerBoundPerRun(recipe, state) * (double) times;
                        if (lower >= bestQuality.materialCost - 1e-12D) {
                            continue;
                        }
                    }
                    if (reachable != null && bestQuality != null && !bestQuality.possible && !bestQuality.loop
                        && !bestQuality.detour) {
                        long[] lower = recipeMissingLowerBound(recipe);
                        if (lower[0] > bestQuality.unmakeableMissing
                            || (lower[0] == bestQuality.unmakeableMissing && lower[1] > bestQuality.missingTotal)) {
                            continue;
                        }
                    }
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
                        int toolCount = recipe.getTools()
                            .size();
                        boolean freeCircuit = isFreeCircuit(recipe);
                        boolean needsCircuit = needsCircuitTool(recipe);
                        int totalTools = toolCount + (needsCircuit ? 1 : 0);
                        for (int ti = 0; ti < totalTools; ti++) {
                            Ingredient tool = ti < toolCount ? recipe.getTools()
                                .get(ti) : Ingredient.of(recipe.getCircuit());
                            if (MachineCircuit.isFreeInMachine(tool)) {
                                continue;
                            }
                            if (freeCircuit && recipe.getCircuit() != null && tool.matches(recipe.getCircuit())) {
                                continue;
                            }
                            RecipeChoices.IngredientChoice fixedTool = fixedIngredientChoice(tool);
                            if (fixedTool != null && fixedTool.isItem()
                                && !ingredientAccepts(tool, fixedTool.getItem())) {
                                missingMachineTool = fixedTool.getItem();
                                failed = true;
                                break;
                            }
                            if (toolAvailableForChoice(trial, tool)) {
                                continue;
                            }
                            ItemKey toolKey = representativeToolKey(tool);
                            if (toolKey == null) {
                                missingMachineTool = fixedTool != null && fixedTool.isItem() ? fixedTool.getItem()
                                    : firstToolKey(tool);
                                failed = true;
                                break;
                            }
                            Outcome toolOutcome = supplyMachineTool(trial, tool, toolKey, depth + 1);
                            if (!toolOutcome.isSuccess()) {
                                failed = true;
                                Failure failure = toolOutcome.failure;
                                if (failure.problem != null) {
                                    sawLimit = true;
                                    if (limitProblem == null) {
                                        limitProblem = failure.problem;
                                    }
                                } else {
                                    sawCycle = true;
                                    trial.pathHits++;
                                    ItemKey repeated = failure.repeatedKey;
                                    if (repeated != null && state.path.contains(repeated)) {
                                        if (ancestorCycle == null) {
                                            ancestorCycle = repeated;
                                        }
                                    } else if (repeated != null && repeated.equals(key)) {
                                        selfCycle = key;
                                    } else if (cycleFailure == null) {
                                        cycleFailure = failure;
                                    }
                                }
                                break;
                            }
                            trial = toolOutcome.state;
                        }
                    }
                    if (!failed) {
                        for (Ingredient ingredient : recipe.getIngredients()) {
                            if (selfMachine && ingredientIsOutput(ingredient, recipe)) {
                                continue;
                            }
                            Outcome ingredientOutcome = supplyIngredient(trial, ingredient, times, depth + 1);
                            if (!ingredientOutcome.isSuccess()) {
                                failed = true;
                                Failure failure = ingredientOutcome.failure;
                                if (failure.problem != null) {
                                    sawLimit = true;
                                    if (limitProblem == null) {
                                        limitProblem = failure.problem;
                                    }
                                } else {
                                    sawCycle = true;
                                    trial.pathHits++;
                                    ItemKey repeated = failure.repeatedKey;
                                    if (repeated != null && state.path.contains(repeated)) {
                                        if (ancestorCycle == null) {
                                            ancestorCycle = repeated;
                                        }
                                    } else if (repeated != null && repeated.equals(key)) {
                                        selfCycle = key;
                                    } else if (cycleFailure == null) {
                                        cycleFailure = failure;
                                    }
                                }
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
                    addRecipeReturns(trial, recipe, times);
                    if (machine && machineTiming != null) {
                        trial.timeTicks += machineTiming.getTicksPerRun() * (double) times;
                        trial.energyEu += machineTiming.getEnergyPerRun() * (double) times;
                    } else {
                        trial.timeTicks += environment.tableTicks(times);
                    }
                    CraftStep step = new CraftStep(
                        recipe,
                        times,
                        stepContribution.itemsUsed,
                        stepContribution.fluidUsed,
                        stepContribution.toolUses);
                    trial.steps.add(step);
                    trial.crafts = Math.addExact(trial.crafts, times);
                    ItemKey soleInput = soleInputKey(recipe);
                    boolean detour = soleInput != null && isUnpackDetour(recipe)
                        && addedAmount(trial.missingItems, baseMissing, soleInput) > 0L;
                    Quality quality = quality(trial, baseMissing, baseMissingFluids, detour);
                    trial.path.remove(key);
                    if (bestQuality == null || quality.betterThan(bestQuality)) {
                        bestState = trial;
                        bestQuality = quality;
                    }
                    if (reachable != null && bestQuality != null && !bestQuality.possible && !bestQuality.loop
                        && !bestQuality.detour && bestQuality.unmakeableMissing == 0 && bestQuality.missingTotal <= 1L
                        && bestQuality.materialCost <= 1e-12D) {
                        break;
                    }
                } catch (ArithmeticException e) {
                    sawLimit = true;
                    if (limitProblem == null) {
                        limitProblem = PlanProblem.ARITHMETIC_OVERFLOW;
                    }
                }
                if (visited > visitLimit) {
                    visited = branchVisited;
                }
            }
        }
        if (bestState != null) {
            if (memoEligible && memoKey != null
                && !sawCycle
                && bestState.takenTotal == baseTaken
                && bestState.stockSeen == baseStockSeen
                && bestState.fluidTouches == baseFluidTouches
                && bestState.pathHits == basePathHits
                && bestState.activeTools.isEmpty()
                && bestState.toolCounters.isEmpty()
                && bestState.fluidConsumed.isEmpty()
                && bestState.delivered.isEmpty()) {
                memo.put(
                    memoKey,
                    CachedOutcome.of(
                        state,
                        bestState,
                        baseSteps,
                        baseMissing,
                        baseMissingFluids,
                        bestState.crafts - baseCrafts));
            }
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
        if (missingMachineTool != null) {
            State next = state.copy();
            addMissingItem(next, missingMachineTool, 1L);
            addProduced(next, key, shortage);
            return Outcome.success(next, new Contribution());
        }
        if (sawCycle) {
            if (ancestorCycle != null) {
                return Outcome.failure(Failure.cycle(ancestorCycle));
            }
            if (selfCycle != null) {
                State next = state.copy();
                addMissingItem(next, key, shortage);
                addProduced(next, key, shortage);
                return Outcome.success(next, new Contribution());
            }
            return Outcome.failure(cycleFailure != null ? cycleFailure : Failure.cycle(key));
        }
        if (!attempted) {
            State next = state.copy();
            addMissingItem(next, key, shortage);
            addProduced(next, key, shortage);
            if (memoEligible && memoKey != null
                && next.takenTotal == baseTaken
                && next.stockSeen == baseStockSeen
                && next.fluidTouches == baseFluidTouches
                && next.pathHits == basePathHits
                && next.activeTools.isEmpty()
                && next.toolCounters.isEmpty()
                && next.fluidConsumed.isEmpty()
                && next.delivered.isEmpty()) {
                memo.put(
                    memoKey,
                    CachedOutcome.of(state, next, baseSteps, baseMissing, baseMissingFluids, next.crafts - baseCrafts));
            }
            return Outcome.success(next, new Contribution());
        }
        State next = state.copy();
        addMissingItem(next, key, shortage);
        addProduced(next, key, shortage);
        return Outcome.success(next, new Contribution());
    }

    /** Supplies one kept machine tool, trying every concrete tool variant/craft recipe. */
    private Outcome supplyMachineTool(State base, Ingredient tool, ItemKey fallbackKey, int depth) {
        checkCancelled();
        if (MachineCircuit.isFreeInMachine(tool)) {
            return Outcome.success(base.copy(), new Contribution());
        }
        RecipeChoices.IngredientChoice fixedTool = fixedIngredientChoice(tool);
        List<ItemStack> acceptedTemplates = tool.accepted();
        if (fixedTool != null && fixedTool.isItem()) {
            if (!ingredientAccepts(tool, fixedTool.getItem())) {
                State next = base.copy();
                addMissingItem(next, fixedTool.getItem(), 1L);
                return Outcome.success(next, new Contribution());
            }
            acceptedTemplates = Collections.singletonList(
                fixedTool.getItem()
                    .toStack(1));
        }
        LinkedHashSet<ItemKey> candidates = new LinkedHashSet<ItemKey>();
        for (ItemStack accepted : acceptedTemplates) {
            checkCancelled();
            ItemKey direct = ItemKey.of(accepted);
            if (direct != null) {
                candidates.add(direct);
            }
            List<CraftRecipe> recipes = recipesMatchingChoice(accepted);
            if (recipes != null) {
                for (CraftRecipe recipe : recipes) {
                    if (recipe == null || recipe.getOutputCount() <= 0) {
                        continue;
                    }
                    ItemKey output = recipe.getOutputKey();
                    if (output != null && RecipeSource.patternMatches(accepted, output)) {
                        candidates.add(output);
                    }
                }
            }
        }
        if (candidates.isEmpty() && fallbackKey != null) {
            candidates.add(fallbackKey);
        }
        if (candidates.isEmpty()) {
            return Outcome.failure(Failure.cycle());
        }
        Choice choice = new Choice(base);
        for (ItemKey candidate : candidates) {
            checkCancelled();
            long branchVisited = visited;
            State trial = base.copy();
            long beforeProduced = countOf(trial.produced, candidate);
            double beforeRaw = trial.rawCost;
            Outcome ensured = ensureAvailable(trial, candidate, 1L, depth);
            if (!ensured.isSuccess()) {
                if (ensured.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                choice.consider(ensured);
                continue;
            }
            trial = ensured.state;
            double delta = trial.rawCost - beforeRaw;
            long producedCopies = countOf(trial.produced, candidate) - beforeProduced;
            double perTool;
            if (delta > 0.0D && producedCopies > 0L) {
                trial.rawCost -= delta;
                perTool = delta / (double) producedCopies;
            } else {
                perTool = toolMaterialValue(candidate);
            }
            if (!trial.toolValues.containsKey(candidate)) {
                trial.toolValues.put(candidate, Double.valueOf(perTool));
            }
            choice.consider(Outcome.success(trial, new Contribution()));
        }
        return choice.result();
    }

    private Outcome supplyIngredient(State state, Ingredient ingredient, long uses, int depth) {
        checkCancelled();
        if (uses <= 0L) {
            return Outcome.success(state, new Contribution());
        }
        if (depth > MAX_DEPTH) {
            return Outcome.failure(Failure.limit(PlanProblem.DEPTH_LIMIT));
        }
        if (++visited > visitLimit) {
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        List<ItemStack> templates = ingredient.accepted();
        RecipeChoices.IngredientChoice fixedIngredient = fixedIngredientChoice(ingredient);
        if (fixedIngredient != null && fixedIngredient.isItem()) {
            if (!ingredientAccepts(ingredient, fixedIngredient.getItem())) {
                State next = state.copy();
                addMissingItem(next, fixedIngredient.getItem(), uses);
                return Outcome.success(next, new Contribution());
            }
            templates = Collections.singletonList(
                fixedIngredient.getItem()
                    .toStack(1));
        }
        if (reachable != null && fixedIngredient == null && !ingredientReachable(ingredient)) {
            return supplyMissingIngredient(state, ingredient, uses, depth);
        }
        LinkedHashMap<ToolKind, ToolGroup> toolGroups = new LinkedHashMap<ToolKind, ToolGroup>();
        List<FilledTemplate> filled = new ArrayList<FilledTemplate>();
        List<ItemStack> plainTemplates = new ArrayList<ItemStack>();
        boolean unresolvedTool = false;
        for (ItemStack template : templates) {
            checkCancelled();
            TemplateInfo info = templateInfo(template);
            if (reachable != null && fixedIngredient == null) {
                boolean templateReachable = reachable.containsTemplate(template);
                if (!templateReachable && info.fluidInfo != null) {
                    FluidKey fluid = info.fluidInfo.getFluid();
                    if (fluid != null && reachable.containsFluid(fluid)) {
                        ItemStack empty = info.fluidInfo.getEmptyContainer();
                        templateReachable = info.fluidInfo.recipeReturnsEmpty() || empty == null
                            || reachable.containsTemplate(empty);
                    }
                }
                if (!templateReachable) {
                    continue;
                }
            }
            if (info.fluidInfo != null) {
                filled.add(new FilledTemplate(template, info.fluidInfo));
                if (fluidOption != FluidOption.FLUID_ONLY) {
                    plainTemplates.add(template);
                }
                continue;
            }
            if (info.kind != null) {
                ToolGroup group = toolGroup(toolGroups, info.kind);
                addGroupTemplate(group, template);
                ItemKey key = ItemKey.of(template);
                if (key != null) {
                    addGroupOption(group, key, template);
                }
                continue;
            }
            if (info.toolStack) {
                if (discoverToolGroups(state, template, toolGroups)) {
                    continue;
                }
                // A container-callback placeholder with no holdable candidate: never treat it
                // as a one-use tool that breaks on every craft.
                unresolvedTool = true;
                continue;
            }
            plainTemplates.add(template);
        }
        Choice choice = new Choice(state);
        for (ToolGroup group : toolGroups.values()) {
            checkCancelled();
            long branchVisited = visited;
            Outcome outcome = supplyToolKind(state.copy(), group, uses, depth);
            if (!outcome.isSuccess() && outcome.failure.problem != null && visited > visitLimit) {
                visited = branchVisited;
            }
            choice.consider(outcome);
        }
        if (fluidOption != FluidOption.CONTAINER_ONLY && !filled.isEmpty()) {
            for (FilledTemplate filledTemplate : filled) {
                checkCancelled();
                long branchVisited = visited;
                Outcome outcome = supplyFilledTemplate(state.copy(), filledTemplate, uses, depth);
                if (!outcome.isSuccess() && outcome.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                choice.consider(outcome);
            }
        }
        if (!plainTemplates.isEmpty()) {
            Outcome outcome = supplyPlainItems(state.copy(), plainTemplates, uses, depth, true, false);
            choice.consider(outcome);
        }
        if (choice.state == null && unresolvedTool
            && toolGroups.isEmpty()
            && filled.isEmpty()
            && plainTemplates.isEmpty()
            && !templates.isEmpty()) {
            State next = state.copy();
            ItemKey missingKey = ItemKey.of(templates.get(0));
            if (missingKey == null) {
                return Outcome.failure(Failure.cycle());
            }
            addMissingItem(next, missingKey, 1L);
            addProduced(next, missingKey, 1L);
            return Outcome.success(next, new Contribution());
        }
        return choice.result();
    }

    private Outcome supplyMissingIngredient(State state, Ingredient ingredient, long uses, int depth) {
        List<ItemStack> accepted = ingredient.accepted();
        ItemStack chosen = null;
        for (ItemStack candidate : accepted) {
            if (candidate == null || candidate.getItem() == null) {
                continue;
            }
            ItemKey key = ItemKey.of(candidate);
            if (key != null && state.path.contains(key)) {
                continue;
            }
            if (isPlaceholderKey(ItemKey.of(candidate))) {
                continue;
            }
            chosen = candidate;
            break;
        }
        if (chosen == null) {
            for (ItemStack candidate : accepted) {
                if (candidate == null || candidate.getItem() == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(candidate);
                if (key != null && state.path.contains(key)) {
                    continue;
                }
                chosen = candidate;
                break;
            }
        }
        if (chosen == null && !accepted.isEmpty()) {
            chosen = accepted.get(0);
        }
        if (chosen == null) {
            State next = state.copy();
            return Outcome.success(next, new Contribution());
        }
        ItemStack copy = chosen.copy();
        copy.stackSize = 1;
        if (copy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            copy.setItemDamage(0);
        }
        ItemKey key = ItemKey.of(copy);
        if (key == null) {
            State next = state.copy();
            return Outcome.success(next, new Contribution());
        }
        TemplateInfo info = templateInfo(chosen);
        boolean toolLike = info.kind != null || info.toolStack || ToolLogic.isToolStack(chosen);
        long needed = toolLike ? 1L : uses;
        if (missingExpandBudget > 0 && depth < 16) {
            missingExpandBudget--;
            State trial = state.copy();
            try {
                Outcome ensured = ensureAvailable(trial, key, needed, depth + 1);
                if (ensured.isSuccess()) {
                    trial = ensured.state;
                    long got = takeFromPool(trial, key, needed);
                    Contribution contribution = new Contribution();
                    if (got > 0L) {
                        contribution.addItem(key, got);
                    }
                    return Outcome.success(trial, contribution);
                }
            } catch (ArithmeticException e) {
                // fall through to a direct missing item
            }
        }
        State next = state.copy();
        addMissingItem(next, key, needed);
        addProduced(next, key, needed);
        Contribution contribution = new Contribution();
        long got = takeFromPool(next, key, needed);
        if (got > 0L) {
            contribution.addItem(key, got);
        }
        return Outcome.success(next, contribution);
    }

    private Outcome supplyPlainItems(State state, List<ItemStack> templates, long uses, int depth, boolean addRemainder,
        boolean strictNbt) {
        if (reachable != null) {
            List<ItemStack> filtered = new ArrayList<ItemStack>(templates.size());
            for (ItemStack template : templates) {
                if (template != null && template.getItem() != null && reachable.containsTemplate(template)) {
                    filtered.add(template);
                }
            }
            if (!filtered.isEmpty()) {
                templates = filtered;
            }
        }
        List<ItemStack> orderedTemplates = orderByPreference(templates);
        State work = state.copy();
        Contribution contribution = new Contribution();
        long remaining = uses;
        for (ItemStack template : orderedTemplates) {
            checkCancelled();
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
        Quality bestQuality = null;
        boolean sawLimit = false;
        PlanProblem limitProblem = null;
        Failure firstFailure = null;
        for (ItemKey candidate : candidates) {
            checkCancelled();
            long branchVisited = visited;
            State trial = work.copy();
            try {
                Outcome ensured = ensureAvailable(trial, candidate, remaining, depth + 1);
                if (!ensured.isSuccess()) {
                    if (ensured.failure.problem != null) {
                        sawLimit = true;
                        if (limitProblem == null) {
                            limitProblem = ensured.failure.problem;
                        }
                        if (visited > visitLimit) {
                            visited = branchVisited;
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
                Quality quality = quality(trial, work.missingItems, work.missingFluids, false);
                if (bestQuality == null || quality.betterThan(bestQuality)) {
                    bestState = trial;
                    bestContribution = trialContribution;
                    bestQuality = quality;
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
        Choice candidates = new Choice(state);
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

    private Outcome supplyToolKind(State state, ToolGroup group, long uses, int depth) {
        State work = state.copy();
        ToolKind kind = group.kind;
        Contribution contribution = new Contribution();
        ToolCounter counter = toolCounter(work, kind);
        counter.usesNeeded = Math.addExact(counter.usesNeeded, uses);
        long remaining = uses;
        while (remaining > 0L) {
            checkCancelled();
            ActiveTool active = findActiveTool(work, kind);
            if (active != null) {
                if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
                    markUsed(work, active.state);
                    remaining = 0L;
                    break;
                }
                long activeRemaining = active.remainingUses;
                if (activeRemaining < 0L) {
                    activeRemaining = toolWear.remainingUses(active.state, kind);
                }
                if (activeRemaining > 0L && activeRemaining != ToolWear.UNKNOWN) {
                    long block = Math.min(activeRemaining, remaining);
                    if (block == activeRemaining) {
                        chargeToolWear(work, active.materialValue, active.maxUses, block, 1.0D);
                        markUsed(work, active.state);
                        work.activeTools.remove(active);
                        counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
                        remaining -= block;
                        continue;
                    }
                    ToolWear.Advance advance = toolWear.advance(active.state, kind, block);
                    if (!advance.unknown && !advance.broken && advance.state != null) {
                        chargeToolWear(work, active.materialValue, active.maxUses, block, 1.0D);
                        markUsed(work, active.state);
                        active.state = advance.state;
                        active.remainingUses = activeRemaining - block;
                        markUsed(work, active.state);
                        remaining -= block;
                        continue;
                    }
                }
                // Wear could not be compared: use one use at a time as before.
                chargeToolWear(work, active.materialValue, active.maxUses, 1L, 1.0D);
                markUsed(work, active.state);
                ItemStack next = ToolLogic.useTool(active.state, kind);
                if (next == null) {
                    counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
                    work.activeTools.remove(active);
                } else {
                    active.state = next;
                    active.remainingUses = ToolWear.UNKNOWN;
                    markUsed(work, next);
                }
                remaining--;
                continue;
            }
            Selection selected = selectToolCandidate(work, kind, group);
            if (selected != null) {
                long used = consumeSelectedBlock(work, kind, selected, remaining, counter);
                if (used <= 0L) {
                    return Outcome.failure(Failure.cycle());
                }
                remaining -= used;
                continue;
            }
            Outcome obtained = obtainTools(work, group, remaining, depth, counter);
            if (!obtained.isSuccess()) {
                return obtained;
            }
            work = obtained.state;
            counter = toolCounter(work, kind);
            remaining = 0L;
        }
        contribution.addTool(kind, uses);
        return Outcome.success(work, contribution);
    }

    private void loadStaticOptions(ToolGroup group) {
        if (group.staticLoaded) {
            return;
        }
        group.staticLoaded = true;
        for (ItemStack template : group.pendingTemplates) {
            for (ToolGroupTemplate cached : staticToolTemplates(template)) {
                if (!cached.kind.equals(group.kind)) {
                    continue;
                }
                addGroupTemplate(group, template);
                group.options.addAll(cached.options);
                group.pristine.addAll(cached.pristine);
                if (group.cachedKeys.isEmpty()) {
                    group.cachedKeys = cached.keys;
                }
            }
        }
    }

    private boolean hasAvailableMatching(State state, ItemStack template) {
        if (template == null || template.getItem() == null) {
            return false;
        }
        Item item = template.getItem();
        List<ItemKey> stockKeys = stockKeysByItem.get(item);
        if (stockKeys != null) {
                    for (ItemKey key : stockKeys) {
                        ItemStack candidate = key.toStack(1);
                        if (stockRemaining(state, key) > 0L && !ToolLogic.precious(template, candidate.stackTagCompound)
                            && ToolLogic.templateMatches(template, candidate)) {
                            return true;
                        }
                    }
        }
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L
                && entry.getKey()
                    .getItem() == item
                && ToolLogic.templateMatches(template, entry.getKey()
                    .toStack(1))) {
                return true;
            }
        }
        return false;
    }

    private boolean pathMatchesTemplate(State state, ItemStack template) {
        if (state == null || template == null || template.getItem() == null) {
            return false;
        }
        for (ItemKey pathKey : state.path) {
            if (pathKey == null) {
                continue;
            }
            ItemStack pathStack = pathKey.toStack(1);
            if ((template.getItem() == pathKey.getItem() && template.getItemDamage() == pathKey.getDamage()
                && (template.stackTagCompound == null || template.stackTagCompound.equals(pathKey.getTag())))
                || ToolLogic.templateMatches(template, pathStack)) {
                return true;
            }
        }
        return false;
    }

    private boolean ingredientBlockedByPath(Ingredient ingredient, State state) {
        boolean anyReachable = false;
        for (ItemStack accepted : ingredient.accepted()) {
            if (accepted == null || accepted.getItem() == null
                || (reachable != null && !reachable.containsTemplate(accepted))) {
                continue;
            }
            anyReachable = true;
            ItemKey key = ItemKey.of(accepted);
            if (key == null) {
                return false;
            }
            if (hasAvailableMatching(state, accepted)) {
                return false;
            }
            if (!state.path.contains(key)) {
                return false;
            }
        }
        return anyReachable;
    }

    private boolean recipeBlockedByPath(CraftRecipe recipe, State state) {
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientBlockedByPath(ingredient, state)) {
                return true;
            }
        }
        for (Ingredient tool : recipe.getTools()) {
            if (MachineCircuit.isFreeInMachine(tool)) {
                continue;
            }
            if (isFreeCircuit(recipe) && recipe.getCircuit() != null && tool.matches(recipe.getCircuit())) {
                continue;
            }
            if (ingredientBlockedByPath(tool, state)) {
                return true;
            }
        }
        if (needsCircuitTool(recipe) && ingredientBlockedByPath(Ingredient.of(recipe.getCircuit()), state)) {
            return true;
        }
        return false;
    }

    private boolean optionBlockedByPath(ItemKey key, State state) {
        if (key == null || state == null || state.path.isEmpty()) {
            return false;
        }
        if (state.path.contains(key) || pathMatchesTemplate(state, key.toStack(1))) {
            return true;
        }
        boolean anyFeasible = false;
        for (CraftRecipe recipe : recipesForChoice(key)) {
            if (recipe == null || !key.equals(recipe.getOutputKey())) {
                continue;
            }
            if (recipe.isMachineRecipe() && environment
                .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick()) == null) {
                continue;
            }
            if (reachable != null && !recipeCanBePossible(recipe)) {
                continue;
            }
            anyFeasible = true;
            if (!recipeBlockedByPath(recipe, state)) {
                return false;
            }
        }
        return anyFeasible;
    }

    private Outcome obtainTools(State base, ToolGroup group, long remaining, int depth, ToolCounter baseCounter) {
        loadStaticOptions(group);
        Choice choice = new Choice(base);
        boolean sawOption = false;
        for (ItemStack option : group.options) {
            checkCancelled();
            sawOption = true;
            ItemStack prototype = ToolLogic.copySingle(option);
            ItemKey optionKey = ItemKey.of(prototype);
            if (optionKey == null || (reachable != null && !concreteProducible(optionKey))) {
                continue;
            }
            if (reachable != null && optionBlockedByPath(optionKey, base)) {
                continue;
            }
            long perTool = toolWear.remainingUses(prototype, group.kind);
            long toolsNeeded;
            if (group.kind.getMode() == ToolKind.WearMode.REUSABLE || perTool == ToolWear.UNLIMITED) {
                toolsNeeded = 1L;
            } else if (perTool == ToolWear.UNKNOWN || perTool <= 0L) {
                toolsNeeded = remaining;
            } else {
                toolsNeeded = ceilDiv(remaining, perTool);
            }
            if (reachable != null && choice.state != null && choice.quality != null && choice.quality.possible
                && group.kind.getMode() != ToolKind.WearMode.REUSABLE && perTool > 0L
                && perTool != ToolWear.UNLIMITED) {
                double lower = materialValue(optionKey) * (double) remaining / (double) perTool;
                if (lower > choice.quality.materialCost + 1e-9D) {
                    continue;
                }
            }
            long branchVisited = visited;
            State trial = base.copy();
            long beforeProduced = countOf(trial.produced, optionKey);
            double beforeRaw = trial.rawCost;
            Outcome ensured = ensureAvailable(trial, optionKey, toolsNeeded, depth + 1);
            if (!ensured.isSuccess()) {
                if (ensured.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                choice.consider(ensured);
                continue;
            }
            trial = ensured.state;
            double delta = trial.rawCost - beforeRaw;
            long producedCopies = countOf(trial.produced, optionKey) - beforeProduced;
            if (delta > 0.0D && producedCopies > 0L) {
                trial.rawCost -= delta;
                double acquiredToolValue = delta / (double) producedCopies;
                trial.toolValues.put(optionKey, Double.valueOf(acquiredToolValue));
            } else if (!trial.toolValues.containsKey(optionKey)) {
                trial.toolValues.put(optionKey, Double.valueOf(toolMaterialValue(optionKey)));
            }
            ToolCounter trialCounter = toolCounter(trial, group.kind);
            long need = remaining;
            boolean failed = false;
            while (need > 0L) {
                checkCancelled();
                Selection selected = selectToolCandidate(trial, group.kind, group);
                if (selected == null) {
                    failed = true;
                    break;
                }
                long used = consumeSelectedBlock(trial, group.kind, selected, need, trialCounter);
                if (used <= 0L) {
                    failed = true;
                    break;
                }
                need -= used;
            }
            if (!failed) {
                choice.consider(Outcome.success(trial, new Contribution()));
            }
        }
        if (!sawOption) {
            return Outcome.failure(Failure.cycle());
        }
        return choice.result();
    }

    private double toolValueOf(State state, ItemKey key) {
        Double known = state.toolValues.get(key);
        if (known != null) {
            return known.doubleValue();
        }
        double value = toolMaterialValue(key);
        state.toolValues.put(key, Double.valueOf(value));
        return value;
    }

    private long consumeSelectedBlock(State work, ToolKind kind, Selection selected, long remaining,
        ToolCounter counter) {
        long availableCount = selected.fromProduced ? countOf(work.produced, selected.key)
            : stockRemaining(work, selected.key);
        if (availableCount <= 0L) {
            return 0L;
        }
        double toolValue = toolValueOf(work, selected.key);
        if (kind.getMode() == ToolKind.WearMode.REUSABLE || selected.remaining == ToolWear.UNLIMITED) {
            takeSelectedCopies(work, selected, 1L);
            addToolSource(counter, selected, 1L);
            ActiveTool active = new ActiveTool(kind, ToolLogic.copySingle(selected.stack));
            active.remainingUses = ToolWear.UNLIMITED;
            active.materialValue = toolValue;
            active.maxUses = ToolWear.UNLIMITED;
            work.activeTools.add(active);
            markUsed(work, active.state);
            return remaining;
        }
        long perTool = selected.remaining;
        if (perTool == ToolWear.UNKNOWN || perTool <= 0L) {
            takeSelectedCopies(work, selected, 1L);
            addToolSource(counter, selected, 1L);
            chargeToolWear(work, toolValue, ToolWear.UNKNOWN, 1L, 1.0D);
            markUsed(work, selected.stack);
            ItemStack next = ToolLogic.useTool(selected.stack, kind);
            if (next == null) {
                counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
            } else {
                ActiveTool active = new ActiveTool(kind, next);
                active.remainingUses = ToolWear.UNKNOWN;
                active.materialValue = toolValue;
                active.maxUses = ToolWear.UNKNOWN;
                work.activeTools.add(active);
                markUsed(work, next);
            }
            return 1L;
        }
        long totalUses = saturatedMultiply(availableCount, perTool);
        if (remaining >= totalUses) {
            takeSelectedCopies(work, selected, availableCount);
            addToolSource(counter, selected, availableCount);
            chargeToolWear(work, toolValue, perTool, totalUses, 1.0D);
            counter.toolsBroken = Math.addExact(counter.toolsBroken, availableCount);
            markUsed(work, selected.stack);
            return totalUses;
        }
        long full = remaining / perTool;
        long rem = remaining % perTool;
        long copies = full + (rem > 0L ? 1L : 0L);
        takeSelectedCopies(work, selected, copies);
        addToolSource(counter, selected, copies);
        chargeToolWear(work, toolValue, perTool, remaining, 1.0D);
        counter.toolsBroken = Math.addExact(counter.toolsBroken, full);
        markUsed(work, selected.stack);
        if (rem > 0L) {
            ItemStack fresh = ToolLogic.copySingle(selected.stack);
            ToolWear.Advance advance = toolWear.advance(fresh, kind, rem);
            if (!advance.unknown && !advance.broken && advance.state != null) {
                ActiveTool active = new ActiveTool(kind, advance.state);
                active.remainingUses = perTool - rem;
                active.materialValue = toolValue;
                active.maxUses = perTool;
                work.activeTools.add(active);
                markUsed(work, advance.state);
            } else if (!advance.unknown && advance.broken) {
                counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
            } else {
                ActiveTool active = new ActiveTool(kind, fresh);
                active.remainingUses = ToolWear.UNKNOWN;
                active.materialValue = toolValue;
                active.maxUses = perTool;
                work.activeTools.add(active);
            }
        }
        return remaining;
    }

    private static void addToolSource(ToolCounter counter, Selection selected, long copies) {
        if (selected.fromProduced) {
            counter.toolsCrafted = Math.addExact(counter.toolsCrafted, copies);
        } else {
            counter.toolsTaken = Math.addExact(counter.toolsTaken, copies);
        }
    }

    private static void markUsed(State state, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        if (key != null) {
            state.usedToolStates.add(key);
        }
    }

    private static ActiveTool findActiveTool(State state, ToolKind kind) {
        for (ActiveTool tool : state.activeTools) {
            if (tool.kind.equals(kind)) {
                return tool;
            }
        }
        return null;
    }

    private Selection selectToolCandidate(State state, ToolKind kind, ToolGroup group) {
        List<Selection> candidates = new ArrayList<Selection>();
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getValue() != null && entry.getValue()
                .longValue() > 0L
                && entry.getKey() != null
                && entry.getKey()
                    .getItem() == kind.getItem()) {
                addToolCandidate(candidates, entry.getKey(), true, state, kind, group);
            }
        }
        List<ItemKey> stockKeys = stockKeysByItem.get(kind.getItem());
        if (stockKeys != null) {
            for (ItemKey key : stockKeys) {
                if (stockRemaining(state, key) > 0L) {
                    addToolCandidate(candidates, key, false, state, kind, group);
                }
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

    private void addToolCandidate(List<Selection> candidates, ItemKey key, boolean fromProduced, State state,
        ToolKind kind, ToolGroup group) {
        ItemStack stack = key.toStack(1);
        if (!kind.accepts(stack)) {
            return;
        }
        int rank;
        if (state.usedToolStates.contains(key)) {
            rank = 0;
        } else if (!ToolLogic.isPristine(stack, group.pristine)) {
            rank = 1;
        } else {
            rank = 2;
        }
        long remaining = toolWear.remainingUses(stack, kind);
        candidates.add(new Selection(key, fromProduced, stack, remaining, rank));
    }

    private static int compareFallback(Selection first, Selection second) {
        if (first.rank != second.rank) {
            return first.rank < second.rank ? -1 : 1;
        }
        return 0;
    }

    private void takeSelectedCopies(State state, Selection selection, long copies) {
        if (copies <= 0L) {
            return;
        }
        if (selection.fromProduced) {
            decrementProduced(state, selection.key, copies);
        } else {
            consumeStock(state, selection.key, copies);
        }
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

    private List<CraftRecipe> recipesFor(ItemKey key) {
        if (key == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> cached = recipeCache.get(key);
        if (cached == null) {
            List<CraftRecipe> found = source.recipesFor(key);
            if (found == null || found.isEmpty()) {
                cached = Collections.emptyList();
            } else {
                List<CraftRecipe> ordered = new ArrayList<CraftRecipe>(found.size());
                for (CraftRecipe recipe : found) {
                    if (recipe != null) {
                        ordered.add(recipe);
                    }
                }
                sortRecipes(ordered);
                if (ordered.size() > 1 && choices.fixedRecipe(key) == null) {
                    List<CraftRecipe> unique = new ArrayList<CraftRecipe>(ordered.size());
                    Set<String> seenSignatures = new LinkedHashSet<String>();
                    for (CraftRecipe recipe : ordered) {
                        if (seenSignatures.add(recipeSignature(recipe))) {
                            unique.add(recipe);
                        }
                    }
                    ordered = unique;
                }
                cached = Collections.unmodifiableList(ordered);
            }
            recipeCache.put(key, cached);
        }
        return cached;
    }

    private void sortRecipes(List<CraftRecipe> recipes) {
        if (recipes.size() < 2) {
            return;
        }
        Collections.sort(recipes, (first, second) -> recipeSignature(first).compareTo(recipeSignature(second)));
    }

    private String recipeSignature(CraftRecipe recipe) {
        String cached = recipeSignatureCache.get(recipe);
        if (cached != null) {
            return cached;
        }
        StringBuilder builder = new StringBuilder();
        builder.append(recipe.isMachineRecipe() ? recipe.getMachineType() : "table")
            .append('|');
        appendKey(builder, recipe.getOutputKey());
        builder.append('x')
            .append(recipe.getOutputCount())
            .append('|')
            .append(recipe.getDurationTicks())
            .append(':')
            .append(recipe.getEuPerTick())
            .append('|');
        for (Ingredient ingredient : recipe.getIngredients()) {
            builder.append('[');
            for (ItemStack accepted : ingredient.accepted()) {
                appendKey(builder, ItemKey.of(accepted));
                builder.append(',');
            }
            builder.append(']');
        }
        builder.append('|');
        for (Ingredient tool : recipe.getTools()) {
            builder.append('{');
            for (ItemStack accepted : tool.accepted()) {
                appendKey(builder, ItemKey.of(accepted));
                builder.append(',');
            }
            builder.append('}');
        }
        builder.append('|');
        ItemStack circuit = recipe.getCircuit();
        appendKey(builder, circuit == null ? null : ItemKey.of(circuit));
        builder.append(circuit == null ? 0 : 1)
            .append(':')
            .append(recipe.isCircuitFree() ? 1 : 0)
            .append(':')
            .append(recipe.getGtEut())
            .append(':')
            .append(recipe.getGtDuration())
            .append('|');
        ItemStack special = recipe.getSpecialItem();
        appendKey(builder, special == null ? null : ItemKey.of(special));
        builder.append('|');
        List<String> fluids = new ArrayList<String>();
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            fluids.add(
                fluidSignature(
                    'i',
                    entry.getKey(),
                    entry.getValue()
                        .longValue()));
        }
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidOutputs()
            .entrySet()) {
            fluids.add(
                fluidSignature(
                    'o',
                    entry.getKey(),
                    entry.getValue()
                        .longValue()));
        }
        for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
            fluids.add(fluidSignature('c', output.getFluid(), output.getAmount()) + ":" + output.getChance());
        }
        Collections.sort(fluids);
        builder.append(fluids);
        List<String> extras = new ArrayList<String>();
        for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
            StringBuilder one = new StringBuilder();
            appendKey(one, output.getItem());
            one.append('x')
                .append(output.getCount())
                .append(':')
                .append(output.getChance());
            extras.add(one.toString());
        }
        Collections.sort(extras);
        builder.append('|')
            .append(extras);
        String signature = builder.toString();
        recipeSignatureCache.put(recipe, signature);
        return signature;
    }

    private static String fluidSignature(char kind, FluidKey key, long amount) {
        return kind + ":"
            + (key == null ? "null"
                : key.getName() + "@"
                    + (key.getTag() == null ? 0
                        : key.getTag()
                            .hashCode()))
            + ":"
            + amount;
    }

    private static void appendKey(StringBuilder builder, ItemKey key) {
        if (key == null || key.getItem() == null) {
            builder.append("null");
            return;
        }
        String name = null;
        try {
            name = Item.itemRegistry.getNameForObject(key.getItem());
        } catch (RuntimeException ignored) {
            name = null;
        }
        if (name == null) {
            try {
                name = key.getItem()
                    .getUnlocalizedName();
            } catch (RuntimeException ignored) {
                name = null;
            }
            builder.append(name)
                .append('!')
                .append(System.identityHashCode(key.getItem()));
        } else {
            builder.append(name);
        }
        builder.append('#')
            .append(key.getDamage())
            .append('@')
            .append(
                key.getTag() == null ? 0
                    : key.getTag()
                        .hashCode());
    }

    private List<CraftRecipe> orderedRecipesFor(ItemKey key) {
        if (key == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> cached = orderedRecipeCache.get(key);
        if (cached == null) {
            List<CraftRecipe> base = recipesForChoice(key);
            if (base.size() < 2) {
                cached = base;
            } else {
                List<CraftRecipe> ordered = new ArrayList<CraftRecipe>(base);
                Collections.sort(ordered, (first, second) -> {
                    int cmp = Integer.compare(recipeOrderScore(first), recipeOrderScore(second));
                    if (cmp != 0) {
                        return cmp;
                    }
                    return recipeSignature(first).compareTo(recipeSignature(second));
                });
                cached = Collections.unmodifiableList(ordered);
            }
            orderedRecipeCache.put(key, cached);
        }
        return cached;
    }

    private boolean ingredientHasToolSlot(Ingredient ingredient) {
        Boolean cached = ingredientToolCache.get(ingredient);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean tool = false;
        for (ItemStack accepted : ingredient.accepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            if (ToolLogic.isToolStack(accepted) || ToolLogic.describe(accepted) != null) {
                tool = true;
                break;
            }
        }
        ingredientToolCache.put(ingredient, Boolean.valueOf(tool));
        return tool;
    }

    private boolean ingredientHasStock(Ingredient ingredient) {
        Boolean cached = ingredientStockCache.get(ingredient);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean found = false;
        for (ItemStack accepted : ingredient.accepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted);
            if (key != null && countOf(initialStock, key) > 0L) {
                found = true;
                break;
            }
            if (accepted.getItemDamage() == OreDictionary.WILDCARD_VALUE || accepted.stackTagCompound == null) {
                List<ItemKey> stockKeys = stockKeysByItem.get(accepted.getItem());
                if (stockKeys != null) {
                    for (ItemKey stockKey : stockKeys) {
                        ItemStack candidate = stockKey.toStack(1);
                        if (countOf(initialStock, stockKey) > 0L
                            && !ToolLogic.precious(accepted, candidate.stackTagCompound)
                            && ToolLogic.templateMatches(accepted, candidate)) {
                            found = true;
                            break;
                        }
                    }
                }
                if (found) {
                    break;
                }
            }
        }
        ingredientStockCache.put(ingredient, Boolean.valueOf(found));
        return found;
    }

    private int optionOrderScore(ItemKey key) {
        if (key == null) {
            return Integer.MAX_VALUE;
        }
        Integer cached = optionOrderScoreCache.get(key);
        if (cached != null) {
            return cached.intValue();
        }
        int best = Integer.MAX_VALUE;
        for (CraftRecipe recipe : recipesForChoice(key)) {
            if (recipe == null || !key.equals(recipe.getOutputKey())) {
                continue;
            }
            if (recipe.isMachineRecipe() && environment
                .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick()) == null) {
                continue;
            }
            if (!recipeCanBePossible(recipe)) {
                continue;
            }
            best = Math.min(best, recipeOrderScore(recipe));
        }
        optionOrderScoreCache.put(key, Integer.valueOf(best));
        return best;
    }

    private int recipeOrderScore(CraftRecipe recipe) {
        if (recipe == null) {
            return Integer.MAX_VALUE;
        }
        Integer cached = recipeOrderScoreCache.get(recipe);
        if (cached != null) {
            return cached.intValue();
        }
        int toolSlots = 0;
        int nonStockSlots = 0;
        int slots = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            slots++;
            if (ingredientHasToolSlot(ingredient)) {
                toolSlots++;
            } else if (!ingredientHasStock(ingredient)) {
                nonStockSlots++;
            }
        }
        int nonFreeTools = 0;
        for (Ingredient tool : recipe.getTools()) {
            if (MachineCircuit.isFreeInMachine(tool)) {
                continue;
            }
            if (isFreeCircuit(recipe) && recipe.getCircuit() != null && tool.matches(recipe.getCircuit())) {
                continue;
            }
            nonFreeTools++;
        }
        if (needsCircuitTool(recipe)) {
            nonFreeTools++;
        }
        int score = toolSlots * 1000000 + nonStockSlots * 10000 + slots * 10 + nonFreeTools * 5;
        recipeOrderScoreCache.put(recipe, Integer.valueOf(score));
        return score;
    }

    /** Optimistic raw material cost of one run, never above the real cost of the recipe branch. */
    private double recipeLowerBoundPerRun(CraftRecipe recipe, State state) {
        if (state.produced.isEmpty()) {
            Double cached = recipeLowerBoundCache.get(recipe);
            if (cached != null) {
                return cached.doubleValue();
            }
        }
        double baseCost = 0.0D;
        boolean hasProduced = !state.produced.isEmpty();
        double cost = baseCost;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientHasToolSlot(ingredient)) {
                continue;
            }
            double cheapest = Double.POSITIVE_INFINITY;
            for (ItemStack accepted : ingredient.accepted()) {
                if (accepted == null || accepted.getItem() == null) {
                    continue;
                }
                if (ToolLogic.isToolStack(accepted)) {
                    cheapest = 0.0D;
                    break;
                }
                FluidContainerInfo fluid = FluidContainerInfo.of(accepted);
                if (fluid != null) {
                    FluidKey fluidKey = fluid.getFluid();
                    if (reachable == null || fluidKey == null || reachable.containsFluid(fluidKey)) {
                        cheapest = 0.0D;
                        break;
                    }
                    continue;
                }
                if (reachable != null && !reachable.containsTemplate(accepted)) {
                    continue;
                }
                if (hasProduced && hasProducedMatching(state, accepted)) {
                    cheapest = 0.0D;
                    break;
                }
                ItemKey key = ItemKey.of(accepted);
                if (key != null) {
                    cheapest = Math.min(cheapest, materialValue(key));
                }
            }
            if (Double.isFinite(cheapest)) {
                cost += cheapest;
            }
        }
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                cost += (double) entry.getValue()
                    .longValue() * fluidWeight(entry.getKey());
            }
        }
        for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
            if (output != null && output.getChance() > 0) {
                cost -= (double) output.getCount() * (double) output.getChance() / 10000.0D
                    * materialValue(output.getItem());
            }
        }
        for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
            if (output != null && output.getChance() > 0) {
                cost -= (double) output.getAmount() * (double) output.getChance() / 10000.0D
                    * fluidWeight(output.getFluid());
            }
        }
        if (state.produced.isEmpty()) {
            recipeLowerBoundCache.put(recipe, Double.valueOf(cost));
        }
        return cost;
    }

    private boolean hasProducedMatching(State state, ItemStack template) {
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            Long amount = entry.getValue();
            if (entry.getKey() != null && amount != null && amount.longValue() > 0L
                && ToolLogic.templateMatches(template, entry.getKey()
                    .toStack(1))) {
                return true;
            }
        }
        return false;
    }

    private long[] recipeMissingLowerBound(CraftRecipe recipe) {
        if (reachable == null || recipe == null || choices.hasFixedRecipes() || choices.hasFixedIngredients()) {
            return new long[] { 0L, 0L };
        }
        long unmakeable = 0L;
        long missing = 0L;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientReachable(ingredient)) {
                continue;
            }
            missing = saturatedAdd(missing, 1L);
            boolean any = false;
            boolean allUnmakeable = true;
            for (ItemStack accepted : ingredient.accepted()) {
                if (accepted == null || accepted.getItem() == null) {
                    continue;
                }
                any = true;
                ItemStack copy = accepted.copy();
                copy.stackSize = 1;
                if (copy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    copy.setItemDamage(0);
                }
                ItemKey key = ItemKey.of(copy);
                if (key == null || !isUnmakeableMissing(key)) {
                    allUnmakeable = false;
                    break;
                }
            }
            if (any && allUnmakeable) {
                unmakeable = saturatedAdd(unmakeable, 1L);
            }
        }
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            if (entry.getKey() != null && !reachable.containsFluid(entry.getKey())) {
                missing = saturatedAdd(missing, 1L);
            }
        }
        if (needsCircuitTool(recipe) && !ingredientReachable(Ingredient.of(recipe.getCircuit()))) {
            missing = saturatedAdd(missing, 1L);
            ItemKey circuit = ItemKey.of(recipe.getCircuit());
            if (circuit != null && isUnmakeableMissing(circuit)) {
                unmakeable = saturatedAdd(unmakeable, 1L);
            }
        }
        return new long[] { unmakeable, missing };
    }

    private boolean ingredientReachable(Ingredient ingredient) {
        if (ingredient == null) {
            return false;
        }
        for (ItemStack accepted : ingredient.accepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            if (reachable.containsTemplate(accepted)) {
                return true;
            }
            FluidContainerInfo info = FluidContainerInfo.of(accepted);
            if (info != null && info.getFluid() != null && reachable.containsFluid(info.getFluid())) {
                ItemStack empty = info.getEmptyContainer();
                if (info.recipeReturnsEmpty() || empty == null || reachable.containsTemplate(empty)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean concreteProducible(ItemKey key) {
        if (key == null) {
            return false;
        }
        if (reachable == null) {
            return true;
        }
        Boolean cached = concreteProducibleCache.get(key);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean result = false;
        if (countOf(initialStock, key) > 0L || machineTools.contains(key) || seedStockCount(key) > 0L) {
            result = true;
        } else if (reachable.contains(key)) {
            for (CraftRecipe recipe : recipesForChoice(key)) {
                if (recipe == null || !key.equals(recipe.getOutputKey())) {
                    continue;
                }
                if (recipe.isMachineRecipe() && environment
                    .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick()) == null) {
                    continue;
                }
                if (recipeCanBePossible(recipe)) {
                    result = true;
                    break;
                }
            }
        }
        concreteProducibleCache.put(key, Boolean.valueOf(result));
        return result;
    }

    /** True when nothing in the recipe can never be produced from the current stock. */
    private boolean recipeCanBePossible(CraftRecipe recipe) {
        if (reachable == null || recipe == null) {
            return true;
        }
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (!ingredientReachable(ingredient)) {
                return false;
            }
        }
        for (Ingredient tool : recipe.getTools()) {
            if (MachineCircuit.isFreeInMachine(tool)) {
                continue;
            }
            if (isFreeCircuit(recipe) && recipe.getCircuit() != null && tool.matches(recipe.getCircuit())) {
                continue;
            }
            if (!ingredientReachable(tool)) {
                return false;
            }
        }
        if (needsCircuitTool(recipe) && !ingredientReachable(Ingredient.of(recipe.getCircuit()))) {
            return false;
        }
        for (FluidKey fluid : recipe.getFluidInputs()
            .keySet()) {
            if (!reachable.containsFluid(fluid)) {
                return false;
            }
        }
        return true;
    }

    private List<CraftRecipe> recipesForChoice(ItemKey key) {
        if (key == null) {
            return Collections.emptyList();
        }
        String fixedId = choices.fixedRecipe(key);
        if (fixedId == null) {
            return recipesFor(key);
        }
        List<CraftRecipe> cached = choiceRecipeCache.get(key);
        if (cached == null) {
            CraftRecipe fixed = recipeWithId(recipesFor(key), fixedId, key);
            cached = fixed == null ? Collections.<CraftRecipe>emptyList() : Collections.singletonList(fixed);
            choiceRecipeCache.put(key, cached);
        }
        return cached;
    }

    private static CraftRecipe recipeWithId(List<CraftRecipe> recipes, String id, ItemKey key) {
        if (recipes == null || id == null || key == null) {
            return null;
        }
        for (CraftRecipe recipe : recipes) {
            if (recipe != null && id.equals(recipe.getId()) && key.equals(recipe.getOutputKey())) {
                return recipe;
            }
        }
        return null;
    }

    private List<CraftRecipe> recipesMatchingChoice(ItemStack pattern) {
        List<CraftRecipe> all = recipesMatching(pattern);
        if (!choices.hasFixedRecipes() || all == null || all.isEmpty()) {
            return all;
        }
        List<CraftRecipe> filtered = new ArrayList<CraftRecipe>(all.size());
        for (CraftRecipe recipe : all) {
            if (recipe == null) {
                continue;
            }
            String fixed = choices.fixedRecipe(recipe.getOutputKey());
            if (fixed == null || fixed.equals(recipe.getId())) {
                filtered.add(recipe);
            }
        }
        return filtered;
    }

    private RecipeChoices.IngredientChoice fixedIngredientChoice(Ingredient ingredient) {
        if (ingredient == null || !choices.hasFixedIngredients()) {
            return null;
        }
        if (ingredientChoiceCache.containsKey(ingredient)) {
            return ingredientChoiceCache.get(ingredient);
        }
        RecipeChoices.IngredientChoice choice = choices.fixedIngredient(ingredient);
        ingredientChoiceCache.put(ingredient, choice);
        return choice;
    }

    private static boolean ingredientAccepts(Ingredient ingredient, ItemKey chosen) {
        return ingredient != null && chosen != null && ingredient.matches(chosen.toStack(1));
    }

    private boolean toolAvailableForChoice(State state, Ingredient tool) {
        RecipeChoices.IngredientChoice fixed = fixedIngredientChoice(tool);
        if (fixed != null && fixed.isItem()) {
            return ingredientAccepts(tool, fixed.getItem()) && templateAvailable(
                state,
                fixed.getItem()
                    .toStack(1));
        }
        return toolAvailable(state, tool);
    }

    private List<CraftRecipe> recipesMatching(ItemStack template) {
        if (template == null) {
            return Collections.emptyList();
        }
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> cached = outputMatchCache.get(key);
        if (cached == null) {
            List<CraftRecipe> found = source.recipesMatchingOutput(template);
            if (found == null || found.isEmpty()) {
                cached = Collections.emptyList();
            } else {
                List<CraftRecipe> ordered = new ArrayList<CraftRecipe>(found.size());
                for (CraftRecipe recipe : found) {
                    if (recipe != null) {
                        ordered.add(recipe);
                    }
                }
                sortRecipes(ordered);
                cached = Collections.unmodifiableList(ordered);
            }
            outputMatchCache.put(key, cached);
        }
        return cached;
    }

    private TemplateInfo templateInfo(ItemStack template) {
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return computeTemplateInfo(template);
        }
        TemplateInfo cached = templateCache.get(key);
        if (cached == null) {
            cached = computeTemplateInfo(template);
            templateCache.put(key, cached);
        }
        return cached;
    }

    private static TemplateInfo computeTemplateInfo(ItemStack template) {
        FluidContainerInfo fluid = FluidContainerInfo.of(template);
        if (fluid != null) {
            return new TemplateInfo(fluid, null, false);
        }
        ToolKind kind = ToolLogic.describe(template);
        if (kind != null) {
            return new TemplateInfo(null, kind, false);
        }
        return new TemplateInfo(null, null, ToolLogic.isToolStack(template));
    }

    private ToolKind toolKindKnown(ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return null;
        }
        if (toolKindCache.containsKey(key)) {
            return toolKindCache.get(key);
        }
        ToolKind kind = ToolLogic.describeKnown(stack);
        toolKindCache.put(key, kind);
        return kind;
    }

    private ToolGroup toolGroup(Map<ToolKind, ToolGroup> groups, ToolKind kind) {
        ToolGroup group = groups.get(kind);
        if (group == null) {
            group = new ToolGroup(kind);
            groups.put(kind, group);
        }
        return group;
    }

    private static void addGroupTemplate(ToolGroup group, ItemStack template) {
        for (ItemStack existing : group.pristine) {
            if (ToolLogic.sameStack(existing, template)) {
                return;
            }
        }
        ItemStack copy = ToolLogic.copySingle(template);
        group.templates.add(copy);
        group.pristine.add(copy);
    }

    private static void addGroupOption(ToolGroup group, ItemKey key, ItemStack stack) {
        if (key == null || group.cachedKeys.contains(key) || group.addedKeys.contains(key)) {
            return;
        }
        group.addedKeys.add(key);
        ItemStack copy = ToolLogic.copySingle(stack);
        group.options.add(copy);
        group.pristine.add(copy.copy());
    }

    private List<ToolTemplateRaw> sharedRawToolTemplates(ItemStack template, ItemKey key) {
        if (!(source instanceof ReachabilitySource)) {
            return buildRawToolTemplates(template);
        }
        Map<ItemKey, List<ToolTemplateRaw>> shared;
        synchronized (SHARED_TOOL_TEMPLATES) {
            shared = SHARED_TOOL_TEMPLATES.get(source);
            if (shared == null) {
                shared = new HashMap<ItemKey, List<ToolTemplateRaw>>();
                SHARED_TOOL_TEMPLATES.put(source, shared);
            }
        }
        List<ToolTemplateRaw> raw;
        synchronized (shared) {
            raw = shared.get(key);
        }
        if (raw == null) {
            List<ToolTemplateRaw> built = buildRawToolTemplates(template);
            synchronized (shared) {
                List<ToolTemplateRaw> existing = shared.get(key);
                if (existing != null) {
                    raw = existing;
                } else {
                    shared.put(key, built);
                    raw = built;
                }
            }
        }
        return raw;
    }

    private List<ToolTemplateRaw> buildRawToolTemplates(ItemStack template) {
        Map<ToolKind, LinkedHashMap<ItemKey, ItemStack>> byKind = new LinkedHashMap<ToolKind, LinkedHashMap<ItemKey, ItemStack>>();
        for (CraftRecipe recipe : recipesMatching(template)) {
            checkCancelled();
            if (recipe == null) {
                continue;
            }
            ItemStack output = recipe.getOutput();
            if (!ToolLogic.regularMatch(template, output)) {
                continue;
            }
            ToolKind kind = toolKindKnown(output);
            if (kind == null) {
                continue;
            }
            ItemKey outKey = ItemKey.of(output);
            if (outKey == null) {
                continue;
            }
            LinkedHashMap<ItemKey, ItemStack> group = byKind.get(kind);
            if (group == null) {
                group = new LinkedHashMap<ItemKey, ItemStack>();
                byKind.put(kind, group);
            }
            if (!group.containsKey(outKey)) {
                group.put(outKey, ToolLogic.copySingle(output));
            }
        }
        if (byKind.isEmpty()) {
            return Collections.emptyList();
        }
        List<ToolTemplateRaw> result = new ArrayList<ToolTemplateRaw>(byKind.size());
        for (Map.Entry<ToolKind, LinkedHashMap<ItemKey, ItemStack>> entry : byKind.entrySet()) {
            ToolTemplateRaw raw = new ToolTemplateRaw(entry.getKey());
            raw.options.putAll(entry.getValue());
            result.add(raw);
        }
        return Collections.unmodifiableList(result);
    }

    private List<ToolGroupTemplate> staticToolTemplates(ItemStack template) {
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return Collections.emptyList();
        }
        List<ToolGroupTemplate> cached = toolTemplateCache.get(key);
        if (cached != null) {
            return cached;
        }
        List<ToolTemplateRaw> rawGroups = sharedRawToolTemplates(template, key);
        if (rawGroups.isEmpty()) {
            cached = Collections.emptyList();
        } else {
            List<ToolGroupTemplate> sortedGroups = new ArrayList<ToolGroupTemplate>(rawGroups.size());
            for (ToolTemplateRaw raw : rawGroups) {
                ToolGroupTemplate group = new ToolGroupTemplate(raw.kind);
                List<Map.Entry<ItemKey, ItemStack>> entries = new ArrayList<Map.Entry<ItemKey, ItemStack>>(
                    raw.options.entrySet());
                Collections.sort(entries, (first, second) -> Integer.compare(
                    optionOrderScore(first.getKey()),
                    optionOrderScore(second.getKey())));
                for (Map.Entry<ItemKey, ItemStack> option : entries) {
                    group.keys.add(option.getKey());
                    group.options.add(option.getValue());
                    group.pristine.add(option.getValue());
                }
                sortedGroups.add(group);
            }
            cached = Collections.unmodifiableList(sortedGroups);
        }
        toolTemplateCache.put(key, cached);
        return cached;
    }

    private boolean discoverToolGroups(State state, ItemStack template, Map<ToolKind, ToolGroup> groups) {
        boolean matched = false;
        for (ItemStack candidate : matchingPoolStacks(state, template)) {
            ToolKind kind = toolKindKnown(candidate);
            if (kind == null) {
                continue;
            }
            ToolGroup group = toolGroup(groups, kind);
            addGroupTemplate(group, template);
            ItemKey key = ItemKey.of(candidate);
            if (key != null) {
                addGroupOption(group, key, candidate);
            }
            matched = true;
        }
        if (!matched) {
            for (ToolGroupTemplate cachedGroup : staticToolTemplates(template)) {
                ToolGroup group = toolGroup(groups, cachedGroup.kind);
                addGroupTemplate(group, template);
                group.options.addAll(cachedGroup.options);
                group.pristine.addAll(cachedGroup.pristine);
                group.cachedKeys = cachedGroup.keys;
                group.staticLoaded = true;
                matched = true;
            }
        } else {
            for (ToolGroup group : groups.values()) {
                if (!group.pendingTemplates.contains(template)) {
                    group.pendingTemplates.add(template.copy());
                }
            }
        }
        if (!matched) {
            ToolKind known = ToolLogic.describeKnown(template);
            boolean holdable = (template.stackTagCompound != null && !template.stackTagCompound.hasNoTags())
                || template.isItemStackDamageable();
            if (known != null && holdable) {
                ToolGroup group = toolGroup(groups, known);
                addGroupTemplate(group, template);
                ItemKey key = ItemKey.of(template);
                if (key != null) {
                    addGroupOption(group, key, template);
                }
                matched = true;
            }
        }
        return matched;
    }

    private List<ItemStack> matchingPoolStacks(State state, ItemStack template) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        Item item = template.getItem();
        if (item == null) {
            return result;
        }
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L
                || entry.getKey() == null
                || entry.getKey()
                    .getItem() != item) {
                continue;
            }
            ItemStack stack = entry.getKey()
                .toStack(1);
            if (ToolLogic.regularMatch(template, stack)) {
                result.add(stack);
            }
        }
        List<ItemKey> stockKeys = stockKeysByItem.get(item);
        if (stockKeys != null) {
            for (ItemKey key : stockKeys) {
                if (stockRemaining(state, key) <= 0L) {
                    continue;
                }
                ItemStack stack = key.toStack(1);
                if (!ToolLogic.precious(template, stack.stackTagCompound) && ToolLogic.regularMatch(template, stack)) {
                    result.add(stack);
                }
            }
        }
        return result;
    }

    private boolean templateAvailable(State state, ItemStack template) {
        ItemKey key = ItemKey.of(template);
        if (key != null
            && (machineTools.contains(key) || stockRemaining(state, key) > 0L || countOf(state.produced, key) > 0L)) {
            return true;
        }
        Item item = template.getItem();
        if (item != null) {
            for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .longValue() > 0L
                    && entry.getKey() != null
                    && entry.getKey()
                        .getItem() == item
                    && templateMatches(
                        template,
                        entry.getKey()
                            .toStack(1))) {
                    return true;
                }
            }
            List<ItemKey> stockKeys = stockKeysByItem.get(item);
            if (stockKeys != null) {
                for (ItemKey stockKey : stockKeys) {
                    ItemStack candidate = stockKey.toStack(1);
                    if (stockRemaining(state, stockKey) > 0L && !ToolLogic.precious(template, candidate.stackTagCompound)
                        && templateMatches(template, candidate)) {
                        return true;
                    }
                }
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
        return ToolLogic.templateMatches(template, candidate);
    }

    private boolean toolAvailable(State state, Ingredient tool) {
        for (ItemStack accepted : tool.accepted()) {
            if (templateAvailable(state, accepted)) {
                return true;
            }
        }
        return false;
    }

    private ItemKey representativeToolKey(Ingredient tool) {
        for (ItemStack accepted : tool.accepted()) {
            ToolKind kind = ToolLogic.describe(accepted);
            if (kind != null) {
                ItemKey key = ItemKey.of(accepted);
                if (key != null) {
                    return key;
                }
            }
            for (CraftRecipe recipe : recipesMatching(accepted)) {
                if (recipe == null) {
                    continue;
                }
                ItemStack output = recipe.getOutput();
                if (ToolLogic.regularMatch(accepted, output) && ToolLogic.describeKnown(output) != null) {
                    ItemKey key = ItemKey.of(output);
                    if (key != null) {
                        return key;
                    }
                }
            }
            if ((accepted.stackTagCompound != null && !accepted.stackTagCompound.hasNoTags())
                || accepted.isItemStackDamageable()) {
                ItemKey key = ItemKey.of(accepted);
                if (key != null) {
                    return key;
                }
            }
        }
        return firstToolKey(tool);
    }

    private static ItemKey firstToolKey(Ingredient tool) {
        for (ItemStack accepted : tool.accepted()) {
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
        for (ItemStack accepted : ingredient.accepted()) {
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
        Item item = template.getItem();
        for (Map.Entry<ItemKey, Long> entry : state.produced.entrySet()) {
            if (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L
                || entry.getKey() == null
                || entry.getKey()
                    .getItem() != item) {
                continue;
            }
            ItemStack candidate = entry.getKey()
                .toStack(1);
            if (strictNbt ? ToolLogic.exactMatch(template, candidate)
                : ToolLogic.templateMatches(template, candidate)) {
                keys.add(entry.getKey());
            }
        }
        List<ItemKey> stockKeys = stockKeysByItem.get(item);
        if (stockKeys != null) {
            for (ItemKey key : stockKeys) {
                if (stockRemaining(state, key) <= 0L) {
                    continue;
                }
                ItemStack candidate = key.toStack(1);
                if (!ToolLogic.precious(template, candidate.stackTagCompound)
                    && (strictNbt ? ToolLogic.exactMatch(template, candidate)
                        : ToolLogic.templateMatches(template, candidate))) {
                    keys.add(key);
                }
            }
        }
        return new ArrayList<ItemKey>(keys);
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
            if (ToolLogic.describeKnown(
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
        state.fluidTouches++;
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

    private long consumeFluid(State state, FluidKey fluid, long amount) {
        long available = countOf(state.fluidRemaining, fluid);
        long actual = Math.min(available, amount);
        if (actual > 0L) {
            decrementFluid(state.fluidRemaining, fluid, actual);
            addMapFluid(state.fluidConsumed, fluid, actual);
            state.rawCost += (double) actual * fluidWeight(fluid);
        }
        return actual;
    }

    private boolean memoEligible(State state) {
        return state.produced.isEmpty() && state.activeTools.isEmpty()
            && state.toolCounters.isEmpty()
            && state.usedToolStates.isEmpty()
            && state.delivered.isEmpty();
    }

    private double itemWeight(ItemKey key) {
        if (key == null) {
            return 0.0D;
        }
        long stock = countOf(initialStock, key);
        return stock > 0L ? 1.0D / (double) stock : 1.0D;
    }

    private double fluidWeight(FluidKey fluid) {
        if (fluid == null) {
            return 0.0D;
        }
        Double cached = fluidWeightCache.get(fluid);
        if (cached != null) {
            return cached.doubleValue();
        }
        long amount = 0L;
        try {
            amount = fluidStore.getAmount(fluid);
        } catch (RuntimeException ignored) {
            amount = 0L;
        }
        double weight = amount > 0L ? 1.0D / (double) amount : 1.0D;
        fluidWeightCache.put(fluid, Double.valueOf(weight));
        return weight;
    }

    /** Raw material value of an item in stock-fraction units; recipe cost when not in stock. */
    private double materialValue(ItemKey key) {
        return materialValue(key, 0);
    }

    private double materialValue(ItemKey key, int depth) {
        if (key == null) {
            return 0.0D;
        }
        Double cached = materialValueCache.get(key);
        if (cached != null) {
            return cached.doubleValue();
        }
        long stock = countOf(initialStock, key);
        if (stock > 0L) {
            double value = 1.0D / (double) stock;
            materialValueCache.put(key, Double.valueOf(value));
            return value;
        }
        if (depth > 8 || !materialValueActive.add(key)) {
            return 1.0D;
        }
        double best = Double.POSITIVE_INFINITY;
        try {
            List<CraftRecipe> recipes = recipesForChoice(key);
            int limit = Math.min(recipes.size(), 16);
            for (int i = 0; i < limit; i++) {
                CraftRecipe recipe = recipes.get(i);
                if (recipe == null || recipe.getOutputCount() <= 0) {
                    continue;
                }
                if (recipe.isMachineRecipe() && environment
                    .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick()) == null) {
                    continue;
                }
                if (reachable != null && !recipeCanBePossible(recipe)) {
                    continue;
                }
                double cost = recipeMaterialValue(recipe, depth + 1);
                if (Double.isFinite(cost)) {
                    best = Math.min(best, cost / (double) recipe.getOutputCount());
                }
            }
        } finally {
            materialValueActive.remove(key);
        }
        double value = Double.isFinite(best) ? best : 1.0D;
        materialValueCache.put(key, Double.valueOf(value));
        return value;
    }

    private double recipeMaterialValue(CraftRecipe recipe, int depth) {
        double cost = 0.0D;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientIsToolOnly(ingredient)) {
                continue;
            }
            double cheapest = Double.POSITIVE_INFINITY;
            for (ItemStack accepted : ingredient.accepted()) {
                if (reachable != null && !ToolLogic.isToolStack(accepted)
                    && !reachable.containsTemplate(accepted)) {
                    continue;
                }
                ItemKey key = ItemKey.of(accepted);
                if (key != null) {
                    cheapest = Math.min(cheapest, materialValue(key, depth));
                }
            }
            if (Double.isFinite(cheapest)) {
                cost += cheapest;
            }
        }
        for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
            .entrySet()) {
            if (fluid.getKey() != null && fluid.getValue() != null) {
                cost += (double) fluid.getValue()
                    .longValue() * fluidWeight(fluid.getKey());
            }
        }
        return cost;
    }

    /** Material value of one concrete tool copy: its craft cost, not just its stock weight. */
    private double toolMaterialValue(ItemKey key) {
        if (key == null) {
            return 0.0D;
        }
        ItemStack pattern = key.toStack(1);
        double best = Double.POSITIVE_INFINITY;
        List<CraftRecipe> recipes = recipesMatchingChoice(pattern);
        int limit = Math.min(recipes.size(), 16);
        for (int i = 0; i < limit; i++) {
            CraftRecipe recipe = recipes.get(i);
            if (recipe == null || recipe.getOutputCount() <= 0) {
                continue;
            }
            if (recipe.isMachineRecipe()
                && environment.machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick())
                    == null) {
                continue;
            }
            double cost = recipeMaterialValueStatic(recipe);
            if (Double.isFinite(cost)) {
                best = Math.min(best, cost / (double) recipe.getOutputCount());
            }
        }
        if (Double.isFinite(best)) {
            return best;
        }
        Double cached = materialValueCache.get(key);
        if (cached != null) {
            return cached.doubleValue();
        }
        long stock = countOf(initialStock, key);
        return stock > 0L ? 1.0D / (double) stock : 1.0D;
    }

    private double recipeMaterialValueStatic(CraftRecipe recipe) {
        double cost = 0.0D;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientIsToolOnly(ingredient)) {
                continue;
            }
            double cheapest = Double.POSITIVE_INFINITY;
            for (ItemStack accepted : ingredient.accepted()) {
                ItemKey key = ItemKey.of(accepted);
                if (key != null) {
                    cheapest = Math.min(cheapest, materialValue(key, 0));
                }
            }
            if (Double.isFinite(cheapest)) {
                cost += cheapest;
            }
        }
        for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
            .entrySet()) {
            if (fluid.getKey() != null && fluid.getValue() != null) {
                cost += (double) fluid.getValue()
                    .longValue() * fluidWeight(fluid.getKey());
            }
        }
        return cost;
    }

    private boolean isToolItem(ItemKey key) {
        if (key == null) {
            return false;
        }
        Boolean cached = toolItemCache.get(key);
        if (cached == null) {
            boolean tool;
            try {
                tool = ToolLogic.isToolStack(key.toStack(1));
            } catch (RuntimeException ignored) {
                tool = false;
            }
            cached = Boolean.valueOf(tool);
            toolItemCache.put(key, cached);
        }
        return cached.booleanValue();
    }

    private boolean isPlaceholderKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        String name = "";
        try {
            String registry = Item.itemRegistry.getNameForObject(key.getItem());
            if (registry != null) {
                name += registry;
            }
        } catch (RuntimeException ignored) {
            // fall through to the unlocalized name
        }
        try {
            name += " " + key.getItem()
                .getUnlocalizedName();
        } catch (RuntimeException ignored) {
            // keep the registry name
        }
        try {
            name += " " + key.toStack(1)
                .getDisplayName();
        } catch (RuntimeException ignored) {
            // keep the other names
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("circuit")) {
            if (lower.contains("dreamcraft") || lower.contains("any ") || lower.contains("placeholder")) {
                return true;
            }
            if (lower.matches(".*circuit[^a-z]*(ulv|lv|mv|hv|ev|iv|luv|zpm|uv|uhv|uev|uiv|uxv)([^a-z].*|$).*")) {
                return true;
            }
        }
        return false;
    }

    private boolean isUnmakeableMissing(ItemKey key) {
        if (key == null) {
            return false;
        }
        if (isPlaceholderKey(key)) {
            return true;
        }
        List<CraftRecipe> recipes = recipesFor(key);
        return recipes != null && !recipes.isEmpty();
    }

    private double materialCost(State state) {
        double cost = state.rawCost;
        for (Map.Entry<ItemKey, Long> entry : state.extras.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                cost -= (double) entry.getValue()
                    .longValue() * materialValue(entry.getKey());
            }
        }
        return cost;
    }

    private void addRecipeReturns(State state, CraftRecipe recipe, long times) {
        for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
            if (output == null || output.getChance() <= 0) {
                continue;
            }
            long count = Math.multiplyExact((long) output.getCount(), times);
            if (output.getChance() >= 10000) {
                addProduced(state, output.getItem(), count);
                addMap(state.extras, output.getItem(), count);
            } else {
                double expected = (double) count * (double) output.getChance() / 10000.0D;
                state.rawCost -= expected * materialValue(output.getItem());
            }
        }
        for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
            if (output == null || output.getChance() <= 0) {
                continue;
            }
            double expected = (double) output.getAmount() * (double) times * (double) output.getChance() / 10000.0D;
            state.rawCost -= expected * fluidWeight(output.getFluid());
        }
    }

    private void chargeToolWear(State state, double toolValue, long maxUses, long uses, double wearWeight) {
        if (uses <= 0L) {
            return;
        }
        if (maxUses == ToolWear.UNLIMITED) {
            return;
        }
        double fraction;
        if (maxUses > 0L && maxUses != ToolWear.UNKNOWN) {
            fraction = (double) uses / (double) maxUses;
        } else {
            fraction = (double) uses;
        }
        state.rawCost += fraction * toolValue;
        state.toolWear += fraction * Math.max(0.0D, wearWeight);
    }

    private long stockRemaining(State state, ItemKey key) {
        long initial = countOf(initialStock, key);
        if (initial <= 0L) {
            return 0L;
        }
        long used = countOf(state.taken, key);
        long remaining = initial > used ? initial - used : 0L;
        if (remaining > 0L) {
            state.stockSeen++;
        }
        return remaining;
    }

    private long consumeStock(State state, ItemKey key, long amount) {
        long available = stockRemaining(state, key);
        long actual = Math.min(available, amount);
        if (actual > 0L) {
            addMap(state.taken, key, actual);
            state.takenTotal = Math.addExact(state.takenTotal, actual);
            if (!isToolItem(key)) {
                state.rawCost += (double) actual * itemWeight(key);
            }
        }
        return actual;
    }

    private static void decrementProduced(State state, ItemKey key, long amount) {
        decrement(state.produced, key, amount);
        if (state.extras.containsKey(key)) {
            decrement(state.extras, key, amount);
        }
    }

    private long available(State state, ItemKey key) {
        return Math.addExact(stockRemaining(state, key), countOf(state.produced, key));
    }

    private long consumeFromPool(State state, ItemKey key, long amount) {
        long remaining = amount;
        long fromProduced = Math.min(countOf(state.produced, key), remaining);
        if (fromProduced > 0L) {
            decrementProduced(state, key, fromProduced);
            remaining -= fromProduced;
        }
        long fromStock = consumeStock(state, key, remaining);
        remaining -= fromStock;
        return amount - remaining;
    }

    private long takeFromPool(State state, ItemKey key, long amount) {
        return consumeFromPool(state, key, amount);
    }

    private static Map<ItemKey, Long> positiveItems(Map<ItemKey, Long> map) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        if (map == null) {
            return result;
        }
        for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                result.put(
                    entry.getKey(),
                    Long.valueOf(
                        entry.getValue()
                            .longValue()));
            }
        }
        return result;
    }

    private static Map<FluidKey, Long> positiveFluids(Map<FluidKey, Long> map) {
        Map<FluidKey, Long> result = new LinkedHashMap<FluidKey, Long>();
        if (map == null) {
            return result;
        }
        for (Map.Entry<FluidKey, Long> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                result.put(
                    entry.getKey(),
                    Long.valueOf(
                        entry.getValue()
                            .longValue()));
            }
        }
        return result;
    }

    private static long addedAmount(Map<ItemKey, Long> map, Map<ItemKey, Long> base, ItemKey key) {
        if (key == null) {
            return 0L;
        }
        long current = countOf(map, key);
        long previous = countOf(base, key);
        return current > previous ? current - previous : 0L;
    }

    private Quality quality(State state, Map<ItemKey, Long> baseItems, Map<FluidKey, Long> baseFluids, boolean detour) {
        long total = 0L;
        long unmakeable = 0L;
        boolean loop = false;
        for (Map.Entry<ItemKey, Long> entry : state.missingItems.entrySet()) {
            ItemKey key = entry.getKey();
            Long value = entry.getValue();
            if (key == null || value == null) {
                continue;
            }
            long added = value.longValue() - countOf(baseItems, key);
            if (added <= 0L) {
                continue;
            }
            total = saturatedAdd(total, added);
            if (state.path.contains(key)) {
                loop = true;
            }
            if (isUnmakeableMissing(key)) {
                unmakeable = saturatedAdd(unmakeable, added);
            }
        }
        for (Map.Entry<FluidKey, Long> entry : state.missingFluids.entrySet()) {
            FluidKey key = entry.getKey();
            Long value = entry.getValue();
            if (key == null || value == null) {
                continue;
            }
            long added = value.longValue() - countOf(baseFluids, key);
            if (added > 0L) {
                total = saturatedAdd(total, added);
            }
        }
        return new Quality(
            total == 0L,
            loop,
            detour,
            unmakeable,
            total,
            materialCost(state),
            state.timeTicks,
            state.energyEu,
            state.toolWear,
            state.takenTotal,
            state.crafts,
            state.steps.size());
    }

    private ItemKey soleInputKey(CraftRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        if (soleInputCache.containsKey(recipe)) {
            return soleInputCache.get(recipe);
        }
        ItemKey found = null;
        int consumed = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientIsToolOnly(ingredient)) {
                continue;
            }
            consumed++;
            if (consumed > 1) {
                soleInputCache.put(recipe, null);
                return null;
            }
            ItemKey candidate = null;
            for (ItemStack accepted : ingredient.accepted()) {
                ItemKey key = ItemKey.of(accepted);
                if (key == null) {
                    soleInputCache.put(recipe, null);
                    return null;
                }
                if (candidate == null) {
                    candidate = key;
                } else if (!candidate.equals(key)) {
                    soleInputCache.put(recipe, null);
                    return null;
                }
            }
            found = candidate;
        }
        if (found == null || found.equals(recipe.getOutputKey())) {
            soleInputCache.put(recipe, null);
            return null;
        }
        soleInputCache.put(recipe, found);
        return found;
    }

    private static boolean ingredientIsToolOnly(Ingredient ingredient) {
        for (ItemStack accepted : ingredient.accepted()) {
            if (accepted == null || accepted.getItem() == null || !ToolLogic.isToolStack(accepted)) {
                return false;
            }
        }
        return true;
    }

    private boolean recipeConsumesKey(CraftRecipe recipe, ItemKey wanted) {
        if (recipe == null || wanted == null) {
            return false;
        }
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientIsToolOnly(ingredient)) {
                continue;
            }
            for (ItemStack accepted : ingredient.accepted()) {
                if (wanted.equals(ItemKey.of(accepted))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isUnpackDetour(CraftRecipe recipe) {
        if (recipe == null) {
            return false;
        }
        Boolean cached = detourCache.get(recipe);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean detour = false;
        ItemKey sole = soleInputKey(recipe);
        if (sole != null) {
            ItemKey output = recipe.getOutputKey();
            for (CraftRecipe other : recipesFor(sole)) {
                if (other != null && other != recipe && recipeConsumesKey(other, output)) {
                    detour = true;
                    break;
                }
            }
        }
        detourCache.put(recipe, Boolean.valueOf(detour));
        return detour;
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

    private static long saturatedAdd(long first, long second) {
        if (first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }

    private static long saturatedMultiply(long first, long second) {
        if (first <= 0L || second <= 0L) {
            return 0L;
        }
        if (first > Long.MAX_VALUE / second) {
            return Long.MAX_VALUE;
        }
        return first * second;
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

        final Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>();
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
        final Map<ItemKey, Long> extras = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Double> toolValues = new LinkedHashMap<ItemKey, Double>();
        long takenTotal;
        long crafts;
        long pathHits;
        long stockSeen;
        long fluidTouches;
        double rawCost;
        double timeTicks;
        double energyEu;
        double toolWear;

        boolean hasMissing() {
            return !missingItems.isEmpty() || !missingFluids.isEmpty();
        }

        State copy() {
            State copy = new State();
            copy.taken.putAll(taken);
            copy.produced.putAll(produced);
            copy.fluidRemaining.putAll(fluidRemaining);
            copy.fluidLoaded.addAll(fluidLoaded);
            copy.fluidConsumed.putAll(fluidConsumed);
            copy.missingItems.putAll(missingItems);
            copy.missingFluids.putAll(missingFluids);
            copy.steps.addAll(steps);
            for (ActiveTool tool : activeTools) {
                ActiveTool toolCopy = new ActiveTool(tool.kind, tool.state.copy());
                toolCopy.remainingUses = tool.remainingUses;
                toolCopy.materialValue = tool.materialValue;
                toolCopy.maxUses = tool.maxUses;
                copy.activeTools.add(toolCopy);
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
            copy.extras.putAll(extras);
            copy.toolValues.putAll(toolValues);
            copy.takenTotal = takenTotal;
            copy.crafts = crafts;
            copy.pathHits = pathHits;
            copy.stockSeen = stockSeen;
            copy.fluidTouches = fluidTouches;
            copy.rawCost = rawCost;
            copy.timeTicks = timeTicks;
            copy.energyEu = energyEu;
            copy.toolWear = toolWear;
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
        long remainingUses = ToolWear.UNKNOWN;
        double materialValue;
        long maxUses = ToolWear.UNKNOWN;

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
        final ItemKey repeatedKey;

        private Failure(PlanProblem problem, boolean cycle, ItemKey repeatedKey) {
            this.problem = problem;
            this.cycle = cycle;
            this.repeatedKey = repeatedKey;
        }

        static Failure limit(PlanProblem problem) {
            return new Failure(problem, false, null);
        }

        static Failure cycle() {
            return new Failure(null, true, null);
        }

        static Failure cycle(ItemKey repeatedKey) {
            return new Failure(null, true, repeatedKey);
        }
    }

    private static final class Quality {

        final boolean possible;
        final boolean loop;
        final boolean detour;
        final long unmakeableMissing;
        final long missingTotal;
        final double materialCost;
        final double timeTicks;
        final double energyEu;
        final double toolWear;
        final long materialTaken;
        final long crafts;
        final int steps;

        Quality(boolean possible, boolean loop, boolean detour, long unmakeableMissing, long missingTotal,
            double materialCost, double timeTicks, double energyEu, double toolWear, long materialTaken, long crafts,
            int steps) {
            this.possible = possible;
            this.loop = loop;
            this.detour = detour;
            this.unmakeableMissing = unmakeableMissing;
            this.missingTotal = missingTotal;
            this.materialCost = materialCost;
            this.timeTicks = timeTicks;
            this.energyEu = energyEu;
            this.toolWear = toolWear;
            this.materialTaken = materialTaken;
            this.crafts = crafts;
            this.steps = steps;
        }

        boolean betterThan(Quality other) {
            if (possible != other.possible) {
                return possible;
            }
            if (loop != other.loop) {
                return !loop;
            }
            if (detour != other.detour) {
                return !detour;
            }
            if (unmakeableMissing != other.unmakeableMissing) {
                return unmakeableMissing < other.unmakeableMissing;
            }
            if (missingTotal != other.missingTotal) {
                return missingTotal < other.missingTotal;
            }
            if (!close(materialCost, other.materialCost)) {
                return materialCost < other.materialCost;
            }
            if (materialTaken != other.materialTaken) {
                return materialTaken < other.materialTaken;
            }
            if (!close(timeTicks, other.timeTicks)) {
                return timeTicks < other.timeTicks;
            }
            if (!close(energyEu, other.energyEu)) {
                return energyEu < other.energyEu;
            }
            if (!close(toolWear, other.toolWear)) {
                return toolWear < other.toolWear;
            }
            if (crafts != other.crafts) {
                return crafts < other.crafts;
            }
            if (steps != other.steps) {
                return steps < other.steps;
            }
            return false;
        }

        private static boolean close(double first, double second) {
            if (first == second) {
                return true;
            }
            double scale = Math.max(1.0D, Math.max(Math.abs(first), Math.abs(second)));
            return Math.abs(first - second) <= 1e-12D * scale;
        }
    }

    private final class Choice {

        final Map<ItemKey, Long> baseMissing;
        final Map<FluidKey, Long> baseMissingFluids;
        final Set<ItemKey> path;
        State state;
        Contribution contribution;
        Quality quality;
        boolean sawLimit;
        PlanProblem limitProblem;
        Failure cycleFailure;

        Choice(State base) {
            this.baseMissing = base.missingItems;
            this.baseMissingFluids = base.missingFluids;
            this.path = base.path;
        }

        void consider(Outcome outcome) {
            if (outcome == null) {
                return;
            }
            if (outcome.isSuccess()) {
                Quality candidate = quality(outcome.state, baseMissing, baseMissingFluids, false);
                if (quality == null || candidate.betterThan(quality)) {
                    state = outcome.state;
                    contribution = outcome.contribution;
                    quality = candidate;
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

    private static final class ToolTemplateRaw {

        final ToolKind kind;
        final LinkedHashMap<ItemKey, ItemStack> options = new LinkedHashMap<ItemKey, ItemStack>();

        ToolTemplateRaw(ToolKind kind) {
            this.kind = kind;
        }
    }

    private static final class ToolGroupTemplate {

        final ToolKind kind;
        final List<ItemStack> options = new ArrayList<ItemStack>();
        final List<ItemStack> pristine = new ArrayList<ItemStack>();
        final Set<ItemKey> keys = new LinkedHashSet<ItemKey>();

        ToolGroupTemplate(ToolKind kind) {
            this.kind = kind;
        }
    }

    private static final class ToolGroup {

        final ToolKind kind;
        final List<ItemStack> templates = new ArrayList<ItemStack>();
        final List<ItemStack> pristine = new ArrayList<ItemStack>();
        final List<ItemStack> options = new ArrayList<ItemStack>();
        final List<ItemStack> pendingTemplates = new ArrayList<ItemStack>();
        Set<ItemKey> cachedKeys = Collections.emptySet();
        final Set<ItemKey> addedKeys = new LinkedHashSet<ItemKey>();
        boolean staticLoaded;

        ToolGroup(ToolKind kind) {
            this.kind = kind;
        }
    }

    private static final class TemplateInfo {

        final FluidContainerInfo fluidInfo;
        final ToolKind kind;
        final boolean toolStack;

        TemplateInfo(FluidContainerInfo fluidInfo, ToolKind kind, boolean toolStack) {
            this.fluidInfo = fluidInfo;
            this.kind = kind;
            this.toolStack = toolStack;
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

    private static final class MemoKey {

        final ItemKey key;
        final long shortage;
        final int depth;

        MemoKey(ItemKey key, long shortage, int depth) {
            this.key = key;
            this.shortage = shortage;
            this.depth = depth;
        }

        @Override
        public int hashCode() {
            int result = key == null ? 0 : key.hashCode();
            result = 31 * result + (int) (shortage ^ (shortage >>> 32));
            result = 31 * result + depth;
            return result;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof MemoKey)) {
                return false;
            }
            MemoKey other = (MemoKey) obj;
            return shortage == other.shortage && depth == other.depth
                && (key == null ? other.key == null : key.equals(other.key));
        }
    }

    private static final class CachedOutcome {

        final Map<ItemKey, Long> produced;
        final Map<ItemKey, Long> extras;
        final Map<ItemKey, Long> missingItems;
        final Map<FluidKey, Long> missingFluids;
        final List<CraftStep> steps;
        final long crafts;
        final double rawCost;
        final double timeTicks;
        final double energyEu;
        final double toolWear;

        private CachedOutcome(Map<ItemKey, Long> produced, Map<ItemKey, Long> extras, Map<ItemKey, Long> missingItems,
            Map<FluidKey, Long> missingFluids, List<CraftStep> steps, long crafts, double rawCost, double timeTicks,
            double energyEu, double toolWear) {
            this.produced = produced;
            this.extras = extras;
            this.missingItems = missingItems;
            this.missingFluids = missingFluids;
            this.steps = steps;
            this.crafts = crafts;
            this.rawCost = rawCost;
            this.timeTicks = timeTicks;
            this.energyEu = energyEu;
            this.toolWear = toolWear;
        }

        static CachedOutcome of(State before, State after, int baseSteps, Map<ItemKey, Long> baseMissingItems,
            Map<FluidKey, Long> baseMissingFluids, long crafts) {
            List<CraftStep> deltaSteps = new ArrayList<CraftStep>();
            if (after.steps.size() > baseSteps) {
                deltaSteps.addAll(after.steps.subList(baseSteps, after.steps.size()));
            }
            return new CachedOutcome(
                itemDelta(after.produced, before.produced),
                itemDelta(after.extras, before.extras),
                itemDelta(after.missingItems, baseMissingItems),
                fluidDelta(after.missingFluids, baseMissingFluids),
                deltaSteps,
                crafts,
                after.rawCost - before.rawCost,
                after.timeTicks - before.timeTicks,
                after.energyEu - before.energyEu,
                after.toolWear - before.toolWear);
        }

        void apply(State state) {
            for (Map.Entry<ItemKey, Long> entry : produced.entrySet()) {
                addMap(
                    state.produced,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<ItemKey, Long> entry : extras.entrySet()) {
                addMap(
                    state.extras,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<ItemKey, Long> entry : missingItems.entrySet()) {
                addMap(
                    state.missingItems,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<FluidKey, Long> entry : missingFluids.entrySet()) {
                addMapFluid(
                    state.missingFluids,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            state.steps.addAll(steps);
            state.crafts = Math.addExact(state.crafts, crafts);
            state.rawCost += rawCost;
            state.timeTicks += timeTicks;
            state.energyEu += energyEu;
            state.toolWear += toolWear;
        }

        private static Map<ItemKey, Long> itemDelta(Map<ItemKey, Long> after, Map<ItemKey, Long> before) {
            Map<ItemKey, Long> delta = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : after.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                long difference = entry.getValue()
                    .longValue() - countOf(before, entry.getKey());
                if (difference > 0L) {
                    delta.put(entry.getKey(), Long.valueOf(difference));
                }
            }
            return delta;
        }

        private static Map<FluidKey, Long> fluidDelta(Map<FluidKey, Long> after, Map<FluidKey, Long> before) {
            Map<FluidKey, Long> delta = new LinkedHashMap<FluidKey, Long>();
            for (Map.Entry<FluidKey, Long> entry : after.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                long difference = entry.getValue()
                    .longValue() - countOf(before, entry.getKey());
                if (difference > 0L) {
                    delta.put(entry.getKey(), Long.valueOf(difference));
                }
            }
            return delta;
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
