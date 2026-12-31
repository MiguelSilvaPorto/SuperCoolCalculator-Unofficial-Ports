package io.github.miguelsilvaporto.sccport.craft;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable prepared recipe index. It is produced either from scratch or by reusing per-recipe
 * entries from the cache file; only recipes whose content fingerprint changed are confirmed again.
 * Analysis and cache file IO are extras: failures there never discard a working recipe index.
 */
public final class RecipeCache implements RecipeSource {

    /** Format version is part of both the content fingerprint and the cache file header. */
    static final int FORMAT_VERSION = 2;

    private static final Logger DEFAULT_LOGGER = LogManager.getLogger("scc_unofficial");

    private final Map<ItemKey, List<CraftRecipe>> index;
    private final RecipeAnalysis analysis;
    private final byte[] fingerprint;
    private final int recipeCount;
    private final int usableRecipeCount;
    private final int unknownCount;
    private final int refusedCount;
    private final int failedCount;
    private final Map<String, Integer> unknownKinds;
    private final Throwable firstFailure;
    private final String report;
    private final Map<Item, List<ItemKey>> keysByItem;
    private final Map<Item, Map<Integer, List<ItemKey>>> keysByItemDamage;
    private final java.util.concurrent.ConcurrentHashMap<ItemKey, MissingKind> missingKinds = new java.util.concurrent.ConcurrentHashMap<ItemKey, MissingKind>();
    private volatile AvailabilityIndex availabilityIndex;

    private RecipeCache(Map<ItemKey, List<CraftRecipe>> index, RecipeAnalysis analysis, byte[] fingerprint,
        int recipeCount, int usableRecipeCount, int unknownCount, int refusedCount, int failedCount,
        Map<String, Integer> unknownKinds, Throwable firstFailure, String report) {
        this.index = index;
        this.keysByItem = RecipeSource.keysByItem(index.keySet());
        this.keysByItemDamage = RecipeSource.keysByItemDamage(index.keySet());
        this.analysis = analysis;
        this.fingerprint = fingerprint == null ? null : fingerprint.clone();
        this.recipeCount = recipeCount;
        this.usableRecipeCount = usableRecipeCount;
        this.unknownCount = unknownCount;
        this.refusedCount = refusedCount;
        this.failedCount = failedCount;
        this.unknownKinds = Collections.unmodifiableMap(new LinkedHashMap<String, Integer>(unknownKinds));
        this.firstFailure = firstFailure;
        this.report = report;
    }

    static final class LoadPlan {

        final Map<RecipeKey, PreparedRecipe> reused;
        final List<RawRecipe> pending;
        final int reusedCount;
        final int preparedCount;
        final boolean cacheEnabled;
        final boolean cacheValid;
        final boolean cacheUnchanged;
        final boolean analysisLoaded;
        final boolean entryFailure;
        final String cacheProblem;

        LoadPlan(Map<RecipeKey, PreparedRecipe> reused, List<RawRecipe> pending, boolean cacheEnabled,
            boolean cacheValid, boolean cacheUnchanged, boolean analysisLoaded, boolean entryFailure,
            String cacheProblem) {
            this.reused = reused;
            this.pending = pending;
            this.reusedCount = reused.size();
            this.preparedCount = pending.size();
            this.cacheEnabled = cacheEnabled;
            this.cacheValid = cacheValid;
            this.cacheUnchanged = cacheUnchanged;
            this.analysisLoaded = analysisLoaded;
            this.entryFailure = entryFailure;
            this.cacheProblem = cacheProblem;
        }
    }

    static RecipeCache prepareInMemory(RecipeSnapshot snapshot, ItemNames names) {
        return prepare(snapshot, null, names, null);
    }

