package io.github.miguelsilvaporto.sccport.craft;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.CraftingRecipeCache;

/**
 * Incremental recipe preparation. Reading the CraftingManager list, ore entries and confirming
 * recipes with foreign code ({@code IRecipe.matches}, {@code getCraftingResult},
 * {@code getContainerItem}) happens on the server/main thread in small time slices. Hashing,
 * analysis and cache file IO happen on a daemon worker thread. A failure of the optional extras
 * never removes working recipes; when nothing usable remains the state is {@link State#FAILED}.
 */
public final class RecipePreparer implements RecipeSource {

    public enum State {
        NOT_STARTED,
        PREPARING,
        READY,
        FAILED
    }

    private enum Phase {
        IDLE,
        SETTLE,
        START_CAPTURE,
        CAPTURE_ORES,
        CAPTURE_RECIPES,
        WAITING_HASH,
        CONVERTING,
        WAITING_FINAL,
        START_LOAD
    }

    interface RecipeInput {

        List<IRecipe> recipes();

        OreEntries ores();
    }

    private static final class LiveRecipeInput implements RecipeInput {

        @Override
        public List<IRecipe> recipes() {
            return CraftingManager.getInstance()
                .getRecipeList();
        }

        @Override
        public OreEntries ores() {
            return OreEntries.oreDictionary();
        }
    }

    private static final class BackgroundResult {

        final long generation;
        final Object value;
        final Throwable error;

        BackgroundResult(long generation, Object value, Throwable error) {
            this.generation = generation;
            this.value = value;
            this.error = error;
        }
    }

    private static final class HashResult {

        final RecipeSnapshot snapshot;
        final RecipeCache.LoadPlan plan;

        HashResult(RecipeSnapshot snapshot, RecipeCache.LoadPlan plan) {
            this.snapshot = snapshot;
            this.plan = plan;
        }
    }

    public static final long DEFAULT_BUDGET_NANOS = 5_000_000L;
    public static final int DEFAULT_SETTLE_TICKS = 20;
    public static final int DEFAULT_CHECK_TICKS = 20;
    private static final String PREPARING_MESSAGE = "Autocrafting recipes are still being prepared";

    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final Object LOCK = new Object();
    private static final AtomicReference<RecipePreparer> CURRENT = new AtomicReference<RecipePreparer>();

    private final RecipeInput input;
    private final RecipeSnapshot preCapturedSnapshot;
    private final File cacheFile;
    private final ItemNames names;
    private final Logger logger;
    private final int settleTicks;
    private final int checkTicks;

    private volatile State state = State.NOT_STARTED;
    private volatile RecipeCache cache;
    private volatile String report;
    private volatile String statusMessage = "Autocrafting recipes are not prepared";
    private volatile Throwable lastFailure;
    private volatile long generation;
    private volatile boolean stopped;
    private volatile Thread workerThread;
    private final AtomicReference<BackgroundResult> background = new AtomicReference<BackgroundResult>();

    // Main-thread only state.
    private Phase phase = Phase.IDLE;
    private int stableTicks;
    private long observedSignature;
    private long captureSignature;
    private long readySignature;
    private int checkCountdown;
    private List<IRecipe> captureList;
    private String[] captureOreNames;
    private int captureOreIndex;
    private final Map<String, List<StackData>> oreStacks = new LinkedHashMap<String, List<StackData>>();
    private final IdentityHashMap<Object, List<String>> oreIdentity = new IdentityHashMap<Object, List<String>>();
    private CapturedOres capturedOres;
    private final List<Throwable> oreErrors = new ArrayList<Throwable>();
    private final List<RawRecipe> capturedRecipes = new ArrayList<RawRecipe>();
    private int captureRecipeIndex;
    private RecipeSnapshot snapshot;
    private RecipeCache.LoadPlan loadPlan;
    private Map<RecipeKey, PreparedRecipe> prepared;
    private List<RawRecipe> pending;
    private int pendingIndex;
    private Throwable firstConversionError;
    private long preparationStartedNanos;

    RecipePreparer(RecipeSnapshot snapshot, File cacheFile, ItemNames names, Logger logger) {
        this.input = null;
        this.preCapturedSnapshot = snapshot;
        this.cacheFile = cacheFile;
        this.names = names == null ? ItemNames.registry() : names;
        this.logger = logger == null ? LOG : logger;
        this.settleTicks = 0;
        this.checkTicks = DEFAULT_CHECK_TICKS;
    }

