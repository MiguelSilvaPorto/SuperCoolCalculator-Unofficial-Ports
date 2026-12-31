/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side execution of "Order all" adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/OrderListScreen.java order queue. The port runs every line through
 * the normal server order pipeline, keeps the terminal busy with at most 44 jobs, limits starts
 * per tick and keeps the saved list authoritative. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Executes order list "Order all" jobs for viewers on the server thread. */
public final class OrderListOrders {

    public static final int MAX_IN_FLIGHT_PER_LIST = 44;
    public static final int MAX_IN_FLIGHT_GLOBAL = 64;
    public static final int STARTS_PER_TICK = 2;

    private static final class LineWait {

        final int index;
        final ItemKey key;
        final long amount;
        final String networkKey;
        boolean released;
        boolean counted = true;

        LineWait(int index, ItemKey key, long amount, String networkKey) {
            this.index = index;
            this.key = key;
            this.amount = amount;
            this.networkKey = networkKey;
        }
    }

    private static final class ListJob {

        final EntityPlayerMP player;
        final World world;
        final int x;
        final int y;
        final int z;
        final String listId;
        final String name;
        final boolean topUp;
        final List<OrderBook.Line> lines;
        int next;
        int inFlight;
        int accepted;
        int rejected;
        int stocked;
        int waveRemaining = -1;
        boolean cancelled;
        boolean finished;
        final Map<Integer, LineWait> waiting = new HashMap<Integer, LineWait>();

        ListJob(EntityPlayerMP player, World world, int x, int y, int z, OrderBook.OrderList list) {
            this.player = player;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.listId = list.id();
            this.name = list.name();
            this.topUp = list.topUp();
            this.lines = new ArrayList<OrderBook.Line>(list.lines());
        }
    }

    private static final List<ListJob> JOBS = new ArrayList<ListJob>();
    private static int globalInFlight;
    private static int startsThisTick;

    private OrderListOrders() {}

    /** Starts ordering a saved list; list content is read here from the server controller. */
    public static void start(EntityPlayerMP player, World world, int x, int y, int z, NetworkView view,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        if (player == null || world == null || view == null || controller == null || data == null) {
            return;
        }
        String id = data.getString("id");
        if (id.isEmpty() || id.length() > OrderBook.MAX_ID_CHARS) {
            return;
        }
        OrderBook.OrderList list = controller.orderBook()
            .byId(id);
        if (list == null || list.lines()
            .isEmpty()) {
            return;
        }
        JOBS.add(new ListJob(player, world, x, y, z, list));
    }

    public static void serverStarted() {
        JOBS.clear();
        globalInFlight = 0;
        startsThisTick = 0;
    }

    public static void serverStopping() {
        serverStarted();
    }

    /** Number of active jobs and in-flight lines; test seam. */
    public static int activeJobs() {
        return JOBS.size();
    }

    public static int inFlight() {
        return globalInFlight;
    }

    /** Called every server tick after the order worker completions were drained. */
    public static void tick() {
        if (JOBS.isEmpty()) {
            return;
        }
        startsThisTick = 0;
        Iterator<ListJob> iterator = JOBS.iterator();
        while (iterator.hasNext()) {
            ListJob job = iterator.next();
            try {
                tickJob(job, iterator);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Order list execution failed", e);
                cancel(job);
                if (job.inFlight == 0) {
                    iterator.remove();
                }
            }
        }
    }

