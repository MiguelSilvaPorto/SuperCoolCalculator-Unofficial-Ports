/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), ExportOrders and
 * the craft-for-export path of TransferCalculatorBlockEntity; see
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.jobs.JobActivity;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Craft-for-export order tracker of the Transfer Calculator. Mirrors the grouping and waits of
 * SCC 1.7.3 {@code ExportOrders.join} and {@code TransferCalculatorBlockEntity.orderMissing()}:
 * an item that the export filter wants while the network has none is ordered once, planning runs
 * on an {@link OrderWorker} thread, execution happens when the server thread drains the result,
 * and a failed order waits 200 ticks before it is tried again. A successful order waits 20 ticks
 * so the delivered stock can show up before another order is placed.
 */
public final class TransferOrders {

    /** Ticks to wait after a successful order before ordering the same item again. */
    public static final int SUCCESS_WAIT_TICKS = 20;
    /** Ticks to wait after a failed order before ordering the same item again. */
    public static final int FAILURE_WAIT_TICKS = 200;
    /** Maximum amount of one export order, as {@code min(batch(), 32 * 16)} in the original. */
    public static final int MAX_ORDER = 32 * 16;

    /** What the tracker needs from the world / network around one Transfer Calculator. */
    public interface Backend {

        /** Game time in ticks, used only for the waits. */
        long now();

        /** Current item stock of the network, copied before planning on the worker thread. */
        Map<ItemKey, Long> stockSnapshot();

        /** Immutable fluid amounts for planning on the worker thread. */
        FluidStore fluidSnapshot();

        /** Recipe source for the planning job; may be null or not ready. */
        RecipeSource recipeSource();

        /** True when the network has a terminal, as the original order path requires. */
        boolean hasTerminal();

        /** Player fixed choices that apply to this export order; none when it has no player. */
        default RecipeChoices choices() {
            return RecipeChoices.NONE;
        }

        /** Network recipe rules of the controller this export order runs on. */
        default RecipeRules recipeRules() {
            return RecipeRules.EMPTY;
        }

        /** Network tag rules for automatic use; null when the network has none. */
        default io.github.miguelsilvaporto.sccport.tag.NetworkTags networkTags() {
            return null;
        }

        /**
         * Leaves table work to a Calculation Crafter. Null when the plan is carried out by {@link #execute} instead;
         * otherwise it says whether the order is still being worked on, or was refused from the start.
         */
        default java.util.function.BooleanSupplier queue(ItemKey key, int amount, boolean quiet, CraftPlan plan) {
            return null;
        }

        /** Executes the plan on the live network on the server thread. Null means failure. */
        ExecutionResult execute(CraftPlan plan);

        /** Delivers items that execution could not put back into the network. */
        void deliverHomeless(Map<ItemKey, Long> items);

        /** Called for a loud order that succeeded. */
        void ordered(ItemKey key, int amount);

        /** Called for a loud order that failed; {@code reason} is a translation key or text. */
        void failed(ItemKey key, int amount, String reason);

        /** Server world of the host tile, used by the common job list. */
        default World world() {
            return null;
        }

        default int anchorX() {
            return 0;
        }

        default int anchorY() {
            return 0;
        }

        default int anchorZ() {
            return 0;
        }

        default String ownerName() {
            return "";
        }

        default String networkKey() {
            return "";
        }
    }

    private static final class Entry {

        boolean inFlight;
        long waitUntil;
        boolean cancelled;
        JobActivity.Entry activity;
        /** Order in the queue: no second one for the item while it is worked on. */
        java.util.function.BooleanSupplier working;
    }

    private final OrderWorker worker;
    private final Map<ItemKey, Entry> entries = new HashMap<ItemKey, Entry>();

    public TransferOrders(OrderWorker worker) {
        if (worker == null) {
            throw new IllegalArgumentException("worker");
        }
        this.worker = worker;
    }

    public OrderWorker worker() {
        return worker;
    }

    /** True while an order for this item is being planned/executed or waits after its result. */
    public boolean busy(ItemKey key, long now) {
        if (key == null) {
            return false;
        }
        Entry entry = entries.get(key);
        if (entry == null) {
            return false;
        }
        if (entry.inFlight) {
            return true;
        }
        if (entry.working != null) {
            if (entry.working.getAsBoolean()) {
                return true;
            }
            entry.working = null;
        }
        long remaining = entry.waitUntil - now;
        if (remaining > 0L && remaining <= FAILURE_WAIT_TICKS) {
            return true;
        }
        entries.remove(key);
        return false;
    }

    public boolean isInFlight(ItemKey key) {
        Entry entry = key == null ? null : entries.get(key);
        return entry != null && entry.inFlight;
    }

