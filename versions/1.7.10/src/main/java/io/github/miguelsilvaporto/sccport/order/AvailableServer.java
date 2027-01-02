/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side availability pass and changes-only delivery adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/screen/NetworkTerminalScreen.java and CraftSim answer cache.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityChecker;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityIndex;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityRecipes;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipeGraph;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/**
 * Server side worker orchestration for the "only with ingredients" filter. Work is grouped per
 * network (not per player), taken from a stock snapshot on the server thread, submitted to the
 * existing order worker pool, rate limited to about one pass per second per network, cancelled
 * when the snapshot changes or the last terminal closes, and delivered per player as full then
 * changes-only chunked messages.
 */
public final class AvailableServer {

    public static final long MIN_INTERVAL_NANOS = 1_000_000_000L;
    private static final long NEXT_PART_NANOS = 250_000_000L;
    public static final long BUDGET_NANOS = AvailabilityChecker.DEFAULT_BUDGET_NANOS;
    private static final int REMEMBERED_RECIPES = 4;
    private static final Map<List<Object>, AvailabilityRecipes> RECIPES = new LinkedHashMap<List<Object>, AvailabilityRecipes>(
        8,
        0.75F,
        true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<List<Object>, AvailabilityRecipes> eldest) {
            return size() > REMEMBERED_RECIPES;
        }
    };

    private static final ConcurrentLinkedQueue<Runnable> REQUESTS = new ConcurrentLinkedQueue<Runnable>();
    private static final Map<EntityPlayerMP, Session> SESSIONS = new LinkedHashMap<EntityPlayerMP, Session>();
    private static final IdentityHashMap<NetworkView, NetworkState> NETWORKS = new IdentityHashMap<NetworkView, NetworkState>();
    private static final AvailabilityMemory MEMORY = new AvailabilityMemory();
    private static long epoch;

    private AvailableServer() {}

    static final class ComputeToken implements AvailabilityChecker.CancelCheck {

        private volatile boolean cancelled;

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        void cancel() {
            cancelled = true;
        }
    }

    private static final class Session {

        final EntityPlayerMP player;
        final World world;
        final int x;
        final int y;
        final int z;
        final AvailableDelivery delivery;
        final AvailableDelivery machineDelivery;
        NetworkState network;

        Session(EntityPlayerMP player, World world, int x, int y, int z) {
            this.player = player;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.delivery = new AvailableDelivery(x, y, z, OrderWire.REGISTRY);
            this.machineDelivery = new AvailableDelivery(x, y, z, OrderWire.REGISTRY);
        }
    }

    private static final class NetworkState {

        final NetworkView view;
        final World world;
        final Set<Session> sessions = new LinkedHashSet<Session>();
        /** The live stock of the network; copied only when a pass starts. */
        Map<ItemKey, Long> latestStock = Collections.emptyMap();
        long stockVersion;
        boolean dirty = true;
        long lastScheduledNanos = Long.MIN_VALUE;
        /** The last pass ran out of time: the next one follows soon. */
        boolean unfinished;
        /** When refusals older than the stock are due, or 0. */
        long recheckNanos;
        RecipeCache lastCache;
        String lastRules = "";
        ComputeToken runningToken;
        Set<ItemKey> availableSet;
        /** All that the machines here have a recipe for; replaced only when it changes. */
        volatile AvailableDelivery.Ready machineSet;
        AvailableDelivery.Ready machineSetSent;
        final AvailabilityChecker.Cache passCache;
        /** Under which the answers are remembered. */
        final String name;

        NetworkState(NetworkView view, World world) {
            this.view = view;
            this.world = world;
            this.name = nameOf(world, view);
            AvailabilityMemory.Known known = MEMORY.recall(name, System.nanoTime());
            this.passCache = known == null ? new AvailabilityChecker.Cache() : known.answers;
            this.availableSet = known == null ? null : known.shown;
        }
    }

    /** A network that cannot be read is only remembered as itself; that must never keep a terminal from opening. */
    private static String nameOf(World world, NetworkView view) {
        try {
            return AvailabilityMemory.nameOf(world, view);
        } catch (RuntimeException error) {
            return "view " + System.identityHashCode(view);
        }
    }

    /** Called from the server started/stopping events (through OrderServer). */
    public static void reset() {
        epoch++;
        for (NetworkState state : new ArrayList<NetworkState>(NETWORKS.values())) {
            cancelRunning(state);
            state.sessions.clear();
            state.availableSet = null;
        }
        NETWORKS.clear();
        MEMORY.clear();
        SESSIONS.clear();
        REQUESTS.clear();
        synchronized (RECIPES) {
            RECIPES.clear();
        }
    }

    public static void playerOpenedTerminal(EntityPlayerMP player, World world, int x, int y, int z) {
        if (player == null) {
            return;
        }
        Session old = SESSIONS.remove(player);
        if (old != null) {
            detach(old);
        }
        SESSIONS.put(player, new Session(player, world, x, y, z));
    }

    public static void playerClosedTerminal(EntityPlayerMP player, World world, int x, int y, int z) {
        if (player == null) {
            return;
        }
        Session session = SESSIONS.get(player);
        if (session == null) {
            return;
        }
        if (session.world != world || session.x != x || session.y != y || session.z != z) {
            return;
        }
        SESSIONS.remove(player);
        detach(session);
    }

    /**
     * Called on the server thread from ContainerTerminal's poll with the current stock listing.
     * A changed version marks the network dirty. A pass that is under way goes on to its end and is
     * shown: with a stock that changes all the time, stopping it would mean that none ever ends.
     */
    public static void terminalPolled(EntityPlayerMP player, World world, int x, int y, int z, NetworkView network,
        long version, Map<ItemKey, Long> stock) {
        if (player == null || world == null || network == null) {
            return;
        }
        Session session = SESSIONS.get(player);
        if (session == null) {
            return;
        }
        if (session.world != world || session.x != x || session.y != y || session.z != z) {
            return;
        }
        NetworkState state = NETWORKS.get(network);
        if (state == null) {
            NetworkState before = session.network;
            if (before != null) {
                // The network was read anew, for example after a block was placed.
                MEMORY.keep(before.name, before.passCache, before.availableSet, System.nanoTime());
            }
            state = new NetworkState(network, world);
            NETWORKS.put(network, state);
            state.dirty = true;
        }
        if (stock != state.latestStock || version != state.stockVersion) {
            state.latestStock = stock;
            state.stockVersion = version;
            state.dirty = true;
        }
        if (session.network != state) {
            if (session.network != null) {
                session.network.sessions.remove(session);
                if (session.network.sessions.isEmpty()) {
                    dropState(session.network);
                }
            }
            session.network = state;
            state.sessions.add(session);
            if (state.availableSet != null) {
                session.delivery.offer(state.availableSet);
            }
            if (state.machineSet != null) {
                session.machineDelivery.offer(state.machineSet);
            }
        }
    }

    public static void enqueueRequest(final EntityPlayerMP player, final OrderAvailableRequestMessage message) {
        if (player == null || message == null) {
            return;
        }
        REQUESTS.add(new Runnable() {

            @Override
            public void run() {
                handleRequest(player, message);
            }
        });
    }

    private static void handleRequest(EntityPlayerMP player, OrderAvailableRequestMessage message) {
        if (!isOnline(player) || message == null || !message.isValid()) {
            return;
        }
        if (!(player.openContainer instanceof ContainerTerminal)) {
            return;
        }
        ContainerTerminal container = (ContainerTerminal) player.openContainer;
        if (!container.isServerSide() || container.getX() != message.getX()
            || container.getY() != message.getY()
            || container.getZ() != message.getZ()
            || !container.canInteractWith(player)) {
            return;
        }
        if (!SccSecurity.check(
            player,
            container.getWorld(),
            container.getX(),
            container.getY(),
            container.getZ(),
            SccSecurity.Right.ORDER)) {
            return;
        }
        Session session = SESSIONS.get(player);
        if (session == null || session.x != message.getX()
            || session.y != message.getY()
            || session.z != message.getZ()) {
            return;
        }
        session.delivery.requestFull();
        session.machineDelivery.requestFull();
        NetworkState state = session.network;
        if (state != null && state.machineSet != null) {
            session.machineDelivery.offer(state.machineSet);
        }
        if (state != null && state.availableSet != null) {
            session.delivery.offer(state.availableSet);
        }
    }

    /** Called every server tick after OrderServer drained worker completions. */
    public static void tickServer() {
        long now = System.nanoTime();
        drainRequests();
        Iterator<Map.Entry<EntityPlayerMP, Session>> iterator = SESSIONS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<EntityPlayerMP, Session> entry = iterator.next();
            if (!isOnline(entry.getKey())) {
                iterator.remove();
                detach(entry.getValue());
            }
        }
        RecipePreparer preparer = RecipePreparer.current();
        RecipeCache cache = preparer != null && preparer.isReady() ? preparer.getCache() : null;
        if (cache != null) {
            for (NetworkState state : new ArrayList<NetworkState>(NETWORKS.values())) {
                if (state.sessions.isEmpty()) {
                    dropState(state);
                    continue;
                }
                if (state.lastCache != cache) {
                    state.dirty = true;
                    cancelRunning(state);
                }
                if (state.world != null && state.world.getTotalWorldTime() % 20L == 0L) {
                    String currentRules = ControllerRules.recipeRules(state.world, state.view)
                        .encode();
                    if (!currentRules.equals(state.lastRules)) {
                        state.dirty = true;
                        cancelRunning(state);
                    }
                }
                if (state.recheckNanos != 0L && now - state.recheckNanos >= 0L) {
                    state.recheckNanos = 0L;
                    state.dirty = true;
                }
                if (state.dirty && state.runningToken == null
                    && (due(state.lastScheduledNanos, now)
                        || state.unfinished && now - state.lastScheduledNanos >= NEXT_PART_NANOS)) {
                    schedule(state, cache, now);
                }
            }
        }
        for (Session session : new ArrayList<Session>(SESSIONS.values())) {
            if (!isOnline(session.player)) {
                continue;
            }
            send(session.player, session.delivery.tick(), false);
            send(session.player, session.machineDelivery.tick(), true);
        }
    }

    private static void send(EntityPlayerMP player, AvailableDelivery.Outgoing part, boolean machines) {
        if (part == null) {
            return;
        }
        OrderAvailableMessage message = new OrderAvailableMessage(
            part.getX(),
            part.getY(),
            part.getZ(),
            part.getVersion(),
            part.getChunkIndex(),
            part.getChunkCount(),
            part.getData());
        OrderNetwork.sendTo(machines ? message.ofMachines() : message, player);
    }

    private static void drainRequests() {
        Runnable task;
        while ((task = REQUESTS.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Available set request failed", e);
            }
        }
    }

    static boolean due(long lastScheduledNanos, long now) {
        if (lastScheduledNanos == Long.MIN_VALUE) {
            return true;
        }
        return now < lastScheduledNanos || now - lastScheduledNanos >= MIN_INTERVAL_NANOS;
    }

    private static void schedule(final NetworkState state, final RecipeCache cache, long now) {
        if (state.latestStock == null || state.sessions.isEmpty()) {
            return;
        }
        final long jobEpoch = epoch;
        final Map<ItemKey, Long> stock = Collections.unmodifiableMap(positiveCopy(state.latestStock));
        // Changes from here on belong to the next pass.
        state.dirty = false;
        FluidStore fluids;
        try {
            fluids = NetworkFluidStore.snapshot(new NetworkFluids(state.view));
        } catch (Throwable e) {
            fluids = FluidStore.empty();
        }
        final FluidStore fluidSnapshot = fluids;
        NetworkMachines.Info machines;
        try {
            machines = NetworkMachines.scan(state.world, state.view);
        } catch (Throwable e) {
            machines = new NetworkMachines.Info();
        }
        final NetworkMachines.Info machineInfo = machines;
        final PlanEnvironment environment = OrderServer.planEnvironment(state.world, state.view, machineInfo);
        final boolean crafter = CrafterOrderRouting.hasWorkingCrafter(state.world, state.view);
        final RecipeRules rules = ControllerRules.recipeRules(state.world, state.view);
        state.lastRules = rules.encode();
        final ComputeToken token = new ComputeToken();
        state.lastCache = cache;
        state.lastScheduledNanos = now;
        state.runningToken = token;
        OrderServer.submitAvailabilityJob(new OrderWorker.Job<AvailabilityChecker.Result>() {

            @Override
            public AvailabilityChecker.Result run() {
                Set<ItemKey> made = machineMakes(machineInfo.source(cache));
                AvailableDelivery.Ready known = state.machineSet;
                if (known == null || !known.holds(made)) {
                    state.machineSet = new AvailableDelivery.Ready(made, OrderWire.REGISTRY);
                }
                return compute(
                    cache,
                    machineInfo,
                    crafter,
                    environment,
                    stock,
                    fluidSnapshot,
                    rules,
                    null,
                    token,
                    state.passCache);
            }
        }, new OrderWorker.Done<AvailabilityChecker.Result>() {

            @Override
            public void done(AvailabilityChecker.Result result, Throwable error) {
                onComputeDone(jobEpoch, state, token, result, error);
            }
        });
    }

    /** What can be ordered with this stock; for the terminal and for an ME network. Runs on a worker thread. */
    static AvailabilityChecker.Result compute(RecipeCache cache, NetworkMachines.Info machineInfo, boolean crafter,
        PlanEnvironment environment, Map<ItemKey, Long> stock, FluidStore fluids, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags, ComputeToken token,
        AvailabilityChecker.Cache passCache) {
        if (token.isCancelled() || Thread.currentThread()
            .isInterrupted()) {
            return null;
        }
        // Without a Calculation Crafter nothing on the network can do a crafting-table recipe.
        AvailabilityIndex base = crafter ? cache.getAvailabilityIndex() : AvailabilityIndex.empty();
        if (token.isCancelled() || Thread.currentThread()
            .isInterrupted()) {
            return null;
        }
        List<CraftRecipe> extraRecipes = new ArrayList<CraftRecipe>();
        MachineRecipeSource everything = null;
        final Set<ItemKey> craftable = crafter ? cache.getOutputKeys() : Collections.<ItemKey>emptySet();
        Set<ItemKey> orderable = craftable;
        try {
            RecipeSource machineSource = machineInfo.source(cache);
            if (machineSource instanceof MachineRecipeSource) {
                // Like an order: a machine without power or with too little voltage makes nothing.
                List<CraftRecipe> all = ((MachineRecipeSource) machineSource).extraRecipes();
                for (CraftRecipe recipe : all) {
                    if (environment
                        .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick())
                        != null) {
                        extraRecipes.add(recipe);
                    }
                }
                if (!extraRecipes.isEmpty()) {
                    orderable = orderable(craftable, extraRecipes);
                }
                if (crafter && extraRecipes.size() == all.size()) {
                    everything = (MachineRecipeSource) machineSource;
                }
            }
        } catch (Throwable e) {
            SccPort.LOG.warn("Could not index machine recipes for the available set", e);
        }
        if (token.isCancelled() || Thread.currentThread()
            .isInterrupted()) {
            return null;
        }
        AvailabilityRecipes graph = recipesOf(crafter ? cache : null, base, extraRecipes, everything);
        return AvailabilityChecker.compute(
            graph,
            stock,
            fluids,
            FluidOption.AUTO,
            stock,
            new LinkedHashSet<ItemKey>(machineInfo.heldTools()),
            machineInfo.selectableCircuitTypes(),
            orderable,
            rules,
            tags,
            BUDGET_NANOS,
            token,
            passCache);
    }

    /**
     * The recipes of one network with their graph. It is the one that orders use when they know the same recipes, and
     * is
     * otherwise built here; the last ones are kept, as building one reads every recipe of the pack.
     */
    private static AvailabilityRecipes recipesOf(RecipeCache table, AvailabilityIndex base, List<CraftRecipe> extra,
        MachineRecipeSource sameAsOrders) {
        List<Object> key = new ArrayList<Object>(extra.size() + 1);
        key.add(base);
        key.addAll(extra);
        synchronized (RECIPES) {
            AvailabilityRecipes known = RECIPES.get(key);
            if (known != null) {
                return known;
            }
        }
        RecipeGraph graph = sameAsOrders == null ? null : sameAsOrders.recipeGraph();
        if (graph == null) {
            List<CraftRecipe> all = new ArrayList<CraftRecipe>();
            if (table != null) {
                for (ItemKey output : table.getOutputKeys()) {
                    all.addAll(table.recipesFor(output));
                }
            }
            all.addAll(extra);
            graph = RecipeGraph.of(all);
        }
        AvailabilityRecipes made = AvailabilityRecipes.of(base, AvailabilityIndex.ofRecipes(extra), graph);
        synchronized (RECIPES) {
            RECIPES.put(key, made);
        }
        return made;
    }

    /** What the table makes and what the machines of this network make: both can be ordered, so both are listed. */
    static Set<ItemKey> orderable(Set<ItemKey> table, List<CraftRecipe> machine) {
        final Set<ItemKey> result = new LinkedHashSet<ItemKey>(table);
        for (CraftRecipe recipe : machine) {
            ItemKey key = recipe == null ? null : ItemKey.of(recipe.getOutput());
            if (key != null) {
                result.add(key);
            }
        }
        return result;
    }

    /** All results of the machines, whether or not their ingredients are there. */
    static Set<ItemKey> machineMakes(RecipeSource source) {
        return source instanceof MachineRecipeSource
            ? orderable(Collections.<ItemKey>emptySet(), ((MachineRecipeSource) source).extraRecipes())
            : Collections.<ItemKey>emptySet();
    }

    private static void onComputeDone(long jobEpoch, NetworkState state, ComputeToken token,
        AvailabilityChecker.Result result, Throwable error) {
        if (jobEpoch != epoch || state.runningToken != token || token.isCancelled()) {
            return;
        }
        state.runningToken = null;
        if (state.machineSet != state.machineSetSent) {
            state.machineSetSent = state.machineSet;
            for (Session session : state.sessions) {
                session.machineDelivery.offer(state.machineSet);
            }
        }
        // The pause counts from the end, so that slow passes do not follow each other at once.
        state.lastScheduledNanos = System.nanoTime();
        if (error != null) {
            state.dirty = true;
            SccPort.LOG.warn("Availability check failed", error);
            return;
        }
        if (result == null || result.isCancelled()) {
            state.dirty = true;
            return;
        }
        Set<ItemKey> shown = new LinkedHashSet<ItemKey>(result.getAvailable());
        if (state.availableSet != null) {
            // Not worked out yet: as it was, so that nothing blinks.
            for (ItemKey key : result.getUnconfirmed()) {
                if (state.availableSet.contains(key)) {
                    shown.add(key);
                }
            }
        }
        state.availableSet = shown;
        state.unfinished = result.isBudgetExceeded() && result.getCheckedCount() > 0;
        state.recheckNanos = result.isAnswersOwed()
            ? Math.max(1L, state.lastScheduledNanos + AvailabilityChecker.Cache.SWEEP_NANOS)
            : 0L;
        if (state.unfinished) {
            // The answers so far are kept, the next pass goes on behind them.
            state.dirty = true;
        }
        for (Session session : state.sessions) {
            if (isOnline(session.player)) {
                session.delivery.offer(state.availableSet);
            }
        }
    }

    private static void cancelRunning(NetworkState state) {
        ComputeToken token = state.runningToken;
        if (token != null) {
            token.cancel();
            state.runningToken = null;
        }
    }

    private static void detach(Session session) {
        NetworkState state = session.network;
        session.network = null;
        if (state == null) {
            return;
        }
        state.sessions.remove(session);
        if (state.sessions.isEmpty()) {
            dropState(state);
        }
    }

    private static void dropState(NetworkState state) {
        cancelRunning(state);
        NETWORKS.remove(state.view);
        MEMORY.keep(state.name, state.passCache, state.availableSet, System.nanoTime());
        state.sessions.clear();
        state.availableSet = null;
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }

    private static Map<ItemKey, Long> positiveCopy(Map<ItemKey, Long> source) {
        Map<ItemKey, Long> copy = new LinkedHashMap<ItemKey, Long>();
        if (source != null) {
            for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return copy;
    }
}