    RecipePreparer(RecipeInput input, File cacheFile, ItemNames names, Logger logger) {
        this(input, cacheFile, names, logger, DEFAULT_SETTLE_TICKS, DEFAULT_CHECK_TICKS);
    }

    RecipePreparer(RecipeInput input, File cacheFile, ItemNames names, Logger logger, int settleTicks, int checkTicks) {
        this.input = input;
        this.preCapturedSnapshot = null;
        this.cacheFile = cacheFile;
        this.names = names == null ? ItemNames.registry() : names;
        this.logger = logger == null ? LOG : logger;
        this.settleTicks = Math.max(0, settleTicks);
        this.checkTicks = Math.max(1, checkTicks);
    }

    /** Starts or restarts preparation for a running server (new world or dedicated server). */
    public static void serverStarted(File cacheFile) {
        CraftingRecipeCache.recipesChanged();
        synchronized (LOCK) {
            RecipePreparer existing = CURRENT.get();
            if (existing != null) {
                existing.stop();
            }
            RecipePreparer created = new RecipePreparer(
                new LiveRecipeInput(),
                cacheFile,
                ItemNames.registry(),
                LOG,
                DEFAULT_SETTLE_TICKS,
                DEFAULT_CHECK_TICKS);
            CURRENT.set(created);
            created.start();
        }
    }

    /**
     * Starts a fresh recipe preparation for the running server, optionally deleting the saved
     * cache file first. Used by the analysis window's Start/Re-analyse and Clear cache actions.
     */
    public static boolean restart(boolean clearCache) {
        synchronized (LOCK) {
            RecipePreparer existing = CURRENT.get();
            if (existing == null) {
                return false;
            }
            File cacheFile = existing.cacheFile;
            if (clearCache && cacheFile != null) {
                try {
                    if (cacheFile.exists() && !cacheFile.delete()) {
                        LOG.warn("Could not delete the recipe cache file {}", cacheFile);
                    }
                } catch (SecurityException e) {
                    LOG.warn("Could not delete the recipe cache file {}", cacheFile, e);
                }
            }
            existing.stop();
            RecipePreparer created = new RecipePreparer(
                new LiveRecipeInput(),
                cacheFile,
                ItemNames.registry(),
                LOG,
                DEFAULT_SETTLE_TICKS,
                DEFAULT_CHECK_TICKS);
            CURRENT.set(created);
            created.start();
            return true;
        }
    }

    /** Stops a running preparation (analysis window Cancel), keeping the index available to restart. */
    public static boolean cancelCurrent() {
        synchronized (LOCK) {
            RecipePreparer existing = CURRENT.get();
            if (existing == null || existing.state != State.PREPARING) {
                return false;
            }
            existing.stop();
            return true;
        }
    }

    /** Stops preparation when the server or single-player world is closing. */
    public static void serverStopping() {
        CraftingRecipeCache.recipesChanged();
        synchronized (LOCK) {
            RecipePreparer existing = CURRENT.getAndSet(null);
            if (existing != null) {
                existing.stop();
            }
        }
    }

    /**
     * Starts preparation for the current server session if none is active. Later calls in the same
     * session return the existing instance. Use {@link #serverStarted(File)} and
     * {@link #serverStopping()} around server/world lifecycles.
     */
    public static RecipePreparer startOnce(File cacheFile) {
        synchronized (LOCK) {
            RecipePreparer existing = CURRENT.get();
            if (existing != null && existing.state != State.NOT_STARTED) {
                return existing;
            }
            RecipePreparer created = new RecipePreparer(
                new LiveRecipeInput(),
                cacheFile,
                ItemNames.registry(),
                LOG,
                DEFAULT_SETTLE_TICKS,
                DEFAULT_CHECK_TICKS);
            CURRENT.set(created);
            created.start();
            return created;
        }
    }

    /** Returns the current preparation, or null before a server preparation was started. */
    public static RecipePreparer current() {
        return CURRENT.get();
    }

    /** Drives the current preparation for one server tick with the default time budget. */
    public static void tickServer() {
        RecipePreparer current = CURRENT.get();
        if (current != null) {
            current.tick(DEFAULT_BUDGET_NANOS);
        }
    }

