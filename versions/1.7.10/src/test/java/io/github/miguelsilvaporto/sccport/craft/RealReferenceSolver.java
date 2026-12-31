package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.real.RealRecipes;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Slow reference solver for real-pack benchmarks. It computes the possible-item closure
 * independently from the raw recipe dump with a simple forward worklist, then minimises the
 * planner's weighted raw-stock cost by plain recursive enumeration with memoisation. It uses
 * the closure only to skip branches that can never become possible.
 */
public final class RealReferenceSolver {

    private static final double INF = Double.POSITIVE_INFINITY;
    private static final int MAX_VISITS = 500000;
    private static final int MAX_DEPTH = 20;
    private static final Map<RealRecipes, RawModel> MODELS = new HashMap<RealRecipes, RawModel>();

    public static final class Result {

        public final boolean possible;
        public final double materialCost;

        Result(boolean possible, double materialCost) {
            this.possible = possible;
            this.materialCost = materialCost;
        }
    }

    private final RealRecipes real;
    private final RawModel model;
    private final Map<ItemKey, Long> stock;
    private final PlanEnvironment environment;
    private final FluidStore fluids;
    private final boolean[] reachableFamily;
    private final double[] least;
    private final Map<MemoKey, Double> memo = new HashMap<MemoKey, Double>();
    private final Map<MemoKey, Double> templateMemo = new HashMap<MemoKey, Double>();
    private final Set<ItemKey> visiting = new HashSet<ItemKey>();
    private final Set<String> visitingToolTemplates = new HashSet<String>();
    private final Map<String, Double> toolPerUseCache = new HashMap<String, Double>();
    private int visits;
    private int aborts;

    public RealReferenceSolver(RealRecipes real, Map<ItemKey, Long> stock, PlanEnvironment environment,
        FluidStore fluids) {
        this.real = real;
        synchronized (MODELS) {
            RawModel cached = MODELS.get(real);
            if (cached == null) {
                cached = new RawModel(real);
                MODELS.put(real, cached);
            }
            this.model = cached;
        }
        this.stock = stock == null ? java.util.Collections.<ItemKey, Long>emptyMap() : stock;
        this.environment = environment;
        this.fluids = fluids == null ? FluidStore.empty() : fluids;
        this.reachableFamily = computeClosure();
        this.least = computeLeast();
    }

    public boolean debugReachable(ItemKey key) {
        return keyReachable(key);
    }

    public Result solve(ItemKey target, long amount) {
        memo.clear();
        templateMemo.clear();
        visiting.clear();
        visitingToolTemplates.clear();
        toolPerUseCache.clear();
        visits = 0;
        aborts = 0;
        double cost = solveKey(target, amount, 0, INF);
        if (Double.isFinite(cost)) {
            return new Result(true, cost);
        }
        return new Result(false, INF);
    }

