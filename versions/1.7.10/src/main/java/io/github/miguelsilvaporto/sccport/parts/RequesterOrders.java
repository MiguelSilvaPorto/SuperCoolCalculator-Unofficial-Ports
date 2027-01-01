/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Requester asynchronous order planning/execution, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/RequesterBlockEntity.java and network/CraftOrders.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.jobs.JobActivity;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.order.OrderChoices;
import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderMaxPlanner;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.transfer.TransferFluidStore;

/** Shared Requester order service: plans on a worker, executes on the server thread. */
public final class RequesterOrders {

    public static final int MAX_ORDER = 100000;
    public static final int MAX_BACKOFF_SECONDS = 600;
    /** A parked write is abandoned after this many turns, so a changing network cannot hold it for ever. */
    private static final int MAX_PENDING_TICKS = 1200;

    private static OrderWorker worker;
    private static int active;
    private static final List<PendingRequest> PENDING = new ArrayList<PendingRequest>();

    private static final class PendingRequest {

        final TileEntityRequester tile;
        final int rowIndex;
        final long requestedAmount;
        final boolean quiet;
        final int token;
        final JobActivity.Entry activity;
        int attempts;

        PendingRequest(TileEntityRequester tile, int rowIndex, long requestedAmount, boolean quiet, int token,
            JobActivity.Entry activity) {
            this.tile = tile;
            this.rowIndex = rowIndex;
            this.requestedAmount = requestedAmount;
            this.quiet = quiet;
            this.token = token;
            this.activity = activity;
        }
    }

    private RequesterOrders() {}

    /** A planned requester order and the amount actually ordered (possibly a partial batch). */
    public static final class PlannedOrder {

        private final CraftPlan plan;
        private final int amount;

        PlannedOrder(CraftPlan plan, int amount) {
            this.plan = plan;
            this.amount = amount;
        }

        public CraftPlan getPlan() {
            return plan;
        }

        public int getAmount() {
            return amount;
        }
    }

    /** Rounds a partial maximum down to a batch multiple when it reaches one batch. */
    public static int partialAmount(int maxCraftable, int batchSize) {
        if (maxCraftable <= 0) {
            return 0;
        }
        int capped = Math.min(maxCraftable, MAX_ORDER);
        if (batchSize > 0 && capped >= batchSize) {
            capped = (capped / batchSize) * batchSize;
        }
        return Math.max(1, capped);
    }

    /**
     * Plans an order for {@code amount}; when only part can be made because of missing
     * ingredients the maximum craftable amount (rounded to the row batch) is ordered instead.
     */
    public static PlannedOrder planOrder(ItemStack target, int amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, RecipeChoices choices, int batchSize) {
        return planOrder(target, amount, stock, source, fluids, choices, batchSize, RecipeRules.EMPTY);
    }

    public static PlannedOrder planOrder(ItemStack target, int amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, RecipeChoices choices, int batchSize, RecipeRules rules) {
        return planOrder(target, amount, stock, source, fluids, choices, batchSize, rules, null);
    }