    /** Begins preparation on this instance; later calls are no-ops unless it was stopped/failed. */
    public RecipePreparer start() {
        if (stopped || state == State.NOT_STARTED || state == State.FAILED) {
            beginPreparation();
        }
        return this;
    }

    private void beginPreparation() {
        stopped = false;
        generation++;
        interruptWorker();
        background.set(null);
        cache = null;
        report = null;
        lastFailure = null;
        statusMessage = PREPARING_MESSAGE;
        state = State.PREPARING;
        phase = Phase.IDLE;
        stableTicks = 0;
        observedSignature = 0L;
        captureSignature = 0L;
        readySignature = 0L;
        checkCountdown = checkTicks;
        resetCapture();
        preparationStartedNanos = System.nanoTime();
        if (preCapturedSnapshot != null) {
            phase = Phase.START_LOAD;
        } else if (settleTicks <= 0) {
            phase = Phase.START_CAPTURE;
        } else {
            phase = Phase.SETTLE;
        }
    }

    private void restartPreparation() {
        if (stopped) {
            return;
        }
        CraftingRecipeCache.recipesChanged();
        beginPreparation();
    }

    private void resetCapture() {
        captureList = null;
        captureOreNames = null;
        captureOreIndex = 0;
        oreStacks.clear();
        oreIdentity.clear();
        capturedOres = null;
        oreErrors.clear();
        capturedRecipes.clear();
        captureRecipeIndex = 0;
        snapshot = null;
        loadPlan = null;
        prepared = null;
        pending = null;
        pendingIndex = 0;
        firstConversionError = null;
    }

    public void stop() {
        stopped = true;
        generation++;
        interruptWorker();
        background.set(null);
        state = State.NOT_STARTED;
        phase = Phase.IDLE;
        cache = null;
        resetCapture();
        statusMessage = "Autocrafting recipes are not prepared";
    }

    private void interruptWorker() {
        Thread worker = workerThread;
        workerThread = null;
        if (worker != null) {
            worker.interrupt();
        }
    }

    /** Runs one main-thread step with the default 5 ms budget. */
    public void tick() {
        tick(DEFAULT_BUDGET_NANOS);
    }

    /**
     * Runs one main-thread step using at most approximately the given nanosecond budget. Foreign
     * recipe calls happen only in this method, on the caller's thread.
     */
    public void tick(long budgetNanos) {
        if (stopped || state == State.NOT_STARTED) {
            return;
        }
        if (state == State.READY || state == State.FAILED) {
            if (input != null && state != State.NOT_STARTED) {
                if (--checkCountdown <= 0) {
                    checkCountdown = checkTicks;
                    long signature = signature(input.recipes());
                    if (signature != readySignature) {
                        restartPreparation();
                    }
                }
            }
            return;
        }
        if (state != State.PREPARING) {
            return;
        }

        long deadline = System.nanoTime() + Math.max(1L, budgetNanos);
        try {
            List<IRecipe> live = null;
            long liveSignature = 0L;
            if (input != null) {
                live = input.recipes();
                liveSignature = signature(live);
                if (phase == Phase.SETTLE) {
                    if (liveSignature == observedSignature) {
                        stableTicks++;
                    } else {
                        observedSignature = liveSignature;
                        stableTicks = 0;
                    }
                    if (stableTicks < settleTicks) {
                        return;
                    }
                    phase = Phase.START_CAPTURE;
                } else if (phase == Phase.START_CAPTURE) {
                    startCapture(live, liveSignature);
                } else if (phase != Phase.IDLE && phase != Phase.START_LOAD && liveSignature != captureSignature) {
                    restartPreparation();
                    return;
                }
            }

            while (System.nanoTime() < deadline) {
                boolean progressed;
                switch (phase) {
                    case START_LOAD:
                        submitLoadPlanBackground();
                        phase = Phase.WAITING_HASH;
                        progressed = false;
                        break;
                    case START_CAPTURE:
                        if (live == null) {
                            live = input.recipes();
                            liveSignature = signature(live);
                        }
                        startCapture(live, liveSignature);
                        progressed = true;
                        break;
                    case CAPTURE_ORES:
                        progressed = captureOresStep(deadline);
                        break;
                    case CAPTURE_RECIPES:
                        progressed = captureRecipesStep(deadline);
                        break;
                    case WAITING_HASH:
                        progressed = pollHashStep();
                        break;
                    case CONVERTING:
                        progressed = convertStep(deadline);
                        break;
                    case WAITING_FINAL:
                        progressed = pollFinalStep();
                        break;
                    case SETTLE:
                    case IDLE:
                    default:
                        progressed = false;
                        break;
                }
                if (!progressed) {
                    break;
                }
            }
        } catch (Throwable e) {
            if (state == State.PREPARING) {
                failState(e, "recipe preparation failed");
            }
        }
    }