    static RecipeCache prepare(RecipeSnapshot snapshot, File cacheFile, ItemNames names, Logger logger) {
        long started = System.nanoTime();
        ItemNames itemNames = names == null ? ItemNames.registry() : names;
        Logger log = logger == null ? DEFAULT_LOGGER : logger;

        LoadPlan plan = loadPlan(snapshot, cacheFile, itemNames);
        Map<RecipeKey, PreparedRecipe> prepared = new LinkedHashMap<RecipeKey, PreparedRecipe>(plan.reused);
        Throwable firstConversionError = null;
        for (RawRecipe raw : plan.pending) {
            PreparedRecipe result = convertSafely(raw);
            if (result.isFailed() && firstConversionError == null) {
                firstConversionError = result.error;
            }
            if (raw.fingerprint != null) {
                prepared.put(new RecipeKey(raw.fingerprint), result);
            }
        }
        RecipeCache cache = finish(snapshot, prepared, plan, cacheFile, itemNames, firstConversionError, started);
        if (logger != null) {
            log.info(cache.report);
        }
        return cache;
    }

    static PreparedRecipe convertSafely(RawRecipe raw) {
        if (raw == null) {
            return PreparedRecipe.failed(new IllegalArgumentException("missing recipe"));
        }
        if (raw.captureFailed || raw.fingerprint == null) {
            return PreparedRecipe
                .failed(raw.failure == null ? new IllegalStateException("recipe capture failed") : raw.failure);
        }
        try {
            return RecipeConverter.prepare(raw);
        } catch (Throwable e) {
            return PreparedRecipe.failed(e);
        }
    }

    /**
     * Reads what can be reused from the cache file and lists the recipes that still need
     * confirmation on the main thread. Pure data operations only: safe on a worker thread.
     */
    static LoadPlan loadPlan(RecipeSnapshot snapshot, File cacheFile, ItemNames names) {
        ItemNames itemNames = names == null ? ItemNames.registry() : names;
        Map<RecipeKey, RawRecipe> unique = new LinkedHashMap<RecipeKey, RawRecipe>();
        for (RawRecipe raw : snapshot.recipes) {
            if (raw == null || raw.captureFailed || raw.fingerprint == null) {
                continue;
            }
            try {
                RecipeKey key = new RecipeKey(raw.fingerprint);
                if (!unique.containsKey(key)) {
                    unique.put(key, raw);
                }
            } catch (Throwable ignored) {
                // This recipe is left out by the caller as a failed recipe.
            }
        }

        RecipeCacheFile.Loaded loaded = null;
        if (cacheFile != null) {
            try {
                loaded = RecipeCacheFile.load(cacheFile, itemNames);
            } catch (Throwable e) {
                loaded = RecipeCacheFile.Loaded.invalid("cache file could not be read");
            }
        }
        boolean cacheEnabled = cacheFile != null;
        boolean cacheValid = loaded != null && loaded.valid;
        boolean unchanged = cacheValid && snapshot.globalFingerprint != null
            && Arrays.equals(loaded.globalFingerprint, snapshot.globalFingerprint);
        boolean analysisLoaded = cacheValid && loaded.analysis != null;
        boolean entryFailure = false;

        Map<RecipeKey, PreparedRecipe> reused = new LinkedHashMap<RecipeKey, PreparedRecipe>();
        List<RawRecipe> pending = new ArrayList<RawRecipe>();
        for (Map.Entry<RecipeKey, RawRecipe> entry : unique.entrySet()) {
            if (Thread.currentThread()
                .isInterrupted()) {
                throw new CancellationException("recipe preparation cancelled");
            }
            RecipeKey key = entry.getKey();
            PreparedRecipe result = null;
            if (cacheValid) {
                byte[] payload = loaded.entryPayloads.get(key);
                if (payload != null) {
                    try {
                        result = RecipeCacheFile.decodeEntry(payload, itemNames, key.toString());
                    } catch (Throwable e) {
                        result = null;
                    }
                    if (result == null) {
                        entryFailure = true;
                    }
                } else {
                    entryFailure = true;
                }
            }
            if (result != null) {
                reused.put(key, result);
            } else {
                pending.add(entry.getValue());
            }
        }
        String problem = null;
        if (loaded != null && !loaded.valid) {
            problem = loaded.problem;
        } else if (cacheFile != null && loaded == null) {
            problem = "cache file could not be read";
        }
        return new LoadPlan(
            reused,
            pending,
            cacheEnabled,
            cacheValid,
            unchanged,
            analysisLoaded,
            entryFailure,
            problem);
    }