    private static void tickJob(ListJob job, Iterator<ListJob> iterator) {
        if (job.finished) {
            iterator.remove();
            return;
        }
        if (!isOnline(job.player)) {
            cancel(job);
            job.accepted = 0;
            job.rejected = 0;
            job.finished = true;
            iterator.remove();
            return;
        }
        if (job.cancelled) {
            if (job.inFlight == 0) {
                iterator.remove();
            }
            return;
        }
        if (OrderValidation.openTerminal(job.player, job.x, job.y, job.z) == null) {
            // Closed window: lines not submitted yet are dropped, plans already running finish.
            job.next = job.lines.size();
            if (job.inFlight == 0) {
                finish(job, true);
                iterator.remove();
            }
            return;
        }
        if (job.next >= job.lines.size() || job.inFlight >= MAX_IN_FLIGHT_PER_LIST) {
            if (job.inFlight == 0 && job.next >= job.lines.size()) {
                finish(job, true);
                iterator.remove();
            }
            return;
        }
        if (globalInFlight >= MAX_IN_FLIGHT_GLOBAL || startsThisTick >= STARTS_PER_TICK) {
            return;
        }
        NetworkView view;
        TileEntityCalculatorController controller;
        try {
            view = NetworkCache.view(job.world, job.x, job.y, job.z);
            controller = view == null ? null : SccSecurity.firstController(view);
        } catch (RuntimeException e) {
            view = null;
            controller = null;
        }
        if (view == null || controller == null
            || controller.orderBook()
                .byId(job.listId) == null) {
            job.next = job.lines.size();
            if (job.inFlight == 0) {
                finish(job, false);
                iterator.remove();
            }
            return;
        }
        String networkKey = WorldOrderHost.networkKeyOf(view);
        if (networkKey.isEmpty()) {
            job.next = job.lines.size();
            if (job.inFlight == 0) {
                finish(job, false);
                iterator.remove();
            }
            return;
        }
        Map<ItemKey, Long> stock = view.list();
        Map<ItemKey, Long> onOrder = OrderInFlight.onOrder(job.world, view);
        while (job.next < job.lines.size() && job.inFlight < MAX_IN_FLIGHT_PER_LIST
            && globalInFlight < MAX_IN_FLIGHT_GLOBAL
            && startsThisTick < STARTS_PER_TICK) {
            int index = job.next;
            OrderBook.Line line = job.lines.get(index);
            job.next++;
            if (line == null || line.key() == null) {
                continue;
            }
            ItemKey key = line.key();
            long have = Math.max(0L, valueOf(stock, key));
            long coming = Math.max(0L, valueOf(onOrder, key));
            long toOrder = job.topUp ? Math.max(0L, line.amount() - have - coming) : line.amount();
            if (toOrder <= 0L) {
                job.stocked++;
                continue;
            }
            int amount = (int) Math.min(OrderBook.MAX_AMOUNT, toOrder);
            OrderRequestMessage message = new OrderRequestMessage(job.x, job.y, job.z, key.toStack(1), amount);
            LineWait wait = new LineWait(index, key, amount, networkKey);
            job.waiting.put(Integer.valueOf(index), wait);
            job.inFlight++;
            globalInFlight++;
            startsThisTick++;
            OrderInFlight.reserve(networkKey, key, amount);
            OrderServer.handleOrderRequest(job.player, message, new OrderServer.OrderSink() {

                @Override
                public void onResult(OrderResultData result) {
                    onLineResult(job, wait, result);
                }
            });
        }
        if (job.next < job.lines.size() && job.inFlight >= MAX_IN_FLIGHT_PER_LIST) {
            int remaining = job.lines.size() - job.next;
            if (job.waveRemaining != remaining) {
                job.waveRemaining = remaining;
                sendStatus(job, "wave", remaining);
            }
        }
        if (job.inFlight == 0 && job.next >= job.lines.size()) {
            finish(job, true);
            iterator.remove();
        }
    }

    private static long valueOf(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static void onLineResult(ListJob job, LineWait wait, OrderResultData result) {
        if (wait.counted) {
            wait.counted = false;
            job.waiting.remove(Integer.valueOf(wait.index));
            if (job.inFlight > 0) {
                job.inFlight--;
            }
            if (globalInFlight > 0) {
                globalInFlight--;
            }
        }
        if (!wait.released) {
            wait.released = true;
            OrderInFlight.release(wait.networkKey, wait.key, wait.amount);
        }
        if (job.cancelled || job.finished) {
            return;
        }
        if (result != null && result.getKind() == OrderResultData.Kind.ORDERED) {
            job.accepted++;
        } else {
            job.rejected++;
        }
    }

    private static void cancel(ListJob job) {
        if (job.cancelled) {
            return;
        }
        job.cancelled = true;
        for (LineWait wait : job.waiting.values()) {
            if (!wait.released) {
                wait.released = true;
                OrderInFlight.release(wait.networkKey, wait.key, wait.amount);
            }
            if (wait.counted) {
                wait.counted = false;
                if (job.inFlight > 0) {
                    job.inFlight--;
                }
                if (globalInFlight > 0) {
                    globalInFlight--;
                }
            }
        }
        job.waiting.clear();
        job.inFlight = 0;
    }

    private static void finish(ListJob job, boolean announce) {
        if (job.finished) {
            return;
        }
        cancel(job);
        job.finished = true;
        if (announce && job.accepted > 0) {
            job.player.addChatMessage(
                new ChatComponentTranslation("scc.msg.orderlist.ordered", job.name, Integer.valueOf(job.accepted)));
        }
        if (announce && job.rejected > 0) {
            job.player.addChatMessage(
                new ChatComponentTranslation("scc.msg.orderlist.partial", Integer.valueOf(job.rejected)));
        }
        if (isOnline(job.player)) {
            sendStatus(job, "done", 0);
        }
    }

    private static void sendStatus(ListJob job, String kind, int waiting) {
        NBTTagCompound status = new NBTTagCompound();
        status.setString("kind", kind);
        status.setInteger("sent", job.accepted);
        status.setInteger("failure", job.rejected);
        status.setInteger("stocked", job.stocked);
        status.setInteger("waiting", waiting);
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("status", status);
        OrderBookServer.sendEvent(job.player, job.x, job.y, job.z, event);
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }
}