    private void startCapture(List<IRecipe> live, long liveSignature) {
        resetCapture();
        captureList = live;
        captureSignature = liveSignature;
        preparationStartedNanos = System.nanoTime();
        String[] oreNames;
        try {
            OreEntries ores = input.ores();
            oreNames = ores == null ? new String[0] : ores.oreNames();
        } catch (Throwable e) {
            oreErrors.add(e);
            oreNames = new String[0];
        }
        captureOreNames = oreNames == null ? new String[0] : oreNames;
        captureOreIndex = 0;
        phase = Phase.CAPTURE_ORES;
    }

    private boolean captureOresStep(long deadline) {
        if (captureOreNames == null) {
            phase = Phase.CAPTURE_RECIPES;
            return true;
        }
        boolean progressed = false;
        while (captureOreIndex < captureOreNames.length) {
            if (progressed && System.nanoTime() >= deadline) {
                break;
            }
            String name = captureOreNames[captureOreIndex++];
            progressed = true;
            if (name == null) {
                continue;
            }
            List<ItemStack> liveStacks;
            try {
                OreEntries ores = input.ores();
                liveStacks = ores == null ? Collections.<ItemStack>emptyList() : ores.ores(name);
            } catch (Throwable e) {
                if (oreErrors.isEmpty()) {
                    oreErrors.add(e);
                }
                continue;
            }
            List<StackData> captured = RecipeSnapshot.captureOreList(liveStacks, names, oreErrors);
            oreStacks.put(name, captured);
            if (liveStacks != null) {
                List<String> identityNames = oreIdentity.get(liveStacks);
                if (identityNames == null) {
                    identityNames = new ArrayList<String>();
                    oreIdentity.put(liveStacks, identityNames);
                }
                identityNames.add(name);
            }
        }
        if (captureOreIndex >= captureOreNames.length) {
            capturedOres = new CapturedOres(oreStacks, oreIdentity);
            phase = Phase.CAPTURE_RECIPES;
            return true;
        }
        return progressed;
    }

    private boolean captureRecipesStep(long deadline) {
        if (captureList == null) {
            return false;
        }
        int size;
        try {
            size = captureList.size();
        } catch (Throwable e) {
            restartPreparation();
            return false;
        }
        boolean progressed = false;
        while (captureRecipeIndex < size) {
            if (progressed && System.nanoTime() >= deadline) {
                break;
            }
            IRecipe recipe;
            try {
                recipe = captureList.get(captureRecipeIndex++);
            } catch (Throwable e) {
                restartPreparation();
                return false;
            }
            progressed = true;
            if (recipe == null) {
                continue;
            }
            capturedRecipes.addAll(RecipeSnapshot.captureRecipesSafe(recipe, names, capturedOres));
        }
        try {
            size = captureList.size();
        } catch (Throwable e) {
            restartPreparation();
            return false;
        }
        if (captureRecipeIndex >= size) {
            if (input != null && signature(input.recipes()) != captureSignature) {
                restartPreparation();
                return false;
            }
            submitHashBackground();
            phase = Phase.WAITING_HASH;
            return true;
        }
        return progressed;
    }

    private void submitLoadPlanBackground() {
        final long gen = generation;
        final RecipeSnapshot fixed = preCapturedSnapshot;
        startBackground(gen, () -> new HashResult(fixed, RecipeCache.loadPlan(fixed, cacheFile, names)));
    }

    private void submitHashBackground() {
        final long gen = generation;
        final List<RawRecipe> raws = new ArrayList<RawRecipe>(capturedRecipes);
        final CapturedOres ores = capturedOres == null ? CapturedOres.empty() : capturedOres;
        startBackground(gen, () -> {
            RecipeSnapshot built = RecipeSnapshot.finishCapture(raws, ores, names);
            RecipeCache.LoadPlan plan = RecipeCache.loadPlan(built, cacheFile, names);
            return new HashResult(built, plan);
        });
    }

