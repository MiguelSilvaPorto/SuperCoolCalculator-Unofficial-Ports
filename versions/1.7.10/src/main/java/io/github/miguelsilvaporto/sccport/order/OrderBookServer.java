/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side order lists and farm watch adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/OrderBookPayload.java and CalculatorControllerBlockEntity order book /
 * stock watch integration. Everything is decided on the server thread after validating the
 * open terminal, the network rights and the packet content.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Server side handler of the order list and farm watch window. */
public final class OrderBookServer {

    private static final class Viewer {

        final EntityPlayerMP player;
        final World world;
        final int x;
        final int y;
        final int z;
        final TileEntityCalculatorController controller;

        Viewer(EntityPlayerMP player, World world, int x, int y, int z, TileEntityCalculatorController controller) {
            this.player = player;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.controller = controller;
        }
    }

    private static final ConcurrentLinkedQueue<Runnable> QUEUE = new ConcurrentLinkedQueue<Runnable>();
    private static final Map<UUID, Viewer> VIEWERS = new HashMap<UUID, Viewer>();
    private static final AtomicInteger TRANSFERS = new AtomicInteger();

    private OrderBookServer() {}

    /** Queues one request from the packet thread; the server tick runs it on the server thread. */
    public static void enqueue(final EntityPlayerMP player, final OrderBookPayload message) {
        if (player == null || message == null) {
            return;
        }
        QUEUE.add(new Runnable() {

            @Override
            public void run() {
                handle(player, message);
            }
        });
    }

    /** Called from the server tick; drains queued requests on the server thread. */
    public static void tickServer() {
        int budget = 64;
        Runnable task;
        while (budget-- > 0 && (task = QUEUE.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Order list request failed", e);
            }
        }
        OrderBookPreview.tick();
        OrderListOrders.tick();
        cleanupViewers();
    }

    public static void serverStarted() {
        QUEUE.clear();
        synchronized (VIEWERS) {
            VIEWERS.clear();
        }
        TRANSFERS.set(0);
        OrderBookPreview.serverStarted();
        OrderListOrders.serverStarted();
        OrderInFlight.clear();
    }

    public static void serverStopping() {
        serverStarted();
    }

    /** Number of queued requests; used by tests and diagnostics. */
    public static int pendingRequests() {
        return QUEUE.size();
    }

