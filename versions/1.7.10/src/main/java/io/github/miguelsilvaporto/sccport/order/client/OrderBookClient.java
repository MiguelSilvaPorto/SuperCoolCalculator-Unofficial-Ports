/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client state of the order list and farm watch windows adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/OrderBookClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderBook;
import io.github.miguelsilvaporto.sccport.order.OrderBookCodec;
import io.github.miguelsilvaporto.sccport.order.OrderBookNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderBookPayload;
import io.github.miguelsilvaporto.sccport.order.OrderBookSyncPayload;
import io.github.miguelsilvaporto.sccport.order.StockWatch;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Client side holder of the lists, watches, previews and short answers of one terminal. */
@SideOnly(Side.CLIENT)
public final class OrderBookClient {

    public enum State {

        STOCKED,
        CRAFT,
        MISSING,
        NORECIPE,
        SLOW;

        public static State parse(String value) {
            if (value != null) {
                if ("stocked".equals(value)) {
                    return STOCKED;
                }
                if ("craft".equals(value)) {
                    return CRAFT;
                }
                if ("missing".equals(value)) {
                    return MISSING;
                }
                if ("slow".equals(value)) {
                    return SLOW;
                }
            }
            return NORECIPE;
        }

        public String key() {
            return "scc.gui.orderlist.state." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Line {

        private final ItemKey key;
        private final long amount;

        public Line(ItemKey key, long amount) {
            this.key = key;
            this.amount = amount;
        }

        public ItemKey key() {
            return key;
        }

        public long amount() {
            return amount;
        }
    }

    public static final class ListView {

        private final String id;
        private final String name;
        private final boolean topUp;
        private final List<Line> lines;

        public ListView(String id, String name, boolean topUp, List<Line> lines) {
            this.id = id == null ? "" : id;
            this.name = name == null ? "" : name;
            this.topUp = topUp;
            this.lines = Collections
                .unmodifiableList(new ArrayList<Line>(lines == null ? Collections.<Line>emptyList() : lines));
        }

        public String id() {
            return id;
        }

        public String name() {
            return name;
        }

        public boolean topUp() {
            return topUp;
        }

        public List<Line> lines() {
            return lines;
        }
    }

    public static final class Watch {

        private final ItemKey key;
        private final boolean alarm;
        private final long threshold;
        private final int stallMinutes;
        private final long count;
        private final long[] fine;
        private final long[] inflow;
        private final long[] coarse;
        private final long sinceIn;
        private final boolean flowing;
        private final boolean stalled;
        private final boolean low;

        public Watch(ItemKey key, boolean alarm, long threshold, int stallMinutes, long count, long[] fine,
            long[] inflow, long[] coarse, long sinceIn, boolean flowing, boolean stalled, boolean low) {
            this.key = key;
            this.alarm = alarm;
            this.threshold = threshold;
            this.stallMinutes = stallMinutes;
            this.count = count;
            this.fine = fine == null ? new long[0] : fine.clone();
            this.inflow = inflow == null ? new long[0] : inflow.clone();
            this.coarse = coarse == null ? new long[0] : coarse.clone();
            this.sinceIn = sinceIn;
            this.flowing = flowing;
            this.stalled = stalled;
            this.low = low;
        }

        public ItemKey key() {
            return key;
        }

        public boolean alarm() {
            return alarm;
        }

        public long threshold() {
            return threshold;
        }

        public int stallMinutes() {
            return stallMinutes;
        }

        public long count() {
            return count;
        }

        public long[] fine() {
            return fine.clone();
        }

        public long[] inflow() {
            return inflow.clone();
        }

        public long[] coarse() {
            return coarse.clone();
        }

        public long sinceIn() {
            return sinceIn;
        }

        public boolean flowing() {
            return flowing;
        }

        public boolean stalled() {
            return stalled;
        }

        public boolean low() {
            return low;
        }

        public long ratePerHour() {
            long total = 0L;
            int seen = 0;
            for (long value : inflow) {
                if (value != StockWatch.UNKNOWN) {
                    total += value;
                    seen++;
                }
            }
            return seen == 0 ? -1L : Math.round(total * (60.0D / seen));
        }
    }

    public static final class PreviewRow {

        private final int index;
        private final State state;
        private final long have;
        private final long onOrder;
        private final long toOrder;
        private final int steps;
        private final Map<ItemKey, Long> missing;

        public PreviewRow(int index, State state, long have, long onOrder, long toOrder, int steps,
            Map<ItemKey, Long> missing) {
            this.index = index;
            this.state = state == null ? State.NORECIPE : state;
            this.have = have;
            this.onOrder = onOrder;
            this.toOrder = toOrder;
            this.steps = steps;
            this.missing = Collections.unmodifiableMap(
                new LinkedHashMap<ItemKey, Long>(missing == null ? Collections.<ItemKey, Long>emptyMap() : missing));
        }

        public int index() {
            return index;
        }

        public State state() {
            return state;
        }

        public long have() {
            return have;
        }

        public long onOrder() {
            return onOrder;
        }

        public long toOrder() {
            return toOrder;
        }

        public int steps() {
            return steps;
        }

        public Map<ItemKey, Long> missing() {
            return missing;
        }
    }

    private static boolean hasPos;
    private static int posX;
    private static int posY;
    private static int posZ;
    private static List<ListView> lists = Collections.emptyList();
    private static Map<ItemKey, Watch> watches = Collections.emptyMap();
    private static List<Watch> watchOrder = Collections.emptyList();
    private static boolean noController;
    private static long receivedAt;
    private static long askedAt;
    private static int outstanding;
    private static int revision;
    private static String select = "";
    private static NBTTagCompound clip = new NBTTagCompound();
    private static NBTTagCompound blueprint = new NBTTagCompound();
    private static NBTTagCompound stock = new NBTTagCompound();
    private static NBTTagCompound status = new NBTTagCompound();
    private static int ticksPerMinute = StockWatch.TICKS_PER_MINUTE;

    private static final Map<Integer, byte[][]> TRANSFERS = new LinkedHashMap<Integer, byte[][]>();
    private static final Map<Integer, Integer> TRANSFER_COUNTS = new LinkedHashMap<Integer, Integer>();
    private static int previewNonce;
    private static int previewFrom;
    private static int previewCount;
    private static boolean previewWaiting;
    private static final Map<Integer, PreviewRow> PREVIEW_ROWS = new LinkedHashMap<Integer, PreviewRow>();
    private static int previewRevision;

    private OrderBookClient() {}

    /** Prepared list sent by the save op; empty names and duplicate lines follow the server rules. */
    public static OrderBook.OrderList encode(String id, String name, boolean topUp, List<Line> lines) {
        List<OrderBook.Line> out = new ArrayList<OrderBook.Line>();
        if (lines != null) {
            for (Line line : lines) {
                if (line != null && line.key != null && out.size() < OrderBook.MAX_LINES) {
                    out.add(new OrderBook.Line(line.key, line.amount));
                }
            }
        }
        return new OrderBook.OrderList(id == null ? "" : id, name, topUp, out);
    }

    public static void refresh(int x, int y, int z, boolean force) {
        long now = System.currentTimeMillis();
        boolean changed = !hasPos || x != posX || y != posY || z != posZ;
        if (!force && !changed && now - askedAt < 60000L) {
            return;
        }
        if (changed) {
            posX = x;
            posY = y;
            posZ = z;
            hasPos = true;
            lists = Collections.emptyList();
            watches = Collections.emptyMap();
            watchOrder = Collections.emptyList();
            noController = false;
            revision++;
            clearPreview();
        }
        send(x, y, z, OrderBookPayload.OP_OPEN, new NBTTagCompound());
    }

    public static boolean send(int x, int y, int z, int op, NBTTagCompound data) {
        OrderBookPayload payload = new OrderBookPayload(x, y, z, op, data);
        if (!payload.isValid()) {
            return false;
        }
        askedAt = System.currentTimeMillis();
        outstanding++;
        OrderBookNetwork.sendToServer(payload, ClientNetwork.player());
        return true;
    }

    public static boolean saveList(int x, int y, int z, OrderBook.OrderList list) {
        if (list == null) {
            return false;
        }
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_SAVE,
            OrderBookPayload.save(x, y, z, list)
                .getData());
    }

