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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.PlayerMainInventory;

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

    private static final OrderRateLimit PLAN_LIMIT = new OrderRateLimit();
    private static final OrderRequestQueue REQUESTS = new OrderRequestQueue();
    private static final OrderPlanTracker PLAN_TRACKER = new OrderPlanTracker();
    private static final AtomicLong EPOCH = new AtomicLong();
    private static volatile OrderWorker worker;
    private static final Map<EntityPlayerMP, Boolean> OPENED = new WeakHashMap<EntityPlayerMP, Boolean>();
    private static final Set<EntityPlayerMP> WAITING = Collections
        .newSetFromMap(new WeakHashMap<EntityPlayerMP, Boolean>());
    private static final Map<EntityPlayerMP, PlanSignature> LAST_PLAN = new WeakHashMap<EntityPlayerMP, PlanSignature>();
    private static final Map<EntityPlayerMP, Long> LAST_PLAN_TICK = new WeakHashMap<EntityPlayerMP, Long>();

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

    private static void resetSession(boolean closeWorker) {
        EPOCH.incrementAndGet();
        OrderWorker old;
        synchronized (OrderServer.class) {
            old = worker;
            worker = null;
            REQUESTS.clear();
            PLAN_TRACKER.clear();
            PLAN_LIMIT.clear();
            OPENED.clear();
            WAITING.clear();
            LAST_PLAN.clear();
            LAST_PLAN_TICK.clear();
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
        if (player == null) {
            return;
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

    /** Called every server tick after recipe preparation; drains queued requests and worker results. */
    public static void tickServer() {
        try {
            REQUESTS.drain();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Order request failed", e);
        }
        OrderWorker current = worker;
        if (current != null) {
            try {
                current.drain();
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
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }

    /** Handler entry point for plan requests; must run on the server thread. */
    public static void handlePlanRequest(EntityPlayerMP player, OrderPlanRequestMessage message) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null) {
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
        try {
            network = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
            liveStock = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(network.list()));
            liveFluids = NetworkFluidStore.snapshot(new NetworkFluids(network));
            machines = NetworkMachines.scan(world, network);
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
        final long epoch = EPOCH.get();
        final OrderPlanTracker.Search search = PLAN_TRACKER
            .begin(player, message.getX(), message.getY(), message.getZ());
        worker().submit(new OrderWorker.Job<byte[]>() {

            @Override
            public byte[] run() {
                search.lock.lock();
                try {
                    if (search.isCancelled() || !PLAN_TRACKER.isCurrent(search)) {
                        return null;
                    }
                    try {
                        OrderPlanData answer;
                        if (maxRequest) {
                            OrderMaxPlanner.Result max = OrderMaxPlanner.evaluate(
                                planTarget,
                                liveStock,
                                preparer,
                                liveFluids,
                                FluidOption.AUTO,
                                environment,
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
                                environment,
                                search::isCancelled);
                        }
                        return OrderPlanCodec.encodeBounded(answer, OrderWire.REGISTRY, OrderLimits.MAX_PLAN_BYTES)
                            .getData();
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
                        return OrderPlanCodec.encodeBounded(answer, OrderWire.REGISTRY, OrderLimits.MAX_PLAN_BYTES)
                            .getData();
                    }
                } finally {
                    search.lock.unlock();
                }
            }
        }, new OrderWorker.Done<byte[]>() {

            @Override
            public void done(byte[] result, Throwable error) {
                boolean current = PLAN_TRACKER.isCurrent(search);
                PLAN_TRACKER.finish(search);
                if (EPOCH.get() != epoch || !current || !isOnline(player)) {
                    return;
                }
                byte[] data = result;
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
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        final ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null) {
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
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendResult(player, OrderResultData.notReady(targetKey, amount, stateKey));
            return;
        }
        final World world = container.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        final int x = message.getX();
        final int y = message.getY();
        final int z = message.getZ();
        final Map<ItemKey, Long> liveStock;
        final FluidStore liveFluids;
        final NetworkMachines.Info machines;
        final NetworkView network;
        try {
            network = NetworkCache.view(world, x, y, z);
            liveStock = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(network.list()));
            liveFluids = NetworkFluidStore.snapshot(new NetworkFluids(network));
            machines = NetworkMachines.scan(world, network);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not list storage for order", e);
            sendResult(player, OrderResultData.executionFailed(targetKey, amount));
            return;
        }
        final ItemStack planTarget = targetStack.copy();
        planTarget.stackSize = 1;
        final RecipeSource source = machines.source(preparer);
        final PlanEnvironment environment = planEnvironment(world, network, machines);
        final Map<ItemKey, Long> seedStock = liveStock;
        final Set<ItemKey> machineTools = machines.heldTools();
        final long epoch = EPOCH.get();
        worker().submit(new OrderWorker.Job<CraftPlan>() {

            @Override
            public CraftPlan run() {
                return OrderPlanning.planCraft(
                    planTarget,
                    amount,
                    liveStock,
                    source,
                    liveFluids,
                    FluidOption.AUTO,
                    seedStock,
                    machineTools,
                    environment);
            }
        }, new OrderWorker.Done<CraftPlan>() {

            @Override
            public void done(CraftPlan plan, Throwable error) {
                if (EPOCH.get() != epoch || !isOnline(player)) {
                    return;
                }
                if (error != null) {
                    SccPort.LOG.warn("Order planning failed", error);
                    sendResult(player, OrderResultData.planFailed(targetKey, amount, OrderKeys.REASON_FAILED));
                    return;
                }
                if (plan == null) {
                    sendResult(player, OrderResultData.planFailed(targetKey, amount, OrderKeys.REASON_FAILED));
                    return;
                }
                if (!plan.isPossible()) {
                    String reason;
                    if (plan.hasMissing()) {
                        reason = OrderKeys.REASON_MISSING;
                    } else if (plan.getProblem() == PlanProblem.RECIPE_LOOP) {
                        reason = OrderKeys.REASON_NO_RECIPE;
                    } else {
                        reason = OrderKeys.reasonKey(plan.getProblem());
                    }
                    sendResult(player, OrderResultData.planFailed(targetKey, amount, reason));
                    return;
                }
                NetworkView network;
                try {
                    network = NetworkCache.view(world, x, y, z);
                } catch (RuntimeException e) {
                    SccPort.LOG.warn("Could not open storage network for order execution", e);
                    sendResult(player, OrderResultData.executionFailed(targetKey, amount));
                    return;
                }
                if (hasMachineStep(plan)) {
                    ProcessingOrderJob job = ProcessingOrders.start(world, x, y, z, player, plan);
                    if (job == null) {
                        sendResult(player, OrderResultData.executionFailed(targetKey, amount));
                        return;
                    }
                    refreshTerminal(player, network, x, y, z);
                    long machineCrafts = 0L;
                    for (CraftStep step : plan.getSteps()) {
                        machineCrafts += step.getTimes();
                    }
                    sendResult(
                        player,
                        OrderResultData.ordered(
                            targetKey,
                            amount,
                            plan.getSteps()
                                .size(),
                            machineCrafts));
                    return;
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
                    sendResult(
                        player,
                        OrderResultData.ordered(
                            targetKey,
                            amount,
                            plan.getSteps()
                                .size(),
                            crafts));
                    return;
                }
                if (routed.full()) {
                    sendResult(player, OrderResultData.busy(targetKey, amount));
                    return;
                }
                ExecutionResult execution;
                try {
                    IInventory main = new PlayerMainInventory(player.inventory);
                    execution = OrderExecution.execute(
                        plan,
                        network,
                        new NetworkFluidStore(new NetworkFluids(network)),
                        main,
                        OrderDelivery.atPlayer(player));
                } catch (RuntimeException e) {
                    SccPort.LOG.warn("Order execution failed", e);
                    sendResult(player, OrderResultData.executionFailed(targetKey, amount));
                    return;
                }
                refreshTerminal(player, network, x, y, z);
                OrderResultData result;
                if (execution.isSuccess()) {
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
                    RecentOrders.record(player, targetKey, amount);
                } else {
                    result = OrderResultData.executionFailed(targetKey, amount);
                }
                sendResult(player, result);
            }
        });
    }

    private static PlanEnvironment planEnvironment(World world, NetworkView network, NetworkMachines.Info machines) {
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
                open.onNetworkChanged(network);
                open.detectAndSendChanges();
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