    public static PlannedOrder planOrder(ItemStack target, int amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, RecipeChoices choices, int batchSize, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
        CraftPlan plan = OrderPlanning.planCraft(
            target,
            amount,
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
        int ordered = amount;
        if (plan != null && !plan.isPossible() && plan.hasMissing() && amount > 1) {
            OrderMaxPlanner.Result max = OrderMaxPlanner.evaluate(
                target,
                stock,
                source,
                fluids,
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                Collections.<String>emptySet(),
                choices,
                rules,
                tags);
            int partial = Math.min(partialAmount(max.getMaxAmount(), batchSize), amount);
            if (partial > 0 && partial < amount) {
                CraftPlan retry = OrderPlanning.planCraft(
                    target,
                    partial,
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
                if (retry != null && retry.isPossible()) {
                    plan = retry;
                    ordered = partial;
                }
            }
        }
        return new PlannedOrder(plan, ordered);
    }

    public static boolean hasPending() {
        return !PENDING.isEmpty() || worker != null && (active > 0 || worker.pendingCompletions() > 0);
    }

    /** Drains finished jobs; call once per server tick. Cheap when no order is active. */
    public static void tickServer() {
        tickPending();
        if (!hasPending()) {
            return;
        }
        OrderWorker current = worker;
        if (current != null) {
            current.drain();
        }
    }

    /** Advances the open reads of orders that lacked items only because the stock was not read yet. */
    private static void tickPending() {
        if (PENDING.isEmpty()) {
            return;
        }
        Iterator<PendingRequest> waiting = PENDING.iterator();
        while (waiting.hasNext()) {
            PendingRequest pending = waiting.next();
            TileEntityRequester tile = pending.tile;
            if (tile == null || tile.isInvalid() || tile.getWorldObj() == null || tile.getWorldObj().isRemote) {
                waiting.remove();
                if (pending.activity != null) {
                    pending.activity.finish(false, "failed", pending.quiet);
                }
                continue;
            }
            RequesterRow row = tile.row(pending.rowIndex);
            if (row.requestId != pending.token) {
                waiting.remove();
                if (pending.activity != null) {
                    pending.activity.finish(false, "failed", pending.quiet);
                }
                continue;
            }
            NetworkView live = tile.orderView();
            if (live != null) {
                live.keepFresh(tile);
            }
            boolean fresh;
            try {
                fresh = live == null || !live.isRefreshing() || live.readMissing();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Requester order operation failed",
                    ignored);
                waiting.remove();
                abandonPending(tile, row);
                continue;
            }
            if (!fresh) {
                pending.attempts++;
                if (pending.attempts > MAX_PENDING_TICKS) {
                    waiting.remove();
                    abandonPending(tile, row);
                }
                continue;
            }
            waiting.remove();
            row.inFlight = false;
            if (live != null) {
                if (pending.activity != null) {
                    pending.activity.setState("processing");
                }
                request(tile, pending.rowIndex, row, pending.requestedAmount, pending.quiet, true, pending.activity);
            } else if (pending.activity != null) {
                pending.activity.finish(false, "failed", pending.quiet);
            }
        }
    }

    public static synchronized void shutdown() {
        if (worker != null) {
            try {
                worker.close();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Requester order operation failed",
                    ignored);
                // Best effort.
            }
            worker = null;
        }
        for (PendingRequest pending : PENDING) {
            if (pending.activity != null) {
                pending.activity.finish(false, "failed", pending.quiet);
            }
        }
        PENDING.clear();
        active = 0;
    }

    private static synchronized OrderWorker worker() {
        if (worker == null) {
            worker = new OrderWorker("scc-requester", 1);
        }
        return worker;
    }

    /**
     * Asks for one order of {@code row.item} up to {@code wanted}. Returns true when a planning
     * job was submitted. Validation and snapshots happen on the server thread.
     */
    public static boolean request(final TileEntityRequester tile, final int rowIndex, final RequesterRow row,
        long wanted, final boolean quiet) {
        return request(tile, rowIndex, row, wanted, quiet, false, null);
    }

    private static JobActivity.Entry startActivity(TileEntityRequester tile, RequesterRow row, ItemKey key, long wanted,
        NetworkView view) {
        World world = tile.getWorldObj();
        EntityPlayer owner = tile.ownerPlayer();
        String ownerName = owner == null ? "" : owner.getCommandSenderName();
        String networkKey = WorldOrderHost.networkKeyOf(view);
        JobActivity.Entry activity = JobActivity.start(
            world,
            "requester",
            key,
            Math.min(wanted, MAX_ORDER),
            ownerName,
            networkKey,
            tile.xCoord,
            tile.yCoord,
            tile.zCoord);
        activity.setState("processing");
        final TileEntityRequester targetTile = tile;
        final RequesterRow targetRow = row;
        activity.onCancel(new Runnable() {

            @Override
            public void run() {
                targetRow.requestId++;
                targetRow.inFlight = false;
                targetRow.waiting = 0;
                targetRow.state = targetRow.have >= targetRow.amount ? "ok" : "low";
                targetRow.nextAt = targetTile.getWorldObj() == null ? 0L
                    : targetTile.getWorldObj()
                        .getTotalWorldTime() + Math.max(1, targetRow.intervalSeconds()) * 20L;
                targetTile.markSync();
            }
        });
        return activity;
    }