    public static boolean deleteList(int x, int y, int z, String id) {
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_DELETE,
            OrderBookPayload.delete(x, y, z, id)
                .getData());
    }

    public static boolean orderList(int x, int y, int z, String id) {
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_ORDER,
            OrderBookPayload.order(x, y, z, id)
                .getData());
    }

    public static boolean requestClipboard(int x, int y, int z, String name, String text) {
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_CLIPBOARD,
            OrderBookPayload.clipboard(x, y, z, name, text)
                .getData());
    }

    public static boolean requestBlueprint(int x, int y, int z) {
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_BLUEPRINT,
            OrderBookPayload.blueprint(x, y, z)
                .getData());
    }

    public static boolean sendWatch(int x, int y, int z, String key, boolean on) {
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_WATCH,
            OrderBookPayload.watch(x, y, z, key, on)
                .getData());
    }

    public static boolean configureWatch(int x, int y, int z, String key, boolean alarm, long threshold,
        int stallMinutes) {
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_WATCHCFG,
            OrderBookPayload.watchConfig(x, y, z, key, alarm, threshold, stallMinutes)
                .getData());
    }

    /** Asks the server for the current stock of the given plan items. */
    public static boolean requestStock(int x, int y, int z, List<ItemKey> keys, int nonce) {
        List<String> encoded = new ArrayList<String>();
        if (keys != null) {
            for (ItemKey key : keys) {
                if (key == null || encoded.size() >= OrderBookPayload.MAX_STOCK_KEYS) {
                    continue;
                }
                String value = TerminalItemCodec.encodeKey(key);
                if (value != null && !value.isEmpty() && value.length() <= OrderBookPayload.MAX_KEY_CHARS) {
                    encoded.add(value);
                }
            }
        }
        return send(
            x,
            y,
            z,
            OrderBookPayload.OP_STOCK,
            OrderBookPayload.stock(x, y, z, nonce, encoded)
                .getData());
    }

    public static void requestPreview(int x, int y, int z, String listId, int from, int count) {
        if (listId == null || listId.isEmpty() || count <= 0) {
            return;
        }
        previewNonce++;
        previewFrom = Math.max(0, from);
        previewCount = Math.min(OrderBookPayload.MAX_PREVIEW_BATCH, count);
        previewWaiting = true;
        send(
            x,
            y,
            z,
            OrderBookPayload.OP_PREVIEW,
            OrderBookPayload.preview(x, y, z, listId, previewFrom, previewCount, previewNonce)
                .getData());
    }

    public static boolean settled() {
        return outstanding <= 0 || System.currentTimeMillis() - askedAt > 3000L;
    }

    public static boolean known(int x, int y, int z) {
        return hasPos && x == posX && y == posY && z == posZ && receivedAt > 0L;
    }

    public static boolean noController() {
        return noController;
    }

    public static List<ListView> lists() {
        return lists;
    }

    public static ListView list(String id) {
        if (id == null) {
            return null;
        }
        for (ListView list : lists) {
            if (list.id()
                .equals(id)) {
                return list;
            }
        }
        return null;
    }

    public static List<Watch> watches() {
        return watchOrder;
    }

    public static Watch watch(ItemKey key) {
        return key == null ? null : watches.get(key);
    }

    public static int ticksPerMinute() {
        return ticksPerMinute;
    }

    public static int revision() {
        return revision;
    }

    public static String takeSelect() {
        String value = select;
        select = "";
        return value;
    }

    public static NBTTagCompound takeClip() {
        NBTTagCompound value = clip;
        clip = new NBTTagCompound();
        return value;
    }

    public static NBTTagCompound takeBlueprint() {
        NBTTagCompound value = blueprint;
        blueprint = new NBTTagCompound();
        return value;
    }

    public static NBTTagCompound takeStatus() {
        NBTTagCompound value = status;
        status = new NBTTagCompound();
        return value;
    }

    public static NBTTagCompound takeStock() {
        NBTTagCompound value = stock;
        stock = new NBTTagCompound();
        return value;
    }

    public static int previewNonce() {
        return previewNonce;
    }

    public static int previewFrom() {
        return previewFrom;
    }

    public static int previewCount() {
        return previewCount;
    }

    public static boolean previewWaiting() {
        return previewWaiting;
    }

    public static int previewRevision() {
        return previewRevision;
    }

    public static PreviewRow previewRow(int index) {
        return PREVIEW_ROWS.get(Integer.valueOf(index));
    }

    public static Map<Integer, PreviewRow> previewRows() {
        return Collections.unmodifiableMap(PREVIEW_ROWS);
    }

    public static void clearPreview() {
        PREVIEW_ROWS.clear();
        previewWaiting = false;
        previewNonce++;
        previewRevision++;
    }

    /** Called from the client proxy on the client thread with one decoded sync message. */
    public static void receive(OrderBookSyncPayload message) {
        if (message == null || !message.isValid()) {
            return;
        }
        if (hasPos && (message.getX() != posX || message.getY() != posY || message.getZ() != posZ)) {
            return;
        }
        if (message.getKind() == OrderBookSyncPayload.KIND_EVENT) {
            acceptEvent(message.getEvent());
            return;
        }
        if (message.getKind() != OrderBookSyncPayload.KIND_CHUNK) {
            return;
        }
        if (!hasPos) {
            posX = message.getX();
            posY = message.getY();
            posZ = message.getZ();
            hasPos = true;
        }
        int total = message.getTotal();
        int index = message.getIndex();
        int transfer = message.getTransferId();
        byte[][] chunks = TRANSFERS.get(Integer.valueOf(transfer));
        if (chunks == null || chunks.length != total) {
            if (TRANSFERS.size() >= 8) {
                Integer oldest = TRANSFERS.keySet()
                    .iterator()
                    .next();
                TRANSFERS.remove(oldest);
                TRANSFER_COUNTS.remove(oldest);
            }
            chunks = new byte[total][];
            TRANSFERS.put(Integer.valueOf(transfer), chunks);
        }
        chunks[index] = message.getChunk();
        int count = TRANSFER_COUNTS.containsKey(Integer.valueOf(transfer))
            ? TRANSFER_COUNTS.get(Integer.valueOf(transfer))
                .intValue()
            : 0;
        count++;
        TRANSFER_COUNTS.put(Integer.valueOf(transfer), Integer.valueOf(count));
        if (count < total) {
            return;
        }
        int size = 0;
        for (byte[] chunk : chunks) {
            if (chunk == null) {
                return;
            }
            size += chunk.length;
        }
        byte[] encoded = new byte[size];
        int at = 0;
        for (byte[] chunk : chunks) {
            System.arraycopy(chunk, 0, encoded, at, chunk.length);
            at += chunk.length;
        }
        TRANSFERS.remove(Integer.valueOf(transfer));
        TRANSFER_COUNTS.remove(Integer.valueOf(transfer));
        try {
            NBTTagCompound root = OrderBookCodec.decodeState(encoded);
            acceptState(message.getX(), message.getY(), message.getZ(), root);
        } catch (RuntimeException ignored) {
            // A corrupt state never replaces what the player sees.
        }
    }

    private static void acceptState(int x, int y, int z, NBTTagCompound root) {
        posX = x;
        posY = y;
        posZ = z;
        hasPos = true;
        receivedAt = System.currentTimeMillis();
        if (outstanding > 0) {
            outstanding--;
        }
        noController = root.getBoolean("nocontroller");
        if (root.hasKey("tpm")) {
            ticksPerMinute = Math.max(1, root.getInteger("tpm"));
        }
        List<ListView> nextLists = new ArrayList<ListView>();
        NBTTagList rawLists = root.getTagList("lists", 10);
        for (int i = 0; i < rawLists.tagCount() && nextLists.size() < OrderBook.MAX_LISTS; i++) {
            OrderBook.OrderList parsed = OrderBook.OrderList.read(rawLists.getCompoundTagAt(i));
            List<Line> lines = new ArrayList<Line>();
            for (OrderBook.Line line : parsed.lines()) {
                lines.add(new Line(line.key(), line.amount()));
            }
            nextLists.add(new ListView(parsed.id(), parsed.name(), parsed.topUp(), lines));
        }
        lists = Collections.unmodifiableList(nextLists);
        if (root.hasKey("watch", 9)) {
            Map<ItemKey, Watch> nextWatches = new LinkedHashMap<ItemKey, Watch>();
            List<Watch> nextOrder = new ArrayList<Watch>();
            NBTTagList rawWatches = root.getTagList("watch", 10);
            for (int i = 0; i < rawWatches.tagCount() && nextOrder.size() < StockWatch.MAX; i++) {
                Watch watch = readWatch(rawWatches.getCompoundTagAt(i));
                if (watch != null && !nextWatches.containsKey(watch.key())) {
                    nextWatches.put(watch.key(), watch);
                    nextOrder.add(watch);
                }
            }
            watches = Collections.unmodifiableMap(nextWatches);
            watchOrder = Collections.unmodifiableList(nextOrder);
        } else {
            watches = Collections.emptyMap();
            watchOrder = Collections.emptyList();
        }
        revision++;
    }

    private static Watch readWatch(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        ItemKey key = TerminalItemCodec.decodeKey(tag.getString("k"));
        if (key == null) {
            return null;
        }
        return new Watch(
            key,
            tag.getBoolean("alarm"),
            Math.max(0L, Math.min(1000000000L, tag.getLong("min"))),
            Math.max(1, Math.min(1440, tag.getInteger("stall"))),
            Math.max(0L, tag.getLong("count")),
            StockWatch.decodeLongs(tag, "fine", StockWatch.FINE),
            StockWatch.decodeLongs(tag, "in", StockWatch.FINE),
            StockWatch.decodeLongs(tag, "coarse", StockWatch.COARSE),
            tag.hasKey("sinceIn") ? tag.getLong("sinceIn") : -1L,
            tag.getBoolean("flowing"),
            tag.getBoolean("stalled"),
            tag.getBoolean("low"));
    }

    private static void acceptEvent(NBTTagCompound event) {
        if (event == null) {
            return;
        }
        if (event.hasKey("select", 8)) {
            String value = event.getString("select");
            select = value != null && value.length() <= OrderBook.MAX_ID_CHARS ? value : "";
        }
        if (event.hasKey("clip", 10)) {
            clip = (NBTTagCompound) event.getCompoundTag("clip")
                .copy();
        }
        if (event.hasKey("bp", 10)) {
            blueprint = (NBTTagCompound) event.getCompoundTag("bp")
                .copy();
        }
        if (event.hasKey("stock", 10)) {
            stock = (NBTTagCompound) event.getCompoundTag("stock")
                .copy();
        }
        if (event.hasKey("status", 10)) {
            status = (NBTTagCompound) event.getCompoundTag("status")
                .copy();
        }
        if (event.hasKey("preview", 10)) {
            acceptPreview(event.getCompoundTag("preview"));
        }
    }

    private static void acceptPreview(NBTTagCompound preview) {
        if (preview == null) {
            return;
        }
        int nonce = preview.getInteger("nonce");
        if (nonce != previewNonce) {
            return;
        }
        int from = preview.getInteger("from");
        if (from != previewFrom) {
            return;
        }
        NBTTagList rows = preview.getTagList("rows", 10);
        for (int i = 0; i < rows.tagCount() && i < OrderBookPayload.MAX_PREVIEW_BATCH; i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            int index = row.getInteger("i");
            if (index < 0 || index >= OrderBook.MAX_LINES) {
                continue;
            }
            Map<ItemKey, Long> missing = new LinkedHashMap<ItemKey, Long>();
            NBTTagList rawMissing = row.getTagList("missing", 10);
            for (int j = 0; j < rawMissing.tagCount() && missing.size() < 64; j++) {
                NBTTagCompound entry = rawMissing.getCompoundTagAt(j);
                ItemKey key = TerminalItemCodec.decodeKey(entry.getString("k"));
                if (key != null) {
                    missing.put(key, Long.valueOf(Math.max(1L, Math.min(OrderBook.MAX_AMOUNT, entry.getLong("n")))));
                }
            }
            PREVIEW_ROWS.put(
                Integer.valueOf(index),
                new PreviewRow(
                    index,
                    State.parse(row.getString("state")),
                    Math.max(0L, row.getLong("have")),
                    Math.max(0L, row.getLong("onOrder")),
                    Math.max(0L, row.getLong("toOrder")),
                    Math.max(0, row.getInteger("steps")),
                    missing));
        }
        previewWaiting = false;
        previewRevision++;
    }

    public static void reset() {
        hasPos = false;
        posX = posY = posZ = 0;
        lists = Collections.emptyList();
        watches = Collections.emptyMap();
        watchOrder = Collections.emptyList();
        noController = false;
        receivedAt = 0L;
        askedAt = 0L;
        outstanding = 0;
        revision++;
        select = "";
        clip = new NBTTagCompound();
        blueprint = new NBTTagCompound();
        stock = new NBTTagCompound();
        status = new NBTTagCompound();
        ticksPerMinute = StockWatch.TICKS_PER_MINUTE;
        TRANSFERS.clear();
        TRANSFER_COUNTS.clear();
        clearPreview();
    }
}