    private void submitFinalizeBackground() {
        final long gen = generation;
        final RecipeSnapshot fixedSnapshot = snapshot;
        final Map<RecipeKey, PreparedRecipe> fixedPrepared = prepared;
        final RecipeCache.LoadPlan fixedPlan = loadPlan;
        final Throwable firstError = firstConversionError;
        final long started = preparationStartedNanos;
        startBackground(gen, () -> {
            RecipeCache built = RecipeCache
                .finish(fixedSnapshot, fixedPrepared, fixedPlan, cacheFile, names, firstError, started);
            return built;
        });
    }

    private void startBackground(long gen, Callable<Object> task) {
        interruptWorker();
        Thread worker = new Thread(() -> {
            try {
                Object value = task.call();
                if (gen == generation && !stopped) {
                    background.set(new BackgroundResult(gen, value, null));
                }
            } catch (Throwable e) {
                if (gen == generation && !stopped) {
                    background.set(new BackgroundResult(gen, null, e));
                }
            }
        }, io.github.miguelsilvaporto.sccport.order.OrderWorker.SERVER_SIDE);
        worker.setDaemon(true);
        workerThread = worker;
        worker.start();
    }

    private boolean pollHashStep() {
        BackgroundResult result = background.getAndSet(null);
        if (result == null) {
            return false;
        }
        if (result.generation != generation) {
            return true;
        }
        if (result.error != null) {
            failState(result.error, "recipe hashing or cache lookup failed");
            return false;
        }
        HashResult hashResult = (HashResult) result.value;
        snapshot = hashResult.snapshot;
        loadPlan = hashResult.plan;
        prepared = new LinkedHashMap<RecipeKey, PreparedRecipe>(loadPlan.reused);
        pending = loadPlan.pending;
        pendingIndex = 0;
        firstConversionError = null;
        phase = Phase.CONVERTING;
        return true;
    }

    private boolean convertStep(long deadline) {
        if (pending == null) {
            pending = Collections.emptyList();
        }
        boolean progressed = false;
        while (pendingIndex < pending.size()) {
            if (progressed && System.nanoTime() >= deadline) {
                break;
            }
            RawRecipe raw = pending.get(pendingIndex++);
            progressed = true;
            PreparedRecipe result = RecipeCache.convertSafely(raw);
            if (result.isFailed() && firstConversionError == null) {
                firstConversionError = result.error;
            }
            if (raw != null && raw.fingerprint != null) {
                prepared.put(new RecipeKey(raw.fingerprint), result);
            }
        }
        if (pendingIndex >= pending.size()) {
            submitFinalizeBackground();
            phase = Phase.WAITING_FINAL;
            return true;
        }
        return progressed;
    }

    private boolean pollFinalStep() {
        BackgroundResult result = background.getAndSet(null);
        if (result == null) {
            return false;
        }
        if (result.generation != generation) {
            return true;
        }
        if (result.error != null) {
            failState(result.error, "recipe finalization failed");
            return false;
        }
        if (input != null) {
            try {
                if (signature(input.recipes()) != captureSignature) {
                    restartPreparation();
                    return false;
                }
            } catch (Throwable e) {
                failState(e, "recipe list check failed");
                return false;
            }
        }
        RecipeCache built = (RecipeCache) result.value;
        publish(built);
        return false;
    }

    private void publish(RecipeCache built) {
        if (built.getUsableRecipeCount() == 0 && built.getRecipeCount() > 0) {
            Throwable cause = built.getFirstFailure();
            if (cause == null) {
                cause = new IllegalStateException(
                    "all " + built.getRecipeCount()
                        + " recipes were left out (unknown "
                        + built.getUnknownCount()
                        + ", refused "
                        + built.getRefusedCount()
                        + ", failed "
                        + built.getFailedCount()
                        + ")");
            }
            failState(cause, built.getReport());
            return;
        }
        CraftingRecipeCache.recipesChanged();
        cache = built;
        report = built.getReport();
        statusMessage = "ready";
        state = State.READY;
        phase = Phase.IDLE;
        readySignature = captureSignature;
        checkCountdown = checkTicks;
        resetCapture();
        if (logger != null) {
            logger.info(built.getReport());
        }
    }

