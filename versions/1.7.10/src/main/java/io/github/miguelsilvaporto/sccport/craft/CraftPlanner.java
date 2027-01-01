package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collection;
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
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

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

    public static final int MAX_DEPTH = 64;
    public static final int MAX_STEPS = 4096;
    public static final int MAX_VISITED_NODES = 100000;
    /** Bounds on trying to make a fluid inside one search, so failed fluid chains cannot stop the plan. */
    private static final long MAX_FLUID_NODES = 512L;
    private static final int MAX_FLUID_RECIPES = 8;
    private static final long FLUID_ATTEMPT_VISITED = 256L;
    private static final long TOOL_ATTEMPT_VISITED = 512L;
    private static final long MAX_TOOL_ATTEMPTS = 512L;
    private static final long RECIPE_ATTEMPT_VISITED = 512L;
    private static final int MAX_WORKED_NODES = 20000;
    /** Work given to the exact comparison before falling back to the first way that works. */
    private static final long EXACT_SEARCH_WORKED = 200L;
    /** Work spent on looking for better ways after a first one was found. */
    private static final int MAX_BETTER_NODES = 1500;
    /** Limit for one part of a plan that lacks something elsewhere. */
    private static final int PART_VISITED_NODES = 4000;
    /** Recipes tried for one item of a plan that lacks something. */
    private static final int COLLECT_RECIPES = 4;
    private static final double COST_MARGIN = 1e-9D;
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
    private final RecipeRules rules;
    private final BooleanSupplier cancelled;
    /** Stock material this order itself needs; tools may not take it when restricted. */
    private final Map<ItemKey, Long> reserved;
    /** Every tool slot is treated as already supplied and costs nothing in this search. */
    private final boolean toolsProvided;
    /** Per-network auto-use rules (player tags). Null means no restrictions. */
    private final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;
    private final java.util.Map<io.github.miguelsilvaporto.sccport.storage.ItemKey, io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision> tagDecisionCache = new java.util.HashMap<io.github.miguelsilvaporto.sccport.storage.ItemKey, io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision>();
    private String tagBlockReason;
    /** True while material is being taken for a tool, not for the order itself. */
    private boolean toolCrafting;
    /** True when a possible search touched a tool slot at all. */
    private boolean touchedTool;
    private final Map<ItemKey, Map<Long, List<CraftRecipe>>> gapRecipeCache = new HashMap<ItemKey, Map<Long, List<CraftRecipe>>>();
    private final Map<CraftRecipe, Double> recipeGapCache = new IdentityHashMap<CraftRecipe, Double>();
    private final Map<Ingredient, Double> ingredientGapCache = new IdentityHashMap<Ingredient, Double>();
    private final Map<ItemKey, Double> templateGapCache = new HashMap<ItemKey, Double>();
    private final IdentityHashMap<ItemStack, TemplateInfo> templateIdentityCache = new IdentityHashMap<ItemStack, TemplateInfo>();
    private final IdentityHashMap<ItemStack, List<CraftRecipe>> matchingIdentityCache = new IdentityHashMap<ItemStack, List<CraftRecipe>>();
    private final IdentityHashMap<ItemStack, Double> gapIdentityCache = new IdentityHashMap<ItemStack, Double>();
    private final Map<FluidKey, List<CraftRecipe>> fluidRecipeCache = new HashMap<FluidKey, List<CraftRecipe>>();
    private final Map<ItemKey, List<CraftRecipe>> choiceRecipeCache = new HashMap<ItemKey, List<CraftRecipe>>();
    private final Map<Ingredient, RecipeChoices.IngredientChoice> ingredientChoiceCache = new IdentityHashMap<Ingredient, RecipeChoices.IngredientChoice>();
    private static final Object NO_TOOL_KIND = new Object();
    private static final Object NO_REMAINDER = new Object();

    private static final class SortedTools {

        final List<ItemStack> options;
        final List<ItemKey> keys;

        SortedTools(List<ItemStack> options, List<ItemKey> keys) {
            this.options = Collections.unmodifiableList(options);
            this.keys = Collections.unmodifiableList(keys);
        }
    }

    private static final class RemainderInfo {

        final ItemKey key;
        final long per;

        RemainderInfo(ItemKey key, long per) {
            this.key = key;
            this.per = per;
        }
    }

    private final ToolWear toolWear = new ToolWear();
    private final Map<MemoKey, CachedOutcome> memo = new HashMap<MemoKey, CachedOutcome>();
    private final Map<CraftRecipe, List<Ingredient>> keptToolsCache = new IdentityHashMap<CraftRecipe, List<Ingredient>>();
    private final Map<CraftRecipe, List<IngredientGroup>> ingredientGroupsCache = new IdentityHashMap<CraftRecipe, List<IngredientGroup>>();
    private final Map<ItemKey, Boolean> toolItemCache = new HashMap<ItemKey, Boolean>();
    private final Map<FluidKey, Double> fluidWeightCache = new HashMap<FluidKey, Double>();
    private final Map<CraftRecipe, Double> recipeLowerBoundCache = new IdentityHashMap<CraftRecipe, Double>();
    private final Map<Ingredient, Set<ItemKey>> slotTypeCache = new IdentityHashMap<Ingredient, Set<ItemKey>>();
    private Set<ItemKey> stockTypes;
    /** What cannot be made while all the items of one of the sets are being made. */
    private final Map<ItemKey, Set<Set<ItemKey>>> aloneFailures = new HashMap<ItemKey, Set<Set<ItemKey>>>();
    private final Map<ItemKey, long[]> aloneCache = new HashMap<ItemKey, long[]>();
    private final Map<ItemKey, Double> toolUseBounds = new HashMap<ItemKey, Double>();
    private final Map<ItemKey, Double> toolCostBounds = new HashMap<ItemKey, Double>();
    private final Map<ItemKey, List<CraftRecipe>> orderedRecipeCache = new HashMap<ItemKey, List<CraftRecipe>>();
    private final Map<ItemKey, Boolean> concreteProducibleCache = new HashMap<ItemKey, Boolean>();
    private final Map<Ingredient, Boolean> ingredientToolCache = new IdentityHashMap<Ingredient, Boolean>();
    private static final int GB_REMAINDER = 0;
    private static final int GB_RECIPES = 1;
    private static final int GB_UNIQUE = 2;
    private static final int GB_SIGNATURE = 3;
    private static final int GB_OUTPUT_MATCH = 4;
    private static final int GB_TEMPLATE = 5;
    private static final int GB_TOOL_KIND = 6;
    private static final int GB_TOOL_TEMPLATES = 7;
    private static final int GB_IS_TOOL = 8;
    private static final int GB_TOOL_TYPE = 9;
    private static final Object NO_SLOT_TYPES = new Object();
    private static final int AB_TOOL_USE = 0;
    private static final int AB_TOOL_COST = 1;
    private static final int AB_ORDERED = 2;
    private static final int AB_LOWER = 3;
    private static final int AB_CONCRETE = 4;
    private static final int AB_FLUID = 5;
    private static final int AB_SORTED_TOOLS = 6;
    private static final int AB_SLOT_TYPES = 7;
    private static final int AB_INGREDIENT_REACHABLE = 8;
    private final Map<Object, Object> localShared = new HashMap<Object, Object>();
    private final Object[] graphBuckets = new Object[12];
    private final Object[] answerBuckets = new Object[10];
    private Boolean toolCacheShared;
    private Boolean planCacheBase;
    private RecipeGraph graph;
    private RecipeGraph.Answer reachable;
    /** Missing things are written down instead of ending the search; see {@link #search}. */
    private boolean collecting;
    /** Counts answers that would be different without the items being made further up. */
    private long pathHits;
    private Map<ItemKey, Long> initialStock = Collections.emptyMap();
    private List<ItemKey> stockKeys = Collections.emptyList();
    private Map<Item, List<ItemKey>> stockKeysByItem = Collections.emptyMap();
    private Map<Item, Map<Integer, List<ItemKey>>> stockKeysByItemDamage = Collections.emptyMap();
    private boolean prepared;
    private long visited;
    /** Like {@link #visited}, but never taken back when a branch is given up. */
    private long worked;
    private long betterWork;
    /** True while a way is worked out only to compare it with one already found. */
    private boolean comparing;
    /** Material above which a way is of no use, because a cheaper one was found further up. */
    private double ceiling = Double.POSITIVE_INFINITY;
    /** Only the question whether there is a way at all, not which one is best. */
    private boolean anyWay;
    private long visitLimit = MAX_VISITED_NODES;
    private long searchWork;
    private long searchWorkLimit = Long.MAX_VALUE;
    private boolean searchBudgetHit;
    private long fluidNodes;
    private long toolAttempts;
    private boolean fluidPlanning;
    private Map<ItemKey, Long> loadedStockSource;
    private Boolean seedStockMatches;

    private CraftPlanner(RecipeSource source, FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferred,
        Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitMachineTypes,
        RecipeChoices choices, PlanEnvironment environment, RecipeRules rules, BooleanSupplier cancelled) {
        this(
            source,
            fluidStore,
            fluidOption,
            preferred,
            seedStock,
            machineTools,
            freeCircuitMachineTypes,
            choices,
            environment,
            rules,
            cancelled,
            Collections.<ItemKey, Long>emptyMap(),
            false,
            null);
    }

    private CraftPlanner(RecipeSource source, FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferred,
        Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitMachineTypes,
        RecipeChoices choices, PlanEnvironment environment, RecipeRules rules, BooleanSupplier cancelled,
        Map<ItemKey, Long> reserved, boolean toolsProvided) {
        this(
            source,
            fluidStore,
            fluidOption,
            preferred,
            seedStock,
            machineTools,
            freeCircuitMachineTypes,
            choices,
            environment,
            rules,
            cancelled,
            reserved,
            toolsProvided,
            null);
    }

    private CraftPlanner(RecipeSource source, FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferred,
        Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools, Set<String> freeCircuitMachineTypes,
        RecipeChoices choices, PlanEnvironment environment, RecipeRules rules, BooleanSupplier cancelled,
        Map<ItemKey, Long> reserved, boolean toolsProvided, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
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
        this.rules = rules == null ? RecipeRules.EMPTY : rules;
        this.cancelled = cancelled;
        this.reserved = reserved == null ? Collections.<ItemKey, Long>emptyMap() : reserved;
        this.toolsProvided = toolsProvided;
        this.tags = tags;
    }

    /** A fresh search with its own caches, optionally reserving order material or supplying tools. */
    private CraftPlanner withOptions(Map<ItemKey, Long> reserve, boolean supplyTools) {
        return new CraftPlanner(
            source,
            fluidStore,
            fluidOption,
            preferred,
            seedStock,
            machineTools,
            freeCircuitMachineTypes,
            choices,
            environment,
            rules,
            cancelled,
            reserve,
            supplyTools,
            tags);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> sharedBucket(Map<Object, Object> root, String name) {
        Object existing = root.get(name);
        if (existing instanceof Map) {
            return (Map<Object, Object>) existing;
        }
        Map<Object, Object> created = new ConcurrentHashMap<Object, Object>();
        Object previous = root.putIfAbsent(name, created);
        return previous instanceof Map ? (Map<Object, Object>) previous : created;
    }

    private Map<Object, Object> graphBucket(String name) {
        // relatedRecipes() asks for recipes before the small local graph exists.
        return sharedBucket(graph == null ? localShared : graph.shared(), name);
    }

    @SuppressWarnings("unchecked")
    private Map<Object, Object> graphBucket(int slot, String name) {
        if (graph == null) {
            return graphBucket(name);
        }
        Map<Object, Object> cached = (Map<Object, Object>) graphBuckets[slot];
        if (cached == null) {
            cached = graphBucket(name);
            graphBuckets[slot] = cached;
        }
        return cached;
    }

    private Map<Object, Object> answerBucket(String name) {
        return reachable == null ? null : sharedBucket(reachable.shared(), name);
    }

    @SuppressWarnings("unchecked")
    private Map<Object, Object> answerBucket(int slot, String name) {
        Map<Object, Object> cached = (Map<Object, Object>) answerBuckets[slot];
        if (cached == null) {
            cached = answerBucket(name);
            answerBuckets[slot] = cached;
        }
        return cached;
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
            environment,
            RecipeRules.EMPTY,
            cancellation);
    }

    /** Full planning with network recipe rules; rules override the player's fixed choices. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices, RecipeRules recipeRules) {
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
            recipeRules,
            null);
    }

    /** Full planning with network rules and cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices, RecipeRules recipeRules,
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
            recipeRules,
            cancellation);
    }

    /** Full planning with environment, network recipe rules and cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        PlanEnvironment environment, RecipeRules recipeRules, BooleanSupplier cancellation) {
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
            environment,
            recipeRules,
            null,
            cancellation);
    }

    /** Full planning with environment, network recipe rules, tag rules and cancellation. */
    public static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        PlanEnvironment environment, RecipeRules recipeRules, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags,
        BooleanSupplier cancellation) {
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
            recipeRules,
            cancellation,
            Collections.<ItemKey, Long>emptyMap(),
            false,
            tags);
        return planner.run(targetKey, amount, stock);
    }

    /** Plans a new fluid amount from items/fluids, using fluid steps when needed. */
    public static CraftPlan planFluid(FluidKey fluid, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        PlanEnvironment environment, BooleanSupplier cancellation) {
        return planFluid(
            fluid,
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
            environment,
            RecipeRules.EMPTY,
            cancellation);
    }

    /** Plans a new fluid amount obeying the network's recipe rules. */
    public static CraftPlan planFluid(FluidKey fluid, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        PlanEnvironment environment, RecipeRules recipeRules, BooleanSupplier cancellation) {
        return planFluid(
            fluid,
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
            environment,
            recipeRules,
            null,
            cancellation);
    }

    /** Plans a new fluid amount obeying the network's recipe rules and tag rules. */
    public static CraftPlan planFluid(FluidKey fluid, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluidStore, FluidOption fluidOption, List<ItemKey> preferredItems, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices recipeChoices,
        PlanEnvironment environment, RecipeRules recipeRules, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags,
        BooleanSupplier cancellation) {
        if (fluid == null) {
            throw new IllegalArgumentException("target fluid must not be null");
        }
        if (amount < 0L) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        if (source == null) {
            throw new IllegalArgumentException("recipe source must not be null");
        }
        if (!source.isReady()) {
            return impossibleFluid(fluid, amount, PlanProblem.RECIPES_NOT_READY, source.getNotReadyReason());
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
            recipeRules,
            cancellation,
            Collections.<ItemKey, Long>emptyMap(),
            false,
            tags);
        return planner.runFluid(fluid, amount, stock);
    }

    private static CraftPlan impossibleFluid(FluidKey fluid, long amount, PlanProblem problem, String message) {
        return new CraftPlan(
            null,
            fluid,
            amount,
            false,
            problem,
            message,
            Collections.<CraftStep>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<FluidKey, Long>emptyMap(),
            Collections.<FluidKey, Long>emptyMap(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<FluidKey, Long>emptyMap(),
            Collections.<ToolSummary>emptyList(),
            Collections.<ToolDetail>emptyList(),
            0.0D);
    }

    private CraftPlan runFluid(FluidKey fluid, long amount, Map<ItemKey, Long> stockInput) {
        loadStock(stockInput);
        if (amount == 0L) {
            return new CraftPlan(
                null,
                fluid,
                amount,
                true,
                PlanProblem.NONE,
                null,
                Collections.<CraftStep>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap(),
                Collections.<ToolSummary>emptyList(),
                Collections.<ToolDetail>emptyList(),
                0.0D);
        }
        prepareFluid(fluid);
        CraftPlan plan = searchFluid(fluid, amount, stockInput, false);
        if (plan != null) {
            return plan;
        }
        plan = searchFluid(fluid, amount, stockInput, true);
        return plan == null ? impossibleFluid(fluid, amount, PlanProblem.RECIPE_LOOP, null) : plan;
    }

    private void prepareFluid(FluidKey fluid) {
        if (prepared) {
            return;
        }
        graph = source instanceof ReachabilitySource ? ((ReachabilitySource) source).recipeGraph() : null;
        if (graph == null) {
            graph = RecipeGraph.of(relatedRecipes(fluid));
        } else {
            prewarmTools();
        }
        fluidPlanning = true;
        reachable = graph.reachable(
            initialStock,
            stockKeys,
            seedStock,
            machineTools,
            fluidStore,
            environment,
            freeCircuitMachineTypes,
            cancelled);
        prepared = true;
    }

    private Collection<CraftRecipe> relatedRecipes(FluidKey targetFluid) {
        Map<CraftRecipe, Boolean> found = new IdentityHashMap<CraftRecipe, Boolean>();
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        Set<ItemKey> seenItems = new HashSet<ItemKey>();
        Set<FluidKey> seenFluids = new HashSet<FluidKey>();
        List<ItemKey> openItems = new ArrayList<ItemKey>();
        List<FluidKey> openFluids = new ArrayList<FluidKey>();
        openFluids.add(targetFluid);
        while (!openItems.isEmpty() || !openFluids.isEmpty()) {
            checkCancelled();
            List<CraftRecipe> recipes = new ArrayList<CraftRecipe>();
            if (!openFluids.isEmpty()) {
                FluidKey fluid = openFluids.remove(openFluids.size() - 1);
                if (!seenFluids.add(fluid)) {
                    continue;
                }
                List<CraftRecipe> foundRecipes = source.recipesForFluid(fluid);
                if (foundRecipes != null) {
                    recipes.addAll(foundRecipes);
                }
            } else {
                ItemKey key = openItems.remove(openItems.size() - 1);
                if (!seenItems.add(key)) {
                    continue;
                }
                ItemStack wanted = key.toStack(1);
                recipes.addAll(recipesForChoice(key));
                if (key.getDamage() == OreDictionary.WILDCARD_VALUE || ToolLogic.isToolStack(wanted)) {
                    recipes.addAll(recipesMatching(wanted));
                }
            }
            for (CraftRecipe recipe : recipes) {
                if (recipe == null || found.put(recipe, Boolean.TRUE) != null) {
                    continue;
                }
                result.add(recipe);
                for (Ingredient ingredient : recipe.getIngredients()) {
                    for (ItemStack accepted : ingredient.accepted()) {
                        openItems.add(ItemKey.of(accepted));
                    }
                }
                for (Ingredient tool : recipe.getTools()) {
                    for (ItemStack accepted : tool.accepted()) {
                        openItems.add(ItemKey.of(accepted));
                    }
                }
                if (recipe.getCircuit() != null) {
                    openItems.add(ItemKey.of(recipe.getCircuit()));
                }
                openFluids.addAll(
                    recipe.getFluidInputs()
                        .keySet());
            }
        }
        return result;
    }

    private CraftPlan searchFluid(FluidKey fluid, long amount, Map<ItemKey, Long> stockInput, boolean collect) {
        loadStock(stockInput);
        prepareFluid(fluid);
        memo.clear();
        visited = 0L;
        fluidNodes = 0L;
        toolAttempts = 0L;
        worked = 0L;
        betterWork = 0L;
        visitLimit = MAX_VISITED_NODES;
        pathHits = 0L;
        comparing = false;
        ceiling = Double.POSITIVE_INFINITY;
        anyWay = false;
        toolCrafting = false;
        touchedTool = false;
        collecting = collect;
        searchWork = 0L;
        searchWorkLimit = Long.MAX_VALUE;
        searchBudgetHit = false;
        State state = new State();
        try {
            Outcome outcome = ensureFluidAvailable(state, fluid, amount, 0);
            if (!outcome.isSuccess()) {
                if (!collect && outcome.failure.problem == null) {
                    return null;
                }
                PlanProblem problem = outcome.failure.problem == null ? PlanProblem.RECIPE_LOOP
                    : outcome.failure.problem;
                return impossibleFluid(fluid, amount, problem, null);
            }
            state = outcome.state;
            boolean possible = !state.hasMissing();
            for (ActiveTool tool : state.activeTools) {
                ItemKey wornKey = ItemKey.of(tool.state);
                if (wornKey != null) {
                    addProduced(state, wornKey, 1L);
                    ToolCounter counter = toolCounter(state, tool.kind);
                    counter.toolsReturned = Math.addExact(counter.toolsReturned, 1L);
                    ToolDetailState detail = toolDetail(state, tool.state, tool.kind);
                    if (detail != null) {
                        detail.returned = Math.addExact(detail.returned, 1L);
                    }
                }
            }
            Map<ItemKey, Long> itemsTaken = positiveItems(state.taken);
            Map<ItemKey, Long> itemsLeft = positiveItems(state.produced);
            Map<FluidKey, Long> fluidUsed = positiveFluids(state.fluidConsumed);
            Map<FluidKey, Long> fluidsLeft = positiveFluids(state.fluidProduced);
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
            List<CraftStep> compacted = compactSteps(state.steps, state);
            PlanProblem problem = PlanProblem.NONE;
            String problemMessage = null;
            if (!possible && tagBlockReason != null) {
                problem = PlanProblem.TAG_RULE;
                problemMessage = tagBlockReason;
            }
            return new CraftPlan(
                null,
                fluid,
                amount,
                possible,
                problem,
                problemMessage,
                compacted,
                itemsTaken,
                itemsLeft,
                fluidUsed,
                fluidsLeft,
                positiveItems(state.missingItems),
                positiveFluids(state.missingFluids),
                tools,
                toolDetails(state, compacted),
                materialCost(state));
        } catch (ArithmeticException e) {
            return impossibleFluid(fluid, amount, PlanProblem.ARITHMETIC_OVERFLOW, null);
        }
    }

    private CraftPlan run(ItemKey targetKey, long amount, Map<ItemKey, Long> stockInput) {
        loadStock(stockInput);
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
        prepare(targetKey);
        CraftPlan plan = null;
        if (countOf(initialStock, targetKey) > 0L || reachable.contains(targetKey)) {
            plan = search(targetKey, amount, stockInput, false);
            if (plan != null) {
                return plan;
            }
            if (touchedTool) {
                // The order itself may need the material a tool was made of. Find what the
                // order takes while every tool is simply there, then reserve that for the
                // order and let tools only use what is left.
                CraftPlanner free = withOptions(Collections.<ItemKey, Long>emptyMap(), true);
                CraftPlan freePossible = free.search(targetKey, amount, stockInput, false);
                if (freePossible != null && freePossible.isPossible()) {
                    Map<ItemKey, Long> reserve = reserveFrom(freePossible);
                    if (!reserve.isEmpty()) {
                        CraftPlan restricted = withOptions(reserve, false).search(targetKey, amount, stockInput, false);
                        if (restricted != null && restricted.isPossible()) {
                            return restricted;
                        }
                        CraftPlan restrictedMissing = withOptions(reserve, false)
                            .search(targetKey, amount, stockInput, true);
                        if (restrictedMissing != null && restrictedMissing.getProblem() == PlanProblem.NONE) {
                            return restrictedMissing;
                        }
                    }
                }
                CraftPlan need = freePossible;
                if (need == null || need.isPossible()) {
                    need = withOptions(Collections.<ItemKey, Long>emptyMap(), true)
                        .search(targetKey, amount, stockInput, true);
                }
                Map<ItemKey, Long> reserve = reserveFrom(need);
                if (!reserve.isEmpty()) {
                    CraftPlan restricted = withOptions(reserve, false).search(targetKey, amount, stockInput, true);
                    if (restricted != null && restricted.getProblem() == PlanProblem.NONE) {
                        return restricted;
                    }
                }
            }
        }
        plan = search(targetKey, amount, stockInput, true);
        if (plan == null) {
            return impossible(
                targetKey,
                amount,
                PlanProblem.RECIPE_LOOP,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<FluidKey, Long>emptyMap());
        }
        return plan;
    }

    private void prepare(ItemKey targetKey) {
        if (prepared) {
            return;
        }
        graph = source instanceof ReachabilitySource ? ((ReachabilitySource) source).recipeGraph() : null;
        if (graph == null) {
            graph = RecipeGraph.of(relatedRecipes(targetKey));
        } else {
            prewarmTools();
        }
        fluidPlanning = graph.hasFluidNodes();
        reachable = graph.reachable(
            initialStock,
            stockKeys,
            seedStock,
            machineTools,
            fluidStore,
            environment,
            freeCircuitMachineTypes,
            cancelled);
        prepared = true;
    }

    /** One fresh search from the given stock; a possible search returns null when nothing fits. */
    private CraftPlan search(ItemKey targetKey, long amount, Map<ItemKey, Long> stockInput, boolean collect) {
        loadStock(stockInput);
        prepare(targetKey);
        resetSearch(collect, false, collect ? Long.MAX_VALUE : EXACT_SEARCH_WORKED);
        CraftPlan plan = search(targetKey, amount);
        if (!collect && searchBudgetHit && (plan == null || !plan.isPossible())) {
            CraftPlan exact = plan;
            resetSearch(false, true, Long.MAX_VALUE);
            CraftPlan fast = search(targetKey, amount);
            if (fast != null) {
                if (fast.isPossible() || exact == null || !exact.isPossible()) {
                    plan = fast;
                }
            } else if (exact == null || !exact.isPossible()) {
                // The fallback found no direct way either; let the normal missing-item pass answer.
                plan = null;
            }
        }
        if (!collect && plan != null && !plan.isPossible() && plan.getProblem() != PlanProblem.NONE) {
            return plan;
        }
        if (!collect && !toolsProvided && rules.isEmpty() && (plan == null || plan.isPossible())) {
            CraftPlan exact = improveWithExactSearch(targetKey, amount, plan);
            if (exact != null) {
                plan = exact;
            }
        }
        return plan;
    }

    private void resetSearch(boolean collect, boolean greedy, long workLimit) {
        memo.clear();
        visited = 0L;
        fluidNodes = 0L;
        toolAttempts = 0L;
        worked = 0L;
        betterWork = 0L;
        visitLimit = MAX_VISITED_NODES;
        pathHits = 0L;
        comparing = false;
        ceiling = Double.POSITIVE_INFINITY;
        anyWay = greedy;
        toolCrafting = false;
        touchedTool = false;
        collecting = collect;
        searchWork = 0L;
        searchWorkLimit = workLimit;
        searchBudgetHit = false;
    }

    /** The order's own stock material: what a plan without tool cost takes and still lacks. */
    private Map<ItemKey, Long> reserveFrom(CraftPlan plan) {
        Map<ItemKey, Long> reserve = new LinkedHashMap<ItemKey, Long>();
        if (plan == null) {
            return reserve;
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L
                && !isToolItem(entry.getKey())) {
                addMap(
                    reserve,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getMissingItems()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L
                && !isToolItem(entry.getKey())) {
                addMap(
                    reserve,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        return reserve;
    }

    /** Every recipe that can have to do with the target, for a source that cannot list its recipes. */
    private void prewarmTools() {
        if (graph == null || !graph.needsToolPrewarm()) {
            return;
        }
        graph.markToolPrewarmed();
    }

    private Collection<CraftRecipe> relatedRecipes(ItemKey targetKey) {
        Map<CraftRecipe, Boolean> found = new IdentityHashMap<CraftRecipe, Boolean>();
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        Set<ItemKey> seen = new HashSet<ItemKey>();
        Set<FluidKey> seenFluids = new HashSet<FluidKey>();
        List<ItemKey> open = new ArrayList<ItemKey>();
        List<FluidKey> openFluids = new ArrayList<FluidKey>();
        open.add(targetKey);
        while (!open.isEmpty() || !openFluids.isEmpty()) {
            checkCancelled();
            List<CraftRecipe> recipes = new ArrayList<CraftRecipe>();
            if (!openFluids.isEmpty()) {
                FluidKey fluid = openFluids.remove(openFluids.size() - 1);
                if (!seenFluids.add(fluid)) {
                    continue;
                }
                List<CraftRecipe> fluidRecipes = source.recipesForFluid(fluid);
                if (fluidRecipes != null) {
                    recipes.addAll(fluidRecipes);
                }
            } else {
                ItemKey key = open.remove(open.size() - 1);
                if (!seen.add(key)) {
                    continue;
                }
                ItemStack wanted = key.toStack(1);
                recipes.addAll(recipesForChoice(key));
                if (key.getDamage() == OreDictionary.WILDCARD_VALUE || ToolLogic.isToolStack(wanted)) {
                    recipes.addAll(recipesMatching(wanted));
                }
            }
            for (CraftRecipe recipe : recipes) {
                if (recipe == null || found.put(recipe, Boolean.TRUE) != null) {
                    continue;
                }
                result.add(recipe);
                for (Ingredient ingredient : recipe.getIngredients()) {
                    addRelated(ingredient, open);
                }
                for (Ingredient tool : recipe.getTools()) {
                    addRelated(tool, open);
                }
                if (recipe.getCircuit() != null) {
                    open.add(ItemKey.of(recipe.getCircuit()));
                }
                openFluids.addAll(
                    recipe.getFluidInputs()
                        .keySet());
            }
        }
        return result;
    }

    private void addRelated(Ingredient ingredient, List<ItemKey> open) {
        for (ItemStack accepted : ingredient.accepted()) {
            open.add(ItemKey.of(accepted));
            if (accepted.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                ItemStack plain = accepted.copy();
                plain.setItemDamage(0);
                open.add(ItemKey.of(plain));
            }
            FluidContainerInfo fluid = templateInfo(accepted).fluidInfo;
            if (fluid != null && fluid.getEmptyContainer() != null) {
                open.add(ItemKey.of(fluid.getEmptyContainer()));
            }
        }
    }

    private void loadStock(Map<ItemKey, Long> stockInput) {
        if (stockInput != null && stockInput == loadedStockSource) {
            return;
        }
        loadedStockSource = stockInput;
        Map<Item, List<ItemKey>> byItem = new IdentityHashMap<Item, List<ItemKey>>();
        Map<Item, Map<Integer, List<ItemKey>>> byItemDamage = new IdentityHashMap<Item, Map<Integer, List<ItemKey>>>();
        if (stockInput == null) {
            this.initialStock = Collections.emptyMap();
            this.stockKeys = Collections.emptyList();
            this.stockKeysByItem = byItem;
            this.stockKeysByItemDamage = byItemDamage;
            return;
        }
        List<ItemKey> keys = new ArrayList<ItemKey>(stockInput.size());
        boolean clean = true;
        for (Map.Entry<ItemKey, Long> entry : stockInput.entrySet()) {
            ItemKey key = entry.getKey();
            Long value = entry.getValue();
            if (key == null || key.getItem() == null || value == null || value.longValue() <= 0L) {
                clean = false;
                continue;
            }
            keys.add(key);
            List<ItemKey> byKind = byItem.get(key.getItem());
            if (byKind == null) {
                byKind = new ArrayList<ItemKey>(4);
                byItem.put(key.getItem(), byKind);
            }
            byKind.add(key);
            Map<Integer, List<ItemKey>> byDamage = byItemDamage.get(key.getItem());
            if (byDamage == null) {
                byDamage = new HashMap<Integer, List<ItemKey>>(4);
                byItemDamage.put(key.getItem(), byDamage);
            }
            Integer damage = Integer.valueOf(key.getDamage());
            List<ItemKey> atDamage = byDamage.get(damage);
            if (atDamage == null) {
                atDamage = new ArrayList<ItemKey>(2);
                byDamage.put(damage, atDamage);
            }
            atDamage.add(key);
        }
        if (clean) {
            this.initialStock = stockInput;
        } else {
            Map<ItemKey, Long> filtered = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : stockInput.entrySet()) {
                ItemKey key = entry.getKey();
                Long value = entry.getValue();
                if (key == null || key.getItem() == null || value == null || value.longValue() <= 0L) {
                    continue;
                }
                filtered.put(key, Long.valueOf(value.longValue()));
            }
            this.initialStock = Collections.unmodifiableMap(filtered);
        }
        this.stockKeys = keys;
        this.stockKeysByItem = byItem;
        this.stockKeysByItemDamage = byItemDamage;
    }

    /**
     * One pass over the recipes. The first pass looks for the cheapest way that lacks nothing and
     * answers null when there is none. Only then the second pass, {@link #collecting}, finds out
     * what the player has to get.
     */
    private CraftPlan search(ItemKey targetKey, long amount) {
        memo.clear();
        visited = 0L;
        fluidNodes = 0L;
        toolAttempts = 0L;
        worked = 0L;
        betterWork = 0L;
        visitLimit = MAX_VISITED_NODES;
        tagBlockReason = null;
        State state = new State();
        try {
            long need = amount;
            long taken = consumeFromPool(state, targetKey, need);
            if (taken > 0L) {
                addMap(state.deliveredForWrite(), targetKey, taken);
                need -= taken;
            }
            if (need > 0L) {
                Outcome outcome = ensureAvailable(state, targetKey, need, 0);
                if (!outcome.isSuccess() && outcome.failure.problem == null && !collecting) {
                    return null;
                }
                if (!outcome.isSuccess()) {
                    PlanProblem problem = outcome.failure.problem == null ? PlanProblem.RECIPE_LOOP
                        : outcome.failure.problem;
                    return impossible(
                        targetKey,
                        amount,
                        problem,
                        outcome.failure.message,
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
                addMap(state.deliveredForWrite(), targetKey, received);
            }
            boolean possible = !state.hasMissing();
            for (ActiveTool tool : state.activeTools) {
                ItemKey wornKey = ItemKey.of(tool.state);
                if (wornKey != null) {
                    addProduced(state, wornKey, 1L);
                    ToolCounter counter = toolCounter(state, tool.kind);
                    counter.toolsReturned = Math.addExact(counter.toolsReturned, 1L);
                    ToolDetailState detail = toolDetail(state, tool.state, tool.kind);
                    if (detail != null) {
                        detail.returned = Math.addExact(detail.returned, 1L);
                    }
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
            List<CraftStep> compacted = compactSteps(state.steps, state);
            PlanProblem problem = PlanProblem.NONE;
            String problemMessage = null;
            if (!possible && tagBlockReason != null) {
                problem = PlanProblem.TAG_RULE;
                problemMessage = tagBlockReason;
            }
            return new CraftPlan(
                targetKey,
                null,
                amount,
                possible,
                problem,
                problemMessage,
                compacted,
                itemsTaken,
                itemsLeft,
                fluidUsed,
                positiveFluids(state.fluidProduced),
                positiveItems(state.missingItems),
                positiveFluids(state.missingFluids),
                tools,
                toolDetails(state, compacted),
                materialCost(state));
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
        if (amount > EXACT_MAX_AMOUNT || normal != null && normal.getProblem() != PlanProblem.NONE) {
            return null;
        }
        if (normal != null && (normal.getSteps()
            .isEmpty()
            || !normal.getTools()
                .isEmpty()
            || !normal.getFluidUsed()
                .isEmpty())) {
            return null;
        }
        for (CraftStep normalStep : normal == null ? Collections.<CraftStep>emptyList() : normal.getSteps()) {
            CraftRecipe normalRecipe = normalStep.getRecipe();
            if (normalRecipe == null || !normalRecipe.getChanceOutputs()
                .isEmpty()
                || !normalRecipe.getChanceFluidOutputs()
                    .isEmpty()
                || !normalRecipe.leftoversView()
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
                    || recipe.hasFluidInputs()
                    || recipe.hasFluidOutputs()
                    || recipe.hasChanceOutputs()
                    || recipe.hasChanceFluidOutputs()
                    || !recipe.leftoversView()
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
        if (normal == null) {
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
        return recipe != null && recipe.isMachineRecipe()
            && recipe.isCircuitFree()
            && recipe.getMachineType() != null
            && freeCircuitMachineTypes.contains(recipe.getMachineType())
            && recipe.getCircuit() != null;
    }

    /** True when a machine recipe still requires a real circuit item after the free ghost slot. */
    private boolean needsCircuitTool(CraftRecipe recipe) {
        return recipe != null && recipe.isMachineRecipe() && recipe.getCircuit() != null && !isFreeCircuit(recipe);
    }

    /** True when a machine recipe has a tool other than the free ghost circuit itself. */
    private boolean hasRequiredTools(CraftRecipe recipe) {
        if (recipe == null || !recipe.hasTools()) {
            return false;
        }
        boolean freeCircuit = isFreeCircuit(recipe);
        ItemStack circuit = freeCircuit ? recipe.getCircuit() : null;
        for (Ingredient tool : recipe.getTools()) {
            if (freeCircuit && circuit != null && tool.matches(circuit)) {
                continue;
            }
            return true;
        }
        return false;
    }

    /**
     * An item or tool that cannot be had. The search for a possible way gives up here; when missing
     * things are collected the plan goes on as if the player had brought it.
     */
    private Outcome lacking(State state, ItemKey key, long missing, ItemKey usable, long usableAmount) {
        if (!collecting) {
            return Outcome.failure(Failure.lacking());
        }
        State next = state.copy();
        addMissingItem(next, key, missing);
        if (usable != null) {
            addProduced(next, usable, usableAmount);
        }
        return Outcome.success(next, new Contribution());
    }

    /** Tries a way without anything missing first, even while missing things are collected. */
    private Outcome tryPossible(Supplier<Outcome> way) {
        long before = visited;
        long limit = visitLimit;
        boolean any = anyWay;
        collecting = false;
        // Nothing gets built from a plan with missing things, so the first way will do for a part of it.
        anyWay = true;
        visitLimit = Math.min(limit, visited + PART_VISITED_NODES);
        try {
            return way.get();
        } finally {
            collecting = true;
            anyWay = any;
            visitLimit = limit;
            // A part that was given up must not use up the search for the others.
            visited = Math.min(visited, before + PART_VISITED_NODES);
        }
    }

    private Outcome ensureAvailable(State state, ItemKey key, long needed, int depth) {
        checkCancelled();
        if (searchBudgetHit) {
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        if (needed <= 0L) {
            return Outcome.success(state, new Contribution());
        }
        if (depth > MAX_DEPTH) {
            return Outcome.failure(Failure.limit(PlanProblem.DEPTH_LIMIT));
        }
        long available = available(state, key);
        if (available >= needed) {
            return Outcome.success(state, new Contribution());
        }
        if (++searchWork > searchWorkLimit) {
            searchBudgetHit = true;
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        if (++visited > visitLimit || ++worked > MAX_WORKED_NODES) {
            return collecting ? lacking(state, key, needed - available, key, needed - available)
                : Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        if (state.path.contains(key)) {
            pathHits++;
            return Outcome.failure(Failure.cycle(key));
        }
        long shortage = needed - available;
        if (!collecting && !state.hasFullStock()
            && state.extras.isEmpty()
            && !possibleAlone(state, key, shortage, depth)) {
            return Outcome.failure(Failure.lacking());
        }
        if (!collecting && depth > 0
            && materialCost(state) + reachable.cost(key) * (double) shortage > ceiling + COST_MARGIN) {
            return Outcome.failure(Failure.lacking());
        }
        if (collecting && depth > 0 && missingKind(key) == MissingKind.RAW) {
            return lacking(state, key, shortage, key, shortage);
        }
        MemoKey memoKey = null;
        if (!collecting && memoEligible(state)) {
            memoKey = new MemoKey(key, shortage, depth);
            CachedOutcome cached = memo.get(memoKey);
            if (cached != null) {
                State next = state.copy();
                cached.apply(next);
                return Outcome.success(next, new Contribution());
            }
        }
        long basePathHits = pathHits;
        double baseMaterialCost = materialCost(state);
        State bestState = null;
        Quality bestQuality = null;
        boolean sawLimit = false;
        long bestHits = 0L;
        double cheapestCycle = Double.POSITIVE_INFINITY;
        PlanProblem limitProblem = null;
        String limitMessage = null;
        ItemKey ancestorCycle = null;
        int tried = 0;
        List<CraftRecipe> ways = collecting ? recipesByGap(key, shortage) : orderedRecipesFor(key);
        for (CraftRecipe recipe : detoursLast(key, ways, state)) {
            checkCancelled();
            if (recipe == null) {
                // Behind this mark are the ways that look like taking something apart.
                if (bestState != null) {
                    break;
                }
                continue;
            }
            if (fluidPlanning && recipe.hasFluidInputs()) {
                ItemStack made = recipe.outputView();
                if (made != null && templateInfo(made).kind != null) {
                    // Hand tools are cheaper from their own material; a fluid-made hand tool
                    // leads into tool/mold cycles that are never needed for the order.
                    continue;
                }
            }
            if (collecting) {
                ItemKey ancestor = turnsBack(recipe, key, state);
                if (ancestor != null) {
                    if (!ancestor.equals(key)) {
                        ancestorCycle = ancestor;
                    }
                    continue;
                }
                if (tried >= COLLECT_RECIPES) {
                    break;
                }
                tried++;
            }
            long selfPerRun = recipe.isSelfConsuming() ? recipe.selfConsumedPerRun() : 0L;
            long netGain = (long) recipe.getOutputCount() - selfPerRun;
            if (selfPerRun > 0L && netGain <= 0L) {
                continue; // rule 7: a recipe with no net gain is never used
            }
            if (state.steps.size() >= MAX_STEPS) {
                sawLimit = true;
                if (limitProblem == null) {
                    limitProblem = PlanProblem.STEP_LIMIT;
                    limitMessage = null;
                }
                break;
            }
            long branchVisited = visited;
            try {
                long times = ceilDiv(shortage, netGain);
                double leastCost = collecting ? 0.0D
                    : baseMaterialCost + recipeLowerBoundPerRun(recipe, state) * (double) times;
                if (bestQuality != null && leastCost > bestQuality.materialCost + COST_MARGIN) {
                    continue;
                }
                if (bestQuality != null && betterWork > MAX_BETTER_NODES
                    && !isDirect(recipe, state, times)
                    && leastCost >= bestQuality.materialCost * 0.9D) {
                    // Nuggets, blocks and dusts of what is there give endless ways that cost about the same.
                    continue;
                }
                ItemKey blocker = collecting ? null : blockedByPath(recipe, state);
                if (blocker != null) {
                    pathHits++;
                    cheapestCycle = Math.min(cheapestCycle, leastCost);
                    if (ancestorCycle == null) {
                        ancestorCycle = blocker;
                    }
                    continue;
                }
                long workBefore = worked;
                boolean wasComparing = comparing;
                comparing |= bestQuality != null;
                long hitsBefore = pathHits;
                double limit = bestQuality == null || recipe.hasChanceOutputs() || recipe.hasChanceFluidOutputs()
                    ? Double.POSITIVE_INFINITY
                    : bestQuality.materialCost;
                double outerCeiling = ceiling;
                ceiling = Math.min(ceiling, limit);
                long attemptVisited = visited;
                long attemptWorked = worked;
                long attemptLimit = visitLimit;
                long attemptCap = attemptLimit;
                boolean capped = false;
                if (!collecting && depth > 0) {
                    long cap = fluidPlanning && depth >= 3 ? RECIPE_ATTEMPT_VISITED : PART_VISITED_NODES;
                    attemptCap = Math.min(attemptLimit, attemptVisited + cap);
                    capped = attemptCap < attemptLimit;
                    visitLimit = attemptCap;
                }
                Outcome made;
                try {
                    made = runRecipe(state, key, recipe, times, netGain, selfPerRun, depth);
                } finally {
                    ceiling = outerCeiling;
                    visitLimit = attemptLimit;
                }
                if (capped && !made.isSuccess()) {
                    // This recipe led into a dead fluid/tool chain; keep the rest of the search.
                    visited = Math.min(visited, attemptVisited);
                    worked = Math.min(worked, attemptWorked + 8L);
                    if (made.failure.problem != null) {
                        sawLimit = true;
                        if (limitProblem == null) {
                            limitProblem = made.failure.problem;
                            limitMessage = made.failure.message;
                        }
                        made = Outcome.failure(Failure.lacking());
                    }
                }
                if (comparing && !wasComparing) {
                    betterWork += worked - workBefore;
                }
                comparing = wasComparing;
                if (made.isSuccess()) {
                    Quality quality = quality(made.state).withRank(rankWithFlow(recipe, rules.recipeRank(key, recipe)));
                    if (bestQuality == null || quality.betterThan(bestQuality)) {
                        bestState = made.state;
                        bestQuality = quality;
                        bestHits = pathHits - hitsBefore;
                    }
                    if (collecting || anyWay) {
                        break;
                    }
                } else if (made.failure.problem != null) {
                    sawLimit = true;
                    if (limitProblem == null) {
                        limitProblem = made.failure.problem;
                        limitMessage = made.failure.message;
                    }
                } else if (made.failure.cycle) {
                    cheapestCycle = Math.min(cheapestCycle, leastCost);
                    ItemKey repeated = made.failure.repeatedKey;
                    if (ancestorCycle == null && repeated != null && state.path.contains(repeated)) {
                        ancestorCycle = repeated;
                    }
                }
            } catch (ArithmeticException e) {
                sawLimit = true;
                if (limitProblem == null) {
                    limitProblem = PlanProblem.ARITHMETIC_OVERFLOW;
                    limitMessage = null;
                }
            }
            if (visited > visitLimit) {
                visited = branchVisited;
            }
        }
        if (searchBudgetHit) {
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        if (bestState != null) {
            // What is being made further up only matters if another recipe might have won without it.
            pathHits = basePathHits + bestHits + (cheapestCycle < bestQuality.materialCost ? 1L : 0L);
            if (memoKey != null && bestState.takenTotal == state.takenTotal
                && bestState.stockSeen == state.stockSeen
                && bestState.fluidTouches == state.fluidTouches
                && pathHits == basePathHits
                && bestState.activeTools.isEmpty()
                && bestState.toolCounters.isEmpty()
                && bestState.fluidConsumed.isEmpty()
                && bestState.delivered.isEmpty()) {
                memo.put(memoKey, CachedOutcome.of(state, bestState));
            }
            return Outcome.success(bestState, new Contribution());
        }
        if (sawLimit && !(collecting && limitProblem == PlanProblem.VISITED_LIMIT)) {
            return Outcome.failure(Failure.of(limitProblem, limitMessage));
        }
        if (ancestorCycle != null) {
            // Only a way that does not lead through the ancestor can help, so the ancestor decides.
            return Outcome.failure(Failure.cycle(ancestorCycle));
        }
        return lacking(state, key, shortage, key, shortage);
    }

    /**
     * False when not even the untouched stock gives this much of the item. What the plan has already
     * taken can only make it harder; just the by-products of its steps could help, so this is not
     * asked when there are any. Every item is looked into once, which keeps the search from failing
     * at the same thing again below every tool and every recipe that needs it.
     */
    private boolean possibleAlone(State state, ItemKey key, long amount, int depth) {
        long[] known = aloneCache.get(key);
        if (known == null) {
            // The largest amount that worked and the smallest that did not.
            known = new long[] { 0L, Long.MAX_VALUE };
            aloneCache.put(key, known);
        }
        if (amount <= known[0]) {
            return true;
        }
        if (amount >= known[1]) {
            return false;
        }
        Set<ItemKey> path = new HashSet<ItemKey>(state.path);
        path.add(key);
        Set<Set<ItemKey>> failed = aloneFailures.get(key);
        if (failed != null && failed.contains(path)) {
            pathHits++;
            return false;
        }
        State alone = new State();
        alone.path.addAll(state.path);
        long hits = pathHits;
        double limit = ceiling;
        boolean any = anyWay;
        ceiling = Double.POSITIVE_INFINITY;
        anyWay = true;
        Outcome outcome;
        try {
            outcome = ensureAvailable(alone, key, amount, depth);
        } finally {
            ceiling = limit;
            anyWay = any;
        }
        if (outcome.isSuccess() || outcome.failure.problem != null) {
            pathHits = hits;
            known[0] = Math.max(known[0], amount);
            return true;
        }
        if (pathHits == hits) {
            known[1] = Math.min(known[1], amount);
        } else {
            // Only impossible while the items further up are being made.
            if (failed == null) {
                failed = new HashSet<Set<ItemKey>>();
                aloneFailures.put(key, failed);
            }
            failed.add(path);
        }
        return false;
    }

    /** Runs one recipe on a copy of the state, with everything it needs supplied before. */
    private Outcome runRecipe(State state, ItemKey key, CraftRecipe recipe, long times, long netGain, long selfPerRun,
        int depth) {
        State trial = state.copy();
        trial.pathForWrite()
            .add(key);
        if (selfPerRun > 0L && available(trial, key) + seedStockCount(key) < selfPerRun) {
            // The recipe multiplies its own output and needs the first pieces from somewhere.
            Outcome seed = lacking(trial, key, selfPerRun, null, 0L);
            if (!seed.isSuccess()) {
                return seed;
            }
            trial = seed.state;
        }
        List<Ingredient> recipeTools = keptTools(recipe);
        for (int ti = 0; ti < recipeTools.size(); ti++) {
            Ingredient tool = recipeTools.get(ti);
            if (toolAvailableForChoice(trial, tool)) {
                continue;
            }
            Outcome supplied = supplyMachineTool(trial, tool, depth + 1);
            if (!supplied.isSuccess()) {
                return supplied;
            }
            trial = supplied.state;
        }
        Contribution contribution = new Contribution();
        List<IngredientGroup> groups = ingredientGroups(recipe, selfPerRun);
        for (int gi = 0; gi < groups.size(); gi++) {
            IngredientGroup group = groups.get(gi);
            long uses = Math.multiplyExact(times, (long) group.count);
            Outcome supplied = supplyIngredient(trial, group.ingredient, uses, depth + 1, !recipe.isMachineRecipe());
            if (!supplied.isSuccess()) {
                return supplied;
            }
            trial = supplied.state;
            contribution.merge(supplied.contribution);
            if (!collecting && materialCost(trial) > ceiling) {
                return Outcome.failure(Failure.lacking());
            }
        }
        for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
            .entrySet()) {
            long need = Math.multiplyExact(
                fluid.getValue()
                    .longValue(),
                times);
            Outcome suppliedFluid = ensureFluidAvailable(trial, fluid.getKey(), need, depth + 1);
            if (!suppliedFluid.isSuccess()) {
                return suppliedFluid;
            }
            trial = suppliedFluid.state;
            long used = consumeFluidAny(trial, fluid.getKey(), need, contribution);
            if (used < need) {
                if (!collecting) {
                    return Outcome.failure(Failure.lacking());
                }
                addMissingFluid(trial, fluid.getKey(), need - used);
            }
            if (!collecting && materialCost(trial) > ceiling) {
                return Outcome.failure(Failure.lacking());
            }
        }
        addProduced(trial, key, Math.multiplyExact(times, netGain));
        addGuaranteedFluidOutputs(trial, recipe, times, null);
        addRecipeReturns(trial, recipe, times);
        if (recipe.isMachineRecipe()) {
            PlanEnvironment.MachineTiming timing = machineTiming(recipe);
            trial.timeTicks += timing.getTicksPerRun() * (double) times;
            trial.energyEu += timing.getEnergyPerRun() * (double) times;
            trial.timeUnknown |= recipe.getDurationTicks() <= 0;
        } else {
            trial.timeTicks += environment.tableTicks(times);
        }
        trial.stepsForWrite()
            .add(new CraftStep(recipe, times, contribution.items(), contribution.fluids(), contribution.tools()));
        trial.crafts = Math.addExact(trial.crafts, times);
        trial.pathForWrite()
            .remove(key);
        return Outcome.success(trial, contribution);
    }

    /**
     * True when a recipe takes an item that is more processed than its output and cannot be had
     * right now. Turning a crafted machine or a plate back into its ingot would only lead into the
     * circle of making it again; a recorded stock item may still be taken apart.
     */
    /**
     * Ways whose ingredients are further from the stock than their product are only tried when no other way works. They
     * must not be left out: with one stick stored a stick is nearer than any plank, and yet the second one comes from
     * planks. A null stands between both groups.
     */
    private List<CraftRecipe> detoursLast(ItemKey key, List<CraftRecipe> ways, State state) {
        if (collecting && countOf(initialStock, key) > 0L) {
            return ways;
        }
        List<CraftRecipe> near = null;
        List<CraftRecipe> detours = null;
        for (int i = 0; i < ways.size(); i++) {
            CraftRecipe recipe = ways.get(i);
            if (disassemblyRecipe(recipe, state)) {
                if (detours == null) {
                    detours = new ArrayList<CraftRecipe>(4);
                    near = new ArrayList<CraftRecipe>(ways.subList(0, i));
                }
                detours.add(recipe);
            } else if (near != null) {
                near.add(recipe);
            }
        }
        if (detours == null) {
            return ways;
        }
        near.add(null);
        near.addAll(detours);
        return near;
    }

    private boolean disassemblyRecipe(CraftRecipe recipe, State state) {
        if (reachable == null) {
            return false;
        }
        ItemKey output = recipe.getOutputKey();
        if (output == null) {
            return false;
        }
        int outDepth = reachable.depth(output);
        if (outDepth == Integer.MAX_VALUE) {
            return false;
        }
        List<Ingredient> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size(); i++) {
            Ingredient ingredient = ingredients.get(i);
            if (ingredientHasToolSlot(ingredient)) {
                continue;
            }
            List<ItemStack> accepted = ingredient.accepted();
            int best = Integer.MAX_VALUE;
            for (int a = 0; a < accepted.size(); a++) {
                ItemStack stack = accepted.get(a);
                int depth = reachable.depth(stack);
                if (depth < best) {
                    best = depth;
                }
            }
            if (best == Integer.MAX_VALUE || best <= outDepth) {
                continue;
            }
            boolean available = false;
            for (int a = 0; a < accepted.size(); a++) {
                ItemKey key = ItemKey.of(accepted.get(a));
                if (key != null && available(state, key) > 0L) {
                    available = true;
                    break;
                }
            }
            if (!available) {
                return true;
            }
        }
        return false;
    }

    /** True when everything the recipe uses up is already there. */
    private boolean isDirect(CraftRecipe recipe, State state, long times) {
        List<Ingredient> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size(); i++) {
            Ingredient ingredient = ingredients.get(i);
            boolean there = ingredientHasToolSlot(ingredient);
            List<ItemStack> acceptedList = ingredient.accepted();
            for (int a = 0; a < acceptedList.size(); a++) {
                there |= available(state, ItemKey.of(acceptedList.get(a))) >= times;
            }
            if (!there) {
                return false;
            }
        }
        return true;
    }

    /** The tools a machine keeps for this recipe, without the circuit it can select for free. */
    private List<Ingredient> keptTools(CraftRecipe recipe) {
        List<Ingredient> cached = keptToolsCache.get(recipe);
        if (cached != null) {
            return cached;
        }
        boolean freeCircuit = isFreeCircuit(recipe);
        ItemStack circuit = recipe.getCircuit();
        List<Ingredient> result;
        if (!recipe.hasTools() && (circuit == null || freeCircuit)) {
            result = Collections.emptyList();
        } else {
            result = new ArrayList<Ingredient>(4);
            List<Ingredient> tools = recipe.rawTools();
            for (int ti = 0; ti < tools.size(); ti++) {
                Ingredient tool = tools.get(ti);
                if (!freeCircuit || !tool.matches(circuit)) {
                    result.add(tool);
                }
            }
            if (needsCircuitTool(recipe)) {
                result.add(Ingredient.of(circuit));
            }
            result = Collections.unmodifiableList(result);
        }
        keptToolsCache.put(recipe, result);
        return result;
    }

    /** Ingredient slots merged by equal template, cached per recipe. */
    private List<IngredientGroup> ingredientGroups(CraftRecipe recipe, long selfPerRun) {
        List<IngredientGroup> cached = ingredientGroupsCache.get(recipe);
        if (cached != null) {
            return cached;
        }
        List<IngredientGroup> groups = new ArrayList<IngredientGroup>(4);
        Map<Integer, List<IngredientGroup>> buckets = null;
        List<Ingredient> ingredients = recipe.rawIngredients();
        for (int ii = 0; ii < ingredients.size(); ii++) {
            Ingredient ingredient = ingredients.get(ii);
            if (selfPerRun > 0L && recipe.getOutputKey() != null && ingredient.takesOnly(recipe.getOutputKey())) {
                continue;
            }
            IngredientGroup group = null;
            if (groups.size() <= 8) {
                for (int gi = 0; gi < groups.size(); gi++) {
                    IngredientGroup existing = groups.get(gi);
                    if (sameIngredient(existing.ingredient, ingredient)) {
                        group = existing;
                        break;
                    }
                }
            } else {
                if (buckets == null) {
                    buckets = new HashMap<Integer, List<IngredientGroup>>();
                    for (int gi = 0; gi < groups.size(); gi++) {
                        addIngredientBucket(buckets, groups.get(gi));
                    }
                }
                int hash = ingredientHash(ingredient);
                List<IngredientGroup> bucket = buckets.get(Integer.valueOf(hash));
                if (bucket != null) {
                    for (int bi = 0; bi < bucket.size(); bi++) {
                        IngredientGroup existing = bucket.get(bi);
                        if (sameIngredient(existing.ingredient, ingredient)) {
                            group = existing;
                            break;
                        }
                    }
                }
            }
            if (group == null) {
                group = new IngredientGroup(ingredient);
                groups.add(group);
                if (buckets != null) {
                    addIngredientBucket(buckets, group);
                }
            }
            group.count++;
        }
        List<IngredientGroup> frozen = Collections.unmodifiableList(groups);
        ingredientGroupsCache.put(recipe, frozen);
        return frozen;
    }

    private PlanEnvironment.MachineTiming machineTiming(CraftRecipe recipe) {
        return environment.machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick());
    }

    private static void addIngredientBucket(Map<Integer, List<IngredientGroup>> buckets, IngredientGroup group) {
        Integer hash = Integer.valueOf(ingredientHash(group.ingredient));
        List<IngredientGroup> bucket = buckets.get(hash);
        if (bucket == null) {
            bucket = new ArrayList<IngredientGroup>(2);
            buckets.put(hash, bucket);
        }
        bucket.add(group);
    }

    private static int ingredientHash(Ingredient ingredient) {
        int hash = 1;
        List<ItemStack> acceptedList = ingredient.accepted();
        for (int i = 0; i < acceptedList.size(); i++) {
            ItemStack stack = acceptedList.get(i);
            hash = 31 * hash + stack.getItem()
                .hashCode();
            hash = 31 * hash + stack.getItemDamage();
            hash = 31 * hash + (stack.stackTagCompound == null ? 0 : stack.stackTagCompound.hashCode());
        }
        return hash;
    }

    private static boolean sameIngredient(Ingredient first, Ingredient second) {
        if (first == second) {
            return true;
        }
        List<ItemStack> left = first.accepted();
        List<ItemStack> right = second.accepted();
        if (left.size() != right.size()) {
            return false;
        }
        for (int i = 0; i < left.size(); i++) {
            if (!ToolLogic.sameStack(left.get(i), right.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static final class IngredientGroup {

        final Ingredient ingredient;
        int count;

        IngredientGroup(Ingredient ingredient) {
            this.ingredient = ingredient;
        }
    }

    /** True when the recipe gives this very item, gives more of it than it takes, and has a machine. */
    private boolean canRun(CraftRecipe recipe, ItemKey output) {
        if (recipe == null || !output.equals(recipe.getOutputKey())) {
            return false;
        }
        long self = recipe.selfConsumedPerRun();
        if (self > 0L && (long) recipe.getOutputCount() <= self) {
            return false;
        }
        if (!recipe.isMachineRecipe()) {
            return true;
        }
        return machineTiming(recipe) != null;
    }

    /**
     * The item that a recipe would only turn into itself again, or null. When the thing being made
     * could go into a slot of the recipe itself, asking the player for another item for that slot is
     * no help: a circuit is not made from a programmed circuit that is made from any other circuit.
     */
    private ItemKey turnsBack(CraftRecipe recipe, ItemKey key, State state) {
        if (recipe.selfConsumedPerRun() > 0L) {
            return null;
        }
        for (Ingredient ingredient : recipe.getIngredients()) {
            ItemKey ancestor = null;
            boolean otherWay = false;
            for (ItemStack accepted : ingredient.accepted()) {
                ItemKey acceptedKey = ItemKey.of(accepted);
                if (acceptedKey.equals(key) || state.path.contains(acceptedKey)) {
                    ancestor = acceptedKey;
                } else {
                    otherWay |= reachable.containsTemplate(accepted);
                }
            }
            if (ancestor != null && !otherWay) {
                return ancestor;
            }
        }
        return null;
    }

    /** The recipes this network can run, that lacks least first. */
    private List<CraftRecipe> recipesByGap(ItemKey key, long amount) {
        Map<Long, List<CraftRecipe>> byAmount = gapRecipeCache.get(key);
        Long amountKey = Long.valueOf(amount);
        if (byAmount != null) {
            List<CraftRecipe> cached = byAmount.get(amountKey);
            if (cached != null) {
                return cached;
            }
        } else {
            byAmount = new HashMap<Long, List<CraftRecipe>>(4);
            gapRecipeCache.put(key, byAmount);
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        final Map<CraftRecipe, Double> gaps = new IdentityHashMap<CraftRecipe, Double>();
        for (CraftRecipe recipe : recipesForChoice(key)) {
            if (canRun(recipe, key)) {
                result.add(recipe);
                long gain = recipe.getOutputCount() - recipe.selfConsumedPerRun();
                gaps.put(recipe, Double.valueOf(gap(recipe) * (double) ceilDiv(amount, gain)));
            }
        }
        Collections.sort(result, (first, second) -> {
            int firstRank = rankWithFlow(first, rules.recipeRank(key, first));
            int secondRank = rankWithFlow(second, rules.recipeRank(key, second));
            if (firstRank != secondRank) {
                return Integer.compare(firstRank, secondRank);
            }
            int order = Double.compare(
                gaps.get(first)
                    .doubleValue(),
                gaps.get(second)
                    .doubleValue());
            return order != 0 ? order : recipeSignature(first).compareTo(recipeSignature(second));
        });
        result = Collections.unmodifiableList(result);
        byAmount.put(amountKey, result);
        return result;
    }

    /** Weight of everything missing for one run; see {@link MissingKind}. */
    private double gap(CraftRecipe recipe) {
        Double cached = recipeGapCache.get(recipe);
        if (cached != null) {
            return cached.doubleValue();
        }
        double sum = 0.0D;
        List<Ingredient> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size(); i++) {
            sum += gap(ingredients.get(i));
        }
        for (Ingredient tool : keptTools(recipe)) {
            sum += gap(tool);
        }
        for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
            .entrySet()) {
            sum += reachable.gap(fluid.getKey(), source, cancelled) * fluid.getValue()
                .doubleValue();
        }
        recipeGapCache.put(recipe, Double.valueOf(sum));
        return sum;
    }

    private double gap(Ingredient ingredient) {
        Double cached = ingredientGapCache.get(ingredient);
        if (cached != null) {
            return cached.doubleValue();
        }
        double least = Double.POSITIVE_INFINITY;
        List<ItemStack> accepted = ingredient.accepted();
        for (int i = 0; i < accepted.size(); i++) {
            least = Math.min(least, gap(accepted.get(i)));
        }
        ingredientGapCache.put(ingredient, Double.valueOf(least));
        return least;
    }

    private double gap(ItemStack template) {
        Double identityCached = gapIdentityCache.get(template);
        if (identityCached != null) {
            return identityCached.doubleValue();
        }
        ItemKey lookup = ItemKey.lookup(template);
        Double cached = lookup == null ? null : templateGapCache.get(lookup);
        if (cached != null) {
            return cached.doubleValue();
        }
        double least = reachable.gap(template, source, cancelled);
        FluidContainerInfo fluid = templateInfo(template).fluidInfo;
        if (fluid != null && fluidOption != FluidOption.CONTAINER_ONLY) {
            double asFluid = reachable.gap(fluid.getFluid(), source, cancelled) * (double) fluid.getAmount();
            if (!fluid.recipeReturnsEmpty() && fluid.getEmptyContainer() != null) {
                asFluid += reachable.gap(fluid.getEmptyContainer(), source, cancelled);
            }
            least = Math.min(least, asFluid);
        }
        if (lookup != null) {
            templateGapCache.put(lookup, Double.valueOf(least));
        }
        gapIdentityCache.put(template, Double.valueOf(least));
        return least;
    }

    /** The accepted item that can be had with the least that is missing; not one already being made. */
    private ItemStack leastGap(State state, List<ItemStack> templates) {
        ItemStack best = null;
        double least = Double.POSITIVE_INFINITY;
        List<ItemKey> networkPreferred = networkPreferredMaterials(templates);
        List<ItemStack> ordered = orderByPreference(templates, networkPreferred);
        for (int i = 0; i < ordered.size(); i++) {
            ItemStack template = ordered.get(i);
            ItemKey lookup = ItemKey.lookup(template);
            double gap = lookup != null && state.path.contains(lookup) ? Double.MAX_VALUE : gap(template);
            if (best == null || gap < least) {
                best = template;
                least = gap;
            }
        }
        return best;
    }

    /** Supplies one kept machine tool, trying every concrete tool variant/craft recipe. */
    private Outcome supplyMachineTool(State base, Ingredient tool, int depth) {
        checkCancelled();
        touchedTool = true;
        if (toolsProvided) {
            return Outcome.success(base.copy(), new Contribution());
        }
        if (collecting) {
            Outcome possible = tryPossible(() -> supplyMachineTool(base, tool, depth));
            if (possible.isSuccess()) {
                return possible;
            }
        }
        RecipeChoices.IngredientChoice fixedTool = fixedIngredientChoice(tool);
        List<ItemStack> acceptedTemplates = tool.accepted();
        if (fixedTool != null && fixedTool.isItem()) {
            if (!ingredientAccepts(tool, fixedTool.getItem())) {
                return lacking(base, fixedTool.getItem(), 1L, null, 0L);
            }
            acceptedTemplates = Collections.singletonList(
                fixedTool.getItem()
                    .toStack(1));
        }
        if (collecting) {
            acceptedTemplates = Collections.singletonList(leastGap(base, acceptedTemplates));
        }
        List<ItemKey> candidates = new ArrayList<ItemKey>(4);
        for (int ai = 0; ai < acceptedTemplates.size(); ai++) {
            ItemStack accepted = acceptedTemplates.get(ai);
            checkCancelled();
            ItemKey direct = ItemKey.of(accepted);
            if (direct != null && !candidates.contains(direct)) {
                candidates.add(direct);
            }
            List<CraftRecipe> recipes = recipesMatchingChoice(accepted);
            if (recipes != null) {
                for (CraftRecipe recipe : recipes) {
                    if (recipe == null || recipe.getOutputCount() <= 0) {
                        continue;
                    }
                    ItemKey output = recipe.getOutputKey();
                    if (output != null && RecipeSource.patternMatches(accepted, output)
                        && !candidates.contains(output)) {
                        candidates.add(output);
                    }
                }
            }
        }
        if (candidates.isEmpty()) {
            return Outcome.failure(Failure.cycle());
        }
        Choice choice = new Choice();
        for (ItemKey candidate : candidates) {
            checkCancelled();
            long branchVisited = visited;
            State trial = base.copy();
            long beforeProduced = countOf(trial.produced, candidate);
            long beforeTaken = countOf(trial.taken, candidate);
            Outcome ensured;
            boolean outer = toolCrafting;
            toolCrafting = true;
            long beforeVisited = visited;
            long beforeWorked = worked;
            long beforeLimit = visitLimit;
            boolean capped = false;
            if (!collecting && beforeLimit > beforeVisited + TOOL_ATTEMPT_VISITED) {
                capped = true;
                visitLimit = Math.min(beforeLimit, beforeVisited + TOOL_ATTEMPT_VISITED);
            }
            try {
                ensured = ensureAvailable(trial, candidate, 1L, depth);
            } finally {
                toolCrafting = outer;
                visitLimit = beforeLimit;
            }
            if (!ensured.isSuccess() && capped) {
                visited = Math.min(visited, beforeVisited);
                worked = Math.min(worked, beforeWorked + 8L);
                if (ensured.failure.problem == PlanProblem.VISITED_LIMIT) {
                    ensured = Outcome.failure(Failure.lacking());
                }
            }
            if (!ensured.isSuccess()) {
                if (ensured.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                choice.consider(ensured);
                continue;
            }
            trial = ensured.state;
            long made = countOf(trial.produced, candidate) - beforeProduced;
            long taken = countOf(trial.taken, candidate) - beforeTaken;
            if (made > 0L || taken > 0L) {
                ItemStack toolStack = candidate.toStack(1);
                ToolDetailState detail = toolDetail(trial, toolStack, ToolLogic.describeKnown(toolStack));
                if (detail != null) {
                    if (made > 0L) {
                        detail.made = Math.addExact(detail.made, made);
                    }
                    if (taken > 0L) {
                        detail.taken = Math.addExact(detail.taken, taken);
                    }
                }
            }
            // A made tool keeps its whole material cost in rawCost; its use adds no wear.
            if (!trial.toolValues.containsKey(candidate)) {
                trial.toolValuesForWrite()
                    .put(candidate, Double.valueOf(0.0D));
            }
            choice.consider(Outcome.success(trial, new Contribution()));
            if (collecting || anyWay) {
                break;
            }
        }
        return choice.result();
    }

    private Outcome supplyIngredient(State state, Ingredient ingredient, long uses, int depth,
        boolean containerReturns) {
        checkCancelled();
        if (uses <= 0L) {
            return Outcome.success(state, new Contribution());
        }
        if (depth > MAX_DEPTH) {
            return Outcome.failure(Failure.limit(PlanProblem.DEPTH_LIMIT));
        }
        if (++visited > visitLimit && !collecting) {
            return Outcome.failure(Failure.limit(PlanProblem.VISITED_LIMIT));
        }
        RecipeChoices.IngredientChoice fixedIngredient = fixedIngredientChoice(ingredient);
        boolean fixedItem = fixedIngredient != null && fixedIngredient.isItem();
        if (collecting) {
            if (ingredientReachable(ingredient)) {
                Outcome possible = tryPossible(
                    () -> supplyIngredient(state, ingredient, uses, depth, containerReturns));
                if (possible.isSuccess()) {
                    return possible;
                }
            } else {
                // The possible way stops at the reachability check; keep its single visit.
                checkCancelled();
                visited++;
            }
        }
        List<ItemStack> templates = ingredient.accepted();
        if (fixedItem) {
            if (!ingredientAccepts(ingredient, fixedIngredient.getItem())) {
                return lacking(state, fixedIngredient.getItem(), uses, null, 0L);
            }
            templates = Collections.singletonList(
                fixedIngredient.getItem()
                    .toStack(1));
        }
        if (!collecting && !ingredientReachable(ingredient)) {
            return Outcome.failure(Failure.lacking());
        }
        ItemStack wanted = collecting ? leastGap(state, templates) : null;
        boolean wantedSpecial = collecting && wanted != null && templateInfo(wanted).isSpecial();
        LinkedHashMap<ToolKind, ToolGroup> toolGroups = null;
        List<FilledTemplate> filled = null;
        List<ItemStack> plainTemplates = null;
        boolean unresolvedTool = false;
        for (int ti = 0; ti < templates.size(); ti++) {
            ItemStack template = templates.get(ti);
            checkCancelled();
            TemplateInfo info = templateInfo(template);
            if (collecting && template != wanted && (info.isSpecial() || wantedSpecial)) {
                continue;
            }
            if (!collecting) {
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
                if (!containerReturns) {
                    // A machine consumes the filled cell/bucket item itself; it does not take
                    // the fluid straight from the network and does not return its container.
                    if (plainTemplates == null) {
                        plainTemplates = new ArrayList<ItemStack>(2);
                    }
                    plainTemplates.add(template);
                    continue;
                }
                if (filled == null) {
                    filled = new ArrayList<FilledTemplate>(2);
                }
                filled.add(new FilledTemplate(template, info.fluidInfo));
                if (fluidOption == FluidOption.CONTAINER_ONLY || fluidOption == FluidOption.AUTO && !collecting) {
                    if (plainTemplates == null) {
                        plainTemplates = new ArrayList<ItemStack>(2);
                    }
                    plainTemplates.add(template);
                }
                continue;
            }
            if (info.kind != null) {
                if (toolGroups == null) {
                    toolGroups = new LinkedHashMap<ToolKind, ToolGroup>(2);
                }
                ToolGroup group = toolGroup(toolGroups, info.kind);
                ItemKey key = ItemKey.of(template);
                addGroupTemplate(group, template, key);
                if (key != null) {
                    addGroupOption(group, key, template);
                }
                continue;
            }
            if (info.toolStack) {
                if (toolGroups == null) {
                    toolGroups = new LinkedHashMap<ToolKind, ToolGroup>(2);
                }
                if (discoverToolGroups(state, template, toolGroups)) {
                    continue;
                }
                // A container-callback placeholder with no holdable candidate: never treat it
                // as a one-use tool that breaks on every craft.
                unresolvedTool = true;
                continue;
            }
            if (plainTemplates == null) {
                plainTemplates = new ArrayList<ItemStack>(templates.size());
            }
            plainTemplates.add(template);
        }
        Choice choice = new Choice();
        boolean toolGroupSucceeded = false;
        if (toolGroups != null && !toolGroups.isEmpty()) {
            List<ToolGroup> orderedGroups = new ArrayList<ToolGroup>(toolGroups.values());
            Collections.sort(orderedGroups, (first, second) -> {
                boolean firstOne = first.kind.getMode() == ToolKind.WearMode.ONE_USE;
                boolean secondOne = second.kind.getMode() == ToolKind.WearMode.ONE_USE;
                return Boolean.compare(firstOne, secondOne);
            });
            for (int gi = 0; gi < orderedGroups.size(); gi++) {
                ToolGroup group = orderedGroups.get(gi);
                checkCancelled();
                if (group.kind.getMode() == ToolKind.WearMode.ONE_USE && choice.state != null) {
                    continue;
                }
                long branchVisited = visited;
                Outcome outcome = supplyToolKind(state, group, uses, depth);
                if (!outcome.isSuccess() && outcome.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                if (outcome.isSuccess()) {
                    toolGroupSucceeded = true;
                }
                choice.consider(outcome);
                if (anyWay && choice.state != null) {
                    break;
                }
            }
        }
        if (fluidOption != FluidOption.CONTAINER_ONLY && filled != null && !filled.isEmpty()) {
            for (int fi = 0; fi < filled.size(); fi++) {
                FilledTemplate filledTemplate = filled.get(fi);
                checkCancelled();
                long branchVisited = visited;
                Outcome outcome = supplyFilledTemplate(state, filledTemplate, uses, depth);
                if (!outcome.isSuccess() && outcome.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                choice.consider(outcome);
                if (anyWay && choice.state != null) {
                    break;
                }
            }
        }
        if (plainTemplates != null && !plainTemplates.isEmpty()
            && !(choice.state != null && toolGroupSucceeded)
            && !(collecting && choice.state != null)
            && !(anyWay && choice.state != null)) {
            choice.consider(supplyPlainItems(state, plainTemplates, uses, depth, containerReturns, false));
        }
        if (choice.state == null && unresolvedTool
            && (toolGroups == null || toolGroups.isEmpty())
            && (filled == null || filled.isEmpty())
            && (plainTemplates == null || plainTemplates.isEmpty())
            && !templates.isEmpty()) {
            ItemKey missingKey = ItemKey.of(templates.get(0));
            return lacking(state, missingKey, 1L, missingKey, 1L);
        }
        return choice.result();
    }

    private Outcome supplyPlainItems(State state, List<ItemStack> templates, long uses, int depth, boolean addRemainder,
        boolean strictNbt) {
        if (!collecting) {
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
        List<ItemKey> networkPreferred = networkPreferredMaterials(templates);
        List<ItemStack> orderedTemplates = orderByPreference(templates, networkPreferred);
        State work = state;
        boolean workCopied = false;
        Contribution contribution = new Contribution();
        long remaining = uses;
        // Where enchanted things are allowed they come after every plain one, no matter which template they fit.
        int kinds = orderedTemplates.size();
        for (int ti = 0; ti < (choices.usesEnchanted() ? kinds * 2 : kinds); ti++) {
            ItemStack template = orderedTemplates.get(ti % kinds);
            checkCancelled();
            if (remaining <= 0L) {
                break;
            }
            List<ItemKey> keys = matchingKeys(work, template, strictNbt);
            if (choices.usesEnchanted()) {
                final boolean enchantedTurn = ti >= kinds;
                keys.removeIf(key -> (key.hasTag() && ToolLogic.onlyEnchanted(key.getTag())) != enchantedTurn);
            }
            sortByPreference(keys, networkPreferred);
            for (int ki = 0; ki < keys.size(); ki++) {
                ItemKey key = keys.get(ki);
                if (remaining <= 0L) {
                    break;
                }
                if (isToolItem(key)) {
                    continue;
                }
                long available = available(work, key);
                if (available <= 0L) {
                    continue;
                }
                long take = Math.min(available, remaining);
                if (!workCopied) {
                    work = state.copy();
                    workCopied = true;
                }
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
            if (!workCopied) {
                work = state.copy();
            }
            return Outcome.success(work, contribution);
        }
        List<ItemKey> candidates = new ArrayList<ItemKey>(4);
        if (collecting) {
            orderedTemplates = Collections.singletonList(leastGap(work, orderedTemplates));
        }
        for (int ti = 0; ti < orderedTemplates.size(); ti++) {
            ItemStack template = orderedTemplates.get(ti);
            ItemStack pattern = template;
            if (pattern.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                pattern = new ItemStack(pattern.getItem(), 1, 0);
                pattern.stackTagCompound = template.stackTagCompound;
            }
            ItemKey key = ItemKey.of(pattern);
            if (key != null && !candidates.contains(key)) {
                candidates.add(key);
            }
            if (!collecting && template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                // "Planks of any kind" can be made of birch too when there is no oak.
                for (CraftRecipe recipe : recipesMatching(template)) {
                    ItemKey kind = recipe.getOutputKey();
                    if (candidates.size() < MAX_KINDS && kind != null
                        && reachable.contains(kind)
                        && !candidates.contains(kind)) {
                        candidates.add(kind);
                    }
                }
            }
        }
        if (!collecting && candidates.size() > 1 && preferred.isEmpty()) {
            Collections.sort(candidates, (first, second) -> {
                int byDepth = Integer.compare(reachable.depth(first), reachable.depth(second));
                if (byDepth != 0) {
                    return byDepth;
                }
                return Double.compare(reachable.cost(first), reachable.cost(second));
            });
        }
        State bestState = null;
        Contribution bestContribution = null;
        Quality bestQuality = null;
        boolean sawLimit = false;
        PlanProblem limitProblem = null;
        String limitMessage = null;
        Failure firstFailure = null;
        for (int ci = 0; ci < candidates.size(); ci++) {
            ItemKey candidate = candidates.get(ci);
            checkCancelled();
            if (bestQuality != null && !collecting
                && materialCost(work) + reachable.cost(candidate) * (double) remaining
                    > bestQuality.materialCost + COST_MARGIN) {
                continue;
            }
            long branchVisited = visited;
            State trial = work.copy();
            try {
                long beforeWorked = worked;
                long beforeLimit = visitLimit;
                boolean capped = false;
                if (!collecting && beforeLimit > branchVisited + TOOL_ATTEMPT_VISITED) {
                    capped = true;
                    visitLimit = Math.min(beforeLimit, branchVisited + TOOL_ATTEMPT_VISITED);
                }
                Outcome ensured;
                try {
                    ensured = ensureAvailable(trial, candidate, remaining, depth + 1);
                } finally {
                    visitLimit = beforeLimit;
                }
                if (!ensured.isSuccess() && capped) {
                    visited = Math.min(visited, branchVisited);
                    worked = Math.min(worked, beforeWorked + 8L);
                    if (ensured.failure.problem == PlanProblem.VISITED_LIMIT) {
                        ensured = Outcome.failure(Failure.lacking());
                    }
                }
                if (!ensured.isSuccess()) {
                    if (ensured.failure.problem != null) {
                        sawLimit = true;
                        if (limitProblem == null) {
                            limitProblem = ensured.failure.problem;
                            limitMessage = ensured.failure.message;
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
                int materialRank = networkPreferred.indexOf(candidate);
                Quality quality = quality(trial).withRank(materialRank < 0 ? Integer.MAX_VALUE : materialRank);
                if (bestQuality == null || quality.betterThan(bestQuality)) {
                    bestState = trial;
                    bestContribution = trialContribution;
                    bestQuality = quality;
                }
                if (anyWay) {
                    break;
                }
            } catch (ArithmeticException e) {
                sawLimit = true;
                if (limitProblem == null) {
                    limitProblem = PlanProblem.ARITHMETIC_OVERFLOW;
                    limitMessage = null;
                }
            }
        }
        if (bestState != null) {
            return Outcome.success(bestState, bestContribution);
        }
        if (!collecting && !sharing && remaining > 1L && candidates.size() > 1) {
            Outcome shared = supplyFromSeveral(work, contribution, candidates, remaining, depth, addRemainder);
            if (shared != null) {
                return shared;
            }
        }
        if (sawLimit) {
            return Outcome
                .failure(Failure.of(limitProblem == null ? PlanProblem.VISITED_LIMIT : limitProblem, limitMessage));
        }
        if (firstFailure != null) {
            return Outcome.failure(firstFailure);
        }
        return Outcome.failure(Failure.cycle());
    }

    /** True while one need is being shared out among several kinds; what lies below is not shared out again. */
    private boolean sharing;
    private static final int MAX_SHARED_KINDS = 8;

    /**
     * No single kind is enough: one oak log and one birch log still make the eight planks of a chest. Every kind gives
     * as much as it can. Null when even all together are not enough.
     */
    private Outcome supplyFromSeveral(State work, Contribution given, List<ItemKey> kinds, long needed, int depth,
        boolean addRemainder) {
        long visitedBefore = visited;
        long workedBefore = worked;
        long limitBefore = visitLimit;
        sharing = true;
        visitLimit = Math.min(limitBefore, visited + TOOL_ATTEMPT_VISITED);
        try {
            State state = work;
            Contribution contribution = new Contribution();
            contribution.merge(given);
            long left = needed;
            for (int i = 0; i < kinds.size() && i < MAX_SHARED_KINDS && left > 0L; i++) {
                ItemKey kind = kinds.get(i);
                State best = null;
                long most = 0L;
                long tooMuch = left + 1L;
                for (long wanted = 1L; wanted > most && wanted < tooMuch;) {
                    State trial = withMade(state, kind, wanted, depth);
                    if (trial == null) {
                        tooMuch = wanted;
                    } else {
                        best = trial;
                        most = wanted;
                    }
                    wanted = tooMuch > left ? Math.min(left, Math.max(most + 1L, most * 2L))
                        : most + (tooMuch - most) / 2L;
                }
                if (best == null) {
                    continue;
                }
                long got = takeFromPool(best, kind, most);
                if (got <= 0L) {
                    continue;
                }
                state = best;
                contribution.addItem(kind, got);
                if (addRemainder) {
                    addContainerRemainder(state, kind, got);
                }
                left -= got;
            }
            return left <= 0L ? Outcome.success(state, contribution) : null;
        } catch (ArithmeticException tooLarge) {
            return null;
        } finally {
            sharing = false;
            visitLimit = limitBefore;
            visited = Math.min(visited, visitedBefore);
            worked = Math.min(worked, workedBefore + 8L);
        }
    }

    private State withMade(State state, ItemKey kind, long amount, int depth) {
        Outcome made = ensureAvailable(state.copy(), kind, amount, depth + 1);
        return made.isSuccess() && available(made.state, kind) >= amount ? made.state : null;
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
        Contribution contribution = new Contribution();
        if (fluidOption == FluidOption.FLUID_ONLY) {
            State work = state.copy();
            long total = Math.multiplyExact(uses, perUse);
            long available = fluidAvailable(work, fluid);
            long actual = Math.min(available, total);
            if (actual > 0L) {
                contribution.addFluid(fluid, consumeFluid(work, fluid, actual));
            }
            long missing = total - actual;
            if (missing > 0L) {
                if (!collecting) {
                    return Outcome.failure(Failure.lacking());
                }
                addMissingFluid(work, fluid, missing);
            }
            return Outcome.success(work, contribution);
        }
        long available = fluidAvailable(state, fluid);
        long fluidUses = Math.min(uses, available / perUse);
        long fluidAmount = Math.multiplyExact(fluidUses, perUse);
        State work = state;
        if (fluidAmount > 0L) {
            work = state.copy();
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
        long maxFluidUses = Math.min(uses, availableFluid / perUse);
        if (maxFluidUses > 0L && info.getEmptyContainer() != null) {
            Contribution fluidContribution = new Contribution();
            Outcome emptyOutcome = supplyPlainItems(
                state,
                Collections.singletonList(info.getEmptyContainer()),
                maxFluidUses,
                depth,
                false,
                true);
            if (emptyOutcome.isSuccess()) {
                State fluidWork = emptyOutcome.state;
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
                Contribution mixedContribution = new Contribution();
                Outcome emptyOutcome = supplyPlainItems(
                    state,
                    Collections.singletonList(emptyTemplate),
                    stockEmptyUses,
                    depth,
                    false,
                    true);
                if (emptyOutcome.isSuccess()) {
                    State mixedWork = emptyOutcome.state;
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
        Outcome containerOutcome = supplyPlainItems(
            state,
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
        State work = state;
        Contribution contribution = new Contribution();
        ItemStack empty = info.getEmptyContainer();
        if (empty == null) {
            return lacking(work, ItemKey.of(filled.template), uses, null, 0L);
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
            if (!collecting) {
                return Outcome.failure(Failure.lacking());
            }
            addMissingFluid(work, fluid, missing);
        }
        return Outcome.success(work, contribution);
    }

    private Outcome supplyToolKind(State state, ToolGroup group, long uses, int depth) {
        touchedTool = true;
        if (toolsProvided) {
            ToolCounter counter = toolCounter(state, group.kind);
            counter.usesNeeded = Math.addExact(counter.usesNeeded, uses);
            Contribution contribution = new Contribution();
            contribution.addTool(group.kind, uses);
            return Outcome.success(state.copy(), contribution);
        }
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
                    addToolUses(work, active.state, kind, remaining);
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
                        addToolUses(work, active.state, kind, block);
                        addToolBroken(work, active.state, kind, 1L);
                        chargeToolWear(work, active.materialValue, active.maxUses, block, 1.0D);
                        markUsed(work, active.state);
                        work.activeTools.remove(active);
                        work.invalidateBeingMade();
                        counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
                        remaining -= block;
                        continue;
                    }
                    ToolWear.Advance advance = toolWear.advance(active.state, kind, block);
                    if (!advance.unknown && !advance.broken && advance.state != null) {
                        addToolUses(work, active.state, kind, block);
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
                addToolUses(work, active.state, kind, 1L);
                chargeToolWear(work, active.materialValue, active.maxUses, 1L, 1.0D);
                markUsed(work, active.state);
                ItemStack next = ToolLogic.useTool(active.state, kind);
                if (next == null) {
                    addToolBroken(work, active.state, kind, 1L);
                    counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
                    work.activeTools.remove(active);
                    work.invalidateBeingMade();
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
                    if (tagBlockReason != null) {
                        return Outcome.failure(Failure.of(PlanProblem.TAG_RULE, tagBlockReason));
                    }
                    return Outcome.failure(Failure.cycle());
                }
                remaining -= used;
                continue;
            }
            Outcome obtained = obtainTools(work, group, remaining, depth, counter);
            if (!obtained.isSuccess()) {
                if (tagBlockReason != null) {
                    return Outcome.failure(Failure.of(PlanProblem.TAG_RULE, tagBlockReason));
                }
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
                addGroupTemplate(group, template, null);
                addCachedOptions(group, cached);
                if (group.cachedKeys.isEmpty()) {
                    group.cachedKeys = cached.keys;
                }
            }
        }
    }

    /** A tool by item and damage; the material in its NBT does not matter for a recipe. */
    private ItemKey toolType(ItemKey key) {
        if (key == null || !key.hasTag()) {
            return key;
        }
        Map<Object, Object> bucket = graphBucket(GB_TOOL_TYPE, "toolTypes");
        Object cached = bucket.get(key);
        if (cached instanceof ItemKey) {
            return (ItemKey) cached;
        }
        ItemKey plain = ItemKey.of(new ItemStack(key.getItem(), 1, key.getDamage()));
        if (plain == null) {
            return key;
        }
        Object previous = bucket.putIfAbsent(key, plain);
        return previous instanceof ItemKey ? (ItemKey) previous : plain;
    }

    /** What can pay a slot of a recipe, by item and damage; null when any damage will do. */
    @SuppressWarnings("unchecked")
    private Set<ItemKey> slotTypes(Ingredient ingredient) {
        if (slotTypeCache.containsKey(ingredient)) {
            return slotTypeCache.get(ingredient);
        }
        Map<Object, Object> bucket = answerBucket(AB_SLOT_TYPES, "slotTypes");
        if (bucket != null) {
            Object cached = bucket.get(ingredient);
            if (cached != null) {
                Set<ItemKey> result = cached == NO_SLOT_TYPES ? null : (Set<ItemKey>) cached;
                slotTypeCache.put(ingredient, result);
                return result;
            }
        }
        Set<ItemKey> types = new HashSet<ItemKey>();
        for (ItemStack accepted : ingredient.accepted()) {
            TemplateInfo info = templateInfo(accepted);
            if (accepted.getItemDamage() == OreDictionary.WILDCARD_VALUE || info.fluidInfo != null
                || info.kind != null && info.kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR) {
                types = null;
                break;
            }
            // What cannot be had anyway is no way out.
            if (info.kind != null || info.toolStack || reachable.containsTemplate(accepted)) {
                types.add(toolType(ItemKey.of(accepted)));
            }
        }
        if (bucket != null) {
            bucket.putIfAbsent(ingredient, types == null ? NO_SLOT_TYPES : types);
        }
        slotTypeCache.put(ingredient, types);
        return types;
    }

    /**
     * The item that keeps a recipe from running because it is being made further up, or null: a stick
     * by saw needs a saw, and a saw needs a stick. Known before anything else of the recipe is
     * looked for, this saves going through every material a saw can be made of.
     */
    private ItemKey blockedByPath(CraftRecipe recipe, State state) {
        if (state.path.isEmpty()) {
            return null;
        }
        for (Ingredient ingredient : recipe.getIngredients()) {
            Set<ItemKey> types = slotTypes(ingredient);
            if (types == null || types.isEmpty() || types.size() > state.path.size()) {
                continue;
            }
            if (!state.beingMadeComputed) {
                computeBeingMade(state);
            }
            ItemKey found = null;
            boolean all = true;
            for (ItemKey type : types) {
                int at = findBeingMade(state, type);
                if (at < 0) {
                    all = false;
                    break;
                }
                if (found == null) {
                    found = state.beingMadeKeys[at];
                }
            }
            if (all) {
                return found;
            }
        }
        return null;
    }

    private static int findBeingMade(State state, ItemKey type) {
        for (int i = 0; i < state.beingMadeSize; i++) {
            if (state.beingMadeTypes[i].equals(type)) {
                return i;
            }
        }
        return -1;
    }

    private static int removeBeingMade(State state, ItemKey type) {
        int count = state.beingMadeSize;
        for (int i = 0; i < count; i++) {
            if (state.beingMadeTypes[i].equals(type)) {
                int moved = count - i - 1;
                if (moved > 0) {
                    System.arraycopy(state.beingMadeTypes, i + 1, state.beingMadeTypes, i, moved);
                    System.arraycopy(state.beingMadeKeys, i + 1, state.beingMadeKeys, i, moved);
                }
                count--;
                state.beingMadeTypes[count] = null;
                state.beingMadeKeys[count] = null;
                i--;
            }
        }
        return count;
    }

    private void computeBeingMade(State state) {
        int capacity = state.path.size();
        ItemKey[] types = new ItemKey[capacity];
        ItemKey[] keys = new ItemKey[capacity];
        int count = 0;
        for (int pi = 0; pi < state.path.size(); pi++) {
            ItemKey pathKey = state.path.itemAt(pi);
            ItemKey type = toolType(pathKey);
            int at = -1;
            for (int i = 0; i < count; i++) {
                if (types[i].equals(type)) {
                    at = i;
                    break;
                }
            }
            if (at >= 0) {
                keys[at] = pathKey;
            } else {
                types[count] = type;
                keys[count] = pathKey;
                count++;
            }
        }
        state.beingMadeTypes = types;
        state.beingMadeKeys = keys;
        state.beingMadeSize = count;
        state.beingMadeComputed = true;
        for (ActiveTool tool : state.activeTools) {
            state.beingMadeSize = removeBeingMade(state, toolType(ItemKey.of(tool.state)));
        }
        for (int pi = 0; pi < state.produced.size(); pi++) {
            state.beingMadeSize = removeBeingMade(state, toolType(state.produced.keyAt(pi)));
        }
        Set<ItemKey> stocked = stockTypes();
        if (!stocked.isEmpty()) {
            for (int i = 0; i < state.beingMadeSize; i++) {
                if (stocked.contains(state.beingMadeTypes[i])) {
                    state.beingMadeSize = removeBeingMade(state, state.beingMadeTypes[i]);
                    i--;
                }
            }
        }
    }

    private Set<ItemKey> pathTypes(State state) {
        if (state.pathTypesCache == null) {
            Set<ItemKey> types = new HashSet<ItemKey>();
            for (ItemKey pathKey : state.path) {
                types.add(toolType(pathKey));
            }
            state.pathTypesCache = types;
        }
        return state.pathTypesCache;
    }

    /** Everything in stock by item and damage. */
    private Set<ItemKey> stockTypes() {
        if (stockTypes == null) {
            stockTypes = new HashSet<ItemKey>();
            for (ItemKey key : stockKeys) {
                stockTypes.add(toolType(key));
            }
        }
        return stockTypes;
    }

    /** True when every recipe for a tool needs something that is being made further up. */
    private boolean optionBlockedByPath(ItemKey key, State state) {
        if (state.path.isEmpty()) {
            return false;
        }
        if (pathTypes(state).contains(toolType(key))) {
            return true;
        }
        boolean anyRecipe = false;
        for (CraftRecipe recipe : recipesForChoice(key)) {
            if (!canRun(recipe, key)) {
                continue;
            }
            anyRecipe = true;
            if (blockedByPath(recipe, state) == null) {
                return false;
            }
        }
        return anyRecipe;
    }

    private Outcome obtainTools(State base, ToolGroup group, long remaining, int depth, ToolCounter baseCounter) {
        loadStaticOptions(group);
        Choice choice = new Choice();
        boolean sawOption = false;
        List<ItemStack> options;
        List<ItemKey> keys;
        if (collecting && !group.options.isEmpty()) {
            ItemStack least = leastGap(base, group.options);
            options = Collections.singletonList(least);
            keys = Collections.singletonList(optionKeyFor(group, least));
        } else {
            options = cheapestTools(group);
            keys = group.sortedKeys;
        }
        for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
            ItemStack option = options.get(optionIndex);
            checkCancelled();
            sawOption = true;
            ItemKey optionKey = optionIndex < keys.size() ? keys.get(optionIndex) : null;
            if (optionKey == null) {
                optionKey = optionKeyFor(group, option);
            }
            if (optionKey == null) {
                continue;
            }
            if (optionBlockedByPath(optionKey, base)) {
                pathHits++;
                choice.consider(Outcome.failure(Failure.cycle()));
                continue;
            }
            long perTool = toolWear.remainingUses(option, group.kind, optionKey);
            long toolsNeeded;
            if (group.kind.getMode() == ToolKind.WearMode.REUSABLE || perTool == ToolWear.UNLIMITED) {
                toolsNeeded = 1L;
            } else if (perTool == ToolWear.UNKNOWN || perTool <= 0L) {
                toolsNeeded = remaining;
            } else {
                toolsNeeded = ceilDiv(remaining, perTool);
            }
            long branchVisited = visited;
            State trial = base.copy();
            Outcome ensured;
            boolean outer = toolCrafting;
            toolCrafting = true;
            long beforeVisited = visited;
            long beforeWorked = worked;
            long beforeLimit = visitLimit;
            boolean capped = false;
            if (!collecting && beforeLimit > beforeVisited + TOOL_ATTEMPT_VISITED) {
                capped = true;
                visitLimit = Math.min(beforeLimit, beforeVisited + TOOL_ATTEMPT_VISITED);
            }
            try {
                ensured = ensureAvailable(trial, optionKey, toolsNeeded, depth + 1);
            } finally {
                toolCrafting = outer;
                visitLimit = beforeLimit;
            }
            if (!ensured.isSuccess() && capped) {
                visited = Math.min(visited, beforeVisited);
                worked = Math.min(worked, beforeWorked + 8L);
                if (ensured.failure.problem == PlanProblem.VISITED_LIMIT) {
                    ensured = Outcome.failure(Failure.lacking());
                }
            }
            if (!ensured.isSuccess()) {
                if (ensured.failure.problem != null && visited > visitLimit) {
                    visited = branchVisited;
                }
                choice.consider(ensured);
                continue;
            }
            trial = ensured.state;
            // A made tool keeps its whole material cost in rawCost; its use adds no wear.
            if (!trial.toolValues.containsKey(optionKey)) {
                trial.toolValuesForWrite()
                    .put(optionKey, Double.valueOf(0.0D));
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
                break;
            }
        }
        if (!sawOption) {
            return Outcome.failure(Failure.cycle());
        }
        return choice.result();
    }

    /** The tools of a group, the one whose single use takes the least material first. */
    private List<ItemStack> cheapestTools(ToolGroup group) {
        if (group.sortedOptions != null && group.sortedSize == group.options.size()) {
            return group.sortedOptions;
        }
        boolean shareSorted = group.cachedSource != null && shareToolCache() && shareConcreteCache();
        Map<Object, Object> sortedBucket = shareSorted ? answerBucket(AB_SORTED_TOOLS, "sortedToolOptions") : null;
        if (sortedBucket != null) {
            Object storedSorted = sortedBucket.get(group.cachedSource);
            if (storedSorted instanceof SortedTools) {
                SortedTools cached = (SortedTools) storedSorted;
                group.sortedOptions = cached.options;
                group.sortedKeys = cached.keys;
                group.sortedSize = group.options.size();
                return cached.options;
            }
        }
        Map<Object, Object> useBucket = shareToolCache() ? answerBucket(AB_TOOL_USE, "toolUseBounds") : null;
        int optionCount = group.options.size();
        ItemStack[] choices = new ItemStack[optionCount];
        ItemKey[] choiceKeys = new ItemKey[optionCount];
        double[] choiceCosts = new double[optionCount];
        int count = 0;
        for (int i = 0; i < optionCount; i++) {
            ItemStack option = group.options.get(i);
            ItemKey key = i < group.optionKeys.size() ? group.optionKeys.get(i) : null;
            if (key == null) {
                key = optionKeyFor(group, option);
            }
            if (key == null || !concreteProducible(key)) {
                continue;
            }
            Object stored = useBucket == null ? toolUseBounds.get(key) : useBucket.get(key);
            Double cost = stored instanceof Double ? (Double) stored : null;
            if (cost == null) {
                long uses = Math.max(1L, toolWear.remainingUses(option, group.kind, key));
                cost = Double.valueOf(toolCostBound(key) / (double) uses);
                if (useBucket == null) {
                    toolUseBounds.put(key, cost);
                } else {
                    useBucket.putIfAbsent(key, cost);
                }
            }
            choices[count] = option;
            choiceKeys[count] = key;
            choiceCosts[count] = cost.doubleValue();
            count++;
        }
        int[] order = new int[count];
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        if (count > 1) {
            sortToolChoices(order, choiceCosts, new int[count], 0, count - 1);
        }
        List<ItemStack> sorted = new ArrayList<ItemStack>(count);
        List<ItemKey> sortedKeys = new ArrayList<ItemKey>(count);
        for (int i = 0; i < count; i++) {
            sorted.add(choices[order[i]]);
            sortedKeys.add(choiceKeys[order[i]]);
        }
        if (sortedBucket != null) {
            SortedTools computed = new SortedTools(sorted, sortedKeys);
            Object previous = sortedBucket.putIfAbsent(group.cachedSource, computed);
            SortedTools chosen = previous instanceof SortedTools ? (SortedTools) previous : computed;
            group.sortedOptions = chosen.options;
            group.sortedKeys = chosen.keys;
            group.sortedSize = optionCount;
            return chosen.options;
        }
        group.sortedOptions = sorted;
        group.sortedKeys = sortedKeys;
        group.sortedSize = optionCount;
        return sorted;
    }

    private static int compareToolChoice(int first, int second, double[] costs) {
        int byCost = Double.compare(costs[first], costs[second]);
        return byCost != 0 ? byCost : Integer.compare(first, second);
    }

    private static void sortToolChoices(int[] order, double[] costs, int[] temp, int left, int right) {
        if (right - left <= 16) {
            for (int i = left + 1; i <= right; i++) {
                int value = order[i];
                int j = i - 1;
                while (j >= left && compareToolChoice(order[j], value, costs) > 0) {
                    order[j + 1] = order[j];
                    j--;
                }
                order[j + 1] = value;
            }
            return;
        }
        int middle = (left + right) >>> 1;
        sortToolChoices(order, costs, temp, left, middle);
        sortToolChoices(order, costs, temp, middle + 1, right);
        System.arraycopy(order, left, temp, left, right - left + 1);
        int i = left;
        int j = middle + 1;
        int at = left;
        while (i <= middle && j <= right) {
            if (compareToolChoice(temp[i], temp[j], costs) <= 0) {
                order[at++] = temp[i++];
            } else {
                order[at++] = temp[j++];
            }
        }
        while (i <= middle) {
            order[at++] = temp[i++];
        }
        while (j <= right) {
            order[at++] = temp[j++];
        }
    }

    private double toolValueOf(State state, ItemKey key) {
        Double known = state.toolValues.get(key);
        if (known != null) {
            return known.doubleValue();
        }
        double value = toolMaterialValue(key);
        state.toolValuesForWrite()
            .put(key, Double.valueOf(value));
        return value;
    }

    private long consumeSelectedBlock(State work, ToolKind kind, Selection selected, long remaining,
        ToolCounter counter) {
        long availableCount = selected.fromProduced ? countOf(work.produced, selected.key)
            : stockRemaining(work, selected.key);
        if (availableCount <= 0L) {
            return 0L;
        }
        if (!selected.fromProduced && tags != null) {
            io.github.miguelsilvaporto.sccport.tag.TagRule rule = tagRuleFor(selected.stack);
            if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.NEVER) {
                noteTagBlock(selected.stack, rule);
                return 0L;
            }
            if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_ITEMS) {
                long totalKind = 0L;
                java.util.List<ItemKey> kindKeys = stockKeysForDamage(
                    kind.getItem(),
                    kind.getTypeDamage(),
                    kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR);
                for (int i = 0; i < kindKeys.size(); i++) {
                    totalKind += stockRemaining(work, kindKeys.get(i));
                }
                // also count copies of this exact key still in produced? no, produced is fromProduced
                long alreadyTaken = counter.toolsTaken;
                long reserve = Math.max(0L, (long) rule.getAmount());
                long allowedTotal = Math.max(0L, totalKind + alreadyTaken - reserve);
                // how many more can we take from stock across all keys of this kind
                long canTakeMore = Math.max(0L, allowedTotal - alreadyTaken);
                availableCount = Math.min(availableCount, canTakeMore);
                if (availableCount <= 0L) {
                    noteTagBlock(selected.stack, rule);
                    return 0L;
                }
            }
        }
        ToolDetailState detail = toolDetail(work, selected.stack, kind);
        double toolValue = selected.fromProduced ? 0.0D : toolValueOf(work, selected.key);
        if (kind.getMode() == ToolKind.WearMode.REUSABLE || selected.remaining == ToolWear.UNLIMITED) {
            takeSelectedCopies(work, selected, 1L);
            addToolSource(counter, selected, 1L);
            toolSources(detail, selected, 1L);
            if (detail != null) {
                detail.uses = Math.addExact(detail.uses, remaining);
            }
            ActiveTool active = new ActiveTool(kind, ToolLogic.copySingle(selected.stack));
            active.remainingUses = ToolWear.UNLIMITED;
            active.materialValue = toolValue;
            active.maxUses = ToolWear.UNLIMITED;
            work.activeTools.add(active);
            work.invalidateBeingMade();
            markUsed(work, active.state);
            return remaining;
        }
        long perTool = selected.remaining;
        if (perTool == ToolWear.UNKNOWN || perTool <= 0L) {
            if (!selected.fromProduced && tags != null) {
                io.github.miguelsilvaporto.sccport.tag.TagRule rule = tagRuleFor(selected.stack);
                if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_TOOL_USES
                    || rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_TOOL_PERCENT) {
                    noteTagBlock(selected.stack, rule);
                    return 0L;
                }
            }
            takeSelectedCopies(work, selected, 1L);
            addToolSource(counter, selected, 1L);
            toolSources(detail, selected, 1L);
            if (detail != null) {
                detail.uses = Math.addExact(detail.uses, 1L);
            }
            chargeToolWear(work, toolValue, ToolWear.UNKNOWN, 1L, 1.0D);
            markUsed(work, selected.stack);
            ItemStack next = ToolLogic.useTool(selected.stack, kind);
            if (next == null) {
                if (detail != null) {
                    detail.broken = Math.addExact(detail.broken, 1L);
                }
                counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
            } else {
                ActiveTool active = new ActiveTool(kind, next);
                active.remainingUses = ToolWear.UNKNOWN;
                active.materialValue = toolValue;
                active.maxUses = ToolWear.UNKNOWN;
                work.activeTools.add(active);
                work.invalidateBeingMade();
                markUsed(work, next);
            }
            return 1L;
        }
        long perToolAllowed = perTool;
        long reservePerTool = 0L;
        if (!selected.fromProduced && tags != null && perTool != ToolWear.UNLIMITED) {
            io.github.miguelsilvaporto.sccport.tag.TagRule rule = tagRuleFor(selected.stack);
            if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_TOOL_USES
                || rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_TOOL_PERCENT) {
                perToolAllowed = io.github.miguelsilvaporto.sccport.tag.NetworkTags
                    .allowedUsesFromRemaining(selected.stack, kind, perTool, rule);
                reservePerTool = Math.max(0L, perTool - perToolAllowed);
                if (perToolAllowed <= 0L) {
                    noteTagBlock(selected.stack, rule);
                    return 0L;
                }
            } else if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.NEVER) {
                noteTagBlock(selected.stack, rule);
                return 0L;
            }
        }
        long totalUses = saturatedMultiply(availableCount, perToolAllowed);
        if (remaining >= totalUses) {
            takeSelectedCopies(work, selected, availableCount);
            addToolSource(counter, selected, availableCount);
            toolSources(detail, selected, availableCount);
            if (detail != null) {
                detail.uses = Math.addExact(detail.uses, totalUses);
            }
            chargeToolWear(work, toolValue, perTool, totalUses, 1.0D);
            markUsed(work, selected.stack);
            if (reservePerTool <= 0L) {
                if (detail != null) {
                    detail.broken = Math.addExact(detail.broken, availableCount);
                }
                counter.toolsBroken = Math.addExact(counter.toolsBroken, availableCount);
            } else {
                ItemStack reserved = reserveState(selected.stack, kind, reservePerTool);
                if (reserved != null) {
                    ItemKey reservedKey = ItemKey.of(reserved);
                    if (reservedKey != null) {
                        addProduced(work, reservedKey, availableCount);
                        markUsed(work, reserved);
                        if (detail != null) {
                            detail.returned = Math.addExact(detail.returned, availableCount);
                        }
                        counter.toolsReturned = Math.addExact(counter.toolsReturned, availableCount);
                    }
                }
            }
            return totalUses;
        }
        long full = remaining / perToolAllowed;
        long rem = remaining % perToolAllowed;
        long copies = full + (rem > 0L ? 1L : 0L);
        takeSelectedCopies(work, selected, copies);
        addToolSource(counter, selected, copies);
        toolSources(detail, selected, copies);
        if (detail != null) {
            detail.uses = Math.addExact(detail.uses, remaining);
            detail.broken = Math.addExact(detail.broken, reservePerTool <= 0L ? full : 0L);
        }
        chargeToolWear(work, toolValue, perTool, remaining, 1.0D);
        if (reservePerTool <= 0L) {
            counter.toolsBroken = Math.addExact(counter.toolsBroken, full);
        } else if (full > 0L) {
            ItemStack reserved = reserveState(selected.stack, kind, reservePerTool);
            if (reserved != null) {
                ItemKey reservedKey = ItemKey.of(reserved);
                if (reservedKey != null) {
                    addProduced(work, reservedKey, full);
                    markUsed(work, reserved);
                    if (detail != null) {
                        detail.returned = Math.addExact(detail.returned, full);
                    }
                    counter.toolsReturned = Math.addExact(counter.toolsReturned, full);
                }
            }
        }
        markUsed(work, selected.stack);
        if (rem > 0L) {
            ItemStack fresh = ToolLogic.copySingle(selected.stack);
            ToolWear.Advance advance = toolWear.advance(fresh, kind, rem);
            if (!advance.unknown && !advance.broken && advance.state != null) {
                ActiveTool active = new ActiveTool(kind, advance.state);
                active.remainingUses = perToolAllowed - rem;
                active.materialValue = toolValue;
                active.maxUses = perToolAllowed;
                work.activeTools.add(active);
                work.invalidateBeingMade();
                markUsed(work, advance.state);
            } else if (!advance.unknown && advance.broken) {
                if (reservePerTool <= 0L) {
                    if (detail != null) {
                        detail.broken = Math.addExact(detail.broken, 1L);
                    }
                    counter.toolsBroken = Math.addExact(counter.toolsBroken, 1L);
                } else {
                    ItemStack reserved = reserveState(selected.stack, kind, reservePerTool);
                    if (reserved != null) {
                        ItemKey reservedKey = ItemKey.of(reserved);
                        if (reservedKey != null) {
                            addProduced(work, reservedKey, 1L);
                            markUsed(work, reserved);
                            if (detail != null) {
                                detail.returned = Math.addExact(detail.returned, 1L);
                            }
                            counter.toolsReturned = Math.addExact(counter.toolsReturned, 1L);
                        }
                    }
                }
            } else {
                ActiveTool active = new ActiveTool(kind, fresh);
                active.remainingUses = ToolWear.UNKNOWN;
                active.materialValue = toolValue;
                active.maxUses = perTool;
                work.activeTools.add(active);
                work.invalidateBeingMade();
            }
        }
        return remaining;
    }

    private static void addToolUses(State state, ItemStack stack, ToolKind kind, long uses) {
        ToolDetailState detail = toolDetail(state, stack, kind);
        if (detail != null && uses > 0L) {
            detail.uses = Math.addExact(detail.uses, uses);
        }
    }

    private static void addToolBroken(State state, ItemStack stack, ToolKind kind, long count) {
        ToolDetailState detail = toolDetail(state, stack, kind);
        if (detail != null && count > 0L) {
            detail.broken = Math.addExact(detail.broken, count);
        }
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
            state.usedToolStatesForWrite()
                .add(key);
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
        for (int i = 0; i < state.produced.size(); i++) {
            ItemKey key = state.produced.keyAt(i);
            Long value = state.produced.valueAt(i);
            if (value != null && value.longValue() > 0L && key != null && key.getItem() == kind.getItem()) {
                addToolCandidate(candidates, key, true, state, kind, group);
            }
        }
        List<ItemKey> stockKeys = stockKeysForDamage(
            kind.getItem(),
            kind.getTypeDamage(),
            kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR);
        for (int i = 0; i < stockKeys.size(); i++) {
            ItemKey key = stockKeys.get(i);
            if (stockRemaining(state, key) > 0L) {
                addToolCandidate(candidates, key, false, state, kind, group);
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

    private io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision cachedDecide(ItemStack stack) {
        if (tags == null || stack == null) {
            return null;
        }
        io.github.miguelsilvaporto.sccport.storage.ItemKey key = io.github.miguelsilvaporto.sccport.storage.ItemKey
            .of(stack);
        if (key == null) {
            return tags.decide(stack);
        }
        if (tagDecisionCache.containsKey(key)) {
            return tagDecisionCache.get(key);
        }
        io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision decision = tags.decide(stack);
        tagDecisionCache.put(key, decision);
        return decision;
    }

    private io.github.miguelsilvaporto.sccport.tag.TagRule tagRuleFor(ItemStack stack) {
        if (tags == null || stack == null) {
            return io.github.miguelsilvaporto.sccport.tag.TagRule.NONE;
        }
        io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision d = cachedDecide(stack);
        return d == null ? io.github.miguelsilvaporto.sccport.tag.TagRule.NONE : d.rule;
    }

    private io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision tagDecisionFor(ItemStack stack) {
        if (tags == null || stack == null) {
            return null;
        }
        return cachedDecide(stack);
    }

    private ItemStack reserveState(ItemStack stack, ToolKind kind, long reserveUses) {
        if (stack == null || reserveUses <= 0L) {
            return null;
        }
        ItemStack fresh = ToolLogic.copySingle(stack);
        long perTool = toolWear.remainingUses(fresh, kind, ItemKey.of(fresh));
        if (perTool <= 0L || perTool == ToolWear.UNKNOWN || perTool == ToolWear.UNLIMITED) {
            return null;
        }
        long consume = perTool - reserveUses;
        if (consume <= 0L) {
            return fresh;
        }
        ToolWear.Advance advance = toolWear.advance(fresh, kind, consume);
        if (!advance.unknown && !advance.broken && advance.state != null) {
            return advance.state;
        }
        return null;
    }

    private void noteTagBlock(ItemStack stack, io.github.miguelsilvaporto.sccport.tag.TagRule rule) {
        if (tagBlockReason != null || tags == null || stack == null) {
            return;
        }
        io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision decision = cachedDecide(stack);
        io.github.miguelsilvaporto.sccport.tag.TagRule r = (decision != null && decision.hasRule()) ? decision.rule
            : rule;
        if (r == null || !r.decidesAutomaticUse()) {
            // If caller gave us a reason to block but decision didn't match now, still report it.
            if (rule != null && rule.decidesAutomaticUse()) {
                r = rule;
            } else {
                return;
            }
        }
        String tagName = (decision != null && decision.tag != null) ? decision.tag.getName() : "?";
        String amount;
        switch (r.getKind()) {
            case NEVER:
                amount = "scc.tag.rule.never";
                break;
            case KEEP_ITEMS:
                amount = "scc.tag.rule.keep_items:" + r.getAmount();
                break;
            case KEEP_TOOL_USES:
                amount = "scc.tag.rule.keep_tool_uses:" + r.getAmount();
                break;
            case KEEP_TOOL_PERCENT:
                amount = "scc.tag.rule.keep_tool_percent:" + r.getAmount();
                break;
            case ALLOW:
                amount = "scc.tag.rule.allow";
                break;
            default:
                amount = r.toText();
                break;
        }
        tagBlockReason = tagName + ": " + amount;
    }

    private long allowedAutoTakeCount(ItemStack stack, long available,
        io.github.miguelsilvaporto.sccport.tag.TagRule rule) {
        if (available <= 0L) {
            return 0L;
        }
        if (rule == null || !rule.decidesAutomaticUse()) {
            return available;
        }
        if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.NEVER) {
            return 0L;
        }
        if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_ITEMS) {
            return Math.max(0L, available - (long) rule.getAmount());
        }
        // tool durability rules do not limit piece count; they limit uses.
        return available;
    }

    private long allowedStockByTags(ItemKey key, long stockAvailable) {
        if (stockAvailable <= 0L || tags == null || key == null) {
            return Math.max(0L, stockAvailable);
        }
        ItemStack stack = key.toStack(1);
        io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision decision = cachedDecide(stack);
        if (decision == null || !decision.hasRule()) {
            return stockAvailable;
        }
        io.github.miguelsilvaporto.sccport.tag.TagRule rule = decision.rule;
        switch (rule.getKind()) {
            case NONE:
            case ALLOW:
                return stockAvailable;
            case NEVER:
                noteTagBlock(stack, rule);
                return 0L;
            case KEEP_ITEMS:
                // KEEP_ITEMS is enforced at consumption sites (needs total-across-keys awareness).
                return stockAvailable;
            case KEEP_TOOL_USES:
            case KEEP_TOOL_PERCENT:
                // For non-tool items this is meaningless; for tools the tool path handles it.
                return stockAvailable;
            default:
                return stockAvailable;
        }
    }

    private void addToolCandidate(List<Selection> candidates, ItemKey key, boolean fromProduced, State state,
        ToolKind kind, ToolGroup group) {
        if (key == null || kind == null || key.getItem() != kind.getItem() || !isToolItem(key)) {
            return;
        }
        if (kind.getMode() != ToolKind.WearMode.DAMAGE_WEAR && key.getDamage() != kind.getTypeDamage()) {
            return;
        }
        ItemStack stack = key.toStack(1);
        io.github.miguelsilvaporto.sccport.tag.TagRule tagRule = tagRuleFor(stack);
        if (tagRule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.NEVER) {
            noteTagBlock(stack, tagRule);
            return;
        }
        if (tagRule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_ITEMS) {
            long availableCount = fromProduced ? countOf(state.produced, key) : stockRemaining(state, key);
            if (allowedAutoTakeCount(stack, availableCount, tagRule) <= 0L) {
                noteTagBlock(stack, tagRule);
                return;
            }
        }
        int rank;
        if (state.usedToolStates.contains(key)) {
            rank = 0;
        } else if (!isPristine(key, group)) {
            rank = 1;
        } else {
            rank = 2;
        }
        long remaining = toolWear.remainingUses(stack, kind, key);
        if (tagRule.decidesAutomaticUse()
            && (tagRule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_TOOL_USES
                || tagRule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_TOOL_PERCENT)) {
            if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
                // Reusable tool: durability reserve does not apply.
            } else if (remaining == ToolWear.UNKNOWN) {
                noteTagBlock(stack, tagRule);
                return;
            } else if (remaining >= 0L) {
                long allowed = io.github.miguelsilvaporto.sccport.tag.NetworkTags
                    .allowedUsesFromRemaining(stack, kind, remaining, tagRule);
                if (allowed <= 0L) {
                    noteTagBlock(stack, tagRule);
                    return;
                }
                // Keep physical remaining in Selection; consumeSelectedBlock applies the reserve.
            }
        }
        candidates.add(new Selection(key, fromProduced, stack, remaining, rank));
    }

    private static boolean isPristine(ItemKey candidate, ToolGroup group) {
        if (candidate == null) {
            return false;
        }
        if (group.pristineExtra != null && group.pristineExtra.contains(candidate)) {
            return true;
        }
        if (group.pristineShared != null) {
            for (int i = 0; i < group.pristineShared.size(); i++) {
                if (group.pristineShared.get(i)
                    .contains(candidate)) {
                    return true;
                }
            }
        }
        return false;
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

    /** Kept out of every recipe, unless the player lets orders use enchanted things. */
    private boolean precious(ItemStack template, net.minecraft.nbt.NBTTagCompound tag) {
        return ToolLogic.precious(template, tag) && !(choices.usesEnchanted() && ToolLogic.onlyEnchanted(tag));
    }

    private void addContainerRemainder(State state, ItemKey key, long count) {
        if (key == null || count <= 0L) {
            return;
        }
        Map<Object, Object> bucket = graphBucket(GB_REMAINDER, "containerRemainder");
        Object cached = bucket.get(key);
        if (cached == null) {
            Object computed = NO_REMAINDER;
            if (!isToolItem(key)) {
                ItemStack remainder = ToolLogic.containerItem(key.toStack(1));
                if (remainder != null) {
                    ItemKey remainderKey = ItemKey.of(remainder);
                    if (remainderKey != null) {
                        computed = new RemainderInfo(remainderKey, (long) remainder.stackSize);
                    }
                }
            }
            Object previous = bucket.putIfAbsent(key, computed);
            cached = previous == null ? computed : previous;
        }
        if (cached instanceof RemainderInfo) {
            RemainderInfo info = (RemainderInfo) cached;
            addProduced(state, info.key, Math.multiplyExact(count, info.per));
        }
    }

    @SuppressWarnings("unchecked")
    private List<CraftRecipe> recipesFor(ItemKey key) {
        if (key == null) {
            return Collections.emptyList();
        }
        Map<Object, Object> bucket = graphBucket(GB_RECIPES, "recipesByKey");
        Object cached = bucket.get(key);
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
                cached = Collections.unmodifiableList(ordered);
            }
            Object previous = bucket.putIfAbsent(key, cached);
            if (previous != null) {
                cached = previous;
            }
        }
        List<CraftRecipe> ordered = (List<CraftRecipe>) cached;
        if (ordered.size() <= 1 || choices.fixedRecipe(key) != null) {
            return ordered;
        }
        Map<Object, Object> uniqueBucket = graphBucket(GB_UNIQUE, "uniqueRecipesByKey");
        Object unique = uniqueBucket.get(key);
        if (unique == null) {
            List<CraftRecipe> list = new ArrayList<CraftRecipe>(ordered.size());
            Set<String> seenSignatures = new LinkedHashSet<String>();
            for (CraftRecipe recipe : ordered) {
                if (seenSignatures.add(recipeSignature(recipe))) {
                    list.add(recipe);
                }
            }
            unique = Collections.unmodifiableList(list);
            Object previous = uniqueBucket.putIfAbsent(key, unique);
            if (previous != null) {
                unique = previous;
            }
        }
        return (List<CraftRecipe>) unique;
    }

    private void sortRecipes(List<CraftRecipe> recipes) {
        if (recipes.size() < 2) {
            return;
        }
        Collections.sort(recipes, (first, second) -> recipeSignature(first).compareTo(recipeSignature(second)));
    }

    @SuppressWarnings("unchecked")
    private String recipeSignature(CraftRecipe recipe) {
        Map<Object, Object> bucket = graphBucket(GB_SIGNATURE, "recipeSignatures");
        Object cached = bucket.get(recipe);
        if (cached instanceof String) {
            return (String) cached;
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
        bucket.putIfAbsent(recipe, signature);
        return signature;
    }

    private static String fluidSignature(char kind, FluidKey key, long amount) {
        return kind + ":" + (key == null ? "null" : key.getName() + "@" + key.tagHash()) + ":" + amount;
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
            .append(key.tagHash());
    }

    /** The recipes that can lead to a possible plan, the one with the least possible cost first. */
    @SuppressWarnings("unchecked")
    private List<CraftRecipe> orderedRecipesFor(ItemKey key) {
        boolean share = rules.isEmpty() && !choices.hasFixedRecipes() && !toolsProvided && reachable != null;
        Map<Object, Object> bucket = share ? answerBucket(AB_ORDERED, "orderedRecipes") : null;
        Object cached = bucket == null ? orderedRecipeCache.get(key) : bucket.get(key);
        if (cached == null) {
            List<CraftRecipe> list = new ArrayList<CraftRecipe>();
            for (CraftRecipe recipe : recipesForChoice(key)) {
                if (canRun(recipe, key) && recipeCanBePossible(recipe)) {
                    list.add(recipe);
                }
            }
            final Map<CraftRecipe, int[]> metrics = new IdentityHashMap<CraftRecipe, int[]>(list.size() * 2);
            for (CraftRecipe recipe : list) {
                metrics.put(recipe, recipeOrderMetrics(recipe));
            }
            final State empty = new State();
            Collections.sort(list, (first, second) -> {
                int firstRank = rankWithFlow(first, rules.recipeRank(key, first));
                int secondRank = rankWithFlow(second, rules.recipeRank(key, second));
                if (firstRank != secondRank) {
                    return Integer.compare(firstRank, secondRank);
                }
                int[] firstMetrics = metrics.get(first);
                int[] secondMetrics = metrics.get(second);
                if (firstMetrics[2] != secondMetrics[2]) {
                    return Integer.compare(firstMetrics[2], secondMetrics[2]);
                }
                if (firstMetrics[0] != secondMetrics[0]) {
                    return Integer.compare(firstMetrics[0], secondMetrics[0]);
                }
                if (firstMetrics[1] != secondMetrics[1]) {
                    return Integer.compare(firstMetrics[1], secondMetrics[1]);
                }
                int order = Double.compare(
                    recipeLowerBoundPerRun(first, empty) / (double) first.getOutputCount(),
                    recipeLowerBoundPerRun(second, empty) / (double) second.getOutputCount());
                return order != 0 ? order : recipeSignature(first).compareTo(recipeSignature(second));
            });
            cached = Collections.unmodifiableList(list);
            if (bucket == null) {
                orderedRecipeCache.put(key, (List<CraftRecipe>) cached);
            } else {
                Object previous = bucket.putIfAbsent(key, cached);
                if (previous != null) {
                    cached = previous;
                }
            }
        }
        return (List<CraftRecipe>) cached;
    }

    /**
     * Sort aid for one recipe: a recipe that only takes an item apart is last, then the recipes
     * with fewer tools, then those that start from less processed ingredients.
     */
    private int[] recipeOrderMetrics(CraftRecipe recipe) {
        int tools = 0;
        if (recipe.isMachineRecipe()) {
            tools += keptTools(recipe).size();
        } else {
            List<Ingredient> kept = recipe.rawTools();
            for (int i = 0; i < kept.size(); i++) {
                tools++;
            }
        }
        int inputDepth = 0;
        boolean reverse = false;
        ItemKey output = recipe.getOutputKey();
        int outDepth = output == null || reachable == null ? Integer.MAX_VALUE : reachable.depth(output);
        List<Ingredient> ingredients = recipe.rawIngredients();
        for (int i = 0; i < ingredients.size(); i++) {
            Ingredient ingredient = ingredients.get(i);
            if (ingredientHasToolSlot(ingredient)) {
                if (!toolSlotAvailableAtStart(ingredient)) {
                    tools++;
                }
                continue;
            }
            List<ItemStack> accepted = ingredient.accepted();
            int best = Integer.MAX_VALUE;
            for (int a = 0; a < accepted.size(); a++) {
                int depth = reachable == null ? 0 : reachable.depth(accepted.get(a));
                if (depth < best) {
                    best = depth;
                }
            }
            if (best > inputDepth) {
                inputDepth = best;
            }
            if (outDepth != Integer.MAX_VALUE && best != Integer.MAX_VALUE && best > outDepth) {
                reverse = true;
            }
        }
        return new int[] { tools, inputDepth, reverse ? 1 : 0 };
    }

    private boolean toolSlotAvailableAtStart(Ingredient ingredient) {
        if (toolsProvided) {
            return true;
        }
        List<ItemStack> accepted = ingredient.accepted();
        for (int i = 0; i < accepted.size(); i++) {
            ItemStack template = accepted.get(i);
            if (template == null || template.getItem() == null) {
                continue;
            }
            TemplateInfo info = templateInfo(template);
            Item item = template.getItem();
            List<ItemKey> stockKeys = stockKeysForDamage(item, template.getItemDamage(), anyDamage(template, info));
            for (int k = 0; k < stockKeys.size(); k++) {
                ItemKey key = stockKeys.get(k);
                if ((countOf(initialStock, key) > 0L || seedStockCount(key) > 0L || machineTools.contains(key))
                    && templateMatches(template, key, info)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Least material for one copy of a tool, taken from the best recipe for exactly this tool. */
    private double toolCostBound(ItemKey key) {
        Map<Object, Object> bucket = shareToolCache() ? answerBucket(AB_TOOL_COST, "toolCostBounds") : null;
        Object stored = bucket == null ? toolCostBounds.get(key) : bucket.get(key);
        Double cached = stored instanceof Double ? (Double) stored : null;
        if (cached == null) {
            double least = Double.POSITIVE_INFINITY;
            if (countOf(initialStock, key) > 0L) {
                least = 0.0D;
            } else {
                State empty = new State();
                CraftRecipe chosen = null;
                int chosenRank = 0;
                double chosenScore = 0.0D;
                String chosenSignature = null;
                for (CraftRecipe recipe : orderedRecipesFor(key)) {
                    if (recipe == null || recipe.getOutputCount() <= 0) {
                        continue;
                    }
                    int rank = rankWithFlow(recipe, rules.recipeRank(key, recipe));
                    double score = recipeLowerBoundPerRun(recipe, empty) / (double) recipe.getOutputCount();
                    if (chosen == null || rank < chosenRank
                        || rank == chosenRank && (score < chosenScore
                            || score == chosenScore && recipeSignature(recipe).compareTo(chosenSignature) < 0)) {
                        chosen = recipe;
                        chosenRank = rank;
                        chosenScore = score;
                        chosenSignature = recipeSignature(recipe);
                    }
                }
                if (chosen != null) {
                    if (!chosen.hasFluidInputs()) {
                        least = Math.max(0.0D, chosenScore);
                    } else {
                        double cost = 0.0D;
                        for (Ingredient ingredient : chosen.getIngredients()) {
                            double cheapest = Double.POSITIVE_INFINITY;
                            for (ItemStack accepted : ingredient.accepted()) {
                                if (accepted != null && accepted.getItem() != null) {
                                    cheapest = Math.min(cheapest, reachable.cost(accepted));
                                }
                            }
                            if (Double.isFinite(cheapest)) {
                                cost += cheapest;
                            }
                        }
                        for (Long amount : chosen.getFluidInputs()
                            .values()) {
                            if (amount != null) {
                                // Fluid stock is shared with the order itself; do not make a
                                // fluid-hungry tool look cheap just because the tank is full.
                                cost += amount.doubleValue();
                            }
                        }
                        least = Math.max(0.0D, cost / (double) chosen.getOutputCount());
                    }
                }
            }
            cached = Double.valueOf(least);
            if (bucket == null) {
                toolCostBounds.put(key, cached);
            } else {
                bucket.putIfAbsent(key, cached);
            }
        }
        return cached.doubleValue();
    }

    private boolean shareToolCache() {
        if (toolCacheShared == null) {
            toolCacheShared = Boolean
                .valueOf(reachable != null && rules.isEmpty() && !choices.hasFixedRecipes() && !toolsProvided);
        }
        return toolCacheShared.booleanValue();
    }

    private boolean shareConcreteCache() {
        if (planCacheBase == null) {
            planCacheBase = Boolean.valueOf(
                reachable != null && seedMatchesInitialStock()
                    && machineTools.isEmpty()
                    && !toolsProvided
                    && rules.isEmpty()
                    && !choices.hasFixedRecipes()
                    && !choices.hasFixedIngredients());
        }
        return planCacheBase.booleanValue();
    }

    private boolean seedMatchesInitialStock() {
        if (seedStock.isEmpty() || seedStock == initialStock) {
            return true;
        }
        if (seedStockMatches != null) {
            return seedStockMatches.booleanValue();
        }
        boolean same = seedStock.size() == initialStock.size();
        if (same) {
            for (Map.Entry<ItemKey, Long> entry : seedStock.entrySet()) {
                Long other = initialStock.get(entry.getKey());
                if (other == null || entry.getValue() == null
                    || other.longValue() != entry.getValue()
                        .longValue()) {
                    same = false;
                    break;
                }
            }
        }
        seedStockMatches = Boolean.valueOf(same);
        return same;
    }

    private boolean ingredientHasToolSlot(Ingredient ingredient) {
        Boolean cached = ingredientToolCache.get(ingredient);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean tool = false;
        List<ItemStack> acceptedList = ingredient.accepted();
        for (int i = 0; i < acceptedList.size(); i++) {
            ItemStack accepted = acceptedList.get(i);
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            TemplateInfo info = templateInfo(accepted);
            if (info.toolStack || info.kind != null) {
                tool = true;
                break;
            }
        }
        ingredientToolCache.put(ingredient, Boolean.valueOf(tool));
        return tool;
    }

    /** Material one run takes at the very least; never above the real cost of the recipe. */
    private double recipeLowerBoundPerRun(CraftRecipe recipe, State state) {
        boolean fresh = state.produced.isEmpty();
        Map<Object, Object> bucket = fresh ? answerBucket(AB_LOWER, "recipeLowerBound") : null;
        Object cached = fresh ? (bucket == null ? recipeLowerBoundCache.get(recipe) : bucket.get(recipe)) : null;
        if (cached instanceof Double) {
            return ((Double) cached).doubleValue();
        }
        double cost = 0.0D;
        List<Ingredient> ingredients = recipe.rawIngredients();
        for (int ii = 0; ii < ingredients.size(); ii++) {
            Ingredient ingredient = ingredients.get(ii);
            double cheapest = Double.POSITIVE_INFINITY;
            List<ItemStack> acceptedList = ingredient.accepted();
            for (int ai = 0; ai < acceptedList.size(); ai++) {
                ItemStack accepted = acceptedList.get(ai);
                TemplateInfo info = templateInfo(accepted);
                if (info.kind != null || info.toolStack) {
                    cheapest = Math.min(cheapest, reachable.useCost(accepted));
                    continue;
                }
                if (!fresh && hasProducedMatching(state, accepted)) {
                    cheapest = 0.0D;
                    break;
                }
                cheapest = Math.min(cheapest, reachable.cost(accepted));
                FluidContainerInfo fluid = info.fluidInfo;
                if (fluid != null && reachable.containsFluid(fluid.getFluid())) {
                    cheapest = Math.min(cheapest, fluidWeight(fluid.getFluid()) * (double) fluid.getAmount());
                }
            }
            cost += cheapest;
        }
        for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
            .entrySet()) {
            cost += fluid.getValue()
                .doubleValue() * fluidWeight(fluid.getKey());
        }
        for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
            cost -= (double) output.getCount() * (double) output.getChance()
                / 10000.0D
                * materialValue(output.getItem());
        }
        for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
            if (output.getChance() >= 10000) {
                continue;
            }
            cost -= (double) output.getAmount() * (double) output.getChance()
                / 10000.0D
                * fluidWeight(output.getFluid());
        }
        if (recipe.hasFluidInputs() || recipe.hasFluidOutputs()) {
            cost = Math.max(0.0D, cost);
        }
        if (fresh) {
            Double bound = Double.valueOf(cost);
            if (bucket == null) {
                recipeLowerBoundCache.put(recipe, bound);
            } else {
                bucket.putIfAbsent(recipe, bound);
            }
        }
        return cost;
    }

    private boolean hasProducedMatching(State state, ItemStack template) {
        TemplateInfo info = templateInfo(template);
        for (int i = 0; i < state.produced.size(); i++) {
            ItemKey key = state.produced.keyAt(i);
            Long amount = state.produced.valueAt(i);
            if (key != null && amount != null && amount.longValue() > 0L && templateMatches(template, key, info)) {
                return true;
            }
        }
        return false;
    }

    private boolean ingredientReachable(Ingredient ingredient) {
        if (ingredient == null) {
            return false;
        }
        Map<Object, Object> bucket = !toolsProvided && reachable != null
            ? answerBucket(AB_INGREDIENT_REACHABLE, "ingredientReachable")
            : null;
        if (bucket != null) {
            Object cached = bucket.get(ingredient);
            if (cached instanceof Boolean) {
                return ((Boolean) cached).booleanValue();
            }
        }
        boolean result = false;
        List<ItemStack> acceptedList = ingredient.accepted();
        for (int ai = 0; ai < acceptedList.size(); ai++) {
            ItemStack accepted = acceptedList.get(ai);
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            TemplateInfo info = templateInfo(accepted);
            if (toolsProvided && (info.kind != null || info.toolStack)) {
                result = true;
                break;
            }
            if (reachable.containsTemplate(accepted)) {
                result = true;
                break;
            }
            FluidContainerInfo fluid = info.fluidInfo;
            if (fluid != null && fluid.getFluid() != null && reachable.containsFluid(fluid.getFluid())) {
                ItemStack empty = fluid.getEmptyContainer();
                if (fluid.recipeReturnsEmpty() || empty == null || reachable.containsTemplate(empty)) {
                    result = true;
                    break;
                }
            }
        }
        if (bucket != null) {
            bucket.putIfAbsent(ingredient, Boolean.valueOf(result));
        }
        return result;
    }

    private boolean concreteProducible(ItemKey key) {
        if (key == null) {
            return false;
        }
        if (reachable == null) {
            return true;
        }
        Map<Object, Object> bucket = shareConcreteCache() ? answerBucket(AB_CONCRETE, "concreteProducible") : null;
        Object stored = bucket == null ? concreteProducibleCache.get(key) : bucket.get(key);
        Boolean cached = stored instanceof Boolean ? (Boolean) stored : null;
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
        Boolean answer = Boolean.valueOf(result);
        if (bucket == null) {
            concreteProducibleCache.put(key, answer);
        } else {
            bucket.putIfAbsent(key, answer);
        }
        return result;
    }

    /** True when nothing in the recipe can never be produced from the current stock. */
    private boolean recipeCanBePossible(CraftRecipe recipe) {
        if (recipe == null) {
            return true;
        }
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (!ingredientReachable(ingredient)) {
                return false;
            }
        }
        if (!toolsProvided) {
            for (Ingredient tool : recipe.getTools()) {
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
        if (choices.isBase(key)) {
            return Collections.emptyList();
        }
        if (rules.isEmpty() && !choices.hasFixedRecipes()) {
            return recipesFor(key);
        }
        List<CraftRecipe> cached = choiceRecipeCache.get(key);
        if (cached != null) {
            return cached;
        }
        List<CraftRecipe> all = recipesFor(key);
        List<CraftRecipe> result;
        if (rules.isEmpty()) {
            String fixedId = choices.fixedRecipe(key);
            if (fixedId == null) {
                result = all;
            } else {
                CraftRecipe fixed = recipeWithId(all, fixedId, key);
                result = fixed == null ? Collections.<CraftRecipe>emptyList() : Collections.singletonList(fixed);
            }
        } else {
            List<CraftRecipe> allowed = rules.applyTo(key, all);
            String networkPick = rules.preferredRecipe(key);
            boolean networkChosen = networkPick != null && allowed.size() == 1
                && networkPick.equals(
                    allowed.get(0)
                        .getId());
            if (networkChosen) {
                result = allowed;
            } else {
                String fixedId = choices.fixedRecipe(key);
                if (fixedId == null) {
                    result = allowed;
                } else {
                    CraftRecipe fixed = recipeWithId(all, fixedId, key);
                    if (fixed == null) {
                        // Fixed recipe gone: report missing, never silently switch (port rule).
                        result = Collections.emptyList();
                    } else if (rules.forbidsRecipe(fixed)) {
                        // The network rule wins over the player's fixed choice, as in the original.
                        result = allowed;
                    } else if (containsRecipe(allowed, fixed)) {
                        result = Collections.singletonList(fixed);
                    } else {
                        result = allowed;
                    }
                }
            }
        }
        choiceRecipeCache.put(key, result);
        return result;
    }

    private static boolean containsRecipe(List<CraftRecipe> recipes, CraftRecipe wanted) {
        if (recipes == null || wanted == null) {
            return false;
        }
        for (CraftRecipe recipe : recipes) {
            if (recipe == wanted || recipe != null && wanted.getId()
                .equals(recipe.getId())) {
                return true;
            }
        }
        return false;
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

    /** So many kinds of one slot are tried at most. */
    private static final int MAX_KINDS = 24;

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

    @SuppressWarnings("unchecked")
    private List<CraftRecipe> recipesMatching(ItemStack template) {
        if (template == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> identityCached = matchingIdentityCache.get(template);
        if (identityCached != null) {
            return identityCached;
        }
        List<CraftRecipe> result = computeRecipesMatching(template);
        matchingIdentityCache.put(template, result);
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<CraftRecipe> computeRecipesMatching(ItemStack template) {
        ItemKey lookup = ItemKey.lookup(template);
        if (lookup == null) {
            return Collections.emptyList();
        }
        Map<Object, Object> bucket = graphBucket(GB_OUTPUT_MATCH, "outputMatch");
        Object cached = bucket.get(lookup);
        if (cached != null) {
            return (List<CraftRecipe>) cached;
        }
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return Collections.emptyList();
        }
        cached = bucket.get(key);
        if (cached != null) {
            return (List<CraftRecipe>) cached;
        }
        List<CraftRecipe> found = source.recipesMatchingOutput(template);
        List<CraftRecipe> result;
        if (found == null || found.isEmpty()) {
            result = Collections.emptyList();
        } else {
            List<CraftRecipe> ordered = new ArrayList<CraftRecipe>(found.size());
            for (CraftRecipe recipe : found) {
                if (recipe != null) {
                    ordered.add(recipe);
                }
            }
            sortRecipes(ordered);
            result = Collections.unmodifiableList(ordered);
        }
        Object previous = bucket.putIfAbsent(key, result);
        return previous == null ? result : (List<CraftRecipe>) previous;
    }

    private TemplateInfo templateInfo(ItemStack template) {
        TemplateInfo identityCached = templateIdentityCache.get(template);
        if (identityCached != null) {
            return identityCached;
        }
        TemplateInfo info = computeTemplateInfoCached(template);
        templateIdentityCache.put(template, info);
        return info;
    }

    private TemplateInfo computeTemplateInfoCached(ItemStack template) {
        ItemKey lookup = ItemKey.lookup(template);
        if (lookup == null) {
            return computeTemplateInfo(template);
        }
        Map<Object, Object> bucket = graphBucket(GB_TEMPLATE, "templateInfo");
        Object cached = bucket.get(lookup);
        if (cached instanceof TemplateInfo) {
            return (TemplateInfo) cached;
        }
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return computeTemplateInfo(template);
        }
        cached = bucket.get(key);
        if (cached instanceof TemplateInfo) {
            return (TemplateInfo) cached;
        }
        TemplateInfo info = computeTemplateInfo(template);
        Object previous = bucket.putIfAbsent(key, info);
        return previous instanceof TemplateInfo ? (TemplateInfo) previous : info;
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
        ItemKey lookup = ItemKey.lookup(stack);
        if (lookup == null) {
            return null;
        }
        Map<Object, Object> bucket = graphBucket(GB_TOOL_KIND, "toolKind");
        Object cached = bucket.get(lookup);
        if (cached != null) {
            return cached == NO_TOOL_KIND ? null : (ToolKind) cached;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return null;
        }
        cached = bucket.get(key);
        if (cached != null) {
            return cached == NO_TOOL_KIND ? null : (ToolKind) cached;
        }
        ToolKind kind = ToolLogic.describeKnown(stack);
        Object stored = kind == null ? NO_TOOL_KIND : kind;
        Object previous = bucket.putIfAbsent(key, stored);
        if (previous == NO_TOOL_KIND) {
            return null;
        }
        return previous == null ? kind : (ToolKind) previous;
    }

    private ToolGroup toolGroup(Map<ToolKind, ToolGroup> groups, ToolKind kind) {
        ToolGroup group = groups.get(kind);
        if (group == null) {
            group = new ToolGroup(kind);
            groups.put(kind, group);
        }
        return group;
    }

    private static void ownOptions(ToolGroup group) {
        if (group.optionsShared) {
            group.options = new ArrayList<ItemStack>(group.options);
            group.optionKeys = new ArrayList<ItemKey>(group.optionKeys);
            group.optionsShared = false;
        }
    }

    private static void addGroupTemplate(ToolGroup group, ItemStack template, ItemKey key) {
        if (template == null || template.getItem() == null
            || template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            return;
        }
        ItemKey templateKey = key != null ? key : ItemKey.lookup(template);
        if (templateKey != null) {
            extraPristine(group).add(templateKey);
        }
    }

    private static Set<ItemKey> extraPristine(ToolGroup group) {
        if (group.pristineExtra == null) {
            group.pristineExtra = new HashSet<ItemKey>(4);
        }
        return group.pristineExtra;
    }

    private static void addGroupOption(ToolGroup group, ItemKey key, ItemStack stack) {
        if (key == null) {
            return;
        }
        if (stack != null && stack.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
            extraPristine(group).add(key);
        }
        if (group.cachedKeys.contains(key) || group.addedKeys.contains(key)) {
            return;
        }
        group.addedKeys.add(key);
        group.cachedSource = null;
        ItemStack copy = ToolLogic.copySingle(stack);
        ownOptions(group);
        group.options.add(copy);
        group.optionKeys.add(key);
    }

    private static void addCachedOptions(ToolGroup group, ToolGroupTemplate cached) {
        if (group.options.isEmpty() && !group.optionsShared) {
            group.options = cached.options;
            group.optionKeys = cached.keyList;
            group.optionsShared = true;
            group.cachedSource = cached;
        } else {
            ownOptions(group);
            group.cachedSource = null;
            group.options.addAll(cached.options);
            group.optionKeys.addAll(cached.keyList);
        }
        if (!cached.keys.isEmpty()) {
            if (group.pristineShared == null) {
                group.pristineShared = new ArrayList<Set<ItemKey>>(2);
            }
            group.pristineShared.add(cached.keys);
        }
    }

    private static ItemKey optionKeyFor(ToolGroup group, ItemStack option) {
        for (int i = 0; i < group.options.size(); i++) {
            if (group.options.get(i) == option && i < group.optionKeys.size()) {
                return group.optionKeys.get(i);
            }
        }
        return ItemKey.lookup(option);
    }

    private List<ToolTemplateRaw> sharedRawToolTemplates(ItemStack template, ItemKey key) {
        List<ToolTemplateRaw> raw = toolTemplates(
            graph.shared()
                .get(key));
        if (raw == null) {
            raw = buildRawToolTemplates(template);
            graph.shared()
                .put(key, raw);
        }
        return raw;
    }

    @SuppressWarnings("unchecked")
    private static List<ToolTemplateRaw> toolTemplates(Object shared) {
        return (List<ToolTemplateRaw>) shared;
    }

    private List<ToolTemplateRaw> buildRawToolTemplates(ItemStack template) {
        Map<ToolKind, LinkedHashMap<ItemKey, ItemStack>> byKind = new LinkedHashMap<ToolKind, LinkedHashMap<ItemKey, ItemStack>>();
        for (CraftRecipe recipe : recipesMatching(template)) {
            checkCancelled();
            if (recipe == null) {
                continue;
            }
            ItemStack output = recipe.outputView();
            if (!ToolLogic.regularMatch(template, output)) {
                continue;
            }
            ToolKind kind = toolKindKnown(output);
            ItemKey outKey = recipe.getOutputKey();
            if (kind == null || outKey == null) {
                continue;
            }
            LinkedHashMap<ItemKey, ItemStack> group = byKind.get(kind);
            if (group == null) {
                group = new LinkedHashMap<ItemKey, ItemStack>();
                byKind.put(kind, group);
            }
            if (!group.containsKey(outKey)) {
                group.put(outKey, output);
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

    @SuppressWarnings("unchecked")
    private List<ToolGroupTemplate> staticToolTemplates(ItemStack template) {
        ItemKey lookup = ItemKey.lookup(template);
        if (lookup == null) {
            return Collections.emptyList();
        }
        Map<Object, Object> bucket = graphBucket(GB_TOOL_TEMPLATES, "toolTemplates");
        Object cached = bucket.get(lookup);
        if (cached instanceof List) {
            return (List<ToolGroupTemplate>) cached;
        }
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return Collections.emptyList();
        }
        cached = bucket.get(key);
        if (cached instanceof List) {
            return (List<ToolGroupTemplate>) cached;
        }
        List<ToolTemplateRaw> rawGroups = sharedRawToolTemplates(template, key);
        List<ToolGroupTemplate> result;
        if (rawGroups.isEmpty()) {
            result = Collections.emptyList();
        } else {
            List<ToolGroupTemplate> sortedGroups = new ArrayList<ToolGroupTemplate>(rawGroups.size());
            for (ToolTemplateRaw raw : rawGroups) {
                ToolGroupTemplate group = new ToolGroupTemplate(raw.kind);
                List<Map.Entry<ItemKey, ItemStack>> entries = new ArrayList<Map.Entry<ItemKey, ItemStack>>(
                    raw.options.entrySet());
                for (Map.Entry<ItemKey, ItemStack> option : entries) {
                    group.keys.add(option.getKey());
                    group.keyList.add(option.getKey());
                    group.options.add(option.getValue());
                }
                sortedGroups.add(group);
            }
            result = Collections.unmodifiableList(sortedGroups);
        }
        Object previous = bucket.putIfAbsent(key, result);
        return previous instanceof List ? (List<ToolGroupTemplate>) previous : result;
    }

    private boolean discoverToolGroups(State state, ItemStack template, Map<ToolKind, ToolGroup> groups) {
        boolean matched = false;
        ItemKey templateKey = template.getItemDamage() == OreDictionary.WILDCARD_VALUE ? null
            : ItemKey.lookup(template);
        for (ItemKey key : matchingPoolKeys(state, template)) {
            ItemStack candidate = key.toStack(1);
            ToolKind kind = toolKindKnown(candidate);
            if (kind == null) {
                continue;
            }
            ToolGroup group = toolGroup(groups, kind);
            addGroupTemplate(group, template, templateKey);
            if (!group.cachedKeys.contains(key) && !group.addedKeys.contains(key)) {
                ownOptions(group);
                group.cachedSource = null;
                group.addedKeys.add(key);
                group.options.add(candidate);
                group.optionKeys.add(key);
                if (candidate.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
                    extraPristine(group).add(key);
                }
            }
            matched = true;
        }
        if (!matched) {
            for (ToolGroupTemplate cachedGroup : staticToolTemplates(template)) {
                ToolGroup group = toolGroup(groups, cachedGroup.kind);
                addGroupTemplate(group, template, null);
                addCachedOptions(group, cachedGroup);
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
                ItemKey key = ItemKey.of(template);
                addGroupTemplate(group, template, key);
                if (key != null) {
                    addGroupOption(group, key, template);
                }
                matched = true;
            }
        }
        return matched;
    }

    private List<ItemKey> matchingPoolKeys(State state, ItemStack template) {
        List<ItemKey> result = new ArrayList<ItemKey>();
        Item item = template.getItem();
        if (item == null) {
            return result;
        }
        for (int i = 0; i < state.produced.size(); i++) {
            ItemKey key = state.produced.keyAt(i);
            Long value = state.produced.valueAt(i);
            if (value == null || value.longValue() <= 0L || key == null || key.getItem() != item) {
                continue;
            }
            if (RecipeSource.patternMatches(template, key)) {
                result.add(key);
            }
        }
        List<ItemKey> stockCandidates = stockKeysForDamage(
            item,
            template.getItemDamage(),
            template.getItemDamage() == OreDictionary.WILDCARD_VALUE);
        for (int i = 0; i < stockCandidates.size(); i++) {
            ItemKey key = stockCandidates.get(i);
            if (stockRemaining(state, key) <= 0L) {
                continue;
            }
            if (key.hasTag() && template.stackTagCompound == null && precious(template, key.getTag())) {
                continue;
            }
            if (RecipeSource.patternMatches(template, key)) {
                result.add(key);
            }
        }
        return result;
    }

    private boolean templateAvailable(State state, ItemStack template) {
        ItemKey key = ItemKey.lookup(template);
        if (key != null
            && (machineTools.contains(key) || stockRemaining(state, key) > 0L || countOf(state.produced, key) > 0L)) {
            return true;
        }
        TemplateInfo info = templateInfo(template);
        Item item = template.getItem();
        if (item != null) {
            for (int i = 0; i < state.produced.size(); i++) {
                ItemKey producedKey = state.produced.keyAt(i);
                Long value = state.produced.valueAt(i);
                if (value != null && value.longValue() > 0L
                    && producedKey != null
                    && producedKey.getItem() == item
                    && templateMatches(template, producedKey, info)) {
                    return true;
                }
            }
            List<ItemKey> stockCandidates = stockKeysForDamage(
                item,
                template.getItemDamage(),
                anyDamage(template, info));
            for (int i = 0; i < stockCandidates.size(); i++) {
                ItemKey stockKey = stockCandidates.get(i);
                if (stockRemaining(state, stockKey) > 0L
                    && (!stockKey.hasTag() || !precious(template, stockKey.getTag()))
                    && templateMatches(template, stockKey, info)) {
                    return true;
                }
            }
        }
        for (ItemKey held : machineTools) {
            if (held != null && templateMatches(template, held, info)) {
                return true;
            }
        }
        return false;
    }

    private List<ItemKey> stockKeysForDamage(Item item, int damage, boolean anyDamage) {
        if (item == null) {
            return Collections.emptyList();
        }
        if (anyDamage) {
            List<ItemKey> keys = stockKeysByItem.get(item);
            return keys == null ? Collections.<ItemKey>emptyList() : keys;
        }
        Map<Integer, List<ItemKey>> byDamage = stockKeysByItemDamage.get(item);
        if (byDamage == null) {
            return Collections.emptyList();
        }
        List<ItemKey> keys = byDamage.get(Integer.valueOf(damage));
        return keys == null ? Collections.<ItemKey>emptyList() : keys;
    }

    private static boolean anyDamage(ItemStack template, TemplateInfo info) {
        if (template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            return true;
        }
        return info != null && info.kind != null && info.kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR;
    }

    private static boolean templateMatches(ItemStack template, ItemKey candidate, TemplateInfo info) {
        if (template == null || candidate == null) {
            return false;
        }
        if (RecipeSource.patternMatches(template, candidate)) {
            return true;
        }
        return info != null && info.kind != null
            && candidate.getItem() == info.kind.getItem()
            && ToolLogic.compatible(info.kind, candidate.toStack(1));
    }

    private static boolean templateMatches(ItemStack template, ItemStack candidate) {
        if (template == null || candidate == null) {
            return false;
        }
        if (RecipeSource.patternMatches(template, ItemKey.lookup(candidate))) {
            return true;
        }
        return ToolLogic.templateMatches(template, candidate);
    }

    private boolean toolAvailable(State state, Ingredient tool) {
        List<ItemStack> acceptedList = tool.accepted();
        for (int i = 0; i < acceptedList.size(); i++) {
            if (templateAvailable(state, acceptedList.get(i))) {
                return true;
            }
        }
        return false;
    }

    private ItemKey representativeToolKey(Ingredient tool) {
        RecipeChoices.IngredientChoice fixed = fixedIngredientChoice(tool);
        if (fixed != null && fixed.isItem()) {
            return ingredientAccepts(tool, fixed.getItem()) ? fixed.getItem() : null;
        }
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

    private long seedStockCount(ItemKey key) {
        Long value = seedStock.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    private List<ItemKey> matchingKeys(State state, ItemStack template, boolean strictNbt) {
        List<ItemKey> keys = new ArrayList<ItemKey>(4);
        Item item = template.getItem();
        TemplateInfo info = templateInfo(template);
        boolean plain = !strictNbt && info.fluidInfo == null && info.kind == null && !info.toolStack;
        for (int i = 0; i < state.produced.size(); i++) {
            ItemKey producedKey = state.produced.keyAt(i);
            Long value = state.produced.valueAt(i);
            if (value == null || value.longValue() <= 0L || producedKey == null || producedKey.getItem() != item) {
                continue;
            }
            if (plain) {
                if (RecipeSource.patternMatches(template, producedKey) && !keys.contains(producedKey)) {
                    keys.add(producedKey);
                }
                continue;
            }
            ItemStack candidate = producedKey.toStack(1);
            if ((strictNbt ? ToolLogic.exactMatch(template, candidate) : ToolLogic.templateMatches(template, candidate))
                && !keys.contains(producedKey)) {
                keys.add(producedKey);
            }
        }
        boolean allowAnyDamage = plain ? template.getItemDamage() == OreDictionary.WILDCARD_VALUE
            : anyDamage(template, info);
        List<ItemKey> stockCandidates = stockKeysForDamage(item, template.getItemDamage(), allowAnyDamage);
        for (int i = 0; i < stockCandidates.size(); i++) {
            ItemKey key = stockCandidates.get(i);
            if (stockRemaining(state, key) <= 0L) {
                continue;
            }
            if (key.hasTag() && precious(template, key.getTag())) {
                continue;
            }
            if (plain) {
                if (RecipeSource.patternMatches(template, key) && !keys.contains(key)) {
                    keys.add(key);
                }
                continue;
            }
            boolean matches = strictNbt ? key.matches(template) : templateMatches(template, key, info);
            if (matches && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private List<ItemKey> networkPreferredMaterials(List<ItemStack> templates) {
        if (templates == null || templates.size() < 2 || !rules.hasMaterialRules()) {
            return Collections.emptyList();
        }
        List<ItemKey> keys = new ArrayList<ItemKey>(templates.size());
        for (int i = 0; i < templates.size(); i++) {
            ItemStack template = templates.get(i);
            ItemKey key = template == null ? null : ItemKey.of(template);
            if (key != null && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return rules.preferredMaterials(keys);
    }

    private List<ItemStack> orderByPreference(List<ItemStack> templates, List<ItemKey> networkPreferred) {
        if (preferred.isEmpty() && networkPreferred.isEmpty() || templates.size() < 2) {
            return templates;
        }
        List<ItemStack> ordered = new ArrayList<ItemStack>(templates);
        // Collections.sort is stable, so ties keep the recipe's original order.
        Collections.sort(ordered, (first, second) -> {
            int firstRank = templatePreferenceRank(first, networkPreferred);
            int secondRank = templatePreferenceRank(second, networkPreferred);
            if (firstRank != secondRank) {
                return Integer.compare(firstRank, secondRank);
            }
            return Integer.compare(preferenceRank(first), preferenceRank(second));
        });
        return ordered;
    }

    private int templatePreferenceRank(ItemStack template, List<ItemKey> networkPreferred) {
        if (networkPreferred.isEmpty() || template == null) {
            return Integer.MAX_VALUE;
        }
        ItemKey key = ItemKey.of(template);
        if (key == null) {
            return Integer.MAX_VALUE;
        }
        for (int i = 0; i < networkPreferred.size(); i++) {
            if (networkPreferred.get(i)
                .equals(key)
                || ToolLogic.templateMatches(
                    template,
                    networkPreferred.get(i)
                        .toStack(1))) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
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

    private void sortByPreference(List<ItemKey> keys, List<ItemKey> networkPreferred) {
        if (preferred.isEmpty() && networkPreferred.isEmpty() || keys.size() < 2) {
            return;
        }
        // Collections.sort is stable, so unlisted keys keep their produced/stock order.
        Collections.sort(keys, (first, second) -> {
            int firstNet = networkPreferred.indexOf(first);
            int secondNet = networkPreferred.indexOf(second);
            if (firstNet != secondNet) {
                return Integer.compare(
                    firstNet < 0 ? Integer.MAX_VALUE : firstNet,
                    secondNet < 0 ? Integer.MAX_VALUE : secondNet);
            }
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

    private static List<CraftStep> compactSteps(List<CraftStep> steps, State state) {
        if (steps.size() < 2) {
            return steps;
        }
        List<CraftStep> merged = new ArrayList<CraftStep>(steps.size());
        Map<StepKey, Integer> byKey = new LinkedHashMap<StepKey, Integer>();
        for (CraftStep step : steps) {
            if (ToolLogic.describeKnown(
                step.getRecipe()
                    .outputView())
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
        List<CraftStep> ordered = orderSteps(merged, state);
        return ordered == null ? steps : ordered;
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

    /**
     * Orders merged steps by actually running them on the plan's initial stock: a step is ready
     * only when all its items and tools are there. Selecting the earliest ready step keeps the
     * planner's order as much as possible. Unlike waiting for every producer of an item, this also
     * handles one recipe that produces an item another recipe needs and uses what that recipe
     * makes in return (sticks and a saw, for example).
     */
    private static List<CraftStep> orderSteps(List<CraftStep> steps, State state) {
        int size = steps.size();
        Map<ItemKey, Long> available = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : state.taken.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                addMap(
                    available,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        for (Map.Entry<ItemKey, Long> entry : state.missingItems.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                addMap(
                    available,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        Set<ToolKind> heldTools = new HashSet<ToolKind>();
        for (ItemKey key : new ArrayList<ItemKey>(available.keySet())) {
            ToolKind kind = toolKindOf(key);
            if (kind != null) {
                heldTools.add(kind);
            }
        }
        ItemStack[] outputs = new ItemStack[size];
        ToolKind[] outputTools = new ToolKind[size];
        Set<ToolKind> producedToolKinds = new HashSet<ToolKind>();
        for (int i = 0; i < size; i++) {
            ItemKey output = steps.get(i)
                .getRecipe()
                .getOutputKey();
            if (output == null) {
                continue;
            }
            ItemStack stack = output.toStack(1);
            outputs[i] = stack;
            ToolKind kind = toolKindOf(output);
            outputTools[i] = kind;
            if (kind != null) {
                producedToolKinds.add(kind);
            }
        }
        boolean[] done = new boolean[size];
        List<CraftStep> ordered = new ArrayList<CraftStep>(size);
        for (int count = 0; count < size; count++) {
            int pick = -1;
            for (int i = 0; i < size; i++) {
                if (!done[i] && stepReady(steps.get(i), i, outputs, available, heldTools, producedToolKinds)) {
                    pick = i;
                    break;
                }
            }
            if (pick < 0) {
                return null;
            }
            CraftStep step = steps.get(pick);
            done[pick] = true;
            for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                .entrySet()) {
                long left = countOf(available, entry.getKey()) - entry.getValue()
                    .longValue();
                if (left > 0L) {
                    available.put(entry.getKey(), Long.valueOf(left));
                } else {
                    available.remove(entry.getKey());
                }
            }
            ItemKey output = step.getRecipe()
                .getOutputKey();
            if (output != null) {
                addMap(
                    available,
                    output,
                    Math.multiplyExact(
                        step.getTimes(),
                        (long) step.getRecipe()
                            .getOutputCount()));
            }
            if (outputTools[pick] != null) {
                heldTools.add(outputTools[pick]);
            }
            ordered.add(step);
        }
        return ordered;
    }

    private static ToolKind toolKindOf(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return null;
        }
        try {
            return ToolLogic.describeKnown(key.toStack(1));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static boolean stepReady(CraftStep step, int index, ItemStack[] outputs, Map<ItemKey, Long> available,
        Set<ToolKind> heldTools, Set<ToolKind> producedToolKinds) {
        for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
            .entrySet()) {
            if (countOf(available, entry.getKey()) < entry.getValue()
                .longValue()) {
                return false;
            }
        }
        for (ToolKind kind : step.getToolUses()
            .keySet()) {
            if (producedToolKinds.contains(kind) && !heldTools.contains(kind)) {
                return false;
            }
        }
        for (Ingredient tool : step.getRecipe()
            .getTools()) {
            boolean madeByStep = false;
            for (int i = 0; i < outputs.length; i++) {
                if (i != index && outputs[i] != null && tool.matches(outputs[i])) {
                    madeByStep = true;
                    break;
                }
            }
            if (!madeByStep) {
                // A kept tool with no craft step is already in stock.
                continue;
            }
            boolean held = false;
            for (Map.Entry<ItemKey, Long> entry : available.entrySet()) {
                if (entry.getValue()
                    .longValue() > 0L && tool.matches(
                        entry.getKey()
                            .toStack(1))) {
                    held = true;
                    break;
                }
            }
            if (!held) {
                return false;
            }
        }
        return true;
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
            state.fluidLoadedForWrite()
                .add(fluid);
            state.fluidRemainingForWrite()
                .put(fluid, Long.valueOf(amount));
        }
        return countOf(state.fluidRemaining, fluid);
    }

    private long consumeFluid(State state, FluidKey fluid, long amount) {
        long available = countOf(state.fluidRemaining, fluid);
        long actual = Math.min(available, amount);
        if (actual > 0L) {
            decrementFluid(state.fluidRemainingForWrite(), fluid, actual);
            addMapFluid(state.fluidConsumedForWrite(), fluid, actual);
            state.rawCost += (double) actual * fluidWeight(fluid);
        }
        return actual;
    }

    private long fluidTotalAvailable(State state, FluidKey fluid) {
        if (fluid == null) {
            return 0L;
        }
        return Math.addExact(countOf(state.fluidProduced, fluid), fluidAvailable(state, fluid));
    }

    private static void addProducedFluid(State state, FluidKey fluid, long amount, boolean extra) {
        if (fluid == null || amount <= 0L) {
            return;
        }
        addMapFluid(state.fluidProducedForWrite(), fluid, amount);
        if (extra) {
            addMapFluid(state.fluidExtrasForWrite(), fluid, amount);
        }
    }

    /** Consumes produced fluid first, then network storage; returns the amount really used. */
    private long consumeFluidAny(State state, FluidKey fluid, long amount, Contribution contribution) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long fromProduced = Math.min(countOf(state.fluidProduced, fluid), remaining);
        if (fromProduced > 0L) {
            decrementFluid(state.fluidProducedForWrite(), fluid, fromProduced);
            if (state.fluidExtras.containsKey(fluid)) {
                decrementFluid(state.fluidExtrasForWrite(), fluid, fromProduced);
            }
            remaining -= fromProduced;
        }
        long fromStore = consumeFluid(state, fluid, remaining);
        remaining -= fromStore;
        long used = amount - remaining;
        if (contribution != null && used > 0L) {
            contribution.addFluid(fluid, used);
        }
        return used;
    }

    /**
     * Makes sure the fluid amount is available, either from earlier steps/store or by running
     * recipes that give it. Produced fluid stays available for other steps and later use.
     */
    private Outcome ensureFluidAvailable(State state, FluidKey fluid, long needed, int depth) {
        checkCancelled();
        if (needed <= 0L) {
            return Outcome.success(state, new Contribution());
        }
        if (fluid == null) {
            return collecting ? lackingFluid(state, null, needed) : Outcome.failure(Failure.lacking());
        }
        if (depth > MAX_DEPTH) {
            return Outcome.failure(Failure.limit(PlanProblem.DEPTH_LIMIT));
        }
        long available = fluidTotalAvailable(state, fluid);
        if (available >= needed) {
            return Outcome.success(state, new Contribution());
        }
        if (state.fluidPath.contains(fluid)) {
            pathHits++;
            return Outcome.failure(Failure.cycle());
        }
        long shortage = needed - available;
        if (collecting) {
            if (reachable == null || reachable.canMakeFluid(fluid)) {
                Outcome possible = tryPossible(() -> ensureFluidAvailable(state, fluid, needed, depth));
                if (possible.isSuccess()) {
                    return possible;
                }
            }
        }
        List<CraftRecipe> recipes = recipesForFluid(fluid);
        if (recipes.isEmpty()) {
            return collecting ? lackingFluid(state, fluid, shortage) : Outcome.failure(Failure.lacking());
        }
        State bestState = null;
        Quality bestQuality = null;
        double baseMaterialCost = collecting ? 0.0D : materialCost(state);
        double baseMissing = collecting ? stateMissingWeight(state) : 0.0D;
        boolean safeMissingBound = collecting && fluidStore == FluidStore.empty()
            && state.produced.isEmpty()
            && state.extras.isEmpty()
            && state.activeTools.isEmpty()
            && state.fluidProduced.isEmpty()
            && state.fluidExtras.isEmpty();
        int tried = 0;
        int tryLimit = collecting ? Math.min(COLLECT_RECIPES, MAX_FLUID_RECIPES) : MAX_FLUID_RECIPES;
        for (CraftRecipe recipe : recipes) {
            checkCancelled();
            if (recipe == null || !recipe.isMachineRecipe() && !recipe.hasItemOutput()) {
                continue;
            }
            if (recipe.isMachineRecipe() && machineTiming(recipe) == null) {
                continue;
            }
            if (recipe.getFluidInputs()
                .containsKey(fluid)) {
                // A recipe consuming the fluid it makes cannot create the first amount.
                continue;
            }
            long out = recipe.getFluidOutputAmount(fluid);
            if (out <= 0L) {
                continue;
            }
            if (!collecting && !recipeCanBePossible(recipe)) {
                continue;
            }
            if (tried >= tryLimit) {
                break;
            }
            tried++;
            long times = ceilDiv(shortage, out);
            if (!collecting) {
                double least = baseMaterialCost + fluidRecipeLowerBound(recipe, state, fluid) * (double) times;
                if (least > ceiling + COST_MARGIN
                    || bestQuality != null && least > bestQuality.materialCost + COST_MARGIN) {
                    continue;
                }
            } else if (bestQuality != null && safeMissingBound && !recipe.hasTools()) {
                double lower = baseMissing + gap(recipe) * (double) times;
                if (lower > bestQuality.missing + COST_MARGIN) {
                    continue;
                }
            }
            long beforeVisited = visited;
            long beforeWorked = worked;
            long beforeBetter = betterWork;
            long beforeLimit = visitLimit;
            double outerCeiling = ceiling;
            if (!collecting && bestQuality != null && !recipe.hasChanceOutputs() && !recipe.hasChanceFluidOutputs()) {
                ceiling = Math.min(ceiling, bestQuality.materialCost);
            }
            visitLimit = Math.min(beforeLimit, beforeVisited + FLUID_ATTEMPT_VISITED);
            Outcome made;
            try {
                made = runFluidRecipe(state, fluid, recipe, times, depth);
            } finally {
                ceiling = outerCeiling;
                visitLimit = beforeLimit;
            }
            if (!made.isSuccess()) {
                // A failed fluid chain must not use up the work of the item search around it.
                visited = Math.min(visited, beforeVisited);
                worked = Math.min(worked, beforeWorked + 1L);
                betterWork = Math.min(betterWork, beforeBetter);
                continue;
            }
            Quality candidate = quality(made.state)
                .withRank(rankWithFlow(recipe, rules.recipeRank(recipe.getOutputKey(), recipe)));
            if (bestQuality == null || candidate.betterThan(bestQuality)) {
                bestState = made.state;
                bestQuality = candidate;
            }
            if (!collecting && anyWay) {
                break;
            }
        }
        if (bestState != null) {
            return Outcome.success(bestState, new Contribution());
        }
        return collecting ? lackingFluid(state, fluid, shortage) : Outcome.failure(Failure.lacking());
    }

    private double fluidRecipeLowerBound(CraftRecipe recipe, State state, FluidKey primaryFluid) {
        double cost = recipeLowerBoundPerRun(recipe, state);
        ItemKey output = recipe.getOutputKey();
        if (output != null && recipe.getOutputCount() > 0) {
            cost -= (double) recipe.getOutputCount() * materialValue(output);
        }
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidOutputs()
            .entrySet()) {
            FluidKey fluid = entry.getKey();
            if (fluid == null || entry.getValue() == null || fluid.equals(primaryFluid)) {
                continue;
            }
            long out = entry.getValue()
                .longValue();
            Long consumed = recipe.getFluidInputs()
                .get(fluid);
            long net = out - Math.min(out, consumed == null ? 0L : consumed.longValue());
            if (net > 0L) {
                cost -= (double) net * fluidWeight(fluid);
            }
        }
        return cost;
    }

    private Outcome lackingFluid(State state, FluidKey fluid, long missing) {
        if (!collecting) {
            return Outcome.failure(Failure.lacking());
        }
        State next = state.copy();
        if (fluid != null && missing > 0L) {
            addMissingFluid(next, fluid, missing);
            addMapFluid(next.fluidProducedForWrite(), fluid, missing);
        }
        return Outcome.success(next, new Contribution());
    }

    @SuppressWarnings("unchecked")
    private List<CraftRecipe> recipesForFluid(FluidKey fluid) {
        if (fluid == null) {
            return Collections.emptyList();
        }
        Map<Object, Object> bucket = rules.isEmpty() ? answerBucket(AB_FLUID, "fluidRecipes") : null;
        Object cached = bucket == null ? fluidRecipeCache.get(fluid) : bucket.get(fluid);
        if (cached == null) {
            List<CraftRecipe> found = source.recipesForFluid(fluid);
            List<CraftRecipe> result;
            if (found == null || found.isEmpty()) {
                result = Collections.emptyList();
            } else {
                List<CraftRecipe> ordered = new ArrayList<CraftRecipe>(found.size());
                for (CraftRecipe recipe : found) {
                    if (recipe != null) {
                        ordered.add(recipe);
                    }
                }
                if (!rules.isEmpty()) {
                    Map<ItemKey, List<CraftRecipe>> byOutput = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
                    for (CraftRecipe recipe : ordered) {
                        ItemKey output = recipe.getOutputKey();
                        if (output != null) {
                            List<CraftRecipe> group = byOutput.get(output);
                            if (group == null) {
                                group = new ArrayList<CraftRecipe>();
                                byOutput.put(output, group);
                            }
                            group.add(recipe);
                        }
                    }
                    List<CraftRecipe> filtered = new ArrayList<CraftRecipe>(ordered.size());
                    for (CraftRecipe recipe : ordered) {
                        ItemKey output = recipe.getOutputKey();
                        if (output == null) {
                            String type = recipe.getMachineType();
                            if (type != null && rules.forbidsMachine(type, type)) {
                                continue;
                            }
                            filtered.add(recipe);
                            continue;
                        }
                        List<CraftRecipe> group = byOutput.get(output);
                        List<CraftRecipe> allowed = rules.applyTo(output, group);
                        if (containsRecipe(allowed, recipe)) {
                            filtered.add(recipe);
                        }
                    }
                    ordered = filtered;
                }
                final State empty = new State();
                Collections.sort(ordered, (first, second) -> {
                    int firstRank = rankWithFlow(first, rules.recipeRank(first.getOutputKey(), first));
                    int secondRank = rankWithFlow(second, rules.recipeRank(second.getOutputKey(), second));
                    if (firstRank != secondRank) {
                        return Integer.compare(firstRank, secondRank);
                    }
                    double firstAmount = Math.max(1L, first.getFluidOutputAmount(fluid));
                    double secondAmount = Math.max(1L, second.getFluidOutputAmount(fluid));
                    int order = Double.compare(
                        recipeLowerBoundPerRun(first, empty) / firstAmount,
                        recipeLowerBoundPerRun(second, empty) / secondAmount);
                    return order != 0 ? order : recipeSignature(first).compareTo(recipeSignature(second));
                });
                result = Collections.unmodifiableList(ordered);
            }
            cached = result;
            if (bucket == null) {
                fluidRecipeCache.put(fluid, result);
            } else {
                Object previous = bucket.putIfAbsent(fluid, result);
                if (previous != null) {
                    cached = previous;
                }
            }
        }
        return (List<CraftRecipe>) cached;
    }

    private Outcome runFluidRecipe(State state, FluidKey fluid, CraftRecipe recipe, long times, int depth) {
        State trial = state.copy();
        trial.fluidPathForWrite()
            .add(fluid);
        ItemKey itemOutput = recipe.getOutputKey();
        if (itemOutput != null) {
            trial.pathForWrite()
                .add(itemOutput);
        }
        for (Ingredient tool : keptTools(recipe)) {
            if (toolAvailableForChoice(trial, tool)) {
                continue;
            }
            Outcome supplied = supplyMachineTool(trial, tool, depth + 1);
            if (!supplied.isSuccess()) {
                return supplied;
            }
            trial = supplied.state;
        }
        Contribution contribution = new Contribution();
        for (Ingredient ingredient : recipe.getIngredients()) {
            Outcome supplied = supplyIngredient(trial, ingredient, times, depth + 1, !recipe.isMachineRecipe());
            if (!supplied.isSuccess()) {
                return supplied;
            }
            trial = supplied.state;
            contribution.merge(supplied.contribution);
            if (!collecting && materialCost(trial) > ceiling) {
                return Outcome.failure(Failure.lacking());
            }
        }
        for (Map.Entry<FluidKey, Long> input : recipe.getFluidInputs()
            .entrySet()) {
            long need = Math.multiplyExact(
                input.getValue()
                    .longValue(),
                times);
            Outcome supplied = ensureFluidAvailable(trial, input.getKey(), need, depth + 1);
            if (!supplied.isSuccess()) {
                return supplied;
            }
            trial = supplied.state;
            long used = consumeFluidAny(trial, input.getKey(), need, contribution);
            if (used < need) {
                if (!collecting) {
                    return Outcome.failure(Failure.lacking());
                }
                addMissingFluid(trial, input.getKey(), need - used);
            }
            if (!collecting && materialCost(trial) > ceiling) {
                return Outcome.failure(Failure.lacking());
            }
        }
        if (itemOutput != null) {
            long count = Math.multiplyExact((long) recipe.getOutputCount(), times);
            addProduced(trial, itemOutput, count);
            addMap(trial.extrasForWrite(), itemOutput, count);
        }
        addGuaranteedFluidOutputs(trial, recipe, times, fluid);
        addRecipeReturns(trial, recipe, times);
        if (recipe.isMachineRecipe()) {
            PlanEnvironment.MachineTiming timing = machineTiming(recipe);
            trial.timeTicks += timing.getTicksPerRun() * (double) times;
            trial.energyEu += timing.getEnergyPerRun() * (double) times;
            trial.timeUnknown |= recipe.getDurationTicks() <= 0;
        } else {
            trial.timeTicks += environment.tableTicks(times);
        }
        trial.stepsForWrite()
            .add(new CraftStep(recipe, times, contribution.items(), contribution.fluids(), contribution.tools()));
        trial.crafts = Math.addExact(trial.crafts, times);
        trial.fluidPathForWrite()
            .remove(fluid);
        if (itemOutput != null) {
            trial.pathForWrite()
                .remove(itemOutput);
        }
        return Outcome.success(trial, contribution);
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
        long stock = countOf(initialStock, key);
        if (stock > 0L) {
            return 1.0D / (double) stock;
        }
        double cost = reachable.cost(key);
        return cost < Double.POSITIVE_INFINITY ? cost : 1.0D;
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
                    cheapest = Math.min(cheapest, materialValue(key));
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
        Map<Object, Object> bucket = graphBucket(GB_IS_TOOL, "isToolItem");
        Object cached = bucket.get(key);
        if (cached instanceof Boolean) {
            return ((Boolean) cached).booleanValue();
        }
        boolean tool;
        try {
            tool = ToolLogic.isToolStack(key.toStack(1));
        } catch (RuntimeException ignored) {
            tool = false;
        }
        Boolean answer = Boolean.valueOf(tool);
        Object previous = bucket.putIfAbsent(key, answer);
        return previous instanceof Boolean ? ((Boolean) previous).booleanValue() : tool;
    }

    private double materialCost(State state) {
        double cost = state.rawCost;
        for (int i = 0; i < state.extras.size(); i++) {
            ItemKey key = state.extras.keyAt(i);
            Long value = state.extras.valueAt(i);
            if (key != null && value != null && value.longValue() > 0L) {
                cost -= (double) value.longValue() * materialValue(key);
            }
        }
        for (int i = 0; i < state.fluidExtras.size(); i++) {
            FluidKey key = state.fluidExtras.keyAt(i);
            Long value = state.fluidExtras.valueAt(i);
            if (key != null && value != null && value.longValue() > 0L) {
                cost -= (double) value.longValue() * fluidWeight(key);
            }
        }
        return cost;
    }

    /** Adds every guaranteed fluid output as a real availability, crediting unused byproducts. */
    private void addGuaranteedFluidOutputs(State state, CraftRecipe recipe, long times, FluidKey primaryFluid) {
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidOutputs()
            .entrySet()) {
            FluidKey fluid = entry.getKey();
            if (fluid == null || entry.getValue() == null) {
                continue;
            }
            long out = Math.multiplyExact(
                entry.getValue()
                    .longValue(),
                times);
            Long consumed = recipe.getFluidInputs()
                .get(fluid);
            long in = consumed == null ? 0L : Math.multiplyExact(consumed.longValue(), times);
            long net = out - Math.min(out, in);
            if (net > 0L) {
                boolean extra = primaryFluid == null || !primaryFluid.equals(fluid);
                addProducedFluid(state, fluid, net, extra);
            }
        }
    }

    private void addRecipeReturns(State state, CraftRecipe recipe, long times) {
        for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
            if (output == null || output.getChance() <= 0) {
                continue;
            }
            long count = Math.multiplyExact((long) output.getCount(), times);
            if (output.getChance() >= 10000) {
                addProduced(state, output.getItem(), count);
                addMap(state.extrasForWrite(), output.getItem(), count);
            } else {
                double expected = (double) count * (double) output.getChance() / 10000.0D;
                state.rawCost -= expected * materialValue(output.getItem());
            }
        }
        for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
            if (output == null || output.getChance() <= 0 || output.getChance() >= 10000) {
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
        if (remaining > 0L && toolCrafting) {
            long need = countOf(reserved, key);
            long main = countOf(state.mainTaken, key);
            long stillReserved = need > main ? need - main : 0L;
            remaining = Math.max(0L, remaining - stillReserved);
        }
        if (remaining > 0L && tags != null) {
            remaining = allowedStockByTags(key, remaining);
        }
        if (remaining > 0L) {
            state.stockSeen++;
        }
        return remaining;
    }

    private long consumeStock(State state, ItemKey key, long amount) {
        long available = stockRemaining(state, key);
        if (tags != null && available > 0L) {
            available = allowedStockByTags(key, available);
            if (available > 0L && !isToolItem(key)) {
                ItemStack stack = key.toStack(1);
                io.github.miguelsilvaporto.sccport.tag.TagRule rule = tagRuleFor(stack);
                if (rule.getKind() == io.github.miguelsilvaporto.sccport.tag.TagRule.Kind.KEEP_ITEMS) {
                    available = Math.max(0L, available - (long) rule.getAmount());
                    if (available <= 0L) {
                        noteTagBlock(stack, rule);
                    }
                }
            }
        }
        long actual = Math.min(available, amount);
        if (actual > 0L) {
            addMap(state.takenForWrite(), key, actual);
            state.takenTotal = Math.addExact(state.takenTotal, actual);
            if (!toolCrafting) {
                addMap(state.mainTakenForWrite(), key, actual);
            }
            if (!isToolItem(key)) {
                state.rawCost += (double) actual * itemWeight(key);
            }
        }
        return actual;
    }

    private static void decrementProduced(State state, ItemKey key, long amount) {
        decrement(state.producedForWrite(), key, amount);
        if (state.extras.containsKey(key)) {
            decrement(state.extrasForWrite(), key, amount);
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

    private MissingKind missingKind(ItemKey key) {
        return graph == null ? source.missingKind(key) : graph.missingKind(source, key);
    }

    private double stateMissingWeight(State state) {
        double missing = 0.0D;
        for (int i = 0; i < state.missingItems.size(); i++) {
            ItemKey key = state.missingItems.keyAt(i);
            Long amount = state.missingItems.valueAt(i);
            missing += missingKind(key).weightOf(key) * amount.doubleValue();
        }
        for (int i = 0; i < state.missingFluids.size(); i++) {
            Long amount = state.missingFluids.valueAt(i);
            missing += MissingKind.RAW.weight * amount.doubleValue() / RecipeGraph.MB_PER_PIECE;
        }
        return missing;
    }

    private Quality quality(State state) {
        double missing = stateMissingWeight(state);
        return new Quality(
            missing,
            materialCost(state),
            state.timeTicks,
            state.timeUnknown,
            state.energyEu,
            state.toolWear,
            state.takenTotal,
            state.crafts,
            state.steps.size());
    }

    private static boolean ingredientIsToolOnly(Ingredient ingredient) {
        for (ItemStack accepted : ingredient.accepted()) {
            if (accepted == null || accepted.getItem() == null || !ToolLogic.isToolStack(accepted)) {
                return false;
            }
        }
        return true;
    }

    private static void addProduced(State state, ItemKey key, long amount) {
        if (amount > 0L) {
            addMap(state.producedForWrite(), key, amount);
        }
    }

    private static void addMissingItem(State state, ItemKey key, long amount) {
        if (amount > 0L) {
            addMap(state.missingItemsForWrite(), key, amount);
        }
    }

    private static void addMissingFluid(State state, FluidKey fluid, long amount) {
        if (amount > 0L) {
            addMapFluid(state.missingFluidsForWrite(), fluid, amount);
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
        Map<ToolKind, ToolCounter> counters = state.toolCountersForWrite();
        ToolCounter counter = counters.get(kind);
        if (counter == null) {
            counter = new ToolCounter();
            counters.put(kind, counter);
        }
        return counter;
    }

    private static ToolDetailState toolDetail(State state, ItemStack stack, ToolKind kind) {
        ItemKey key = ToolLogic.normalizedToolKey(stack, kind);
        if (key == null) {
            return null;
        }
        Map<ItemKey, ToolDetailState> details = state.toolDetailsForWrite();
        ToolDetailState detail = details.get(key);
        if (detail == null) {
            detail = new ToolDetailState(key, ToolLogic.materialName(stack));
            details.put(key, detail);
        }
        return detail;
    }

    private static ToolDetailState toolDetail(State state, ItemKey key, ToolKind kind) {
        if (key == null) {
            return null;
        }
        return toolDetail(state, key.toStack(1), kind);
    }

    private static void toolSources(ToolDetailState detail, Selection selected, long copies) {
        if (detail == null || copies <= 0L) {
            return;
        }
        if (selected.fromProduced) {
            detail.made = Math.addExact(detail.made, copies);
        } else {
            detail.taken = Math.addExact(detail.taken, copies);
        }
    }

    private static List<ToolDetail> toolDetails(State state, List<CraftStep> steps) {
        Map<ItemKey, Map<ItemKey, Long>> costs = new LinkedHashMap<ItemKey, Map<ItemKey, Long>>();
        for (CraftStep step : steps) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe == null) {
                continue;
            }
            ItemStack output = recipe.outputView();
            ToolKind kind = ToolLogic.describeKnown(output);
            ItemKey outputKey = ToolLogic.normalizedToolKey(output, kind);
            if (outputKey == null) {
                continue;
            }
            boolean tool = kind != null || ToolLogic.isToolStack(output) || state.toolDetails.containsKey(outputKey);
            if (!tool) {
                continue;
            }
            Map<ItemKey, Long> cost = costs.get(outputKey);
            if (cost == null) {
                cost = new LinkedHashMap<ItemKey, Long>();
                costs.put(outputKey, cost);
            }
            for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                .entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    addMap(
                        cost,
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
        }
        List<ToolDetail> result = new ArrayList<ToolDetail>(state.toolDetails.size());
        for (ToolDetailState detail : state.toolDetails.values()) {
            Map<ItemKey, Long> cost = costs.get(detail.tool);
            result.add(
                new ToolDetail(
                    detail.tool,
                    detail.material,
                    detail.uses,
                    detail.taken,
                    detail.made,
                    detail.broken,
                    detail.returned,
                    cost == null ? Collections.<ItemKey, Long>emptyMap() : cost));
        }
        for (Map.Entry<ItemKey, Map<ItemKey, Long>> entry : costs.entrySet()) {
            if (!state.toolDetails.containsKey(entry.getKey())) {
                result.add(
                    new ToolDetail(
                        entry.getKey(),
                        ToolLogic.materialName(
                            entry.getKey()
                                .toStack(1)),
                        0L,
                        0L,
                        0L,
                        0L,
                        0L,
                        entry.getValue()));
            }
        }
        return result;
    }

    private static final class State {

        private static final int OWN_TAKEN = 1;
        private static final int OWN_MAIN_TAKEN = 1 << 1;
        private static final int OWN_PRODUCED = 1 << 2;
        private static final int OWN_FLUID_REMAINING = 1 << 3;
        private static final int OWN_FLUID_LOADED = 1 << 4;
        private static final int OWN_FLUID_CONSUMED = 1 << 5;
        private static final int OWN_FLUID_PRODUCED = 1 << 6;
        private static final int OWN_FLUID_EXTRAS = 1 << 7;
        private static final int OWN_FLUID_PATH = 1 << 8;
        private static final int OWN_MISSING_ITEMS = 1 << 9;
        private static final int OWN_MISSING_FLUIDS = 1 << 10;
        private static final int OWN_STEPS = 1 << 11;
        private static final int OWN_PATH = 1 << 12;
        private static final int OWN_USED_TOOL_STATES = 1 << 13;
        private static final int OWN_DELIVERED = 1 << 14;
        private static final int OWN_EXTRAS = 1 << 15;
        private static final int OWN_TOOL_VALUES = 1 << 16;
        private static final int OWN_TOOL_COUNTERS = 1 << 17;
        private static final int OWN_TOOL_DETAILS = 1 << 18;
        private static final int ALL_SHARED = (1 << 19) - 1;

        SmallMap<ItemKey, Long> taken;
        SmallMap<ItemKey, Long> mainTaken;
        SmallMap<ItemKey, Long> produced;
        SmallMap<FluidKey, Long> fluidRemaining;
        SmallSet<FluidKey> fluidLoaded;
        SmallMap<FluidKey, Long> fluidConsumed;
        SmallMap<FluidKey, Long> fluidProduced;
        SmallMap<FluidKey, Long> fluidExtras;
        SmallSet<FluidKey> fluidPath;
        SmallMap<ItemKey, Long> missingItems;
        SmallMap<FluidKey, Long> missingFluids;
        List<CraftStep> steps;
        final List<ActiveTool> activeTools = new ArrayList<ActiveTool>();
        SmallMap<ToolKind, ToolCounter> toolCounters;
        SmallMap<ItemKey, ToolDetailState> toolDetails;
        SmallSet<ItemKey> path;
        SmallSet<ItemKey> usedToolStates;
        SmallMap<ItemKey, Long> delivered;
        SmallMap<ItemKey, Long> extras;
        SmallMap<ItemKey, Double> toolValues;
        Set<ItemKey> pathTypesCache;
        ItemKey[] beingMadeTypes;
        ItemKey[] beingMadeKeys;
        int beingMadeSize;
        boolean beingMadeComputed;
        private int ownedMask;
        long takenTotal;
        long crafts;
        long stockSeen;
        long fluidTouches;
        double rawCost;
        double timeTicks;
        /** True when a step does not tell how long it takes. */
        boolean timeUnknown;
        double energyEu;
        double toolWear;

        /** True when nothing was taken or made yet. */
        boolean hasFullStock() {
            return taken.isEmpty() && produced.isEmpty() && fluidConsumed.isEmpty() && activeTools.isEmpty();
        }

        boolean hasMissing() {
            return !missingItems.isEmpty() || !missingFluids.isEmpty();
        }

        State() {
            taken = new SmallMap<ItemKey, Long>();
            mainTaken = new SmallMap<ItemKey, Long>();
            produced = new SmallMap<ItemKey, Long>();
            fluidRemaining = new SmallMap<FluidKey, Long>();
            fluidLoaded = new SmallSet<FluidKey>();
            fluidConsumed = new SmallMap<FluidKey, Long>();
            fluidProduced = new SmallMap<FluidKey, Long>();
            fluidExtras = new SmallMap<FluidKey, Long>();
            fluidPath = new SmallSet<FluidKey>();
            missingItems = new SmallMap<ItemKey, Long>();
            missingFluids = new SmallMap<FluidKey, Long>();
            steps = new ArrayList<CraftStep>();
            path = new SmallSet<ItemKey>();
            usedToolStates = new SmallSet<ItemKey>();
            delivered = new SmallMap<ItemKey, Long>();
            extras = new SmallMap<ItemKey, Long>();
            toolValues = new SmallMap<ItemKey, Double>();
            toolCounters = new SmallMap<ToolKind, ToolCounter>();
            toolDetails = new SmallMap<ItemKey, ToolDetailState>();
            ownedMask = ALL_SHARED;
        }

        private Map<ToolKind, ToolCounter> toolCountersForWrite() {
            if ((ownedMask & OWN_TOOL_COUNTERS) == 0) {
                SmallMap<ToolKind, ToolCounter> copy = new SmallMap<ToolKind, ToolCounter>();
                for (int i = 0; i < toolCounters.size(); i++) {
                    copy.put(
                        toolCounters.keyAt(i),
                        toolCounters.valueAt(i)
                            .copy());
                }
                toolCounters = copy;
                ownedMask |= OWN_TOOL_COUNTERS;
            }
            return toolCounters;
        }

        private Map<ItemKey, ToolDetailState> toolDetailsForWrite() {
            if ((ownedMask & OWN_TOOL_DETAILS) == 0) {
                SmallMap<ItemKey, ToolDetailState> copy = new SmallMap<ItemKey, ToolDetailState>();
                for (int i = 0; i < toolDetails.size(); i++) {
                    copy.put(
                        toolDetails.keyAt(i),
                        toolDetails.valueAt(i)
                            .copy());
                }
                toolDetails = copy;
                ownedMask |= OWN_TOOL_DETAILS;
            }
            return toolDetails;
        }

        private State(boolean sharedCopy) {
            ownedMask = 0;
        }

        private Map<ItemKey, Long> takenForWrite() {
            if ((ownedMask & OWN_TAKEN) == 0) {
                taken = SmallMap.copyOf(taken);
                ownedMask |= OWN_TAKEN;
            }
            return taken;
        }

        private Map<ItemKey, Long> mainTakenForWrite() {
            if ((ownedMask & OWN_MAIN_TAKEN) == 0) {
                mainTaken = SmallMap.copyOf(mainTaken);
                ownedMask |= OWN_MAIN_TAKEN;
            }
            return mainTaken;
        }

        private Map<ItemKey, Long> producedForWrite() {
            if ((ownedMask & OWN_PRODUCED) == 0) {
                produced = SmallMap.copyOf(produced);
                ownedMask |= OWN_PRODUCED;
            }
            invalidateBeingMade();
            return produced;
        }

        private Map<FluidKey, Long> fluidRemainingForWrite() {
            if ((ownedMask & OWN_FLUID_REMAINING) == 0) {
                fluidRemaining = SmallMap.copyOf(fluidRemaining);
                ownedMask |= OWN_FLUID_REMAINING;
            }
            return fluidRemaining;
        }

        private Set<FluidKey> fluidLoadedForWrite() {
            if ((ownedMask & OWN_FLUID_LOADED) == 0) {
                fluidLoaded = SmallSet.copyOf(fluidLoaded);
                ownedMask |= OWN_FLUID_LOADED;
            }
            return fluidLoaded;
        }

        private Map<FluidKey, Long> fluidConsumedForWrite() {
            if ((ownedMask & OWN_FLUID_CONSUMED) == 0) {
                fluidConsumed = SmallMap.copyOf(fluidConsumed);
                ownedMask |= OWN_FLUID_CONSUMED;
            }
            return fluidConsumed;
        }

        private Map<FluidKey, Long> fluidProducedForWrite() {
            if ((ownedMask & OWN_FLUID_PRODUCED) == 0) {
                fluidProduced = SmallMap.copyOf(fluidProduced);
                ownedMask |= OWN_FLUID_PRODUCED;
            }
            return fluidProduced;
        }

        private Map<FluidKey, Long> fluidExtrasForWrite() {
            if ((ownedMask & OWN_FLUID_EXTRAS) == 0) {
                fluidExtras = SmallMap.copyOf(fluidExtras);
                ownedMask |= OWN_FLUID_EXTRAS;
            }
            return fluidExtras;
        }

        private Set<FluidKey> fluidPathForWrite() {
            if ((ownedMask & OWN_FLUID_PATH) == 0) {
                fluidPath = SmallSet.copyOf(fluidPath);
                ownedMask |= OWN_FLUID_PATH;
            }
            return fluidPath;
        }

        private Map<ItemKey, Long> missingItemsForWrite() {
            if ((ownedMask & OWN_MISSING_ITEMS) == 0) {
                missingItems = SmallMap.copyOf(missingItems);
                ownedMask |= OWN_MISSING_ITEMS;
            }
            return missingItems;
        }

        private Map<FluidKey, Long> missingFluidsForWrite() {
            if ((ownedMask & OWN_MISSING_FLUIDS) == 0) {
                missingFluids = SmallMap.copyOf(missingFluids);
                ownedMask |= OWN_MISSING_FLUIDS;
            }
            return missingFluids;
        }

        private List<CraftStep> stepsForWrite() {
            if ((ownedMask & OWN_STEPS) == 0) {
                steps = new ArrayList<CraftStep>(steps);
                ownedMask |= OWN_STEPS;
            }
            return steps;
        }

        private Set<ItemKey> pathForWrite() {
            if ((ownedMask & OWN_PATH) == 0) {
                path = SmallSet.copyOf(path);
                ownedMask |= OWN_PATH;
            }
            pathTypesCache = null;
            invalidateBeingMade();
            return path;
        }

        private void invalidateBeingMade() {
            beingMadeComputed = false;
        }

        private Set<ItemKey> usedToolStatesForWrite() {
            if ((ownedMask & OWN_USED_TOOL_STATES) == 0) {
                usedToolStates = SmallSet.copyOf(usedToolStates);
                ownedMask |= OWN_USED_TOOL_STATES;
            }
            return usedToolStates;
        }

        private Map<ItemKey, Long> deliveredForWrite() {
            if ((ownedMask & OWN_DELIVERED) == 0) {
                delivered = SmallMap.copyOf(delivered);
                ownedMask |= OWN_DELIVERED;
            }
            return delivered;
        }

        private Map<ItemKey, Long> extrasForWrite() {
            if ((ownedMask & OWN_EXTRAS) == 0) {
                extras = SmallMap.copyOf(extras);
                ownedMask |= OWN_EXTRAS;
            }
            return extras;
        }

        private Map<ItemKey, Double> toolValuesForWrite() {
            if ((ownedMask & OWN_TOOL_VALUES) == 0) {
                toolValues = SmallMap.copyOf(toolValues);
                ownedMask |= OWN_TOOL_VALUES;
            }
            return toolValues;
        }

        State copy() {
            State copy = new State(true);
            copy.taken = taken;
            copy.mainTaken = mainTaken;
            copy.produced = produced;
            copy.fluidRemaining = fluidRemaining;
            copy.fluidLoaded = fluidLoaded;
            copy.fluidConsumed = fluidConsumed;
            copy.fluidProduced = fluidProduced;
            copy.fluidExtras = fluidExtras;
            copy.fluidPath = fluidPath;
            copy.missingItems = missingItems;
            copy.missingFluids = missingFluids;
            copy.steps = steps;
            copy.path = path;
            copy.usedToolStates = usedToolStates;
            copy.delivered = delivered;
            copy.extras = extras;
            copy.toolValues = toolValues;
            copy.toolCounters = toolCounters;
            copy.toolDetails = toolDetails;
            copy.pathTypesCache = pathTypesCache;
            copy.beingMadeTypes = beingMadeTypes;
            copy.beingMadeKeys = beingMadeKeys;
            copy.beingMadeSize = beingMadeSize;
            copy.beingMadeComputed = beingMadeComputed;
            ownedMask &= ~ALL_SHARED;
            for (ActiveTool tool : activeTools) {
                ActiveTool toolCopy = new ActiveTool(tool.kind, tool.state.copy());
                toolCopy.remainingUses = tool.remainingUses;
                toolCopy.materialValue = tool.materialValue;
                toolCopy.maxUses = tool.maxUses;
                copy.activeTools.add(toolCopy);
            }
            copy.takenTotal = takenTotal;
            copy.crafts = crafts;
            copy.stockSeen = stockSeen;
            copy.fluidTouches = fluidTouches;
            copy.rawCost = rawCost;
            copy.timeTicks = timeTicks;
            copy.timeUnknown = timeUnknown;
            copy.energyEu = energyEu;
            copy.toolWear = toolWear;
            return copy;
        }
    }

    private static final class ToolDetailState {

        final ItemKey tool;
        final String material;
        long uses;
        long taken;
        long made;
        long broken;
        long returned;

        ToolDetailState(ItemKey tool, String material) {
            this.tool = tool;
            this.material = material;
        }

        ToolDetailState copy() {
            ToolDetailState copy = new ToolDetailState(tool, material);
            copy.uses = uses;
            copy.taken = taken;
            copy.made = made;
            copy.broken = broken;
            copy.returned = returned;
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

        Map<ItemKey, Long> itemsUsed;
        Map<FluidKey, Long> fluidUsed;
        Map<ToolKind, Long> toolUses;

        void addItem(ItemKey key, long amount) {
            if (amount > 0L) {
                if (itemsUsed == null) {
                    itemsUsed = new SmallMap<ItemKey, Long>();
                }
                addMap(itemsUsed, key, amount);
            }
        }

        void addFluid(FluidKey key, long amount) {
            if (amount > 0L) {
                if (fluidUsed == null) {
                    fluidUsed = new SmallMap<FluidKey, Long>();
                }
                addMapFluid(fluidUsed, key, amount);
            }
        }

        void addTool(ToolKind kind, long amount) {
            if (amount > 0L) {
                if (toolUses == null) {
                    toolUses = new SmallMap<ToolKind, Long>();
                }
                long current = toolUses.containsKey(kind) ? toolUses.get(kind)
                    .longValue() : 0L;
                toolUses.put(kind, Long.valueOf(Math.addExact(current, amount)));
            }
        }

        void merge(Contribution other) {
            if (other == null) {
                return;
            }
            if (other.itemsUsed != null) {
                for (Map.Entry<ItemKey, Long> entry : other.itemsUsed.entrySet()) {
                    addItem(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
            if (other.fluidUsed != null) {
                for (Map.Entry<FluidKey, Long> entry : other.fluidUsed.entrySet()) {
                    addFluid(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
            if (other.toolUses != null) {
                for (Map.Entry<ToolKind, Long> entry : other.toolUses.entrySet()) {
                    addTool(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
        }

        Map<ItemKey, Long> items() {
            return itemsUsed == null ? Collections.<ItemKey, Long>emptyMap() : itemsUsed;
        }

        Map<FluidKey, Long> fluids() {
            return fluidUsed == null ? Collections.<FluidKey, Long>emptyMap() : fluidUsed;
        }

        Map<ToolKind, Long> tools() {
            return toolUses == null ? Collections.<ToolKind, Long>emptyMap() : toolUses;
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
        final String message;

        private Failure(PlanProblem problem, boolean cycle, ItemKey repeatedKey) {
            this(problem, cycle, repeatedKey, null);
        }

        private Failure(PlanProblem problem, boolean cycle, ItemKey repeatedKey, String message) {
            this.problem = problem;
            this.cycle = cycle;
            this.repeatedKey = repeatedKey;
            this.message = message;
        }

        static Failure limit(PlanProblem problem) {
            return new Failure(problem, false, null);
        }

        /** Something cannot be had, whatever is being made further up. */
        static Failure lacking() {
            return new Failure(null, false, null);
        }

        static Failure cycle() {
            return new Failure(null, true, null);
        }

        static Failure cycle(ItemKey repeatedKey) {
            return new Failure(null, true, repeatedKey);
        }

        static Failure of(PlanProblem problem, String message) {
            return new Failure(problem, false, null, message);
        }
    }

    /** Recipes nobody put in order share this rank; the room below it is for a negative priority. */
    private static final int UNRANKED = Integer.MAX_VALUE - 1000;

    /** Rank of a recipe with the player's own priority: above 0 it goes first, below 0 last. */
    static int rankWithFlow(CraftRecipe recipe, int rank) {
        int base = Math.min(rank, UNRANKED);
        int priority = recipe == null || recipe.getFlow() == null ? 0
            : recipe.getFlow()
                .priority();
        if (priority == 0) {
            return base;
        }
        return priority > 0 ? base - (30 + 3 * priority) : base - 3 * priority;
    }

    private static final class Quality {

        /** Weight of what the way lacks; 0 while a possible way is looked for. */
        final double missing;
        final boolean timeUnknown;
        final double materialCost;
        final double timeTicks;
        final double energyEu;
        final double toolWear;
        final long materialTaken;
        final long crafts;
        final int steps;
        final int rank;

        Quality(double missing, double materialCost, double timeTicks, boolean timeUnknown, double energyEu,
            double toolWear, long materialTaken, long crafts, int steps) {
            this(
                missing,
                materialCost,
                timeTicks,
                timeUnknown,
                energyEu,
                toolWear,
                materialTaken,
                crafts,
                steps,
                Integer.MAX_VALUE);
        }

        Quality(double missing, double materialCost, double timeTicks, boolean timeUnknown, double energyEu,
            double toolWear, long materialTaken, long crafts, int steps, int rank) {
            this.missing = missing;
            this.timeUnknown = timeUnknown;
            this.materialCost = materialCost;
            this.timeTicks = timeTicks;
            this.energyEu = energyEu;
            this.toolWear = toolWear;
            this.materialTaken = materialTaken;
            this.crafts = crafts;
            this.steps = steps;
            this.rank = rank;
        }

        Quality withRank(int newRank) {
            return new Quality(
                missing,
                materialCost,
                timeTicks,
                timeUnknown,
                energyEu,
                toolWear,
                materialTaken,
                crafts,
                steps,
                newRank);
        }

        boolean betterThan(Quality other) {
            boolean firstPossible = missing == 0.0D;
            boolean secondPossible = other.missing == 0.0D;
            if (firstPossible != secondPossible) {
                return firstPossible;
            }
            if (rank != other.rank) {
                return rank < other.rank;
            }
            if (!close(missing, other.missing)) {
                return missing < other.missing;
            }
            if (!close(materialCost, other.materialCost)) {
                return materialCost < other.materialCost;
            }
            if (materialTaken != other.materialTaken) {
                return materialTaken < other.materialTaken;
            }
            boolean timed = !timeUnknown && !other.timeUnknown;
            if (timed && !close(timeTicks, other.timeTicks)) {
                return timeTicks < other.timeTicks;
            }
            if (timed && !close(energyEu, other.energyEu)) {
                return energyEu < other.energyEu;
            }
            if (!close(toolWear, other.toolWear)) {
                return toolWear < other.toolWear;
            }
            if (!timed && steps != other.steps) {
                return steps < other.steps;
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

        State state;
        Contribution contribution;
        Quality quality;
        boolean sawLimit;
        PlanProblem limitProblem;
        String limitMessage;
        Failure cycleFailure;

        void consider(Outcome outcome) {
            if (outcome == null) {
                return;
            }
            if (outcome.isSuccess()) {
                Quality candidate = quality(outcome.state);
                if (quality == null || candidate.betterThan(quality)) {
                    state = outcome.state;
                    contribution = outcome.contribution;
                    quality = candidate;
                }
            } else if (outcome.failure.problem != null) {
                sawLimit = true;
                if (limitProblem == null) {
                    limitProblem = outcome.failure.problem;
                    limitMessage = outcome.failure.message;
                }
            } else if (cycleFailure == null || !cycleFailure.cycle) {
                cycleFailure = outcome.failure;
            }
        }

        Outcome result() {
            if (state != null) {
                return Outcome.success(state, contribution);
            }
            if (sawLimit) {
                return Outcome
                    .failure(Failure.of(limitProblem == null ? PlanProblem.VISITED_LIMIT : limitProblem, limitMessage));
            }
            if (cycleFailure != null) {
                return Outcome.failure(cycleFailure);
            }
            return Outcome.failure(Failure.lacking());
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
        final Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
        final List<ItemKey> keyList = new ArrayList<ItemKey>();

        ToolGroupTemplate(ToolKind kind) {
            this.kind = kind;
        }
    }

    private static final class ToolGroup {

        final ToolKind kind;
        List<ItemStack> options = new ArrayList<ItemStack>();
        List<ItemKey> optionKeys = new ArrayList<ItemKey>();
        final List<ItemStack> pendingTemplates = new ArrayList<ItemStack>();
        Set<ItemKey> pristineExtra;
        List<Set<ItemKey>> pristineShared;
        boolean optionsShared;
        ToolGroupTemplate cachedSource;
        Set<ItemKey> cachedKeys = Collections.emptySet();
        final Set<ItemKey> addedKeys = new LinkedHashSet<ItemKey>();
        boolean staticLoaded;
        List<ItemStack> sortedOptions;
        List<ItemKey> sortedKeys = Collections.emptyList();
        int sortedSize;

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

        boolean isSpecial() {
            return fluidInfo != null || kind != null || toolStack;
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
        final boolean timeUnknown;
        final double energyEu;
        final double toolWear;

        private CachedOutcome(Map<ItemKey, Long> produced, Map<ItemKey, Long> extras, Map<ItemKey, Long> missingItems,
            Map<FluidKey, Long> missingFluids, List<CraftStep> steps, long crafts, double rawCost, double timeTicks,
            boolean timeUnknown, double energyEu, double toolWear) {
            this.timeUnknown = timeUnknown;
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

        static CachedOutcome of(State before, State after) {
            List<CraftStep> deltaSteps = new ArrayList<CraftStep>(
                after.steps.subList(before.steps.size(), after.steps.size()));
            return new CachedOutcome(
                itemDelta(after.produced, before.produced),
                itemDelta(after.extras, before.extras),
                itemDelta(after.missingItems, before.missingItems),
                fluidDelta(after.missingFluids, before.missingFluids),
                deltaSteps,
                after.crafts - before.crafts,
                after.rawCost - before.rawCost,
                after.timeTicks - before.timeTicks,
                after.timeUnknown,
                after.energyEu - before.energyEu,
                after.toolWear - before.toolWear);
        }

        void apply(State state) {
            for (Map.Entry<ItemKey, Long> entry : produced.entrySet()) {
                addMap(
                    state.producedForWrite(),
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<ItemKey, Long> entry : extras.entrySet()) {
                addMap(
                    state.extrasForWrite(),
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<ItemKey, Long> entry : missingItems.entrySet()) {
                addMap(
                    state.missingItemsForWrite(),
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            for (Map.Entry<FluidKey, Long> entry : missingFluids.entrySet()) {
                addMapFluid(
                    state.missingFluidsForWrite(),
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            state.stepsForWrite()
                .addAll(steps);
            state.crafts = Math.addExact(state.crafts, crafts);
            state.rawCost += rawCost;
            state.timeTicks += timeTicks;
            state.timeUnknown |= timeUnknown;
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