    public int inFlightCount() {
        int count = 0;
        for (Entry entry : entries.values()) {
            if (entry.inFlight) {
                count++;
            }
        }
        return count;
    }

    /**
     * Requests one order for {@code key} of at most {@code amount} items. Returns true when a
     * planning job was submitted. Repeated calls while the item is in flight or waiting return
     * false, so one item is never ordered twice at once.
     */
    public boolean request(final ItemKey key, final int amount, final boolean quiet, final Backend backend) {
        if (key == null || backend == null || amount <= 0) {
            return false;
        }
        long now = backend.now();
        if (busy(key, now)) {
            return false;
        }
        if (!safeHasTerminal(backend)) {
            return false;
        }
        final RecipeSource source = safeRecipeSource(backend);
        if (source == null || !source.isReady()) {
            markFailure(key, now);
            if (!quiet) {
                notifyFailed(backend, key, amount, OrderKeys.REASON_FAILED);
            }
            return false;
        }
        final int capped = Math.min(amount, MAX_ORDER);
        final Map<ItemKey, Long> stock;
        final FluidStore fluids;
        final RecipeChoices choices;
        final RecipeRules rules;
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;
        try {
            Map<ItemKey, Long> live = backend.stockSnapshot();
            stock = live == null ? Collections.<ItemKey, Long>emptyMap() : new LinkedHashMap<ItemKey, Long>(live);
            FluidStore liveFluids = backend.fluidSnapshot();
            fluids = liveFluids == null ? FluidStore.empty() : liveFluids;
            RecipeChoices backendChoices = backend.choices();
            choices = backendChoices == null ? RecipeChoices.NONE : backendChoices;
            RecipeRules backendRules = backend.recipeRules();
            rules = backendRules == null ? RecipeRules.EMPTY : backendRules;
            tags = backend.networkTags();
        } catch (Throwable failure) {
            markFailure(key, now);
            if (!quiet) {
                notifyFailed(backend, key, capped, OrderKeys.REASON_FAILED);
            }
            return false;
        }
        final Entry entry = new Entry();
        entry.inFlight = true;
        entries.put(key, entry);
        final JobActivity.Entry activity = JobActivity.start(
            backend.world(),
            "transfer",
            key,
            capped,
            backend.ownerName(),
            backend.networkKey(),
            backend.anchorX(),
            backend.anchorY(),
            backend.anchorZ());
        activity.setState("processing");
        entry.activity = activity;
        activity.onCancel(new Runnable() {

            @Override
            public void run() {
                entry.cancelled = true;
                entry.inFlight = false;
                entry.waitUntil = backend.now();
                entry.activity = null;
                if (entries.get(key) == entry) {
                    entries.remove(key);
                }
            }
        });
        worker.submit(new OrderWorker.Job<CraftPlan>() {

            @Override
            public CraftPlan run() {
                return OrderPlanning.planCraft(
                    key.toStack(1),
                    capped,
                    stock,
                    source,
                    fluids,
                    FluidOption.AUTO,
                    Collections.<ItemKey, Long>emptyMap(),
                    Collections.<ItemKey>emptySet(),
                    Collections.<String>emptySet(),
                    choices == null ? io.github.miguelsilvaporto.sccport.craft.RecipeChoices.NONE : choices,
                    io.github.miguelsilvaporto.sccport.craft.PlanEnvironment.DEFAULT,
                    rules == null ? io.github.miguelsilvaporto.sccport.craft.RecipeRules.EMPTY : rules,
                    tags,
                    null);
            }
        }, new OrderWorker.Done<CraftPlan>() {

            @Override
            public void done(CraftPlan plan, Throwable error) {
                complete(key, capped, quiet, backend, plan, error, entry);
            }
        });
        return true;
    }

