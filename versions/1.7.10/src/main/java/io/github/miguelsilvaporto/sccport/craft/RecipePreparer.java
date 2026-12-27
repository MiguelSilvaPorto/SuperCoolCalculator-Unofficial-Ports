package io.github.miguelsilvaporto.sccport.craft;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Asynchronous, once-per-start recipe preparation. The recipe list is read on the calling (main)
 * thread by {@link #startOnce(File)}; confirmation, analysis and cache IO run on a daemon worker
 * thread. Until the result is ready orders get {@link PlanProblem#RECIPES_NOT_READY}.
 */
public final class RecipePreparer implements RecipeSource {

    public enum State {
        NOT_STARTED,
        PREPARING,
        READY
    }

    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final AtomicReference<RecipePreparer> CURRENT = new AtomicReference<RecipePreparer>();

    private final RecipeSnapshot snapshot;
    private final File cacheFile;
    private final ItemNames names;
    private final Logger logger;
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final CountDownLatch done = new CountDownLatch(1);
    private volatile State state = State.NOT_STARTED;
    private volatile RecipeCache cache;
    private volatile String report;
    private volatile String statusMessage = "Autocrafting recipes are still being prepared";

    RecipePreparer(RecipeSnapshot snapshot, File cacheFile, ItemNames names, Logger logger) {
        this.snapshot = snapshot;
        this.cacheFile = cacheFile;
        this.names = names == null ? ItemNames.registry() : names;
        this.logger = logger == null ? LOG : logger;
    }

    /**
     * Starts preparation once per game launch. Must be called on the main thread; reading the
     * CraftingManager recipe list happens synchronously here, everything expensive happens on the
     * daemon worker. Later calls return the first instance without reading or working again.
     */
    public static RecipePreparer startOnce(File cacheFile) {
        synchronized (CURRENT) {
            RecipePreparer existing = CURRENT.get();
            if (existing != null) {
                return existing;
            }
            ItemNames names = ItemNames.registry();
            RecipeSnapshot snapshot = RecipeSnapshot.readCraftingManager(names, OreEntries.oreDictionary());
            RecipePreparer created = new RecipePreparer(snapshot, cacheFile, names, LOG);
            CURRENT.set(created);
            return created.start();
        }
    }

    /** Returns the current preparation, or null before {@link #startOnce(File)} was called. */
    public static RecipePreparer current() {
        return CURRENT.get();
    }

    /** Starts the background worker once; later calls do nothing and return this instance. */
    public RecipePreparer start() {
        if (started.compareAndSet(false, true)) {
            state = State.PREPARING;
            Thread worker = new Thread(this::prepare, "SCC recipe preparation");
            worker.setDaemon(true);
            worker.start();
        }
        return this;
    }

    private void prepare() {
        try {
            RecipeCache built = RecipeCache.prepare(snapshot, cacheFile, names, logger);
            cache = built;
            report = built.getReport();
            statusMessage = "ready";
        } catch (Throwable error) {
            try {
                RecipeCache fallback = RecipeCache.prepareInMemory(snapshot, names);
                cache = fallback;
                report = fallback.getReport();
                statusMessage = "ready (cache write failed: " + error.getClass()
                    .getSimpleName() + ")";
            } catch (Throwable ignored) {
                statusMessage = "recipe preparation failed";
            }
        } finally {
            state = State.READY;
            done.countDown();
        }
    }

    @Override
    public boolean isReady() {
        return state == State.READY && cache != null;
    }

    @Override
    public String getNotReadyReason() {
        return isReady() ? null : statusMessage;
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    public State getState() {
        return state;
    }

    public String getReport() {
        return report;
    }

    public RecipeCache getCache() {
        return cache;
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        RecipeCache currentCache = cache;
        if (currentCache == null || state != State.READY) {
            return Collections.emptyList();
        }
        return currentCache.recipesFor(output);
    }

    /** Waits for the background preparation; returns whether it became ready in time. */
    public boolean awaitReady(long timeoutMillis) throws InterruptedException {
        done.await(timeoutMillis, TimeUnit.MILLISECONDS);
        return isReady();
    }
}