    private static void cleanupViewers() {
        synchronized (VIEWERS) {
            Iterator<Map.Entry<UUID, Viewer>> iterator = VIEWERS.entrySet()
                .iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Viewer> entry = iterator.next();
                Viewer viewer = entry.getValue();
                if (!stillWatching(viewer)) {
                    iterator.remove();
                }
            }
        }
    }

    private static boolean stillWatching(Viewer viewer) {
        if (viewer == null || viewer.world == null || viewer.controller == null || viewer.controller.isInvalid()) {
            return false;
        }
        if (!isOnline(viewer.player)) {
            return false;
        }
        ContainerTerminal container = OrderValidation.openTerminal(viewer.player, viewer.x, viewer.y, viewer.z);
        return container != null;
    }

    private static void rememberViewer(EntityPlayerMP player, World world, int x, int y, int z,
        TileEntityCalculatorController controller) {
        if (controller == null) {
            return;
        }
        synchronized (VIEWERS) {
            VIEWERS.put(player.getUniqueID(), new Viewer(player, world, x, y, z, controller));
        }
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }

    private static TileEntityCalculatorController controllerOf(NetworkView view) {
        return SccSecurity.firstController(view);
    }

    /** Server thread handler of one order list / farm watch action. */
    public static void handle(EntityPlayerMP player, OrderBookPayload message) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null) {
            return;
        }
        World world = container.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        int x = message.getX();
        int y = message.getY();
        int z = message.getZ();
        int op = message.getOp();
        if (op != OrderBookPayload.OP_OPEN && op != OrderBookPayload.OP_STOCK
            && !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.ORDER)) {
            return;
        }
        NetworkView view = null;
        try {
            view = NetworkCache.view(world, x, y, z);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not open the storage network for order lists", e);
        }
        TileEntityCalculatorController controller = controllerOf(view);
        if (controller != null) {
            rememberViewer(player, world, x, y, z, controller);
        }
        if (op == OrderBookPayload.OP_OPEN) {
            sendState(player, x, y, z, world, controller);
            return;
        }
        if (controller == null) {
            sendState(player, x, y, z, world, null);
            return;
        }
        NBTTagCompound data = message.getData();
        switch (op) {
            case OrderBookPayload.OP_SAVE:
                handleSave(player, world, x, y, z, controller, data);
                break;
            case OrderBookPayload.OP_DELETE:
                handleDelete(player, world, x, y, z, controller, data);
                break;
            case OrderBookPayload.OP_WATCH:
                handleWatch(player, world, x, y, z, view, controller, data);
                break;
            case OrderBookPayload.OP_WATCHCFG:
                handleWatchConfig(player, world, x, y, z, controller, data);
                break;
            case OrderBookPayload.OP_BLUEPRINT:
                handleBlueprint(player, x, y, z, data);
                break;
            case OrderBookPayload.OP_CLIPBOARD:
                handleClipboard(player, world, x, y, z, view, controller, data);
                break;
            case OrderBookPayload.OP_PREVIEW:
                handlePreview(player, world, x, y, z, view, controller, data);
                break;
            case OrderBookPayload.OP_ORDER:
                handleOrder(player, world, x, y, z, view, controller, data);
                break;
            case OrderBookPayload.OP_STOCK:
                handleStock(player, x, y, z, view, data);
                break;
            default:
                break;
        }
    }

    private static boolean validId(String id) {
        return id != null && !id.isEmpty() && id.length() <= OrderBookPayload.MAX_ID_CHARS;
    }

    private static void handleSave(EntityPlayerMP player, World world, int x, int y, int z,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        if (!data.hasKey("list", 10)) {
            return;
        }
        OrderBook.OrderList list = OrderBook.OrderList.read(data.getCompoundTag("list"));
        String id = controller.orderBook()
            .put(list);
        if (id == null) {
            warn(player, "scc.msg.orderlist.full", Integer.valueOf(OrderBook.MAX_LISTS));
            return;
        }
        controller.markDirty();
        broadcastState(world, controller);
        sendSelect(player, x, y, z, id);
    }

    private static void handleDelete(EntityPlayerMP player, World world, int x, int y, int z,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        String id = data.getString("id");
        if (!validId(id)) {
            return;
        }
        if (controller.orderBook()
            .remove(id)) {
            controller.markDirty();
            broadcastState(world, controller);
            sendSelect(player, x, y, z, "");
        }
    }

    private static void handleWatch(EntityPlayerMP player, World world, int x, int y, int z, NetworkView view,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        String key = data.getString("k");
        if (key.isEmpty() || key.length() > OrderBookPayload.MAX_KEY_CHARS) {
            return;
        }
        boolean on = data.getBoolean("on");
        long count = 0L;
        if (on && view != null) {
            ItemKey item = TerminalItemCodec.decodeKey(key);
            if (item != null) {
                try {
                    count = Math.max(0L, view.count(item));
                } catch (RuntimeException e) {
                    count = 0L;
                }
            }
        }
        String error = controller.stockWatch()
            .watch(key, on, player.getUniqueID(), world.getTotalWorldTime(), count);
        if (error != null) {
            warn(player, error, Integer.valueOf(StockWatch.MAX));
            return;
        }
        controller.markDirty();
        broadcastState(world, controller);
    }

    private static void handleWatchConfig(EntityPlayerMP player, World world, int x, int y, int z,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        String key = data.getString("k");
        if (key.isEmpty() || key.length() > OrderBookPayload.MAX_KEY_CHARS) {
            return;
        }
        boolean alarm = data.getBoolean("alarm");
        long threshold = data.getLong("min");
        int stall = data.getInteger("stall");
        if (controller.stockWatch()
            .configure(key, alarm, threshold, stall, player.getUniqueID())) {
            controller.markDirty();
            broadcastState(world, controller);
        }
    }

    private static void handleStock(EntityPlayerMP player, int x, int y, int z, NetworkView view, NBTTagCompound data) {
        if (player == null || data == null) {
            return;
        }
        NBTTagList keys = data.getTagList("keys", 8);
        if (keys.tagCount() > OrderBookPayload.MAX_STOCK_KEYS) {
            return;
        }
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < keys.tagCount(); i++) {
            String encoded = keys.getStringTagAt(i);
            if (encoded == null || encoded.isEmpty() || encoded.length() > OrderBookPayload.MAX_KEY_CHARS) {
                continue;
            }
            ItemKey key = TerminalItemCodec.decodeKey(encoded);
            if (key == null || counts.containsKey(key)) {
                continue;
            }
            long count = 0L;
            if (view != null) {
                try {
                    count = Math.max(0L, view.count(key));
                } catch (RuntimeException e) {
                    count = 0L;
                }
            }
            if (count > 0L) {
                counts.put(key, Long.valueOf(count));
            }
        }
        NBTTagCompound stock = new NBTTagCompound();
        stock.setInteger("nonce", data.getInteger("nonce"));
        NBTTagList items = new NBTTagList();
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            String encoded = TerminalItemCodec.encodeKey(entry.getKey());
            if (encoded == null || encoded.isEmpty() || encoded.length() > OrderBookPayload.MAX_KEY_CHARS) {
                continue;
            }
            NBTTagCompound item = new NBTTagCompound();
            item.setString("k", encoded);
            item.setLong(
                "n",
                entry.getValue()
                    .longValue());
            items.appendTag(item);
        }
        stock.setTag("items", items);
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("stock", stock);
        sendEvent(player, x, y, z, event);
    }

    private static void handleBlueprint(EntityPlayerMP player, int x, int y, int z, NBTTagCompound data) {
        NBTTagCompound result = new NBTTagCompound();
        result.setString("r", "nomod");
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("bp", result);
        sendEvent(player, x, y, z, event);
    }

    private static void handleClipboard(EntityPlayerMP player, World world, int x, int y, int z, NetworkView view,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        String text = data.getString("text");
        String name = OrderBook.normalizeName(data.getString("name"));
        if (text.length() > OrderBookPayload.MAX_CLIPBOARD_CHARS) {
            text = text.substring(0, OrderBookPayload.MAX_CLIPBOARD_CHARS);
        }
        if (text.trim()
            .isEmpty()) {
            BookText book = readWrittenBooks(player);
            if (!book.text.isEmpty()) {
                text = book.text;
                if (name.isEmpty()) {
                    name = OrderBook.normalizeName(book.title);
                }
            }
        }
        if (text.trim()
            .isEmpty()) {
            sendClip(player, x, y, z, "none", "", 0, 0, 0);
            return;
        }
        BlueprintMaterials.Result result;
        try {
            result = BlueprintText.parse(text, name);
        } catch (RuntimeException | LinkageError e) {
            SccPort.LOG.warn("Could not read clipboard materials", e);
            sendClip(player, x, y, z, "none", "", 0, 0, 0);
            return;
        }
        if (result.items()
            .isEmpty()) {
            sendClip(
                player,
                x,
                y,
                z,
                "none",
                "",
                0,
                0,
                result.unknown()
                    .size());
            return;
        }
        List<OrderBook.Line> lines = new ArrayList<OrderBook.Line>();
        int dropped = 0;
        for (Map.Entry<ItemKey, Long> entry : result.items()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            if (lines.size() >= OrderBook.MAX_LINES) {
                dropped++;
                continue;
            }
            lines.add(
                new OrderBook.Line(
                    entry.getKey(),
                    entry.getValue()
                        .longValue()));
        }
        if (lines.isEmpty()) {
            sendClip(
                player,
                x,
                y,
                z,
                "none",
                "",
                0,
                dropped,
                result.unknown()
                    .size());
            return;
        }
        if (name.isEmpty()) {
            name = "Clipboard";
        }
        OrderBook.OrderList list = new OrderBook.OrderList("", name, true, lines);
        String id = controller.orderBook()
            .put(list);
        if (id == null) {
            sendClip(
                player,
                x,
                y,
                z,
                "full",
                "",
                lines.size(),
                dropped,
                result.unknown()
                    .size());
            return;
        }
        controller.markDirty();
        broadcastState(world, controller);
        sendSelect(player, x, y, z, id);
        sendClip(
            player,
            x,
            y,
            z,
            dropped > 0 ? "cut" : "done",
            id,
            lines.size(),
            dropped,
            result.unknown()
                .size());
    }

    private static final class BookText {

        final String text;
        final String title;

        BookText(String text, String title) {
            this.text = text;
            this.title = title;
        }
    }

    private static BookText readWrittenBooks(EntityPlayerMP player) {
        if (player == null || player.inventory == null || player.inventory.mainInventory == null) {
            return new BookText("", "");
        }
        StringBuilder text = new StringBuilder();
        String title = "";
        Item writtenBook = null;
        try {
            Object value = Item.itemRegistry.getObject("minecraft:written_book");
            writtenBook = value instanceof Item ? (Item) value : null;
        } catch (Throwable ignored) {
            writtenBook = null;
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack == null || writtenBook == null
                || stack.getItem() != writtenBook
                || stack.getTagCompound() == null) {
                continue;
            }
            NBTTagCompound tag = stack.getTagCompound();
            NBTTagList pages = tag.getTagList("pages", 8);
            for (int i = 0; i < pages.tagCount() && text.length() < OrderBookPayload.MAX_CLIPBOARD_CHARS; i++) {
                String page = pages.getStringTagAt(i);
                if (page == null) {
                    continue;
                }
                int room = OrderBookPayload.MAX_CLIPBOARD_CHARS - text.length();
                text.append(page.length() > room ? page.substring(0, room) : page)
                    .append('\n');
            }
            if (title.isEmpty() && tag.hasKey("title", 8)) {
                title = tag.getString("title");
            }
            if (text.length() >= OrderBookPayload.MAX_CLIPBOARD_CHARS) {
                break;
            }
        }
        return new BookText(text.toString(), title);
    }

    private static void sendClip(EntityPlayerMP player, int x, int y, int z, String result, String id, int lines,
        int dropped, int unknown) {
        NBTTagCompound clip = new NBTTagCompound();
        clip.setString("r", result);
        clip.setString("id", id == null ? "" : id);
        clip.setInteger("n", lines);
        clip.setInteger("dropped", dropped);
        clip.setInteger("unknown", unknown);
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("clip", clip);
        sendEvent(player, x, y, z, event);
    }

    private static void handlePreview(EntityPlayerMP player, World world, int x, int y, int z, NetworkView view,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        OrderBookPreview.request(player, world, x, y, z, view, controller, data);
    }

    private static void handleOrder(EntityPlayerMP player, World world, int x, int y, int z, NetworkView view,
        TileEntityCalculatorController controller, NBTTagCompound data) {
        OrderListOrders.start(player, world, x, y, z, view, controller, data);
    }

    private static void warn(EntityPlayerMP player, String key, Object... args) {
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key, args));
        }
    }

    private static void broadcastState(World world, TileEntityCalculatorController controller) {
        if (world == null || controller == null) {
            return;
        }
        List<Viewer> viewers = new ArrayList<Viewer>();
        synchronized (VIEWERS) {
            Iterator<Map.Entry<UUID, Viewer>> iterator = VIEWERS.entrySet()
                .iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Viewer> entry = iterator.next();
                Viewer viewer = entry.getValue();
                if (viewer.controller != controller) {
                    continue;
                }
                if (!stillWatching(viewer)) {
                    iterator.remove();
                    continue;
                }
                viewers.add(viewer);
            }
        }
        if (viewers.isEmpty()) {
            return;
        }
        byte[] encoded;
        try {
            encoded = OrderBookCodec.encodeState(
                controller.orderBook(),
                controller.stockWatch(),
                StockWatch.TICKS_PER_MINUTE,
                false,
                world.getTotalWorldTime());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode the order book state", e);
            return;
        }
        for (Viewer viewer : viewers) {
            if (isOnline(viewer.player)) {
                sendEncodedState(viewer.player, viewer.x, viewer.y, viewer.z, encoded);
            }
        }
    }

    private static void sendState(EntityPlayerMP player, int x, int y, int z, World world,
        TileEntityCalculatorController controller) {
        if (player == null) {
            return;
        }
        byte[] encoded;
        try {
            if (controller == null) {
                encoded = OrderBookCodec.encodeState(null, null, StockWatch.TICKS_PER_MINUTE, true, 0L);
            } else {
                encoded = OrderBookCodec.encodeState(
                    controller.orderBook(),
                    controller.stockWatch(),
                    StockWatch.TICKS_PER_MINUTE,
                    false,
                    world == null ? 0L : world.getTotalWorldTime());
            }
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode the order book state", e);
            return;
        }
        sendEncodedState(player, x, y, z, encoded);
    }

    private static void sendEncodedState(EntityPlayerMP player, int x, int y, int z, byte[] encoded) {
        if (encoded == null || player == null) {
            return;
        }
        int total = Math.max(1, (encoded.length + OrderBookCodec.MAX_CHUNK_BYTES - 1) / OrderBookCodec.MAX_CHUNK_BYTES);
        if (total > OrderBookCodec.MAX_STATE_CHUNKS) {
            SccPort.LOG.warn("Order book state is too large to send ({} chunks)", Integer.valueOf(total));
            return;
        }
        int transfer = TRANSFERS.incrementAndGet();
        for (int index = 0; index < total; index++) {
            int from = index * OrderBookCodec.MAX_CHUNK_BYTES;
            int to = Math.min(encoded.length, from + OrderBookCodec.MAX_CHUNK_BYTES);
            byte[] chunk = new byte[Math.max(1, to - from)];
            if (to > from) {
                System.arraycopy(encoded, from, chunk, 0, to - from);
            }
            OrderBookSyncPayload payload = OrderBookSyncPayload.chunk(x, y, z, transfer, index, total, chunk);
            if (payload.isValid()) {
                OrderBookNetwork.sendTo(player, payload);
            }
        }
    }

    private static void sendSelect(EntityPlayerMP player, int x, int y, int z, String id) {
        NBTTagCompound event = new NBTTagCompound();
        event.setString("select", id == null ? "" : id);
        sendEvent(player, x, y, z, event);
    }

    static void sendEvent(EntityPlayerMP player, int x, int y, int z, NBTTagCompound event) {
        if (player == null || event == null) {
            return;
        }
        OrderBookSyncPayload payload = OrderBookSyncPayload.event(x, y, z, event);
        if (payload.isValid()) {
            OrderBookNetwork.sendTo(player, payload);
        }
    }
}
