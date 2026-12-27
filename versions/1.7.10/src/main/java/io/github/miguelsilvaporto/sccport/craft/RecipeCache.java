package io.github.miguelsilvaporto.sccport.craft;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable prepared recipe index. It is produced either from scratch or by reusing per-recipe
 * entries from the cache file; only recipes whose content fingerprint changed are confirmed again.
 */
public final class RecipeCache implements RecipeSource {

    /** Format version is part of both the content fingerprint and the cache file header. */
    static final int FORMAT_VERSION = 1;

    private static final Logger DEFAULT_LOGGER = LogManager.getLogger("scc_unofficial");

    private final Map<ItemKey, List<CraftRecipe>> index;
    private final RecipeAnalysis analysis;
    private final byte[] fingerprint;
    private final int recipeCount;
    private final String report;

    private RecipeCache(Map<ItemKey, List<CraftRecipe>> index, RecipeAnalysis analysis, byte[] fingerprint,
        int recipeCount, String report) {
        this.index = index;
        this.analysis = analysis;
        this.fingerprint = fingerprint == null ? null : fingerprint.clone();
        this.recipeCount = recipeCount;
        this.report = report;
    }

    static RecipeCache prepareInMemory(RecipeSnapshot snapshot, ItemNames names) {
        return prepare(snapshot, null, names, null);
    }

    static RecipeCache prepare(RecipeSnapshot snapshot, File cacheFile, ItemNames names, Logger logger) {
        long started = System.nanoTime();
        ItemNames itemNames = names == null ? ItemNames.registry() : names;
        Logger log = logger == null ? DEFAULT_LOGGER : logger;

        Map<RecipeKey, RawRecipe> unique = new LinkedHashMap<RecipeKey, RawRecipe>();
        for (RawRecipe raw : snapshot.recipes) {
            RecipeKey key = new RecipeKey(raw.fingerprint);
            if (!unique.containsKey(key)) {
                unique.put(key, raw);
            }
        }

        RecipeCacheFile.Loaded loaded = null;
        if (cacheFile != null) {
            try {
                loaded = RecipeCacheFile.load(cacheFile, itemNames);
            } catch (RuntimeException e) {
                loaded = RecipeCacheFile.Loaded.invalid("cache file could not be read");
            } catch (LinkageError e) {
                loaded = RecipeCacheFile.Loaded.invalid("cache file could not be read");
            }
        }

        boolean unchanged = loaded != null && loaded.valid
            && Arrays.equals(loaded.globalFingerprint, snapshot.globalFingerprint);
        boolean entryFailure = false;
        int reused = 0;
        int preparedCount = 0;
        Map<RecipeKey, PreparedRecipe> prepared = new LinkedHashMap<RecipeKey, PreparedRecipe>();
        for (Map.Entry<RecipeKey, RawRecipe> entry : unique.entrySet()) {
            RecipeKey key = entry.getKey();
            PreparedRecipe result = null;
            if (loaded != null && loaded.valid) {
                byte[] payload = loaded.entryPayloads.get(key);
                if (payload != null) {
                    try {
                        result = RecipeCacheFile.decodeEntry(payload, itemNames);
                    } catch (IOException e) {
                        result = null;
                    } catch (RuntimeException e) {
                        result = null;
                    } catch (LinkageError e) {
                        result = null;
                    }
                    if (result == null) {
                        entryFailure = true;
                    }
                } else {
                    entryFailure = true;
                }
            }
            if (result == null) {
                result = RecipeConverter.prepare(entry.getValue());
                preparedCount++;
            } else {
                reused++;
            }
            prepared.put(key, result);
        }

        Map<ItemKey, List<CraftRecipe>> mutableIndex = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        for (RawRecipe raw : snapshot.recipes) {
            PreparedRecipe entry = prepared.get(new RecipeKey(raw.fingerprint));
            if (entry == null || entry.isSkipped()) {
                continue;
            }
            ItemKey output = entry.recipe.getOutputKey();
            if (output == null) {
                continue;
            }
            List<CraftRecipe> list = mutableIndex.get(output);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                mutableIndex.put(output, list);
            }
            list.add(entry.recipe);
        }
        Map<ItemKey, List<CraftRecipe>> immutableIndex = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : mutableIndex.entrySet()) {
            immutableIndex.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        Map<ItemKey, List<CraftRecipe>> index = Collections.unmodifiableMap(immutableIndex);

        boolean analysisLoaded = loaded != null && loaded.valid && loaded.analysis != null;
        boolean allReused = loaded != null && loaded.valid
            && !entryFailure
            && preparedCount == 0
            && reused == unique.size();
        boolean used = loaded != null && loaded.valid && unchanged && allReused && analysisLoaded;
        RecipeAnalysis finalAnalysis;
        if (analysisLoaded && unchanged && allReused) {
            finalAnalysis = loaded.analysis;
        } else {
            finalAnalysis = RecipeAnalysis.compute(index, snapshot.recipes.size(), itemNames);
        }

        String status;
        String why;
        if (used) {
            status = "used";
            why = "unchanged";
        } else {
            status = "rebuilt";
            if (loaded == null) {
                why = "in-memory preparation";
            } else if (!loaded.valid) {
                why = loaded.problem;
            } else if (!unchanged) {
                why = "recipes changed (" + preparedCount + " prepared, " + reused + " reused)";
            } else if (!analysisLoaded) {
                why = "cache analysis incomplete (" + preparedCount + " prepared, " + reused + " reused)";
            } else {
                why = "cache entries incomplete (" + preparedCount + " prepared, " + reused + " reused)";
            }
        }

        if (cacheFile != null && !used) {
            try {
                RecipeCacheFile.write(cacheFile, snapshot.globalFingerprint, prepared, finalAnalysis, itemNames);
            } catch (IOException e) {
                why = why + "; cache not saved: " + safeMessage(e);
            } catch (RuntimeException e) {
                why = why + "; cache not saved: " + safeMessage(e);
            }
        }

        long elapsed = (System.nanoTime() - started) / 1_000_000L;
        String report = "Recipe cache " + status
            + ": "
            + why
            + ", "
            + snapshot.recipes.size()
            + " recipes, "
            + elapsed
            + " ms";
        if (logger != null) {
            log.info(report);
        }
        return new RecipeCache(index, finalAnalysis, snapshot.globalFingerprint, snapshot.recipes.size(), report);
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        if (message == null) {
            return error.getClass()
                .getSimpleName();
        }
        return message.replace('\n', ' ')
            .replace('\r', ' ');
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> recipes = index.get(output);
        return recipes == null ? Collections.<CraftRecipe>emptyList() : recipes;
    }

    public RecipeAnalysis getAnalysis() {
        return analysis;
    }

    public int getRecipeCount() {
        return recipeCount;
    }

    public byte[] getFingerprint() {
        return fingerprint == null ? null : fingerprint.clone();
    }

    /** One-line summary used for the startup log. */
    public String getReport() {
        return report;
    }
}