    /**
     * Builds the immutable index, computes the optional analysis and writes the optional cache
     * file. Only captured/produced data is touched here, so this can run on the worker thread.
     */
    static RecipeCache finish(RecipeSnapshot snapshot, Map<RecipeKey, PreparedRecipe> preparedInput, LoadPlan plan,
        File cacheFile, ItemNames names, Throwable firstConversionError, long startedNanos) {
        ItemNames itemNames = names == null ? ItemNames.registry() : names;
        Map<RecipeKey, PreparedRecipe> cacheEntries = preparedInput;
        Map<ItemKey, List<CraftRecipe>> mutableIndex = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        int usable = 0;
        int unknownCount = 0;
        int refusedCount = 0;
        int failedCount = 0;
        Map<String, Integer> unknownKinds = new LinkedHashMap<String, Integer>();
        Throwable firstFailure = snapshot.firstFailure != null ? snapshot.firstFailure : firstConversionError;
        boolean cacheEntriesChanged = false;

        for (RawRecipe raw : snapshot.recipes) {
            if (Thread.currentThread()
                .isInterrupted()) {
                throw new CancellationException("recipe preparation cancelled");
            }
            if (raw == null) {
                continue;
            }
            if (raw.captureFailed || raw.fingerprint == null) {
                failedCount++;
                if (firstFailure == null) {
                    firstFailure = raw.failure;
                }
                continue;
            }
            RecipeKey key;
            try {
                key = new RecipeKey(raw.fingerprint);
            } catch (Throwable e) {
                failedCount++;
                if (firstFailure == null) {
                    firstFailure = e;
                }
                continue;
            }
            if (raw.kind == RawRecipe.Kind.UNSUPPORTED) {
                unknownCount++;
                String kind = raw.recipeClass == null || raw.recipeClass.isEmpty() ? "unknown" : raw.recipeClass;
                Integer current = unknownKinds.get(kind);
                unknownKinds.put(kind, Integer.valueOf(current == null ? 1 : current.intValue() + 1));
                continue;
            }
            PreparedRecipe entry = preparedInput.get(key);
            if (entry == null) {
                failedCount++;
                if (firstFailure == null) {
                    firstFailure = new IllegalStateException("recipe was not prepared: " + raw.recipeClass);
                }
                continue;
            }
            if (entry.isFailed()) {
                failedCount++;
                if (firstFailure == null) {
                    firstFailure = entry.error;
                }
                cacheEntries.put(key, PreparedRecipe.failed(entry.error));
                continue;
            }
            if (entry.isSkipped()) {
                refusedCount++;
                continue;
            }
            try {
                validateRecipe(entry.recipe);
                ItemKey output = entry.recipe.getOutputKey();
                if (output == null) {
                    throw new IllegalStateException("recipe has no output item key");
                }
                List<CraftRecipe> list = mutableIndex.get(output);
                if (list == null) {
                    list = new ArrayList<CraftRecipe>();
                    mutableIndex.put(output, list);
                }
                list.add(entry.recipe);
                usable++;
            } catch (Throwable e) {
                failedCount++;
                if (firstFailure == null) {
                    firstFailure = e;
                }
                cacheEntries.put(key, PreparedRecipe.failed(e));
                cacheEntriesChanged = true;
            }
        }

        Map<ItemKey, List<CraftRecipe>> immutableIndex = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : mutableIndex.entrySet()) {
            immutableIndex.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        Map<ItemKey, List<CraftRecipe>> index = Collections.unmodifiableMap(immutableIndex);

        RecipeAnalysis analysis;
        String analysisProblem = null;
        try {
            if (index.isEmpty()) {
                analysis = RecipeAnalysis.empty(snapshot.recipes.size());
            } else {
                analysis = RecipeAnalysis.compute(index, snapshot.recipes.size(), itemNames);
            }
        } catch (Throwable e) {
            analysis = RecipeAnalysis.empty(snapshot.recipes.size());
            analysisProblem = safeMessage(e);
        }

        boolean allReused = plan.cacheValid && !plan.entryFailure && plan.pending.isEmpty();
        boolean used = plan.cacheValid && plan.cacheUnchanged
            && allReused
            && plan.analysisLoaded
            && analysisProblem == null
            && usable > 0
            && !cacheEntriesChanged;
        String status;
        String why;
        if (used) {
            status = "used";
            why = "unchanged";
        } else {
            status = "rebuilt";
            if (!plan.cacheEnabled) {
                why = "in-memory preparation";
            } else if (!plan.cacheValid) {
                why = plan.cacheProblem == null ? "cache file could not be read" : plan.cacheProblem;
            } else if (!plan.cacheUnchanged) {
                why = "recipes changed (" + plan.preparedCount + " prepared, " + plan.reusedCount + " reused)";
            } else if (!plan.analysisLoaded) {
                why = "cache analysis incomplete (" + plan.preparedCount
                    + " prepared, "
                    + plan.reusedCount
                    + " reused)";
            } else {
                why = "cache entries incomplete (" + plan.preparedCount + " prepared, " + plan.reusedCount + " reused)";
            }
        }

        if (cacheFile != null && !used) {
            try {
                RecipeCacheFile.write(cacheFile, snapshot.globalFingerprint, cacheEntries, analysis, itemNames);
            } catch (Throwable e) {
                why = why + "; cache not saved: " + safeMessage(e);
            }
        }
        if (analysisProblem != null) {
            why = why + "; analysis incomplete: " + analysisProblem;
        }

        long elapsed = Math.max(0L, (System.nanoTime() - startedNanos) / 1_000_000L);
        int leftOut = Math.max(0, snapshot.recipes.size() - usable);
        StringBuilder reportBuilder = new StringBuilder();
        reportBuilder.append("Recipe cache ")
            .append(status)
            .append(": ")
            .append(why)
            .append(", ")
            .append(snapshot.recipes.size())
            .append(" recipes, ")
            .append(usable)
            .append(" ready, ")
            .append(leftOut)
            .append(" left out (unknown ")
            .append(unknownCount)
            .append(", refused ")
            .append(refusedCount)
            .append(", failed ")
            .append(failedCount)
            .append(")");
        if (!unknownKinds.isEmpty()) {
            reportBuilder.append(" unknown kinds [");
            List<Map.Entry<String, Integer>> kinds = new ArrayList<Map.Entry<String, Integer>>(unknownKinds.entrySet());
            kinds.sort((first, second) -> {
                int compare = Integer.compare(
                    second.getValue()
                        .intValue(),
                    first.getValue()
                        .intValue());
                if (compare != 0) {
                    return compare;
                }
                return first.getKey()
                    .compareTo(second.getKey());
            });
            int limit = Math.min(8, kinds.size());
            for (int i = 0; i < limit; i++) {
                if (i > 0) {
                    reportBuilder.append(", ");
                }
                Map.Entry<String, Integer> kind = kinds.get(i);
                reportBuilder.append(kind.getKey())
                    .append('=')
                    .append(kind.getValue());
            }
            if (kinds.size() > limit) {
                reportBuilder.append(", +")
                    .append(kinds.size() - limit)
                    .append(" more");
            }
            reportBuilder.append(']');
        }
        reportBuilder.append(", ")
            .append(elapsed)
            .append(" ms");
        String report = reportBuilder.toString();
        return new RecipeCache(
            index,
            analysis,
            snapshot.globalFingerprint,
            snapshot.recipes.size(),
            usable,
            unknownCount,
            refusedCount,
            failedCount,
            unknownKinds,
            firstFailure,
            report);
    }