    private void complete(ItemKey key, int amount, boolean quiet, Backend backend, CraftPlan plan, Throwable error,
        Entry entry) {
        if (entry == null || entry.cancelled || entries.get(key) != entry) {
            return;
        }
        JobActivity.Entry activity = entry.activity;
        try {
            if (error != null || plan == null || !plan.isPossible()) {
                String reason = plan == null || plan.getProblem() == null ? OrderKeys.REASON_FAILED
                    : OrderKeys.reasonKey(plan.getProblem());
                if (plan != null && plan.hasMissing()) {
                    reason = OrderKeys.REASON_MISSING;
                }
                if (activity != null) {
                    activity.finish(false, reason, quiet);
                    entry.activity = null;
                }
                markFailure(key, backend.now());
                if (!quiet) {
                    notifyFailed(backend, key, amount, reason);
                }
                return;
            }
            ExecutionResult result = null;
            java.util.function.BooleanSupplier queued = null;
            try {
                queued = backend.queue(key, amount, quiet, plan);
                result = queued == null ? backend.execute(plan) : null;
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Transfer order operation failed",
                    ignored);
                result = null;
            }
            if (result != null && result.getHomeless() != null
                && !result.getHomeless()
                    .isEmpty()) {
                try {
                    backend.deliverHomeless(result.getHomeless());
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                        "Transfer order operation failed",
                        ignored);
                    // The caller already tried the network; a broken drop sink must not kill the tick.
                }
            }
            boolean success = queued != null ? queued.getAsBoolean() : result != null && result.isSuccess();
            entry.working = success ? queued : null;
            entry.inFlight = false;
            entry.waitUntil = backend.now() + (success ? SUCCESS_WAIT_TICKS : FAILURE_WAIT_TICKS);
            if (activity != null) {
                activity.finish(success, success ? "done" : OrderKeys.REASON_EXECUTION, quiet);
                entry.activity = null;
            }
            if (!quiet) {
                if (success) {
                    try {
                        backend.ordered(key, amount);
                    } catch (Throwable ignored) {
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                            "Transfer order operation failed",
                            ignored);
                        // Notices must never stop an order.
                    }
                } else {
                    notifyFailed(backend, key, amount, OrderKeys.REASON_EXECUTION);
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer order operation failed",
                ignored);
            if (activity != null) {
                activity.finish(false, OrderKeys.REASON_EXECUTION, quiet);
                entry.activity = null;
            }
            markFailure(key, backend.now());
        }
    }

    private void markFailure(ItemKey key, long now) {
        Entry entry = entries.get(key);
        if (entry == null) {
            entry = new Entry();
            entries.put(key, entry);
        }
        entry.inFlight = false;
        entry.waitUntil = now + FAILURE_WAIT_TICKS;
    }

    private static boolean safeHasTerminal(Backend backend) {
        try {
            return backend.hasTerminal();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer order operation failed",
                ignored);
            return false;
        }
    }

    private static RecipeSource safeRecipeSource(Backend backend) {
        try {
            return backend.recipeSource();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer order operation failed",
                ignored);
            return null;
        }
    }

    private static void notifyFailed(Backend backend, ItemKey key, int amount, String reason) {
        try {
            backend.failed(key, amount, reason);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer order operation failed",
                ignored);
            // Notices must never stop an order.
        }
    }

    /** Drains finished planning/execution callbacks; call once per server tick. */
    public int tick() {
        return worker.drain();
    }

    /** Removes entries whose wait is over; keeps the tracker small on long-running servers. */
    public void prune(long now) {
        java.util.Iterator<Map.Entry<ItemKey, Entry>> iterator = entries.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next()
                .getValue();
            if (!entry.inFlight && entry.waitUntil <= now
                && (entry.working == null || !entry.working.getAsBoolean())) {
                iterator.remove();
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Shared service: one tracker and one worker per running world, weak on the world object.
    // ---------------------------------------------------------------------------------------------

    private static final Map<Object, TransferOrders> SHARED = new WeakHashMap<Object, TransferOrders>();

    /** Returns the shared tracker for one world, creating it and its daemon worker on first use. */
    public static TransferOrders shared(Object worldKey) {
        if (worldKey == null) {
            return null;
        }
        synchronized (SHARED) {
            TransferOrders orders = SHARED.get(worldKey);
            if (orders == null) {
                orders = new TransferOrders(new OrderWorker("scc-transfer-order", 1));
                SHARED.put(worldKey, orders);
            }
            return orders;
        }
    }

    /** Drains every shared tracker; cheap when nothing is in flight. */
    public static void tickShared() {
        java.util.List<TransferOrders> snapshot;
        synchronized (SHARED) {
            if (SHARED.isEmpty()) {
                return;
            }
            snapshot = new java.util.ArrayList<TransferOrders>(SHARED.values());
        }
        for (TransferOrders orders : snapshot) {
            try {
                orders.tick();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Transfer order operation failed",
                    ignored);
                // One broken order must not stop the other networks.
            }
        }
    }

    /** Stops shared workers on server stop; the next server session creates fresh ones. */
    public static void shutdownShared() {
        java.util.List<TransferOrders> snapshot;
        synchronized (SHARED) {
            snapshot = new java.util.ArrayList<TransferOrders>(SHARED.values());
            SHARED.clear();
        }
        for (TransferOrders orders : snapshot) {
            try {
                orders.worker.close();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Transfer order operation failed",
                    ignored);
                // Shutdown is best effort.
            }
        }
    }
}