    private void failState(Throwable cause, String details) {
        generation++;
        interruptWorker();
        background.set(null);
        Throwable failure = cause == null ? new IllegalStateException("recipe preparation failed") : cause;
        lastFailure = failure;
        report = details;
        String causeText = RecipeCache.safeMessageForLog(failure);
        statusMessage = "Autocrafting recipe preparation failed: " + causeText;
        cache = null;
        state = State.FAILED;
        phase = Phase.IDLE;
        readySignature = captureSignature;
        checkCountdown = checkTicks;
        resetCapture();
        if (logger != null) {
            String suffix = details == null || details.isEmpty() ? "" : " [" + details + "]";
            logger.error("Autocrafting recipe preparation failed: " + causeText + suffix);
        }
    }

    /** Server thread only, like {@link #tick()}. */
    public RecipeProgress progress() {
        RecipeCache ready = cache;
        if (state == State.READY && ready != null) {
            int usable = ready.getUsableRecipeCount();
            return new RecipeProgress(RecipeProgress.DONE, 1000, usable, usable);
        }
        if (state == State.FAILED) {
            return new RecipeProgress(RecipeProgress.FAILED, 0, 0, 0);
        }
        if (state != State.PREPARING) {
            return new RecipeProgress(RecipeProgress.NONE, 0, 0, 0);
        }
        int permille = 0;
        int done = 0;
        int total = 0;
        switch (phase) {
            case CAPTURE_ORES:
                permille = RecipeProgress
                    .between(0, 50, captureOreIndex, captureOreNames == null ? 0 : captureOreNames.length);
                break;
            case CAPTURE_RECIPES:
                total = captureList == null ? 0 : captureList.size();
                done = captureRecipeIndex;
                permille = RecipeProgress.between(50, 400, done, total);
                break;
            case WAITING_HASH:
                permille = 400;
                break;
            case CONVERTING:
                total = pending == null ? 0 : pending.size();
                done = pendingIndex;
                permille = RecipeProgress.between(450, 950, done, total);
                break;
            case WAITING_FINAL:
                permille = 950;
                break;
            default:
                break;
        }
        return new RecipeProgress(RecipeProgress.RUNNING, permille, done, total);
    }

    private static long signature(List<IRecipe> list) {
        if (list == null) {
            return 0L;
        }
        try {
            int size = list.size();
            long hash = 0xcbf29ce484222325L ^ size;
            for (int i = 0; i < size; i++) {
                IRecipe recipe = list.get(i);
                long id = recipe == null ? 0L : System.identityHashCode(recipe);
                hash ^= id;
                hash *= 0x100000001b3L;
                hash ^= hash >>> 32;
            }
            return hash;
        } catch (Throwable e) {
            return Long.MIN_VALUE;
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

    public Throwable getLastFailure() {
        return lastFailure;
    }

    /** Recipe output keys of the current ready cache, or an empty set while not ready. */
    public java.util.Set<ItemKey> getCraftableKeys() {
        RecipeCache currentCache = cache;
        if (currentCache == null || state != State.READY) {
            return Collections.emptySet();
        }
        return currentCache.getOutputKeys();
    }

    /** The ready cache itself: it never changes, while this object gets a new one after a reload. */
    @Override
    public RecipeSource content() {
        RecipeCache currentCache = cache;
        return currentCache == null || state != State.READY ? this : currentCache;
    }

    @Override
    public java.util.Set<ItemKey> outputKeys() {
        RecipeCache currentCache = cache;
        if (currentCache == null || state != State.READY) {
            return Collections.emptySet();
        }
        return currentCache.outputKeys();
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        RecipeCache currentCache = cache;
        if (currentCache == null || state != State.READY) {
            return Collections.emptyList();
        }
        return currentCache.recipesFor(output);
    }

    @Override
    public MissingKind missingKind(ItemKey key) {
        RecipeSource current = content();
        return current == this ? RecipeSource.super.missingKind(key) : current.missingKind(key);
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        RecipeCache currentCache = cache;
        if (currentCache == null || state != State.READY) {
            return Collections.emptyList();
        }
        return currentCache.recipesMatchingOutput(pattern);
    }

    /** Waits for preparation; returns whether it became ready in time. Caller must keep ticking. */
    public boolean awaitReady(long timeoutMillis) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMillis));
        while (state == State.PREPARING && System.nanoTime() < deadline) {
            Thread.sleep(1L);
        }
        return isReady();
    }
}