    private static void validateRecipe(CraftRecipe recipe) {
        if (recipe == null) {
            throw new IllegalStateException("prepared recipe is missing");
        }
        validateKey(recipe.getOutputKey());
        for (Ingredient ingredient : recipe.getIngredients()) {
            for (net.minecraft.item.ItemStack stack : ingredient.getAccepted()) {
                validateKey(ItemKey.of(stack));
            }
        }
        for (net.minecraft.item.ItemStack leftover : recipe.getLeftovers()) {
            validateKey(ItemKey.of(leftover));
        }
    }

    private static void validateKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            throw new IllegalStateException("item key cannot be built");
        }
        if (key.getTag() != null) {
            NbtCodec.encode(key.getTag());
        }
        key.hashCode();
    }

    private static String safeMessage(Throwable error) {
        if (error == null) {
            return "unknown error";
        }
        String message = error.getMessage();
        if (message == null) {
            return error.getClass()
                .getSimpleName();
        }
        return message.replace('\n', ' ')
            .replace('\r', ' ');
    }

    /**
     * Reverse ingredient -> recipes index, built once for this immutable cache and reused by every
     * availability pass.
     */
    public AvailabilityIndex getAvailabilityIndex() {
        AvailabilityIndex built = availabilityIndex;
        if (built == null) {
            synchronized (this) {
                built = availabilityIndex;
                if (built == null) {
                    built = AvailabilityIndex.of(this);
                    availabilityIndex = built;
                }
            }
        }
        return built;
    }

    @Override
    public java.util.Set<ItemKey> outputKeys() {
        return getOutputKeys();
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> recipes = index.get(output);
        return recipes == null ? Collections.<CraftRecipe>emptyList() : recipes;
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        if (pattern == null || pattern.getItem() == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        List<ItemKey> keys;
        if (pattern.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
            keys = keysByItem.get(pattern.getItem());
        } else {
            Map<Integer, List<ItemKey>> byDamage = keysByItemDamage.get(pattern.getItem());
            keys = byDamage == null ? null : byDamage.get(Integer.valueOf(pattern.getItemDamage()));
        }
        if (keys != null) {
            for (ItemKey key : keys) {
                if (RecipeSource.patternMatches(pattern, key)) {
                    result.addAll(index.get(key));
                }
            }
        }
        return result;
    }

    @Override
    public MissingKind missingKind(ItemKey key) {
        if (key == null) {
            return MissingKind.UNKNOWN;
        }
        MissingKind cached = missingKinds.get(key);
        if (cached != null) {
            return cached;
        }
        MissingKind computed = RecipeSource.super.missingKind(key);
        MissingKind previous = missingKinds.putIfAbsent(key, computed);
        return previous == null ? computed : previous;
    }

    /** All item keys produced by at least one usable recipe. The view is immutable. */
    public java.util.Set<ItemKey> getOutputKeys() {
        return index.keySet();
    }

    public RecipeAnalysis getAnalysis() {
        return analysis;
    }

    public int getRecipeCount() {
        return recipeCount;
    }

    public int getUsableRecipeCount() {
        return usableRecipeCount;
    }

    public int getLeftOutCount() {
        return Math.max(0, recipeCount - usableRecipeCount);
    }

    public int getUnknownCount() {
        return unknownCount;
    }

    public int getRefusedCount() {
        return refusedCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public Map<String, Integer> getUnknownKinds() {
        return unknownKinds;
    }

    public Throwable getFirstFailure() {
        return firstFailure;
    }

    public byte[] getFingerprint() {
        return fingerprint == null ? null : fingerprint.clone();
    }

    /** One-line summary used for the startup log. */
    public String getReport() {
        return report;
    }

    static String safeMessageForLog(Throwable error) {
        if (error == null) {
            return "unknown error";
        }
        String message = error.getMessage();
        String text = error.getClass()
            .getName()
            + (message == null ? ""
                : ": " + message.replace('\n', ' ')
                    .replace('\r', ' '));
        StackTraceElement[] trace = error.getStackTrace();
        if (trace != null && trace.length > 0) {
            text = text + " at " + trace[0].toString();
        }
        return text;
    }
}
