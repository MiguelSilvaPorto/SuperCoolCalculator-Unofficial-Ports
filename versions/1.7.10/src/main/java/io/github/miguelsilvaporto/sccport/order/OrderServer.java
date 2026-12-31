/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order request handling, rate limit and execution flow adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), files network/CraftOrders.java, client/OrderClient.java and
 * client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobDetails;
import io.github.miguelsilvaporto.sccport.jobs.JobNotices;
import io.github.miguelsilvaporto.sccport.processing.FluidOutputStorage;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/**
 * Server side of terminal orders: validation, per-player plan rate limit, asynchronous planning
 * on immutable stock snapshots, execution on the server thread, delivery of homeless items, list
 * refresh and the lazy chunked transfer of the craftable item set.
 *
 * <p>
 * Planning work always runs on {@link OrderWorker} threads; requests are queued from packet
 * threads and drained on the server thread in {@link #tickServer()}, where only short stock
 * listings plus plan execution touch the world. The worker returns an immutable result through
 * {@link OrderWorker#drain()} in the server tick.
 */
public final class OrderServer {

    /** Receiver of the outcome of one order; used by the order list without flooding the chat. */
    public interface OrderSink {

        void onResult(OrderResultData result);
    }

    private static final OrderRateLimit PLAN_LIMIT = new OrderRateLimit();
    private static final OrderRateLimit TREE_LIMIT = new OrderRateLimit(
        OrderLimits.TREE_REQUESTS_PER_WINDOW,
        OrderLimits.REQUEST_WINDOW_TICKS);
    private static final OrderRateLimit RECIPE_LIMIT = new OrderRateLimit(
        OrderLimits.RECIPE_REQUESTS_PER_WINDOW,
        OrderLimits.REQUEST_WINDOW_TICKS);
    private static final OrderRateLimit CHOICE_LIMIT = new OrderRateLimit(
        OrderLimits.CHOICE_REQUESTS_PER_WINDOW,
        OrderLimits.REQUEST_WINDOW_TICKS);
    private static final OrderRequestQueue REQUESTS = new OrderRequestQueue();
    /** Job list requests are answered first in the tick, never behind order or planner work. */
    private static final OrderRequestQueue JOB_REQUESTS = new OrderRequestQueue();
    static final OrderPlanTracker PLAN_TRACKER = new OrderPlanTracker();
    /** Planning work on the server thread in one tick: queued requests and finished plans. */
    public static final long TICK_BUDGET_NANOS = 5_000_000L;
    private static final AtomicLong EPOCH = new AtomicLong();
    private static volatile OrderWorker worker;
    private static final Map<EntityPlayerMP, Boolean> OPENED = new WeakHashMap<EntityPlayerMP, Boolean>();
    private static final Set<EntityPlayerMP> WAITING = Collections
        .newSetFromMap(new WeakHashMap<EntityPlayerMP, Boolean>());
    private static final Map<EntityPlayerMP, PlanSignature> LAST_PLAN = new WeakHashMap<EntityPlayerMP, PlanSignature>();
    private static final Map<EntityPlayerMP, Long> LAST_PLAN_TICK = new WeakHashMap<EntityPlayerMP, Long>();
    private static final List<PendingOrder> PENDING_ORDERS = new ArrayList<PendingOrder>();
    /** A parked order is answered after this many turns, so a changing network cannot hold it for ever. */
    private static final int MAX_PENDING_TICKS = 1200;

    private static final class PendingOrder {

        final EntityPlayerMP player;
        final OrderRequestMessage message;
        final NetworkView network;
        final long epoch;
        final OrderSink sink;
        int attempts;

        PendingOrder(EntityPlayerMP player, OrderRequestMessage message, NetworkView network, long epoch,
            OrderSink sink) {
            this.player = player;
            this.message = message;
            this.network = network;
            this.epoch = epoch;
            this.sink = sink;
        }
    }

    private static final class PlanSignature {

        final int x;
        final int y;
        final int z;
        final ItemKey target;