    private static boolean request(final TileEntityRequester tile, final int rowIndex, final RequesterRow row,
        long wanted, final boolean quiet, final boolean refreshed, final JobActivity.Entry existingActivity) {
        if (tile == null || row == null || row.item == null || row.inFlight || wanted <= 0L) {
            return false;
        }
        World world = tile.getWorldObj();
        if (world == null || world.isRemote) {
            return false;
        }
        NetworkView view = tile.orderView();
        if (view == null || !tile.hasTerminal(view)) {
            row.state = "noterminal";
            row.nextAt = world.getTotalWorldTime() + 100L;
            return false;
        }
        view.keepFresh(tile);
        io.github.miguelsilvaporto.sccport.order.NetworkPlanner planner = io.github.miguelsilvaporto.sccport.order.NetworkPlanner
            .of(world, view);
        final RecipeSource source = planner == null ? RecipePreparer.current() : planner.source();
        if (source == null || !source.isReady()) {
            row.state = "norecipe";
            row.nextAt = world.getTotalWorldTime() + 200L;
            return false;
        }
        JobActivity.Entry activity = existingActivity != null ? existingActivity
            : startActivity(tile, row, row.item, wanted, view);
        if (!refreshed && view.isDiscovering() && !view.readMissing()) {
            int token = ++row.requestId;
            row.inFlight = true;
            row.waiting = 600;
            row.state = "order";
            activity.setState("waiting");
            PENDING.add(new PendingRequest(tile, rowIndex, wanted, quiet, token, activity));
            return true;
        }
        final Map<ItemKey, Long> stock;
        final FluidStore fluids;
        try {
            stock = Collections.unmodifiableMap(
                io.github.miguelsilvaporto.sccport.order.OrderReservations.stockForPlanning(world, view, view.list()));
            fluids = new TransferFluidStore(new NetworkFluids(view)).snapshot();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Requester order operation failed",
                ignored);
            row.state = "norecipe";
            row.nextAt = world.getTotalWorldTime() + 200L;
            activity.finish(false, "failed", quiet);
            return false;
        }
        final int amount = (int) Math.min(wanted, MAX_ORDER);
        final ItemKey key = row.item;
        final RecipeChoices choices = OrderChoices.choicesFor(world, tile.owner());
        final int batch = row.batchSize();
        final RecipeRules rules = ControllerRules.recipeRules(world, view);
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = ControllerRules.networkTags(world, view);
        final int token = ++row.requestId;
        row.inFlight = true;
        row.waiting = 600;
        row.state = "order";
        synchronized (RequesterOrders.class) {
            active++;
        }
        worker().submit(new OrderWorker.Job<PlannedOrder>() {

            @Override
            public PlannedOrder run() {
                return planOrder(key.toStack(1), amount, stock, source, fluids, choices, batch, rules, tags);
            }
        }, new OrderWorker.Done<PlannedOrder>() {

            @Override
            public void done(PlannedOrder order, Throwable error) {
                complete(tile, rowIndex, key, amount, quiet, token, order, error, refreshed, activity);
            }
        });
        return true;
    }

    private static synchronized void finished() {
        active = Math.max(0, active - 1);
    }

    private static void complete(TileEntityRequester tile, int rowIndex, ItemKey key, int requestedAmount,
        boolean quiet, int token, PlannedOrder order, Throwable error, boolean refreshed, JobActivity.Entry activity) {
        try {
            CraftPlan plan = order == null ? null : order.getPlan();
            int amount = order == null ? requestedAmount : order.getAmount();
            if (tile == null || tile.isInvalid() || tile.getWorldObj() == null || tile.getWorldObj().isRemote) {
                if (activity != null) {
                    activity.finish(false, "failed", quiet);
                }
                return;
            }
            RequesterRow row = tile.row(rowIndex);
            if (row.requestId != token) {
                if (activity != null) {
                    activity.finish(false, "failed", quiet);
                }
                return;
            }
            row.inFlight = false;
            row.waiting = 0;
            World world = tile.getWorldObj();
            long now = world.getTotalWorldTime();
            if (!world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)) {
                if (activity != null) {
                    activity.finish(false, "failed", quiet);
                }
                return;
            }
            if (row.item == null || !row.item.equals(key) || !row.enabled) {
                tile.markSync();
                if (activity != null) {
                    activity.finish(false, "failed", quiet);
                }
                return;
            }
            if (error != null || plan == null || !plan.isPossible()) {
                boolean missing = plan != null && plan.hasMissing();
                if (missing && !refreshed) {
                    NetworkView view = tile.orderView();
                    if (view != null) {
                        view.keepFresh(tile);
                    }
                    if (view != null && view.isRefreshing()) {
                        if (view.readMissing()) {
                            if (activity != null) {
                                activity.setState("processing");
                            }
                            request(tile, rowIndex, row, requestedAmount, quiet, true, activity);
                            return;
                        }
                        row.inFlight = true;
                        row.waiting = 600;
                        row.state = "order";
                        if (activity != null) {
                            activity.setState("waiting");
                        }
                        PENDING.add(new PendingRequest(tile, rowIndex, requestedAmount, quiet, token, activity));
                        return;
                    }
                }
                row.jobFails = Math.min(row.jobFails + 1, 30);
                row.fails = Math.min(row.fails + 1, 30);
                row.state = missing ? "missing" : "norecipe";
                row.nextAt = now + backoffSeconds(row, false) * 20L;
                row.period = backoffSeconds(row, false) * 20;
                row.lastFail = Localized
                    .translate(missing ? "scc_parts.requester.fail.missing" : "scc_parts.requester.fail.norecipe");
                tile.markSync();
                if (activity != null) {
                    activity
                        .setHint(missing ? "scc_parts.requester.fail.missing" : "scc_parts.requester.fail.norecipe");
                    activity.finish(false, missing ? "missing" : "recipe", quiet);
                }
                return;
            }
            NetworkView live = tile.orderView();
            if (live == null) {
                row.jobFails++;
                row.state = "jobfailed";
                row.lastFail = Localized.translate("scc_parts.requester.fail.network_closed");
                row.nextAt = now + backoffSeconds(row, true) * 20L;
                tile.markSync();
                if (activity != null) {
                    activity.setHint("scc_parts.requester.fail.network_closed");
                    activity.finish(false, "failed", quiet);
                }
                return;
            }
            if (OrderQueue.available(world)
                && (OrderQueue.hasMachineStep(plan) || CrafterOrderRouting.hasWorkingCrafter(world, live))) {
                OrderQueue.Request request = new OrderQueue.Request();
                request.x = tile.xCoord;
                request.y = tile.yCoord;
                request.z = tile.zCoord;
                request.networkKey = WorldOrderHost.networkKeyOf(live);
                request.target = key;
                request.amount = (int) Math.min(amount, OrderLimits.MAX_AMOUNT);
                EntityPlayer owner = tile.ownerPlayer();
                request.ownerName = owner == null ? "" : owner.getCommandSenderName();
                request.ownerId = tile.owner() == null ? ""
                    : tile.owner()
                        .toString();
                request.origin = "requester";
                request.quiet = quiet;
                request.plan = plan;
                request.view = live;
                OrderQueue.Outcome outcome = OrderQueue.submit(world, request, plan);
                if (outcome == OrderQueue.Outcome.STARTED || outcome == OrderQueue.Outcome.QUEUED) {
                    row.inFlight = false;
                    row.waiting = 0;
                    row.jobId = request.assignedId;
                    row.clearGap();
                    row.have = live.count(key);
                    row.state = "order";
                    int ticks = Math.max(1, row.intervalSeconds()) * 20;
                    row.period = ticks;
                    row.nextAt = now + ticks;
                    tile.markSync();
                    if (!quiet) {
                        notifyOwner(tile, row, key, amount, true);
                    }
                    if (activity != null) {
                        activity.finish(true, "done", quiet);
                    }
                    return;
                }
                if (outcome == OrderQueue.Outcome.FULL) {
                    row.inFlight = false;
                    row.waiting = 0;
                    row.state = "low";
                    int ticks = Math.max(1, row.intervalSeconds()) * 20;
                    row.period = ticks;
                    row.nextAt = now + ticks;
                    tile.markSync();
                    if (activity != null) {
                        activity.finish(false, "low", quiet);
                    }
                    return;
                }
            }
            ExecutionResult result = null;
            try {
                result = CrafterOrderRouting.lacksCrafter(world, live, plan) ? null
                    : CraftExecutor.execute(plan, live, new TransferFluidStore(new NetworkFluids(live)));
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Requester order operation failed",
                    ignored);
                result = null;
            }
            if (result != null && result.isSuccess()) {
                row.clearJobFails();
                row.clearGap();
                row.have = live.count(key);
                row.state = row.have >= row.amount ? "ok" : "low";
                row.nextAt = now + Math.max(1, row.intervalSeconds()) * 20L;
                row.period = Math.max(1, row.intervalSeconds()) * 20;
                tile.markSync();
                if (!quiet) {
                    notifyOwner(tile, row, key, amount, true);
                }
                if (activity != null) {
                    activity.finish(true, "done", quiet);
                }
                return;
            }
            if (result != null && result.getHomeless() != null
                && !result.getHomeless()
                    .isEmpty()) {
                dropHomeless(tile, result.getHomeless());
            }
            row.jobFails = Math.min(row.jobFails + 1, 30);
            row.state = "jobfailed";
            row.lastFail = result == null || result.getReason() == null
                ? Localized.translate("scc_parts.requester.fail.execution_failed")
                : Localized.translate(result.getReason());
            row.nextAt = now + backoffSeconds(row, true) * 20L;
            row.period = backoffSeconds(row, true) * 20;
            tile.markSync();
            if (!quiet) {
                notifyOwner(tile, row, key, amount, false);
            }
            if (activity != null) {
                activity.setHint(row.lastFail);
                activity.finish(false, "failed", quiet);
            }
        } finally {
            finished();
        }
    }

    private static void abandonPending(TileEntityRequester tile, RequesterRow row) {
        if (row == null) {
            return;
        }
        if (tile != null) {
            int index = -1;
            for (int i = 0; i < TileEntityRequester.ROWS; i++) {
                if (tile.row(i) == row) {
                    index = i;
                    break;
                }
            }
            for (PendingRequest pending : new ArrayList<PendingRequest>(PENDING)) {
                if (pending.tile == tile && pending.rowIndex == index && pending.activity != null) {
                    pending.activity.finish(false, "failed", pending.quiet);
                }
            }
        }
        row.inFlight = false;
        row.waiting = 0;
        row.jobFails = Math.min(row.jobFails + 1, 30);
        row.state = "jobfailed";
        row.lastFail = Localized.translate("scc_parts.requester.fail.execution_failed");
        long now = tile != null && tile.getWorldObj() != null ? tile.getWorldObj()
            .getTotalWorldTime() : 0L;
        row.nextAt = now + backoffSeconds(row, true) * 20L;
        row.period = backoffSeconds(row, true) * 20;
        if (tile != null) {
            tile.markSync();
        }
    }

    static void jobEndedFailed(TileEntityRequester tile, RequesterRow row, ItemKey key) {
        if (tile == null || row == null || key == null) {
            return;
        }
        notifyOwner(tile, row, key, (int) Math.min(row.amount, Integer.MAX_VALUE), false);
    }

    static int backoffSeconds(RequesterRow row, boolean job) {
        int base = job ? 30 : 15;
        int count = job ? row.jobFails : row.fails;
        int exp = Math.max(0, Math.min(count - 1, 6));
        int backoff = Math.min(MAX_BACKOFF_SECONDS, base << exp);
        return Math.max(Math.max(1, row.intervalSeconds()), backoff);
    }

    private static void dropHomeless(TileEntityRequester tile, Map<ItemKey, Long> items) {
        World world = tile.getWorldObj();
        if (world == null || items == null || items.isEmpty()) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long amountValue = entry.getValue();
            if (key == null || amountValue == null || amountValue.longValue() <= 0L) {
                continue;
            }
            long remaining = amountValue.longValue();
            while (remaining > 0L) {
                int chunk = (int) Math.min(64L, remaining);
                net.minecraft.entity.item.EntityItem entity = new net.minecraft.entity.item.EntityItem(
                    world,
                    tile.xCoord + 0.5D,
                    tile.yCoord + 0.5D,
                    tile.zCoord + 0.5D,
                    key.toStack(chunk));
                entity.delayBeforeCanPickup = 0;
                world.spawnEntityInWorld(entity);
                remaining -= chunk;
            }
        }
    }

    private static void notifyOwner(TileEntityRequester tile, RequesterRow row, ItemKey key, int amount,
        boolean success) {
        if (tile == null || tile.getWorldObj() == null || key == null) {
            return;
        }
        World world = tile.getWorldObj();
        net.minecraft.entity.player.EntityPlayer owner = tile.ownerPlayer();
        if (owner == null) {
            return;
        }
        String name = key.toStack(1)
            .getDisplayName();
        String messageKey = success ? "scc.msg.requester.ordered" : "scc.msg.requester.failed";
        if (success) {
            SccNotices.actionBar(
                owner,
                new ChatComponentTranslation(
                    messageKey,
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(amount),
                    name));
        } else {
            owner.addChatMessage(
                new ChatComponentTranslation(
                    messageKey,
                    name,
                    row.lastFail == null || row.lastFail.isEmpty() ? "?" : row.lastFail));
        }
    }
}