    public static boolean isToolKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        ItemStack stack = key.toStack(1);
        return ToolLogic.isToolStack(stack) || ToolLogic.describe(stack) != null;
    }

    private boolean[] computeClosure() {
        int families = model.familyCount;
        int recipes = model.recipeCount;
        boolean[] reached = new boolean[families];
        int[] remaining = new int[recipes];
        boolean[] enabled = new boolean[recipes];
        int[] queue = new int[families];
        int head = 0;
        int tail = 0;
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            int[] numbers = real.numbersForKey(entry.getKey());
            for (int number : numbers) {
                tail = markFamily(model.numberFamily[number], reached, queue, tail);
            }
        }
        for (int r = 0; r < recipes; r++) {
            if (model.outNumber[r] < 0 || model.hasFluidInput[r]) {
                continue;
            }
            if (model.machine[r] != null && !environment.canRunMachine(model.machine[r])) {
                continue;
            }
            enabled[r] = true;
            remaining[r] = model.recipeSlotStart[r + 1] - model.recipeSlotStart[r];
            if (remaining[r] == 0) {
                tail = markFamily(model.numberFamily[model.outNumber[r]], reached, queue, tail);
            }
        }
        while (head < tail) {
            int family = queue[head++];
            int start = model.familySlotStart[family];
            int end = model.familySlotStart[family + 1];
            for (int i = start; i < end; i++) {
                int slot = model.familySlots[i];
                int recipe = model.slotRecipe[slot];
                if (!enabled[recipe]) {
                    continue;
                }
                int left = remaining[recipe] - 1;
                remaining[recipe] = left;
                if (left == 0) {
                    tail = markFamily(model.numberFamily[model.outNumber[recipe]], reached, queue, tail);
                }
            }
        }
        return reached;
    }

    private int markFamily(int family, boolean[] reached, int[] queue, int tail) {
        int result = tail;
        for (int node = family; node >= 0 && !reached[node]; node = model.familyWildcard[node]) {
            reached[node] = true;
            queue[result++] = node;
        }
        return result;
    }

    private double solveKey(ItemKey key, long need, int depth, double limit) {
        if (key == null || need <= 0L) {
            return need <= 0L ? 0.0D : INF;
        }
        if (depth > MAX_DEPTH || need > 4096L) {
            aborts++;
            return INF;
        }
        if (!keyReachable(key)) {
            return INF;
        }
        Long stockCount = stock.get(key);
        if (stockCount != null && stockCount.longValue() > 0L) {
            long available = stockCount.longValue();
            long used = Math.min(need, available);
            double cost = (double) used / (double) available;
            if (cost >= limit) {
                return INF;
            }
            if (used == need) {
                return cost;
            }
            double rest = solveRecipes(key, need - used, depth, limit - cost);
            return Double.isFinite(rest) ? cost + rest : INF;
        }
        return solveRecipes(key, need, depth, limit);
    }

    private double solveRecipes(ItemKey key, long need, int depth, double limit) {
        MemoKey memoKey = new MemoKey(key, need);
        Double cached = memo.get(memoKey);
        if (cached != null) {
            double value = cached.doubleValue();
            if (value < 0.0D) {
                return INF;
            }
            return value < limit ? value : INF;
        }
        if (!visiting.add(key)) {
            aborts++;
            return INF;
        }
        int abortsBefore = aborts;
        try {
            double best = limit;
            for (CraftRecipe recipe : orderedRecipes(real.recipesFor(key))) {
                if (recipe == null || recipe.getOutputCount() <= 0) {
                    continue;
                }
                double cost = recipeCost(recipe, need, depth, best);
                if (cost < best) {
                    best = cost;
                }
            }
            if (best < limit) {
                // Another way to this item may allow recipes that are closed here, unless none can be cheaper.
                if (aborts == abortsBefore || best <= leastCost(key) * (double) need * (1.0D + 1e-9D)) {
                    memo.put(memoKey, Double.valueOf(best));
                }
                return best;
            }
            if (Double.isInfinite(limit) && aborts == abortsBefore) {
                memo.put(memoKey, Double.valueOf(-1.0D));
            }
            return INF;
        } finally {
            visiting.remove(key);
        }
    }

    private double recipeCost(CraftRecipe recipe, long need, int depth, double limit) {
        if (depth > MAX_DEPTH) {
            aborts++;
            return INF;
        }
        touch();
        if (recipe.isMachineRecipe() && !environment.canRunMachine(recipe.getMachineType())) {
            return INF;
        }
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            FluidKey fluid = entry.getKey();
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (fluid == null || amount <= 0L || availableFluid(fluid) < amount) {
                return INF;
            }
        }
        long times = ceilDiv(need, (long) recipe.getOutputCount());
        if (leastCost(recipe) * (double) times >= limit) {
            return INF;
        }
        double cost = 0.0D;
        Map<String, Integer> plainGroups = new java.util.LinkedHashMap<String, Integer>();
        Map<String, Ingredient> plainIngredients = new HashMap<String, Ingredient>();
        Map<String, Ingredient> toolGroups = new java.util.LinkedHashMap<String, Ingredient>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            String signature = ingredientSignature(ingredient);
            if (ingredientHasTool(ingredient)) {
                if (!toolGroups.containsKey(signature)) {
                    toolGroups.put(signature, ingredient);
                }
                continue;
            }
            Integer count = plainGroups.get(signature);
            plainGroups.put(signature, Integer.valueOf(count == null ? 1 : count.intValue() + 1));
            if (!plainIngredients.containsKey(signature)) {
                plainIngredients.put(signature, ingredient);
            }
        }
        for (Map.Entry<String, Integer> group : plainGroups.entrySet()) {
            if (cost >= limit) {
                return INF;
            }
            Ingredient ingredient = plainIngredients.get(group.getKey());
            long ingredientNeed = group.getValue()
                .longValue() * times;
            double slotLimit = limit - cost;
            double slot = INF;
            for (ItemStack accepted : ingredient.accepted()) {
                double candidate = templateCost(accepted, ingredientNeed, depth + 1, slotLimit);
                if (candidate < slot) {
                    slot = candidate;
                    slotLimit = slot;
                }
            }
            if (!Double.isFinite(slot) || cost + slot >= limit) {
                return INF;
            }
            cost += slot;
        }
        for (Map.Entry<String, Ingredient> group : toolGroups.entrySet()) {
            if (cost >= limit) {
                return INF;
            }
            Ingredient tool = group.getValue();
            int slots = toolSlotCount(recipe, group.getKey());
            long uses = Math.max(1L, Math.min(Integer.MAX_VALUE, slots * times));
            double slot = toolCost(tool, uses, depth + 1, limit - cost);
            if (!Double.isFinite(slot) || cost + slot >= limit) {
                return INF;
            }
            cost += slot;
        }
        for (Ingredient tool : recipe.getTools()) {
            if (!toolAvailable(tool)) {
                return INF;
            }
            double toolCost = keptToolCost(tool, depth + 1, limit - cost);
            if (!Double.isFinite(toolCost) || cost + toolCost >= limit) {
                return INF;
            }
            cost += toolCost;
        }
        return cost;
    }

    /**
     * A kept machine tool in stock costs nothing, because it is not used up. A missing one has to
     * be crafted once, so its material counts like any other item.
     */
    private double keptToolCost(Ingredient tool, int depth, double limit) {
        for (ItemStack accepted : tool.accepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            if (stockToolMatching(accepted)) {
                return 0.0D;
            }
        }
        double best = limit;
        for (ItemStack accepted : tool.accepted()) {
            if (accepted == null || accepted.getItem() == null || !templateReachable(accepted)) {
                continue;
            }
            double cost = templateCost(accepted, 1L, depth, best);
            if (cost < best) {
                best = cost;
            }
        }
        return best < limit ? best : INF;
    }

    private int toolSlotCount(CraftRecipe recipe, String signature) {
        int count = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientHasTool(ingredient) && signature.equals(ingredientSignature(ingredient))) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    private List<CraftRecipe> orderedRecipes(List<CraftRecipe> recipes) {
        if (recipes == null || recipes.size() < 2) {
            return recipes == null ? Collections.<CraftRecipe>emptyList() : recipes;
        }
        final Map<CraftRecipe, Double> least = new java.util.IdentityHashMap<CraftRecipe, Double>();
        for (CraftRecipe recipe : recipes) {
            least.put(recipe, Double.valueOf(leastCost(recipe) / (double) recipe.getOutputCount()));
        }
        List<CraftRecipe> ordered = new ArrayList<CraftRecipe>(recipes);
        Collections.sort(
            ordered,
            (first, second) -> least.get(first)
                .compareTo(least.get(second)));
        return ordered;
    }

    /** Material that one piece takes at the very least, from {@link #computeLeast()}. */
    public double leastCost(ItemKey key) {
        double best = INF;
        for (int number : real.numbersForKey(key)) {
            best = Math.min(best, least[model.numberFamily[number]]);
        }
        return best;
    }

    private double leastCost(CraftRecipe recipe) {
        double sum = 0.0D;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredientHasTool(ingredient)) {
                continue;
            }
            double slot = INF;
            for (ItemStack accepted : ingredient.accepted()) {
                slot = Math.min(slot, leastCost(ItemKey.of(accepted)));
            }
            sum += slot;
        }
        return sum;
    }

    /**
     * Plain repeated passes over all recipe lines until no item gets cheaper. Tools cost nothing
     * here and nothing is rounded up to whole runs, so no real way can be below this.
     */
    private double[] computeLeast() {
        double[] cost = new double[model.familyCount];
        java.util.Arrays.fill(cost, INF);
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            for (int number : real.numbersForKey(entry.getKey())) {
                lower(
                    cost,
                    model.numberFamily[number],
                    1.0D / entry.getValue()
                        .doubleValue());
            }
        }
        boolean changed = true;
        for (int pass = 0; changed && pass < 100; pass++) {
            changed = false;
            for (int recipe = 0; recipe < model.recipeCount; recipe++) {
                if (model.outNumber[recipe] < 0 || model.hasFluidInput[recipe]
                    || model.machine[recipe] != null && !environment.canRunMachine(model.machine[recipe])) {
                    continue;
                }
                double sum = 0.0D;
                for (int slot = model.recipeSlotStart[recipe]; slot < model.recipeSlotStart[recipe + 1]; slot++) {
                    double least = INF;
                    boolean tool = false;
                    for (int alt = model.slotAltStart[slot]; alt < model.slotAltStart[slot + 1]; alt++) {
                        int family = model.numberFamily[model.slotAltNumbers[alt]];
                        least = Math.min(least, cost[family]);
                        tool |= model.toolFamily[family];
                    }
                    sum += least == INF ? INF : tool ? 0.0D : least * (double) model.slotAmount[slot];
                }
                if (sum < INF) {
                    changed |= lower(
                        cost,
                        model.numberFamily[model.outNumber[recipe]],
                        sum / (double) model.outCount[recipe]);
                }
            }
        }
        return cost;
    }

    private boolean lower(double[] cost, int family, double value) {
        boolean changed = value < cost[family] * (1.0D - 1e-9D);
        if (changed) {
            cost[family] = value;
        }
        for (int node = model.familyWildcard[family]; node >= 0; node = model.familyWildcard[node]) {
            cost[node] = Math.min(cost[node], cost[family]);
        }
        return changed;
    }

    private static String ingredientSignature(Ingredient ingredient) {
        StringBuilder builder = new StringBuilder();
        for (ItemStack accepted : ingredient.accepted()) {
            ItemKey key = ItemKey.of(accepted);
            builder.append(key == null ? "null" : System.identityHashCode(key.getItem()) + ":" + key.getDamage())
                .append(accepted.stackTagCompound == null ? "" : accepted.stackTagCompound.hashCode())
                .append(';');
        }
        return builder.toString();
    }

    private double templateCost(ItemStack template, long need, int depth, double limit) {
        if (template == null || template.getItem() == null || need <= 0L) {
            return need <= 0L ? 0.0D : INF;
        }
        if (depth > MAX_DEPTH || need > 4096L) {
            aborts++;
            return INF;
        }
        if (limit <= 0.0D) {
            return INF;
        }
        if (template.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
            return solveKey(ItemKey.of(template), need, depth, limit);
        }
        MemoKey templateKey = new MemoKey(ItemKey.of(template), need);
        Double cachedTemplate = templateMemo.get(templateKey);
        if (cachedTemplate != null) {
            double value = cachedTemplate.doubleValue();
            if (value < 0.0D) {
                return INF;
            }
            return value < limit ? value : INF;
        }
        int abortsBefore = aborts;
        double best = limit;
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            ItemKey key = entry.getKey();
            Long available = entry.getValue();
            if (key == null || available == null
                || available.longValue() <= 0L
                || !RecipeSource.patternMatches(template, key)) {
                continue;
            }
            long count = available.longValue();
            if (count >= need) {
                double cost = (double) need / (double) count;
                if (cost < best) {
                    best = cost;
                }
            } else if (count > 0L) {
                double rest = solveRemaining(key, need - count, depth + 1, best - 1.0D);
                double cost = 1.0D + rest;
                if (Double.isFinite(rest) && cost < best) {
                    best = cost;
                }
            }
        }
        for (CraftRecipe recipe : orderedRecipes(real.recipesMatchingOutput(template))) {
            if (recipe == null || recipe.getOutputCount() <= 0) {
                continue;
            }
            if (!keyReachable(recipe.getOutputKey())) {
                continue;
            }
            double candidate = solveKey(recipe.getOutputKey(), need, depth + 1, best);
            if (candidate < best) {
                best = candidate;
            }
        }
        if (best < limit) {
            if (aborts == abortsBefore) {
                templateMemo.put(templateKey, Double.valueOf(best));
            }
            return best;
        }
        if (Double.isInfinite(limit) && aborts == abortsBefore) {
            templateMemo.put(templateKey, Double.valueOf(-1.0D));
        }
        return INF;
    }

    private double recipeOutputCost(CraftRecipe recipe, long need, int depth, double limit) {
        ItemKey output = recipe.getOutputKey();
        if (depth > MAX_DEPTH) {
            aborts++;
            return INF;
        }
        if (limit <= 0.0D || output == null) {
            return INF;
        }
        if (!visiting.add(output)) {
            aborts++;
            return INF;
        }
        try {
            return recipeCost(recipe, need, depth, limit);
        } finally {
            visiting.remove(output);
        }
    }

    private double solveRemaining(ItemKey key, long need, int depth, double limit) {
        if (need <= 0L) {
            return 0.0D;
        }
        if (depth > MAX_DEPTH) {
            aborts++;
            return INF;
        }
        if (limit <= 0.0D || !keyReachable(key)) {
            return INF;
        }
        if (!visiting.add(key)) {
            aborts++;
            return INF;
        }
        try {
            double best = limit;
            for (CraftRecipe recipe : orderedRecipes(real.recipesFor(key))) {
                if (recipe == null || recipe.getOutputCount() <= 0) {
                    continue;
                }
                double cost = recipeCost(recipe, need, depth, best);
                if (cost < best) {
                    best = cost;
                }
            }
            return best < limit ? best : INF;
        } finally {
            visiting.remove(key);
        }
    }

    private double toolCost(Ingredient tool, long uses, int depth, double limit) {
        if (limit <= 0.0D) {
            return INF;
        }
        double stockBest = INF;
        for (ItemStack accepted : tool.accepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            double stockWear = stockToolWear(accepted, uses);
            if (stockWear < stockBest) {
                stockBest = stockWear;
            }
        }
        if (Double.isFinite(stockBest)) {
            return stockBest < limit ? stockBest : INF;
        }
        double best = limit;
        for (ItemStack accepted : tool.accepted()) {
            if (accepted == null || accepted.getItem() == null || !templateReachable(accepted)) {
                continue;
            }
            double cost = madeToolCost(accepted, uses, depth + 1, best);
            if (cost < best) {
                best = cost;
            }
        }
        return best < limit ? best : INF;
    }

    private boolean toolAvailable(Ingredient tool) {
        for (ItemStack accepted : tool.accepted()) {
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            if (stockToolMatching(accepted) || templateReachable(accepted)) {
                return true;
            }
        }
        return false;
    }

    private boolean stockToolMatching(ItemStack template) {
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            ItemKey key = entry.getKey();
            Long amount = entry.getValue();
            if (key == null || amount == null || amount.longValue() <= 0L) {
                continue;
            }
            if (ToolLogic.templateMatches(template, key.toStack(1))) {
                return true;
            }
        }
        return false;
    }

    private double madeToolCost(ItemStack template, long uses, int depth, double limit) {
        if (depth > MAX_DEPTH) {
            aborts++;
            return INF;
        }
        if (limit <= 0.0D) {
            return INF;
        }
        String cacheKey = toolTemplateKey(template) + "#" + uses;
        Double cached = toolPerUseCache.get(cacheKey);
        if (cached != null) {
            double value = cached.doubleValue();
            if (value < 0.0D) {
                return INF;
            }
            return value < limit ? value : INF;
        }
        if (!visitingToolTemplates.add(cacheKey)) {
            aborts++;
            return INF;
        }
        int abortsBefore = aborts;
        try {
            double best = limit;
            List<CraftRecipe> candidates = new ArrayList<CraftRecipe>();
            for (CraftRecipe recipe : real.recipesMatchingOutput(template)) {
                if (recipe == null || recipe.getOutputCount() <= 0 || recipe.getOutput() == null) {
                    continue;
                }
                if (recipe.isMachineRecipe() && !environment.canRunMachine(recipe.getMachineType())) {
                    continue;
                }
                boolean fluidOk = true;
                for (Map.Entry<FluidKey, Long> fluidEntry : recipe.getFluidInputs()
                    .entrySet()) {
                    if (fluidEntry.getKey() == null
                        || availableFluid(fluidEntry.getKey()) < (fluidEntry.getValue() == null ? 0L
                            : fluidEntry.getValue()
                                .longValue())) {
                        fluidOk = false;
                        break;
                    }
                }
                if (fluidOk) {
                    candidates.add(recipe);
                }
            }
            if (candidates.size() > 64) {
                candidates = orderedRecipes(candidates);
                candidates = new ArrayList<CraftRecipe>(candidates.subList(0, 64));
            }
            for (CraftRecipe recipe : candidates) {
                ItemStack output = recipe.getOutput();
                ToolKind kind = ToolLogic.describeKnown(output);
                if (kind == null) {
                    continue;
                }
                long toolsNeeded;
                if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
                    toolsNeeded = 1L;
                } else {
                    long remaining = remainingUses(output, kind);
                    if (remaining == ToolWear.UNLIMITED) {
                        return 0.0D;
                    }
                    if (remaining <= 0L || remaining == ToolWear.UNKNOWN) {
                        aborts++;
                        toolsNeeded = Math.max(1L, uses);
                    } else {
                        toolsNeeded = (uses + remaining - 1L) / remaining;
                    }
                }
                long runs = (toolsNeeded + (long) recipe.getOutputCount() - 1L) / (long) recipe.getOutputCount();
                if (leastCost(recipe) * (double) runs >= best) {
                    continue;
                }
                double total = recipeOutputCost(recipe, toolsNeeded, depth + 1, best);
                if (!Double.isFinite(total)) {
                    continue;
                }
                if (total < best) {
                    best = total;
                }
            }
            if (best < limit) {
                // A finite result is a real plan, so it is already an upper bound; keep it even
                // when a cycle in another candidate was cut off, or nested tool lookups repeat
                // the same work until the visit limit.
                toolPerUseCache.put(cacheKey, Double.valueOf(best));
                return best;
            }
            if (Double.isInfinite(limit) && aborts == abortsBefore) {
                toolPerUseCache.put(cacheKey, Double.valueOf(-1.0D));
            }
            return INF;
        } finally {
            visitingToolTemplates.remove(cacheKey);
        }
    }

    private double stockToolWear(ItemStack template, long uses) {
        double best = INF;
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            ItemKey key = entry.getKey();
            Long count = entry.getValue();
            if (key == null || count == null || count.longValue() <= 0L) {
                continue;
            }
            ItemStack candidate = key.toStack(1);
            if (!ToolLogic.templateMatches(template, candidate)) {
                continue;
            }
            ToolKind kind = ToolLogic.describeKnown(candidate);
            double value = 1.0D / (double) count.longValue();
            if (kind == null) {
                continue;
            }
            if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
                return 0.0D;
            }
            long remaining = remainingUses(candidate, kind);
            if (remaining <= 0L || remaining == ToolWear.UNKNOWN) {
                continue;
            }
            if (remaining == ToolWear.UNLIMITED) {
                return 0.0D;
            }
            double fraction = (double) uses / (double) remaining;
            double cost = fraction * value;
            if (cost < best) {
                best = cost;
            }
        }
        return best;
    }

    private static long remainingUses(ItemStack stack, ToolKind kind) {
        if (kind == null || stack == null) {
            return ToolWear.UNKNOWN;
        }
        if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
            return ToolWear.UNLIMITED;
        }
        if (kind.getMode() == ToolKind.WearMode.ONE_USE) {
            return 1L;
        }
        ItemStack before = ToolLogic.copySingle(stack);
        ItemStack after = ToolLogic.useTool(before, kind);
        if (after == null) {
            return 1L;
        }
        if (kind.getMode() == ToolKind.WearMode.NBT_WEAR) {
            net.minecraft.nbt.NBTTagCompound beforeTag = before.stackTagCompound;
            net.minecraft.nbt.NBTTagCompound afterTag = after.stackTagCompound;
            if (beforeTag != null && afterTag != null
                && beforeTag.hasKey("GT.ToolStats", 10)
                && afterTag.hasKey("GT.ToolStats", 10)) {
                net.minecraft.nbt.NBTTagCompound beforeStats = beforeTag.getCompoundTag("GT.ToolStats");
                net.minecraft.nbt.NBTTagCompound afterStats = afterTag.getCompoundTag("GT.ToolStats");
                long maxDamage = beforeStats.getLong("MaxDamage");
                if (maxDamage > 0L) {
                    long damageBefore = beforeStats.getLong("Damage");
                    long step = afterStats.getLong("Damage") - damageBefore;
                    if (step > 0L) {
                        long left = maxDamage - damageBefore;
                        return left <= 0L ? 0L : (left + step - 1L) / step;
                    }
                }
            }
        }
        if (kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR) {
            int maxDamage = before.getItem()
                .getMaxDamage();
            long step = (long) after.getItemDamage() - (long) before.getItemDamage();
            if (maxDamage > 0 && step > 0L) {
                long left = (long) maxDamage - (long) before.getItemDamage();
                return left <= 0L ? 0L : (left + step - 1L) / step;
            }
        }
        return ToolWear.UNKNOWN;
    }

    private boolean keyReachable(ItemKey key) {
        if (key == null) {
            return false;
        }
        int[] numbers = real.numbersForKey(key);
        if (numbers.length == 0) {
            return false;
        }
        for (int number : numbers) {
            if (reachableFamily[model.numberFamily[number]]) {
                return true;
            }
        }
        return false;
    }

    private boolean templateReachable(ItemStack template) {
        if (template == null || template.getItem() == null) {
            return false;
        }
        if (template.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
            return keyReachable(ItemKey.of(template));
        }
        for (int n = 0; n < model.itemCount; n++) {
            if (reachableFamily[model.numberFamily[n]]) {
                if (RecipeSource.patternMatches(template, real.key(n))) {
                    return true;
                }
            }
        }
        return false;
    }

    private long availableFluid(FluidKey fluid) {
        try {
            return fluids.getAmount(fluid);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static boolean ingredientHasTool(Ingredient ingredient) {
        for (ItemStack accepted : ingredient.accepted()) {
            if (isToolKey(ItemKey.of(accepted))) {
                return true;
            }
        }
        return false;
    }

    private static String toolTemplateKey(ItemStack template) {
        return System.identityHashCode(template.getItem()) + ":" + template.getItemDamage();
    }

    private void touch() {
        if (++visits > MAX_VISITS) {
            throw new IllegalStateException("slow reference solver exceeded " + MAX_VISITS + " visits");
        }
    }

    private static long ceilDiv(long value, long divisor) {
        return value <= 0L ? 0L : (value + divisor - 1L) / divisor;
    }

    private static final class MemoKey {

        final ItemKey key;
        final long need;

        MemoKey(ItemKey key, long need) {
            this.key = key;
            this.need = need;
        }

        @Override
        public int hashCode() {
            return 31 * key.hashCode() + (int) (need ^ (need >>> 32));
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof MemoKey)) {
                return false;
            }
            MemoKey other = (MemoKey) obj;
            return need == other.need && key.equals(other.key);
        }
    }

    private static final class IntList {

        private int[] values = new int[1024];
        private int size;

        void add(int value) {
            if (size == values.length) {
                values = java.util.Arrays.copyOf(values, values.length * 2);
            }
            values[size++] = value;
        }

        int get(int index) {
            return values[index];
        }

        int size() {
            return size;
        }

        int[] toArray() {
            return java.util.Arrays.copyOf(values, size);
        }
    }

    private static final class RawModel {

        final int itemCount;
        final int familyCount;
        final int recipeCount;
        final int[] numberFamily;
        final int[] familyWildcard;
        final int[] outNumber;
        final int[] outCount;
        final boolean[] toolFamily;
        final int[] slotAmount;
        final boolean[] hasFluidInput;
        final String[] machine;
        final int[] recipeSlotStart;
        final int[] familySlotStart;
        final int[] familySlots;
        final int[] slotRecipe;
        final int[] slotAltStart;
        final int[] slotAltNumbers;

        RawModel(RealRecipes real) {
            this.itemCount = real.itemCount();
            this.numberFamily = new int[itemCount];
            Map<String, Integer> families = new HashMap<String, Integer>();
            List<String> familyItem = new ArrayList<String>();
            List<Integer> familyDamage = new ArrayList<Integer>();
            for (int n = 0; n < itemCount; n++) {
                RealRecipes.StackInfo info = real.info(n);
                String id = info.itemId + "#" + info.damage + "#" + (info.nbt == null ? "" : info.nbt);
                Integer family = families.get(id);
                if (family == null) {
                    family = Integer.valueOf(families.size());
                    families.put(id, family);
                    familyItem.add(info.itemId);
                    familyDamage.add(Integer.valueOf(info.nbt == null ? info.damage : -1 - info.damage));
                }
                numberFamily[n] = family.intValue();
            }
            this.familyCount = families.size();
            this.familyWildcard = new int[familyCount];
            java.util.Arrays.fill(this.familyWildcard, -1);
            for (int f = 0; f < familyCount; f++) {
                if (familyDamage.get(f)
                    .intValue() == OreDictionary.WILDCARD_VALUE) {
                    continue;
                }
                int damage = familyDamage.get(f)
                    .intValue();
                // With NBT, an item also counts as the same item without a demand on the NBT.
                Integer wildcard = damage >= 0 ? null : families.get(familyItem.get(f) + "#" + (-1 - damage) + "#");
                if (wildcard == null) {
                    wildcard = families.get(familyItem.get(f) + "#" + OreDictionary.WILDCARD_VALUE + "#");
                }
                if (wildcard != null) {
                    this.familyWildcard[f] = wildcard.intValue();
                }
            }
            String[] lines = real.rawRecipeLines();
            this.recipeCount = lines.length;
            this.outNumber = new int[recipeCount];
            this.outCount = new int[recipeCount];
            IntList slotAmountList = new IntList();
            this.hasFluidInput = new boolean[recipeCount];
            this.machine = new String[recipeCount];
            this.recipeSlotStart = new int[recipeCount + 1];
            IntList slotRecipeList = new IntList();
            IntList slotAltStartList = new IntList();
            IntList altNumbersList = new IntList();
            slotAltStartList.add(0);
            for (int i = 0; i < recipeCount; i++) {
                recipeSlotStart[i] = slotRecipeList.size();
                outNumber[i] = -1;
                String line = lines[i];
                String[] p = line.split("\t", -1);
                if (p.length < 2) {
                    continue;
                }
                String machineName = p[0].trim();
                boolean table = "mesa".equals(machineName);
                if (!table) {
                    machine[i] = machineName;
                }
                if (p.length > 4 && !p[4].trim()
                    .isEmpty()) {
                    hasFluidInput[i] = true;
                    continue;
                }
                if (p.length < 3) {
                    continue;
                }
                String[] out = p[1].trim()
                    .split("\\*");
                if (out.length > 0 && !out[0].isEmpty()) {
                    try {
                        outNumber[i] = Integer.parseInt(out[0]);
                        outCount[i] = out.length > 1 ? Integer.parseInt(out[1]) : 1;
                    } catch (NumberFormatException e) {
                        outNumber[i] = -1;
                    }
                }
                if (outNumber[i] < 0) {
                    continue;
                }
                if (!table && p[2].trim()
                    .isEmpty()) {
                    continue;
                }
                int slotCountBefore = slotRecipeList.size();
                if (!p[2].trim()
                    .isEmpty()) {
                    for (String slot : p[2].split(";")) {
                        if (slot.isEmpty()) {
                            continue;
                        }
                        List<Integer> numbers = new ArrayList<Integer>();
                        int amountStar = slot.lastIndexOf('*');
                        int amount = table || amountStar < 0 ? 1 : Integer.parseInt(slot.substring(amountStar + 1));
                        for (String alt : slot.split("\\|")) {
                            int star = alt.indexOf('*');
                            String numberText = star < 0 ? alt : alt.substring(0, star);
                            if (numberText.isEmpty()) {
                                continue;
                            }
                            try {
                                int number = Integer.parseInt(numberText);
                                if (number >= 0 && number < itemCount) {
                                    numbers.add(Integer.valueOf(number));
                                }
                            } catch (NumberFormatException ignored) {
                                // malformed slot alternative
                            }
                        }
                        if (!numbers.isEmpty()) {
                            for (Integer number : numbers) {
                                altNumbersList.add(number.intValue());
                            }
                            slotAltStartList.add(altNumbersList.size());
                            slotRecipeList.add(i);
                            slotAmountList.add(amount);
                        }
                    }
                }
                if (!table && p.length > 3
                    && !p[3].trim()
                        .isEmpty()) {
                    for (String slot : p[3].split(";")) {
                        if (slot.isEmpty()) {
                            continue;
                        }
                        String first = slot;
                        int bar = first.indexOf('|');
                        if (bar >= 0) {
                            first = first.substring(0, bar);
                        }
                        int star = first.indexOf('*');
                        String numberText = star < 0 ? first : first.substring(0, star);
                        try {
                            int number = Integer.parseInt(numberText);
                            if (number < 0 || number >= itemCount) {
                                continue;
                            }
                            RealRecipes.StackInfo info = real.info(number);
                            if ("gregtech:gt.integrated_circuit".equals(info.itemId)) {
                                continue;
                            }
                            altNumbersList.add(number);
                            slotAltStartList.add(altNumbersList.size());
                            slotRecipeList.add(i);
                            // A kept tool costs nothing.
                            slotAmountList.add(0);
                        } catch (NumberFormatException ignored) {
                            // malformed kept tool
                        }
                    }
                }
                if (!table && slotRecipeList.size() == slotCountBefore) {
                    outNumber[i] = -1;
                }
            }
            recipeSlotStart[recipeCount] = slotRecipeList.size();
            this.slotRecipe = slotRecipeList.toArray();
            this.slotAmount = slotAmountList.toArray();
            this.toolFamily = new boolean[familyCount];
            for (int n = 0; n < itemCount; n++) {
                toolFamily[numberFamily[n]] |= isToolKey(real.key(n));
            }
            this.slotAltStart = slotAltStartList.toArray();
            this.slotAltNumbers = altNumbersList.toArray();
            int slots = slotRecipe.length;
            int[] familySlotCounts = new int[familyCount];
            for (int slot = 0; slot < slots; slot++) {
                int start = slotAltStart[slot];
                int end = slotAltStart[slot + 1];
                for (int a = start; a < end; a++) {
                    int family = numberFamily[slotAltNumbers[a]];
                    boolean duplicate = false;
                    for (int b = start; b < a; b++) {
                        if (numberFamily[slotAltNumbers[b]] == family) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (!duplicate) {
                        familySlotCounts[family]++;
                    }
                }
            }
            this.familySlotStart = new int[familyCount + 1];
            for (int f = 0; f < familyCount; f++) {
                familySlotStart[f + 1] = familySlotStart[f] + familySlotCounts[f];
            }
            this.familySlots = new int[familySlotStart[familyCount]];
            int[] fill = java.util.Arrays.copyOf(familySlotStart, familyCount);
            for (int slot = 0; slot < slots; slot++) {
                int start = slotAltStart[slot];
                int end = slotAltStart[slot + 1];
                for (int a = start; a < end; a++) {
                    int family = numberFamily[slotAltNumbers[a]];
                    boolean duplicate = false;
                    for (int b = start; b < a; b++) {
                        if (numberFamily[slotAltNumbers[b]] == family) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (!duplicate) {
                        familySlots[fill[family]++] = slot;
                    }
                }
            }
        }
    }
}