        PlanSignature(int x, int y, int z, ItemKey target) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.target = target;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof PlanSignature)) {
                return false;
            }
            PlanSignature other = (PlanSignature) obj;
            return x == other.x && y == other.y && z == other.z && target.equals(other.target);
        }

        @Override
        public int hashCode() {
            int result = 31 * x + y;
            result = 31 * result + z;
            return 31 * result + target.hashCode();
        }
    }

    private static final CraftableSync CRAFTABLE_SYNC = new CraftableSync();
    private static RecipeCache craftableCache;
    private static CraftableSync.Payload craftablePayload;
    private static Throwable craftableError;

    private OrderServer() {}

    private static OrderWorker worker() {
        OrderWorker current = worker;
        if (current == null) {
            synchronized (OrderServer.class) {
                current = worker;
                if (current == null) {
                    current = new OrderWorker("scc-order", 2);
                    worker = current;
                }
            }
        }
        return current;
    }

    /** Submits availability work to the same server-side worker pool as order planning. */
    static <T> void submitAvailabilityJob(OrderWorker.Job<T> job, OrderWorker.Done<T> done) {
        worker().submit(job, done);
    }

    /** Submits controller planning/order work to the shared worker pool drained by {@link #tickServer()}. */
    public static <T> void submitControllerJob(OrderWorker.Job<T> job, OrderWorker.Done<T> done) {
        worker().submit(job, done);
    }

    /** Session epoch; changes when the server starts or stops and invalidates old answers. */
    public static long sessionEpoch() {
        return EPOCH.get();
    }

    private static void resetSession(boolean closeWorker) {
        EPOCH.incrementAndGet();
        AvailableServer.reset();
        OrderWorker old;
        synchronized (OrderServer.class) {
            old = worker;
            worker = null;
            REQUESTS.clear();
            JOB_REQUESTS.clear();
            JobDetails.reset();
            PLAN_TRACKER.clear();
            PLAN_LIMIT.clear();
            TREE_LIMIT.clear();
            RECIPE_LIMIT.clear();
            CHOICE_LIMIT.clear();
            OPENED.clear();
            WAITING.clear();
            LAST_PLAN.clear();
            LAST_PLAN_TICK.clear();
            PENDING_ORDERS.clear();
            CRAFTABLE_SYNC.clear();
            craftableCache = null;
            craftablePayload = null;
            craftableError = null;
        }
        if (closeWorker && old != null) {
            old.close();
        }
    }

    /** Called from the mod serverStarted event. */
    public static void serverStarted() {
        resetSession(true);
    }

    /** Called from the mod server stopping/stopped events. */
    public static void serverStopping() {
        resetSession(true);
    }

    /** Called from ContainerTerminal when a server side terminal is opened. */
    public static void playerOpenedTerminal(EntityPlayerMP player) {
        playerOpenedTerminal(player, null, 0, 0, 0);
    }

    /** Opens a server side terminal for the craftable set and the availability filter. */
    public static void playerOpenedTerminal(EntityPlayerMP player, World world, int x, int y, int z) {
        if (player == null) {
            return;
        }
        if (world != null) {
            AvailableServer.playerOpenedTerminal(player, world, x, y, z);
        }
        synchronized (OrderServer.class) {
            OPENED.put(player, Boolean.TRUE);
            CraftableSync.Payload payload = craftablePayloadLocked();
            if (payload == null) {
                WAITING.add(player);
                return;
            }
            WAITING.remove(player);
            CRAFTABLE_SYNC.offer(player, payload);
        }
    }

    /** Called from ContainerTerminal when a server side terminal closes. */
    public static void playerClosedTerminal(EntityPlayerMP player, World world, int x, int y, int z) {
        if (player == null) {
            return;
        }
        // A plan that is still being searched for is no longer wanted once the window is gone.
        PLAN_TRACKER.cancel(player);
        if (world != null) {
            AvailableServer.playerClosedTerminal(player, world, x, y, z);
        }
    }

    /** Called from ContainerTerminal's stock poll with the current network listing. */
    public static void terminalPolled(EntityPlayerMP player, World world, int x, int y, int z, NetworkView network,
        long version, Map<ItemKey, Long> stock) {
        AvailableServer.terminalPolled(player, world, x, y, z, network, version, stock);
    }

    private static CraftableSync.Payload craftablePayloadLocked() {
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null || !preparer.isReady()) {
            return null;
        }
        RecipeCache cache = preparer.getCache();
        if (cache == null) {
            return null;
        }
        if (craftablePayload != null && craftableCache == cache) {
            return craftablePayload;
        }
        try {
            CraftableIndex index = CraftableIndex.from(preparer.getCraftableKeys(), OrderWire.REGISTRY);
            byte[] compressed = CraftableCodec.encode(index, OrderWire.REGISTRY);
            int version = CraftableCodec.versionOf(compressed);
            List<byte[]> chunks = split(compressed, OrderCraftableMessage.MAX_CHUNK_BYTES);
            craftableCache = cache;
            craftablePayload = new CraftableSync.Payload(version, chunks);
            craftableError = null;
            return craftablePayload;
        } catch (RuntimeException e) {
            if (craftableError == null || craftableError.getClass() != e.getClass()) {
                craftableError = e;
                SccPort.LOG.warn("Could not build the craftable item set", e);
            }
            return null;
        }
    }

    private static List<byte[]> split(byte[] data, int maxChunk) {
        List<byte[]> chunks = new ArrayList<byte[]>();
        if (data == null || data.length == 0) {
            chunks.add(new byte[0]);
            return chunks;
        }
        int offset = 0;
        while (offset < data.length) {
            int length = Math.min(maxChunk, data.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(data, offset, chunk, 0, length);
            chunks.add(chunk);
            offset += length;
        }
        return chunks;
    }

    /** Queue a plan request from the packet thread; the server tick runs it on the server thread. */
    public static void enqueuePlanRequest(final EntityPlayerMP player, final OrderPlanRequestMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    handlePlanRequest(player, message);
                }
            });
        }
    }

    /** Queue an order request from the packet thread; the server tick runs it on the server thread. */
    public static void enqueueOrderRequest(final EntityPlayerMP player, final OrderRequestMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    handleOrderRequest(player, message);
                }
            });
        }
    }

    /** Queue a job list request/action from the packet thread; the server tick runs it. */
    public static void enqueueJobRequest(final EntityPlayerMP player, final JobDetailRequestMessage message) {
        if (player != null && message != null) {
            JOB_REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    JobDetails.answer(player, message);
                }
            });
        }
    }

    /** Queue a recent orders request from the packet thread; the server tick runs it. */
    public static void enqueueRecentRequest(final EntityPlayerMP player, final OrderRecentRequestMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    RecentOrders.handleRequest(player, message);
                }
            });
        }
    }

    /** Queue a craft tree, recipe page or fixed choice request; the server tick runs it. */
    public static void enqueueTreeRequest(final EntityPlayerMP player, final OrderTreeRequestMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    handleTreeRequest(player, message);
                }
            });
        }
    }

    /** Called every server tick after recipe preparation; drains queued requests and worker results. */
    public static void tickServer() {
        tickServer(TICK_BUDGET_NANOS, System::nanoTime);
    }

    /** Testable tick entry: planning handoff and completions share one budget for the tick. */
    static void tickServer(long budgetNanos, LongSupplier clock) {
        long start = clock.getAsLong();
        try {
            JOB_REQUESTS.drain();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Job list request failed", e);
        }
        try {
            JobDetails.tickServer();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Waiting job list answer failed", e);
        }
        try {
            tickPendingOrders();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Order refresh failed", e);
        }
        try {
            REQUESTS.drain(remainingBudget(budgetNanos, start, clock), clock);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Order request failed", e);
        }
        OrderWorker current = worker;
        if (current != null) {
            try {
                current.drain(remainingBudget(budgetNanos, start, clock), clock);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Order completion failed", e);
            }
        }
        synchronized (OrderServer.class) {
            CraftableSync.Payload payload = craftablePayloadLocked();
            if (payload != null) {
                Iterator<EntityPlayerMP> waiting = WAITING.iterator();
                while (waiting.hasNext()) {
                    EntityPlayerMP player = waiting.next();
                    waiting.remove();
                    if (!isOnline(player)) {
                        OPENED.remove(player);
                        CRAFTABLE_SYNC.forget(player);
                        continue;
                    }
                    CRAFTABLE_SYNC.offer(player, payload);
                }
                for (EntityPlayerMP player : new ArrayList<EntityPlayerMP>(OPENED.keySet())) {
                    if (!isOnline(player)) {
                        OPENED.remove(player);
                        CRAFTABLE_SYNC.forget(player);
                        continue;
                    }
                    if (CRAFTABLE_SYNC.needs(player, payload)) {
                        CRAFTABLE_SYNC.offer(player, payload);
                    }
                }
            }
            for (CraftableSync.Outgoing outgoing : CRAFTABLE_SYNC.tick()) {
                Object target = outgoing.getPlayer();
                if (!(target instanceof EntityPlayerMP) || !isOnline((EntityPlayerMP) target)) {
                    continue;
                }
                OrderNetwork.sendTo(
                    new OrderCraftableMessage(
                        outgoing.getVersion(),
                        outgoing.getChunkIndex(),
                        outgoing.getChunkCount(),
                        outgoing.getData()),
                    (EntityPlayerMP) target);
            }
        }
        try {
            OrderQueue.tickServer();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Order queue tick failed", e);
        }
        try {
            AvailableServer.tickServer();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Available set tick failed", e);
        }
    }

    private static long remainingBudget(long budgetNanos, long start, LongSupplier clock) {
        long elapsed = clock.getAsLong() - start;
        return elapsed >= budgetNanos ? 0L : budgetNanos - elapsed;
    }

    static int pendingCompletions() {
        OrderWorker current = worker;
        return current == null ? 0 : current.pendingCompletions();
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }

    /** Goes on reading the storages of orders that are waiting for the missing part, one turn each tick. */
    private static void tickPendingOrders() {
        if (PENDING_ORDERS.isEmpty()) {
            return;
        }
        Iterator<PendingOrder> waiting = PENDING_ORDERS.iterator();
        while (waiting.hasNext()) {
            PendingOrder pending = waiting.next();
            if (EPOCH.get() != pending.epoch || !isOnline(pending.player)) {
                waiting.remove();
                continue;
            }
            pending.network.keepFresh(pending);
            boolean fresh;
            try {
                fresh = !pending.network.isRefreshing() || pending.network.readMissing();
            } catch (Throwable e) {
                SccPort.LOG.warn("Could not read the missing part of an order", e);
                waiting.remove();
                failPendingOrder(pending.player, pending.message, pending.sink);
                continue;
            }
            if (!fresh) {
                pending.attempts++;
                if (pending.attempts > MAX_PENDING_TICKS) {
                    waiting.remove();
                    failPendingOrder(pending.player, pending.message, pending.sink);
                }
                continue;
            }
            waiting.remove();
            handleOrderRequest(pending.player, pending.message, true, pending.sink);
        }
    }

    private static void failPendingOrder(EntityPlayerMP player, OrderRequestMessage message, OrderSink sink) {
        if (player == null || message == null) {
            return;
        }
        ItemStack stack = message.getTargetStack();
        ItemKey key = stack == null ? null : ItemKey.of(stack);
        if (key != null) {
            deliverResult(player, OrderResultData.executionFailed(key, message.getAmount()), sink);
        }
    }

    /** Handler entry point for plan requests; must run on the server thread. */
    public static void handlePlanRequest(EntityPlayerMP player, OrderPlanRequestMessage message) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null || !SccSecurity.check(
            player,
            container.getWorld(),
            container.getX(),
            container.getY(),
            container.getZ(),
            SccSecurity.Right.ORDER)) {
            return;
        }
        ItemStack targetStack = OrderValidation.validTarget(message.getTargetStack());
        if (targetStack == null || !OrderValidation.validAmount(message.getAmount())) {
            return;
        }
        ItemKey targetKey = ItemKey.of(targetStack);
        if (targetKey == null) {
            return;
        }
        int amount = message.getAmount();
        int nonce = message.getNonce();
        long now = player.worldObj == null ? 0L : player.worldObj.getTotalWorldTime();
        PlanSignature signature = new PlanSignature(message.getX(), message.getY(), message.getZ(), targetKey);
        PlanSignature last = LAST_PLAN.get(player);
        Long lastTick = LAST_PLAN_TICK.get(player);
        boolean revision = last != null && last.equals(signature)
            && lastTick != null
            && now >= lastTick.longValue()
            && now - lastTick.longValue() < OrderLimits.PLAN_WINDOW_TICKS;
        OrderPlanTracker.Search running = PLAN_TRACKER.current(player);
        if (!revision && running == null && !PLAN_LIMIT.allow(player, now)) {
            sendPlan(player, encodeBoundedOrFallback(OrderPlanData.busy(nonce, targetKey, amount)));
            return;
        }
        LAST_PLAN.put(player, signature);
        LAST_PLAN_TICK.put(player, Long.valueOf(now));
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendPlan(player, encodeBoundedOrFallback(OrderPlanData.notReady(nonce, targetKey, amount, stateKey)));
            return;
        }
        World world = container.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        final Map<ItemKey, Long> liveStock;
        final FluidStore liveFluids;
        final NetworkMachines.Info machines;
        final NetworkView network;
        final RecipeRules rules;
        try {
            network = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
            network.keepFresh(player);
            if (network.isDiscovering() && !network.readMissing()) {
                sendPlan(player, encodeBoundedOrFallback(OrderPlanData.busy(nonce, targetKey, amount)));
                return;
            }
            liveStock = Collections.unmodifiableMap(OrderReservations.stockForPlanning(world, network, network.list()));
            liveFluids = NetworkFluidStore.snapshot(new NetworkFluids(network));
            machines = NetworkMachines.scan(world, network);
            rules = ControllerRules.recipeRules(world, network);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for order plan", e);
            sendPlan(
                player,
                encodeBoundedOrFallback(OrderPlanData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED)));
            return;
        }
        final ItemStack planTarget = targetStack.copy();
        planTarget.stackSize = 1;
        final RecipeSource source = machines.source(preparer);
        final PlanEnvironment environment = planEnvironment(world, network, machines);
        final Map<ItemKey, Long> seedStock = liveStock;
        final Set<ItemKey> machineTools = machines.heldTools();
        final boolean maxRequest = message.isMaxRequest();
        final RecipeChoices rawChoices = OrderChoices.choicesFor(player);
        final long epoch = EPOCH.get();
        final int planX = message.getX();
        final int planY = message.getY();
        final int planZ = message.getZ();
        final World planWorld = world;
        final OrderPlanTracker.Search search = PLAN_TRACKER
            .begin(player, message.getX(), message.getY(), message.getZ());
        worker().submit(new OrderWorker.Job<PlanTask>() {

            @Override
            public PlanTask run() {
                search.lock.lock();
                try {
                    if (search.isCancelled() || !PLAN_TRACKER.isCurrent(search)) {
                        return null;
                    }
                    try {
                        OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(rawChoices, source);
                        RecipeChoices choices = pruned.kept;
                        OrderPlanData answer;
                        if (maxRequest) {
                            OrderMaxPlanner.Result max = OrderMaxPlanner.evaluate(
                                planTarget,
                                liveStock,
                                source,
                                liveFluids,
                                FluidOption.AUTO,
                                seedStock,
                                machineTools,
                                machines.selectableCircuitTypes(),
                                choices,
                                environment,
                                rules,
                                search::isCancelled);
                            answer = OrderPlanData.maxAnswer(nonce, targetKey, max.getMaxAmount(), max.getReasonKey());
                        } else {
                            answer = OrderPlanning.planAnswer(
                                nonce,
                                planTarget,
                                amount,
                                liveStock,
                                source,
                                liveFluids,
                                FluidOption.AUTO,
                                seedStock,
                                machineTools,
                                machines.selectableCircuitTypes(),
                                choices,
                                environment,
                                rules,
                                search::isCancelled);
                        }
                        byte[] data = encodeBoundedOrFallback(answer);
                        return new PlanTask(data, choices, pruned.dropped, !pruned.dropped.isEmpty());
                    } catch (CancellationException cancelled) {
                        return null;
                    } catch (Throwable e) {
                        if (search.isCancelled()) {
                            return null;
                        }
                        SccPort.LOG.warn("Order plan failed", e);
                        OrderPlanData answer = maxRequest
                            ? OrderPlanData.maxAnswer(nonce, targetKey, 0, OrderKeys.REASON_FAILED)
                            : OrderPlanData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED);
                        byte[] data = encodeBoundedOrFallback(answer);
                        return new PlanTask(data, rawChoices, Collections.<OrderChoiceRules.Dropped>emptyList(), false);
                    }
                } finally {
                    search.lock.unlock();
                }
            }
        }, new OrderWorker.Done<PlanTask>() {

            @Override
            public void done(PlanTask result, Throwable error) {
                boolean current = PLAN_TRACKER.isCurrent(search);
                PLAN_TRACKER.finish(search);
                if (EPOCH.get() != epoch || !current || !isOnline(player)) {
                    return;
                }
                if (!SccSecurity.check(player, planWorld, planX, planY, planZ, SccSecurity.Right.ORDER)) {
                    return;
                }
                if (result != null && result.save) {
                    OrderChoices.saveAndNotify(player, result.choices, result.dropped);
                }
                byte[] data = result == null ? null : result.data;
                if (error != null || data == null) {
                    if (error != null) {
                        SccPort.LOG.warn("Order plan worker failed", error);
                    }
                    data = encodeBoundedOrFallback(
                        maxRequest ? OrderPlanData.maxAnswer(nonce, targetKey, 0, OrderKeys.REASON_FAILED)
                            : OrderPlanData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED));
                }
                sendPlan(player, data);
            }
        });
    }

    /** Handler entry point for order requests; must run on the server thread. */
    public static void handleOrderRequest(EntityPlayerMP player, OrderRequestMessage message) {
        handleOrderRequest(player, message, false, null);
    }

    /** Same order with a private result receiver (the order list summary) instead of a chat result. */
    public static void handleOrderRequest(EntityPlayerMP player, OrderRequestMessage message, OrderSink sink) {
        handleOrderRequest(player, message, false, sink);
    }

    private static void handleOrderRequest(final EntityPlayerMP player, final OrderRequestMessage message,
        final boolean refreshed) {
        handleOrderRequest(player, message, refreshed, null);
    }

    private static void handleOrderRequest(final EntityPlayerMP player, final OrderRequestMessage message,
        final boolean refreshed, final OrderSink sink) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        final ItemStack targetStack = OrderValidation.validTarget(message.getTargetStack());
        if (targetStack == null || !OrderValidation.validAmount(message.getAmount())) {
            return;
        }
        final ItemKey targetKey = ItemKey.of(targetStack);
        if (targetKey == null) {
            return;
        }
        final int amount = message.getAmount();
        final ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null || !SccSecurity.check(
            player,
            container.getWorld(),
            container.getX(),
            container.getY(),
            container.getZ(),
            SccSecurity.Right.ORDER)) {
            if (sink != null) {
                deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
            }
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            deliverResult(player, OrderResultData.notReady(targetKey, amount, stateKey), sink);
            return;
        }
        final World world = container.getWorld();
        if (world == null || world.isRemote) {
            if (sink != null) {
                deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
            }
            return;
        }
        final int x = message.getX();
        final int y = message.getY();
        final int z = message.getZ();
        final Map<ItemKey, Long> liveStock;
        final FluidStore liveFluids;
        final NetworkMachines.Info machines;
        final NetworkView network;
        final RecipeRules rules;
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;
        final NetworkView snapshotView;
        try {
            network = NetworkCache.view(world, x, y, z);
            snapshotView = network;
            network.keepFresh(player);
            if (network.isDiscovering() && !network.readMissing()) {
                PENDING_ORDERS.add(new PendingOrder(player, message, network, EPOCH.get(), sink));
                SccStory.record(network, SccStory.Kind.ORDER_STUCK, targetKey, "waiting for network");
                return;
            }
            liveStock = Collections.unmodifiableMap(OrderReservations.stockForPlanning(world, network, network.list()));
            liveFluids = NetworkFluidStore.snapshot(new NetworkFluids(network));
            machines = NetworkMachines.scan(world, network);
            rules = ControllerRules.recipeRules(world, network);
            tags = ControllerRules.networkTags(world, network);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for order", e);
            deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
            return;
        }
        final ItemStack planTarget = targetStack.copy();
        planTarget.stackSize = 1;
        final RecipeSource source = machines.source(preparer);
        final PlanEnvironment environment = planEnvironment(world, network, machines);
        final Map<ItemKey, Long> seedStock = liveStock;
        final Set<ItemKey> machineTools = machines.heldTools();
        final RecipeChoices rawChoices = OrderChoices.choicesFor(player);
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<OrderTask>() {

            @Override
            public OrderTask run() {
                OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(rawChoices, source);
                CraftPlan planned = OrderPlanning.planCraft(
                    planTarget,
                    amount,
                    liveStock,
                    source,
                    liveFluids,
                    FluidOption.AUTO,
                    seedStock,
                    machineTools,
                    machines.selectableCircuitTypes(),
                    pruned.kept,
                    environment,
                    rules,
                    tags,
                    null);
                return new OrderTask(planned, pruned.kept, pruned.dropped, !pruned.dropped.isEmpty());
            }
        }, new OrderWorker.Done<OrderTask>() {

            @Override
            public void done(OrderTask task, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    if (sink != null) {
                        deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                    }
                    return;
                }
                // Order planning waits on a worker thread; a right taken away meanwhile must stop it.
                if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.ORDER)) {
                    if (sink != null) {
                        deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                    }
                    return;
                }
                if (error != null) {
                    SccPort.LOG.warn("Order planning failed", error);
                    deliverResult(player, OrderResultData.planFailed(targetKey, amount, OrderKeys.REASON_FAILED), sink);
                    return;
                }
                if (task == null) {
                    deliverResult(player, OrderResultData.planFailed(targetKey, amount, OrderKeys.REASON_FAILED), sink);
                    return;
                }
                if (task.save) {
                    OrderChoices.saveAndNotify(player, task.choices, task.dropped);
                }
                CraftPlan plan = task.plan;
                if (plan == null) {
                    deliverResult(player, OrderResultData.planFailed(targetKey, amount, OrderKeys.REASON_FAILED), sink);
                    return;
                }
                if (!plan.isPossible()) {
                    if (plan.hasMissing() && !refreshed && snapshotView.isRefreshing()) {
                        snapshotView.keepFresh(player);
                        if (snapshotView.readMissing()) {
                            handleOrderRequest(player, message, true, sink);
                        } else {
                            PENDING_ORDERS.add(new PendingOrder(player, message, snapshotView, epoch, sink));
                        }
                        return;
                    }
                    String reason;
                    if (plan.hasMissing()) {
                        reason = OrderKeys.REASON_MISSING;
                    } else if (plan.getProblem() == PlanProblem.RECIPE_LOOP) {
                        reason = OrderKeys.REASON_NO_RECIPE;
                    } else {
                        reason = OrderKeys.reasonKey(plan.getProblem());
                    }
                    SccStory.record(snapshotView, SccStory.Kind.ORDER_STUCK, targetKey, reason);
                    deliverResult(player, OrderResultData.planFailed(targetKey, amount, reason), sink);
                    return;
                }
                SccStory.record(
                    snapshotView,
                    SccStory.Kind.ORDER_PLANNED,
                    targetKey,
                    amount,
                    plan.getSteps()
                        .size());
                NetworkView network;
                try {
                    network = NetworkCache.view(world, x, y, z);
                } catch (RuntimeException e) {
                    SccPort.LOG.warn("Could not open storage network for order execution", e);
                    deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                    return;
                }
                if (hasMachineStep(plan)) {
                    network.keepFresh(player);
                    if ((network.isDiscovering() || network.isRefreshing()) && !network.readMissing()) {
                        PENDING_ORDERS.add(new PendingOrder(player, message, network, epoch, sink));
                        return;
                    }
                    if (!FluidOutputStorage
                        .hasEnoughFluidStorage(plan, new NetworkFluidStore(new NetworkFluids(network)))) {
                        deliverResult(
                            player,
                            OrderResultData.planFailed(targetKey, amount, OrderKeys.REASON_FLUID_STORAGE),
                            sink);
                        return;
                    }
                    OrderQueue.Outcome queued = OrderQueue.available(world)
                        ? OrderQueue
                            .submit(world, queueRequest(player, network, x, y, z, targetKey, amount, plan), plan)
                        : OrderQueue.Outcome.UNAVAILABLE;
                    if (queued != OrderQueue.Outcome.UNAVAILABLE) {
                        if (queued == OrderQueue.Outcome.FULL) {
                            deliverResult(player, OrderResultData.queueFull(targetKey, amount), sink);
                            return;
                        }
                        if (queued == OrderQueue.Outcome.FAILED) {
                            deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                            return;
                        }
                        refreshTerminal(player, network, x, y, z);
                        long machineCrafts = 0L;
                        for (CraftStep step : plan.getSteps()) {
                            machineCrafts += step.getTimes();
                        }
                        deliverResult(
                            player,
                            OrderResultData.ordered(
                                targetKey,
                                amount,
                                plan.getSteps()
                                    .size(),
                                machineCrafts),
                            sink);
                        return;
                    }
                    ProcessingOrderJob job = ProcessingOrders.start(world, x, y, z, player, plan);
                    if (job == null) {
                        deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                        return;
                    }
                    refreshTerminal(player, network, x, y, z);
                    long machineCrafts = 0L;
                    for (CraftStep step : plan.getSteps()) {
                        machineCrafts += step.getTimes();
                    }
                    deliverResult(
                        player,
                        OrderResultData.ordered(
                            targetKey,
                            amount,
                            plan.getSteps()
                                .size(),
                            machineCrafts),
                        sink);
                    return;
                }
                if (CrafterOrderRouting.hasWorkingCrafter(world, network) && OrderQueue.available(world)) {
                    OrderQueue.Outcome queued = OrderQueue
                        .submit(world, queueRequest(player, network, x, y, z, targetKey, amount, plan), plan);
                    if (queued != OrderQueue.Outcome.UNAVAILABLE) {
                        if (queued == OrderQueue.Outcome.FULL) {
                            deliverResult(player, OrderResultData.queueFull(targetKey, amount), sink);
                            return;
                        }
                        if (queued == OrderQueue.Outcome.FAILED) {
                            deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                            return;
                        }
                        long crafts = 0L;
                        for (CraftStep step : plan.getSteps()) {
                            crafts += step.getTimes();
                        }
                        refreshTerminal(player, network, x, y, z);
                        RecentOrders.record(player, targetKey, amount);
                        deliverResult(
                            player,
                            OrderResultData.ordered(
                                targetKey,
                                amount,
                                plan.getSteps()
                                    .size(),
                                crafts),
                            sink);
                        return;
                    }
                }
                CrafterOrderRouting.Result routed = CrafterOrderRouting
                    .route(world, network, plan, player.getCommandSenderName());
                if (routed.assigned()) {
                    long crafts = 0L;
                    for (CraftStep step : plan.getSteps()) {
                        crafts += step.getTimes();
                    }
                    refreshTerminal(player, network, x, y, z);
                    RecentOrders.record(player, targetKey, amount);
                    deliverResult(
                        player,
                        OrderResultData.ordered(
                            targetKey,
                            amount,
                            plan.getSteps()
                                .size(),
                            crafts),
                        sink);
                    return;
                }
                if (routed.full()) {
                    // OrderQueue keeps waiting orders; only an unavailable queue still reports busy.
                    if (CrafterOrderRouting.hasWorkingCrafter(world, network)) {
                        deliverResult(player, OrderResultData.queueFull(targetKey, amount), sink);
                    } else {
                        deliverResult(player, OrderResultData.busy(targetKey, amount), sink);
                    }
                    return;
                }
                ExecutionResult execution;
                try {
                    execution = OrderExecution
                        .executeToPlayer(plan, network, new NetworkFluidStore(new NetworkFluids(network)), player);
                } catch (RuntimeException e) {
                    SccPort.LOG.warn("Order execution failed", e);
                    deliverResult(player, OrderResultData.executionFailed(targetKey, amount), sink);
                    return;
                }
                refreshTerminal(player, network, x, y, z);
                boolean directOk = execution.isSuccess();
                JobNotices.direct(
                    world,
                    "order",
                    x,
                    y,
                    z,
                    WorldOrderHost.networkKeyOf(network),
                    targetKey,
                    amount,
                    player.getCommandSenderName(),
                    directOk,
                    directOk ? "done" : OrderKeys.REASON_EXECUTION);
                OrderResultData result;
                if (directOk) {
                    long crafts = 0L;
                    for (CraftStep step : plan.getSteps()) {
                        crafts += step.getTimes();
                    }
                    result = OrderResultData.ordered(
                        targetKey,
                        amount,
                        plan.getSteps()
                            .size(),
                        crafts);
                    SccStory.record(network, SccStory.Kind.ORDER_PLACED, targetKey, amount);
                    SccStory.record(network, SccStory.Kind.ORDER_FINISHED, targetKey, amount);
                    RecentOrders.record(player, targetKey, amount);
                } else {
                    SccStory.record(network, SccStory.Kind.ORDER_STUCK, targetKey, execution.getReason());
                    result = OrderResultData.executionFailed(targetKey, amount);
                }
                deliverResult(player, result, sink);
            }
        });
    }

    private static final class PlanTask {

        final byte[] data;
        final RecipeChoices choices;
        final List<OrderChoiceRules.Dropped> dropped;
        final boolean save;

        PlanTask(byte[] data, RecipeChoices choices, List<OrderChoiceRules.Dropped> dropped, boolean save) {
            this.data = data;
            this.choices = choices;
            this.dropped = dropped;
            this.save = save;
        }
    }

    private static final class OrderTask {

        final CraftPlan plan;
        final RecipeChoices choices;
        final List<OrderChoiceRules.Dropped> dropped;
        final boolean save;

        OrderTask(CraftPlan plan, RecipeChoices choices, List<OrderChoiceRules.Dropped> dropped, boolean save) {
            this.plan = plan;
            this.choices = choices;
            this.dropped = dropped;
            this.save = save;
        }
    }

    private static final class TreeTask {

        final byte[] data;
        final RecipeChoices choices;
        final List<OrderChoiceRules.Dropped> dropped;
        final boolean save;

        TreeTask(byte[] data, RecipeChoices choices, List<OrderChoiceRules.Dropped> dropped, boolean save) {
            this.data = data;
            this.choices = choices;
            this.dropped = dropped;
            this.save = save;
        }
    }

    private static final class NetworkSnapshot {

        final Map<ItemKey, Long> stock;
        final FluidStore fluids;
        final NetworkMachines.Info machines;
        final PlanEnvironment environment;
        final RecipeRules rules;

        NetworkSnapshot(Map<ItemKey, Long> stock, FluidStore fluids, NetworkMachines.Info machines,
            PlanEnvironment environment, RecipeRules rules) {
            this.environment = environment;
            this.stock = stock;
            this.fluids = fluids;
            this.machines = machines;
            this.rules = rules;
        }
    }

    /** Plans and starts making new fluid for an order from the terminal fluid view. */
    public static boolean startFluidOrder(World world, int x, int y, int z, EntityPlayerMP player, FluidKey fluid,
        long amount) {
        if (world == null || world.isRemote || player == null || fluid == null || amount <= 0L) {
            return false;
        }
        NetworkSnapshot snap;
        try {
            snap = snapshot(world, x, y, z);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not open network for fluid order", e);
            return false;
        }
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null) {
            return false;
        }
        RecipeSource source = snap.machines.source(preparer);
        if (!source.isReady()) {
            return false;
        }
        CraftPlan plan = OrderPlanning.planFluid(
            fluid,
            amount,
            snap.stock,
            source,
            snap.fluids,
            FluidOption.AUTO,
            snap.stock,
            snap.machines.heldTools(),
            snap.machines.selectableCircuitTypes(),
            RecipeChoices.NONE,
            snap.environment,
            snap.rules,
            null);
        if (plan == null || !plan.isPossible() || !hasMachineStep(plan)) {
            return false;
        }
        return ProcessingOrders.start(world, x, y, z, player, plan) != null;
    }

    private static NetworkSnapshot snapshot(World world, int x, int y, int z) {
        NetworkView network = NetworkCache.view(world, x, y, z);
        Map<ItemKey, Long> stock = Collections
            .unmodifiableMap(OrderReservations.stockForPlanning(world, network, network.list()));
        FluidStore fluids = NetworkFluidStore.snapshot(new NetworkFluids(network));
        NetworkMachines.Info machines = NetworkMachines.scan(world, network);
        PlanEnvironment environment = planEnvironment(world, network, machines);
        RecipeRules rules = ControllerRules.recipeRules(world, network);
        return new NetworkSnapshot(stock, fluids, machines, environment, rules);
    }

    /** Server thread handler for tree, recipe page, ingredient option and fixed choice requests. */
    private static void handleTreeRequest(EntityPlayerMP player, OrderTreeRequestMessage message) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null) {
            return;
        }
        SccSecurity.Right right = message.getOperation() == OrderTreeRequestMessage.OP_RULE ? SccSecurity.Right.BUILD
            : SccSecurity.Right.ORDER;
        if (!SccSecurity
            .check(player, container.getWorld(), container.getX(), container.getY(), container.getZ(), right)) {
            return;
        }
        World world = container.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        long now = world.getTotalWorldTime();
        switch (message.getOperation()) {
            case OrderTreeRequestMessage.OP_TREE:
                handleTreeOnly(player, message, world, now);
                break;
            case OrderTreeRequestMessage.OP_RECIPES:
                handleRecipePage(player, message, world, now);
                break;
            case OrderTreeRequestMessage.OP_INGREDIENT:
                handleIngredientOptions(player, message, world, now);
                break;
            case OrderTreeRequestMessage.OP_FIX_RECIPE:
                handleFixRecipe(player, message, world, now);
                break;
            case OrderTreeRequestMessage.OP_FIX_INGREDIENT:
                handleFixIngredient(player, message, world, now);
                break;
            case OrderTreeRequestMessage.OP_RULE:
                handleRuleAction(player, message, world, now);
                break;
            default:
                break;
        }
    }

    /** Applies one recipe-rule op from the order-tree recipe picker and sends a fresh page. */
    private static void handleRuleAction(EntityPlayerMP player, OrderTreeRequestMessage message, World world,
        long now) {
        ItemStack itemStack = OrderValidation.validTarget(message.getItemStack());
        if (itemStack == null) {
            return;
        }
        String op = message.getRuleOp();
        if (op == null || op.isEmpty() || op.length() > OrderTreeRequestMessage.MAX_RULE_OP_CHARS) {
            return;
        }
        NetworkView view = null;
        try {
            view = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not find the controller for a recipe rule action", e);
        }
        TileEntityCalculatorController lead = view == null ? null : ControllerRules.lead(world, view);
        if (lead == null) {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.reciperules.bad"));
        } else {
            String error = lead.applyRecipeRule(op, player.getCommandSenderName());
            if (error != null) {
                player.addChatMessage(new ChatComponentTranslation("scc.msg.reciperules." + error));
            }
        }
        OrderTreeRequestMessage pageMessage = OrderTreeRequestMessage.recipes(
            message.getX(),
            message.getY(),
            message.getZ(),
            message.getNonce(),
            itemStack,
            message.getPage(),
            message.getPageSize());
        if (pageMessage.isValid()) {
            handleRecipePage(player, pageMessage, world, now);
        }
    }

    private static void handleTreeOnly(EntityPlayerMP player, OrderTreeRequestMessage message, World world, long now) {
        final ItemStack targetStack = OrderValidation.validTarget(message.getRootTarget());
        if (targetStack == null || !OrderValidation.validAmount(message.getRootAmount())) {
            return;
        }
        final ItemKey targetKey = ItemKey.of(targetStack);
        if (targetKey == null) {
            return;
        }
        final int amount = message.getRootAmount();
        final int nonce = message.getNonce();
        if (!TREE_LIMIT.allow(player, now)) {
            sendTree(player, treeBytes(OrderTreeData.busy(nonce, targetKey, amount)));
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendTree(player, treeBytes(OrderTreeData.notReady(nonce, targetKey, amount, stateKey)));
            return;
        }
        final NetworkSnapshot snap;
        try {
            snap = snapshot(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for craft tree", e);
            sendTree(player, treeBytes(OrderTreeData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED)));
            return;
        }
        final ItemStack planTarget = targetStack.copy();
        planTarget.stackSize = 1;
        final RecipeSource source = snap.machines.source(preparer);
        final RecipeChoices rawChoices = OrderChoices.choicesFor(player);
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<TreeTask>() {

            @Override
            public TreeTask run() {
                try {
                    OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(rawChoices, source);
                    OrderTreeData tree = OrderTreePlanner.planAndBuild(
                        nonce,
                        planTarget,
                        amount,
                        snap.stock,
                        source,
                        snap.fluids,
                        snap.stock,
                        snap.machines.heldTools(),
                        snap.machines.selectableCircuitTypes(),
                        pruned.kept,
                        snap.environment,
                        snap.rules);
                    return new TreeTask(treeBytes(tree), pruned.kept, pruned.dropped, !pruned.dropped.isEmpty());
                } catch (Throwable e) {
                    SccPort.LOG.warn("Craft tree failed", e);
                    return new TreeTask(
                        treeBytes(OrderTreeData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED)),
                        rawChoices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                }
            }
        }, new OrderWorker.Done<TreeTask>() {

            @Override
            public void done(TreeTask result, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    return;
                }
                if (result != null && result.save) {
                    PLAN_TRACKER.cancel(player);
                    OrderChoices.saveAndNotify(player, result.choices, result.dropped);
                }
                byte[] data = result == null ? null : result.data;
                if (error != null || data == null || data.length == 0) {
                    if (error != null) {
                        SccPort.LOG.warn("Craft tree worker failed", error);
                    }
                    data = treeBytes(OrderTreeData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED));
                }
                sendTree(player, data);
            }
        });
    }

    private static void handleRecipePage(EntityPlayerMP player, OrderTreeRequestMessage message, World world,
        long now) {
        final ItemStack itemStack = OrderValidation.validTarget(message.getItemStack());
        if (itemStack == null) {
            return;
        }
        final ItemKey itemKey = ItemKey.of(itemStack);
        if (itemKey == null) {
            return;
        }
        final int page = message.getPage();
        final int pageSize = message.getPageSize();
        final int nonce = message.getNonce();
        if (page < 0 || pageSize < 1 || pageSize > OrderLimits.MAX_RECIPE_PAGE) {
            return;
        }
        if (!RECIPE_LIMIT.allow(player, now)) {
            sendRecipes(player, recipesBytes(OrderRecipeData.busy(nonce, itemKey, page, pageSize)));
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendRecipes(player, recipesBytes(OrderRecipeData.notReady(nonce, itemKey, page, pageSize, stateKey)));
            return;
        }
        final NetworkSnapshot snap;
        try {
            snap = snapshot(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for recipe page", e);
            sendRecipes(
                player,
                recipesBytes(OrderRecipeData.failed(nonce, itemKey, page, pageSize, OrderKeys.REASON_FAILED)));
            return;
        }
        final ItemStack planItem = itemStack.copy();
        planItem.stackSize = 1;
        final RecipeSource source = snap.machines.source(preparer);
        final RecipeChoices choices = OrderChoices.choicesFor(player);
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<TreeTask>() {

            @Override
            public TreeTask run() {
                try {
                    OrderRecipeData data = OrderRecipeBuilder.build(
                        nonce,
                        planItem,
                        page,
                        pageSize,
                        source,
                        choices,
                        snap.stock,
                        snap.rules,
                        snap.machines.machineTypes());
                    return new TreeTask(
                        recipesBytes(data),
                        choices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                } catch (Throwable e) {
                    SccPort.LOG.warn("Recipe page failed", e);
                    return new TreeTask(
                        recipesBytes(OrderRecipeData.failed(nonce, itemKey, page, pageSize, OrderKeys.REASON_FAILED)),
                        choices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                }
            }
        }, new OrderWorker.Done<TreeTask>() {

            @Override
            public void done(TreeTask result, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    return;
                }
                byte[] data = result == null ? null : result.data;
                if (error != null || data == null || data.length == 0) {
                    if (error != null) {
                        SccPort.LOG.warn("Recipe page worker failed", error);
                    }
                    data = recipesBytes(
                        OrderRecipeData.failed(nonce, itemKey, page, pageSize, OrderKeys.REASON_FAILED));
                }
                sendRecipes(player, data);
            }
        });
    }

    private static void handleIngredientOptions(EntityPlayerMP player, OrderTreeRequestMessage message, World world,
        long now) {
        final ItemStack itemStack = OrderValidation.validTarget(message.getItemStack());
        final String ingredientKey = message.getIngredientKey();
        if (itemStack == null || ingredientKey == null || ingredientKey.isEmpty()) {
            return;
        }
        final ItemKey itemKey = ItemKey.of(itemStack);
        if (itemKey == null) {
            return;
        }
        final int nonce = message.getNonce();
        if (!TREE_LIMIT.allow(player, now)) {
            sendIngredient(player, ingredientBytes(OrderIngredientData.busy(nonce, itemKey, ingredientKey)));
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendIngredient(
                player,
                ingredientBytes(OrderIngredientData.notReady(nonce, itemKey, ingredientKey, stateKey)));
            return;
        }
        final NetworkSnapshot snap;
        try {
            snap = snapshot(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for ingredient options", e);
            sendIngredient(
                player,
                ingredientBytes(OrderIngredientData.failed(nonce, itemKey, ingredientKey, OrderKeys.REASON_FAILED)));
            return;
        }
        final ItemStack planItem = itemStack.copy();
        planItem.stackSize = 1;
        final RecipeSource source = snap.machines.source(preparer);
        final RecipeChoices choices = OrderChoices.choicesFor(player);
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<TreeTask>() {

            @Override
            public TreeTask run() {
                try {
                    OrderIngredientData data = OrderIngredientBuilder
                        .build(nonce, planItem, ingredientKey, source, choices, snap.stock);
                    return new TreeTask(
                        ingredientBytes(data),
                        choices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                } catch (Throwable e) {
                    SccPort.LOG.warn("Ingredient options failed", e);
                    return new TreeTask(
                        ingredientBytes(
                            OrderIngredientData.failed(nonce, itemKey, ingredientKey, OrderKeys.REASON_FAILED)),
                        choices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                }
            }
        }, new OrderWorker.Done<TreeTask>() {

            @Override
            public void done(TreeTask result, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    return;
                }
                byte[] data = result == null ? null : result.data;
                if (error != null || data == null || data.length == 0) {
                    if (error != null) {
                        SccPort.LOG.warn("Ingredient options worker failed", error);
                    }
                    data = ingredientBytes(
                        OrderIngredientData.failed(nonce, itemKey, ingredientKey, OrderKeys.REASON_FAILED));
                }
                sendIngredient(player, data);
            }
        });
    }

    private static void handleFixRecipe(EntityPlayerMP player, OrderTreeRequestMessage message, World world, long now) {
        final ItemStack rootTarget = OrderValidation.validTarget(message.getRootTarget());
        final ItemStack itemStack = OrderValidation.validTarget(message.getItemStack());
        if (rootTarget == null || itemStack == null || !OrderValidation.validAmount(message.getRootAmount())) {
            return;
        }
        final ItemKey rootKey = ItemKey.of(rootTarget);
        final ItemKey itemKey = ItemKey.of(itemStack);
        if (rootKey == null || itemKey == null) {
            return;
        }
        final int amount = message.getRootAmount();
        final int nonce = message.getNonce();
        if (!CHOICE_LIMIT.allow(player, now)) {
            sendTree(player, treeBytes(OrderTreeData.busy(nonce, rootKey, amount)));
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendTree(player, treeBytes(OrderTreeData.notReady(nonce, rootKey, amount, stateKey)));
            return;
        }
        final NetworkSnapshot snap;
        try {
            snap = snapshot(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for fixed recipe", e);
            sendTree(player, treeBytes(OrderTreeData.failed(nonce, rootKey, amount, OrderKeys.REASON_FAILED)));
            return;
        }
        final ItemStack rootPlan = rootTarget.copy();
        rootPlan.stackSize = 1;
        final ItemStack fixedItem = itemStack.copy();
        fixedItem.stackSize = 1;
        final RecipeSource source = snap.machines.source(preparer);
        final RecipeChoices rawChoices = OrderChoices.choicesFor(player);
        final String recipeId = message.getRecipeId();
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<TreeTask>() {

            @Override
            public TreeTask run() {
                try {
                    OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(rawChoices, source);
                    RecipeChoices updated = pruned.kept;
                    boolean changed = false;
                    if (recipeId == null) {
                        RecipeChoices next = updated.withRecipe(itemKey, null);
                        changed = !next.fixedRecipes()
                            .equals(updated.fixedRecipes());
                        updated = next;
                    } else {
                        CraftRecipe match = OrderChoiceRules.findRecipe(source, itemKey, recipeId);
                        if (match != null) {
                            RecipeChoices next = updated.withRecipe(itemKey, recipeId);
                            if (OrderChoicesData.fitsLimit(next)) {
                                changed = !next.fixedRecipes()
                                    .equals(updated.fixedRecipes());
                                updated = next;
                            }
                        }
                    }
                    if (changed) {
                        PLAN_TRACKER.cancel(player);
                    }
                    OrderTreeData tree = OrderTreePlanner.planAndBuild(
                        nonce,
                        rootPlan,
                        amount,
                        snap.stock,
                        source,
                        snap.fluids,
                        snap.stock,
                        snap.machines.heldTools(),
                        snap.machines.selectableCircuitTypes(),
                        updated,
                        snap.environment,
                        snap.rules);
                    return new TreeTask(treeBytes(tree), updated, pruned.dropped, changed || !pruned.dropped.isEmpty());
                } catch (Throwable e) {
                    SccPort.LOG.warn("Fixed recipe request failed", e);
                    return new TreeTask(
                        treeBytes(OrderTreeData.failed(nonce, rootKey, amount, OrderKeys.REASON_FAILED)),
                        rawChoices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                }
            }
        }, new OrderWorker.Done<TreeTask>() {

            @Override
            public void done(TreeTask result, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    return;
                }
                if (result != null && result.save) {
                    PLAN_TRACKER.cancel(player);
                    OrderChoices.saveAndNotify(player, result.choices, result.dropped);
                }
                byte[] data = result == null ? null : result.data;
                if (error != null || data == null || data.length == 0) {
                    if (error != null) {
                        SccPort.LOG.warn("Fixed recipe worker failed", error);
                    }
                    data = treeBytes(OrderTreeData.failed(nonce, rootKey, amount, OrderKeys.REASON_FAILED));
                }
                sendTree(player, data);
            }
        });
    }

    private static void handleFixIngredient(EntityPlayerMP player, OrderTreeRequestMessage message, World world,
        long now) {
        final ItemStack rootTarget = OrderValidation.validTarget(message.getRootTarget());
        final ItemStack itemStack = OrderValidation.validTarget(message.getItemStack());
        if (rootTarget == null || itemStack == null || !OrderValidation.validAmount(message.getRootAmount())) {
            return;
        }
        final ItemKey rootKey = ItemKey.of(rootTarget);
        final ItemKey itemKey = ItemKey.of(itemStack);
        if (rootKey == null || itemKey == null) {
            return;
        }
        final String ingredientKey = message.getIngredientKey();
        final byte choiceKind = message.getChoiceKind();
        if (ingredientKey == null || ingredientKey.isEmpty()) {
            return;
        }
        final int amount = message.getRootAmount();
        final int nonce = message.getNonce();
        if (!CHOICE_LIMIT.allow(player, now)) {
            sendTree(player, treeBytes(OrderTreeData.busy(nonce, rootKey, amount)));
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendTree(player, treeBytes(OrderTreeData.notReady(nonce, rootKey, amount, stateKey)));
            return;
        }
        final NetworkSnapshot snap;
        try {
            snap = snapshot(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for fixed ingredient", e);
            sendTree(player, treeBytes(OrderTreeData.failed(nonce, rootKey, amount, OrderKeys.REASON_FAILED)));
            return;
        }
        final ItemStack rootPlan = rootTarget.copy();
        rootPlan.stackSize = 1;
        final ItemStack fixedItem = itemStack.copy();
        fixedItem.stackSize = 1;
        final ItemStack choiceStack = message.getChoiceItem() == null ? null
            : message.getChoiceItem()
                .copy();
        final RecipeSource source = snap.machines.source(preparer);
        final RecipeChoices rawChoices = OrderChoices.choicesFor(player);
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<TreeTask>() {

            @Override
            public TreeTask run() {
                try {
                    OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(rawChoices, source);
                    RecipeChoices updated = pruned.kept;
                    boolean changed = false;
                    Ingredient found = OrderIngredientBuilder
                        .findIngredient(ItemKey.of(fixedItem), ingredientKey, source);
                    if (found != null) {
                        if (choiceKind == OrderTreeRequestMessage.CHOICE_AUTO) {
                            RecipeChoices next = updated.withIngredient(ingredientKey, null);
                            changed = !next.fixedIngredients()
                                .equals(updated.fixedIngredients());
                            updated = next;
                        } else if (choiceKind == OrderTreeRequestMessage.CHOICE_ANY) {
                            RecipeChoices.IngredientChoice choice = RecipeChoices.IngredientChoice.any();
                            if (!choice.equals(updated.fixedIngredientKey(ingredientKey))) {
                                RecipeChoices next = updated.withIngredient(ingredientKey, choice);
                                if (OrderChoicesData.fitsLimit(next)) {
                                    updated = next;
                                    changed = true;
                                }
                            }
                        } else if (choiceKind == OrderTreeRequestMessage.CHOICE_ITEM && choiceStack != null) {
                            ItemKey chosen = ItemKey.of(choiceStack);
                            if (chosen != null && OrderIngredientBuilder.accepts(found, chosen)) {
                                RecipeChoices.IngredientChoice choice = RecipeChoices.IngredientChoice.item(chosen);
                                if (!choice.equals(updated.fixedIngredientKey(ingredientKey))) {
                                    RecipeChoices next = updated.withIngredient(ingredientKey, choice);
                                    if (OrderChoicesData.fitsLimit(next)) {
                                        updated = next;
                                        changed = true;
                                    }
                                }
                            }
                        }
                    }
                    if (changed) {
                        PLAN_TRACKER.cancel(player);
                    }
                    OrderTreeData tree = OrderTreePlanner.planAndBuild(
                        nonce,
                        rootPlan,
                        amount,
                        snap.stock,
                        source,
                        snap.fluids,
                        snap.stock,
                        snap.machines.heldTools(),
                        snap.machines.selectableCircuitTypes(),
                        updated,
                        snap.environment,
                        snap.rules);
                    return new TreeTask(treeBytes(tree), updated, pruned.dropped, changed || !pruned.dropped.isEmpty());
                } catch (Throwable e) {
                    SccPort.LOG.warn("Fixed ingredient request failed", e);
                    return new TreeTask(
                        treeBytes(OrderTreeData.failed(nonce, rootKey, amount, OrderKeys.REASON_FAILED)),
                        rawChoices,
                        Collections.<OrderChoiceRules.Dropped>emptyList(),
                        false);
                }
            }
        }, new OrderWorker.Done<TreeTask>() {

            @Override
            public void done(TreeTask result, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    return;
                }
                if (result != null && result.save) {
                    PLAN_TRACKER.cancel(player);
                    OrderChoices.saveAndNotify(player, result.choices, result.dropped);
                }
                byte[] data = result == null ? null : result.data;
                if (error != null || data == null || data.length == 0) {
                    if (error != null) {
                        SccPort.LOG.warn("Fixed ingredient worker failed", error);
                    }
                    data = treeBytes(OrderTreeData.failed(nonce, rootKey, amount, OrderKeys.REASON_FAILED));
                }
                sendTree(player, data);
            }
        });
    }

    private static byte[] treeBytes(OrderTreeData data) {
        try {
            return OrderTreeCodec.encodeBounded(data, OrderWire.REGISTRY, OrderLimits.MAX_TREE_BYTES);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode craft tree", e);
            if (data == null || data.getTarget() == null) {
                return new byte[0];
            }
            OrderTreeData failed = OrderTreeData
                .failed(data.getNonce(), data.getTarget(), data.getAmount(), OrderKeys.REASON_FAILED);
            return OrderTreeCodec.encodeBounded(failed, OrderWire.REGISTRY, OrderLimits.MAX_TREE_BYTES);
        }
    }

    private static byte[] recipesBytes(OrderRecipeData data) {
        try {
            return OrderRecipeCodec.encodeBounded(data, OrderWire.REGISTRY, OrderLimits.MAX_RECIPES_BYTES);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode recipe page", e);
            if (data == null || data.getItem() == null) {
                return new byte[0];
            }
            OrderRecipeData failed = OrderRecipeData
                .failed(data.getNonce(), data.getItem(), data.getPage(), data.getPageSize(), OrderKeys.REASON_FAILED);
            return OrderRecipeCodec.encodeBounded(failed, OrderWire.REGISTRY, OrderLimits.MAX_RECIPES_BYTES);
        }
    }

    private static byte[] ingredientBytes(OrderIngredientData data) {
        try {
            return OrderIngredientCodec.encodeBounded(data, OrderWire.REGISTRY, OrderLimits.MAX_INGREDIENT_BYTES);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode ingredient options", e);
            if (data == null || data.getItem() == null || data.getIngredientKey() == null) {
                return new byte[0];
            }
            OrderIngredientData failed = OrderIngredientData
                .failed(data.getNonce(), data.getItem(), data.getIngredientKey(), OrderKeys.REASON_FAILED);
            return OrderIngredientCodec.encodeBounded(failed, OrderWire.REGISTRY, OrderLimits.MAX_INGREDIENT_BYTES);
        }
    }

    private static void sendTree(EntityPlayerMP player, byte[] data) {
        if (isOnline(player) && data != null && data.length > 0) {
            OrderNetwork.sendTo(new OrderTreeMessage(data), player);
        }
    }

    private static void sendRecipes(EntityPlayerMP player, byte[] data) {
        if (isOnline(player) && data != null && data.length > 0) {
            OrderNetwork.sendTo(new OrderRecipesMessage(data), player);
        }
    }

    private static void sendIngredient(EntityPlayerMP player, byte[] data) {
        if (isOnline(player) && data != null && data.length > 0) {
            OrderNetwork.sendTo(new OrderIngredientMessage(data), player);
        }
    }

    static PlanEnvironment planEnvironment(World world, NetworkView network, NetworkMachines.Info machines) {
        PlanEnvironment.Builder builder = PlanEnvironment.builder();
        if (machines.machineUnits()
            .isEmpty()) {
            builder.noMachines();
        } else {
            for (NetworkMachines.MachineUnit unit : machines.machineUnits()) {
                builder.machine(unit.machineType(), 1, unit.voltage(), unit.powered());
            }
        }
        List<TileEntityCalculationCrafter> crafters = CrafterNetwork.crafters(world, network);
        for (TileEntityCalculationCrafter crafter : crafters) {
            if (crafter == null) {
                continue;
            }
            int capacity = crafter.capacity();
            if (capacity > 0) {
                builder.crafter(crafter.speed(), capacity, crafter.remaining());
            }
        }
        return builder.build();
    }

    private static OrderQueue.Request queueRequest(EntityPlayerMP player, NetworkView network, int x, int y, int z,
        ItemKey targetKey, int amount, CraftPlan plan) {
        OrderQueue.Request request = new OrderQueue.Request();
        request.x = x;
        request.y = y;
        request.z = z;
        request.networkKey = WorldOrderHost.networkKeyOf(network);
        request.target = targetKey;
        request.amount = amount;
        request.ownerName = player == null ? "" : player.getCommandSenderName();
        try {
            String id = OrderChoices.playerKey(player);
            request.ownerId = id == null ? "" : id;
        } catch (RuntimeException | LinkageError ignored) {
            request.ownerId = "";
        }
        request.origin = "order";
        request.plan = plan;
        request.view = network;
        return request;
    }

    private static boolean hasMachineStep(CraftPlan plan) {
        if (plan == null) {
            return false;
        }
        for (CraftStep step : plan.getSteps()) {
            if (step != null && step.getRecipe() != null
                && step.getRecipe()
                    .isMachineRecipe()) {
                return true;
            }
        }
        return false;
    }

    private static void refreshTerminal(EntityPlayerMP player, NetworkView network, int x, int y, int z) {
        if (player == null || network == null) {
            return;
        }
        if (player.openContainer instanceof ContainerTerminal) {
            ContainerTerminal open = (ContainerTerminal) player.openContainer;
            if (open.isServerSide() && open.getX() == x && open.getY() == y && open.getZ() == z) {
                open.networkTouched();
            }
        }
    }

    private static byte[] encodeBoundedOrFallback(OrderPlanData data) {
        try {
            return OrderPlanCodec.encodeBounded(data, OrderWire.REGISTRY, OrderLimits.MAX_PLAN_BYTES)
                .getData();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode order plan", e);
            OrderPlanData failed = OrderPlanData
                .failed(data.getNonce(), data.getTarget(), data.getAmount(), OrderKeys.REASON_FAILED);
            return OrderPlanCodec.encodeBounded(failed, OrderWire.REGISTRY, OrderLimits.MAX_PLAN_BYTES)
                .getData();
        }
    }

    private static void sendPlan(EntityPlayerMP player, byte[] data) {
        if (!isOnline(player)) {
            return;
        }
        OrderNetwork.sendTo(new OrderPlanMessage(data), player);
    }

    private static void deliverResult(EntityPlayerMP player, OrderResultData result, OrderSink sink) {
        if (sink != null) {
            try {
                sink.onResult(result);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Order result receiver failed", e);
            }
            return;
        }
        sendResult(player, result);
    }

    private static void sendResult(EntityPlayerMP player, OrderResultData result) {
        if (!isOnline(player)) {
            return;
        }
        try {
            byte[] encoded = OrderResultCodec.encode(result, OrderWire.REGISTRY);
            OrderNetwork.sendTo(new OrderResultMessage(encoded), player);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not send order result", e);
        }
    }
}
