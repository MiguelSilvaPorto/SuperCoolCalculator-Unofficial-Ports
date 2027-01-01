/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side preview of order list rows adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/OrderListScreen.java computeRow/stepPreview. The port plans rows
 * on a worker pool over immutable network snapshots so no client or server tick is blocked.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Plans order list preview rows asynchronously and sends them back to one viewer. */
public final class OrderBookPreview {

    public static final String STATE_STOCKED = "stocked";
    public static final String STATE_CRAFT = "craft";
    public static final String STATE_MISSING = "missing";
    public static final String STATE_NORECIPE = "norecipe";
    public static final String STATE_SLOW = "slow";
    public static final int MAX_MISSING_PER_ROW = 8;
    public static final int MAX_STEPS_PREVIEW = 512;
    private static final long SNAPSHOT_TICKS = 10L;

    /** One previewed line. */
    public static final class Row {

        private final int index;
        private final String state;
        private final long have;
        private final long onOrder;
        private final long toOrder;
        private final int steps;
        private final Map<ItemKey, Long> missing;

        public Row(int index, String state, long have, long onOrder, long toOrder, int steps,
            Map<ItemKey, Long> missing) {
            this.index = index;
            this.state = state == null ? STATE_NORECIPE : state;
            this.have = Math.max(0L, have);
            this.onOrder = Math.max(0L, onOrder);
            this.toOrder = Math.max(0L, toOrder);
            this.steps = Math.max(0, steps);
            this.missing = Collections.unmodifiableMap(
                new LinkedHashMap<ItemKey, Long>(missing == null ? Collections.<ItemKey, Long>emptyMap() : missing));
        }

        public int index() {
            return index;
        }

        public String state() {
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

    private static final class Slice {

        final int index;
        final OrderBook.Line line;

        Slice(int index, OrderBook.Line line) {
            this.index = index;
            this.line = line;
        }
    }

    private static final class PreviewSnapshot {

        final Map<ItemKey, Long> stock;
        final FluidStore fluids;
        final NetworkMachines.Info machines;
        final RecipeRules rules;
        final NetworkTags tags;

        PreviewSnapshot(Map<ItemKey, Long> stock, FluidStore fluids, NetworkMachines.Info machines, RecipeRules rules,
            NetworkTags tags) {
            this.stock = stock;
            this.fluids = fluids;
            this.machines = machines;
            this.rules = rules;
            this.tags = tags;
        }
    }

    private static World cachedWorld;
    private static NetworkView cachedView;
    private static long cachedTick = Long.MIN_VALUE;
    private static PreviewSnapshot cachedSnapshot;
    private static OrderWorker worker;

    private OrderBookPreview() {}

    private static OrderWorker worker() {
        OrderWorker current = worker;
        if (current == null) {
            synchronized (OrderBookPreview.class) {
                current = worker;
                if (current == null) {
                    current = new OrderWorker("scc-order-preview", 1);
                    worker = current;
                }
            }
        }
        return current;
    }

    public static void serverStarted() {
        synchronized (OrderBookPreview.class) {
            if (worker != null) {
                worker.close();
                worker = null;
            }
            cachedWorld = null;
            cachedView = null;
            cachedTick = Long.MIN_VALUE;
            cachedSnapshot = null;
        }
    }

    public static void serverStopping() {
        serverStarted();
    }

    /** Drains worker answers on the server thread; called from the order book server tick. */
    public static int tick() {
        OrderWorker current = worker;
        return current == null ? 0 : current.drain();
    }

    /** Test seam: number of finished preview answers waiting for the server tick. */
    public static int pendingCompletions() {
        OrderWorker current = worker;
        return current == null ? 0 : current.pendingCompletions();
    }

    /** Builds the preview of a slice of lines with the same rules the screen uses. */
    public static List<Row> computeRows(List<OrderBook.Line> lines, int from, boolean topUp, Map<ItemKey, Long> stock,
        Map<ItemKey, Long> onOrder, RecipeSource source, FluidStore fluids, RecipeRules rules, RecipeChoices choices) {
        return computeRows(
            lines,
            from,
            topUp,
            stock,
            onOrder,
            source,
            fluids,
            rules,
            choices,
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet());
    }

    /** Same with the network's machine-held tools and free circuit types. */
    public static List<Row> computeRows(List<OrderBook.Line> lines, int from, boolean topUp, Map<ItemKey, Long> stock,
        Map<ItemKey, Long> onOrder, RecipeSource source, FluidStore fluids, RecipeRules rules, RecipeChoices choices,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, NetworkTags tags) {
        List<Row> rows = new ArrayList<Row>();
        if (lines == null || from >= lines.size()) {
            return rows;
        }
        // delegate to existing implementation by storing tags? We'll just call a helper.
        return computeRowsImpl(
            lines,
            from,
            topUp,
            stock,
            onOrder,
            source,
            fluids,
            rules,
            choices,
            machineTools,
            freeCircuitTypes,
            tags);
    }

    public static List<Row> computeRows(List<OrderBook.Line> lines, int from, boolean topUp, Map<ItemKey, Long> stock,
        Map<ItemKey, Long> onOrder, RecipeSource source, FluidStore fluids, RecipeRules rules, RecipeChoices choices,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes) {
        return computeRowsImpl(
            lines,
            from,
            topUp,
            stock,
            onOrder,
            source,
            fluids,
            rules,
            choices,
            machineTools,
            freeCircuitTypes,
            null);
    }

    private static List<Row> computeRowsImpl(List<OrderBook.Line> lines, int from, boolean topUp,
        Map<ItemKey, Long> stock, Map<ItemKey, Long> onOrder, RecipeSource source, FluidStore fluids, RecipeRules rules,
        RecipeChoices choices, Set<ItemKey> machineTools, Set<String> freeCircuitTypes, NetworkTags tags) {

        List<Row> rows = new ArrayList<Row>();
        if (lines == null || from >= lines.size()) {
            return rows;
        }
        int end = Math.min(lines.size(), from + OrderBookPayload.MAX_PREVIEW_BATCH);
        Map<ItemKey, Long> safeStock = stock == null ? Collections.<ItemKey, Long>emptyMap() : stock;
        Map<ItemKey, Long> safeOnOrder = onOrder == null ? Collections.<ItemKey, Long>emptyMap() : onOrder;
        RecipeSource safeSource = source == null ? RecipeSource.empty() : source;
        FluidStore safeFluids = fluids == null ? FluidStore.empty() : fluids;
        RecipeRules safeRules = rules == null ? RecipeRules.EMPTY : rules;
        RecipeChoices safeChoices = choices == null ? RecipeChoices.NONE : choices;
        for (int index = from; index < end; index++) {
            OrderBook.Line line = lines.get(index);
            if (line == null || line.key() == null) {
                continue;
            }
            ItemKey key = line.key();
            long have = valueOf(safeStock, key);
            long coming = valueOf(safeOnOrder, key);
            long amount = line.amount();
            long toOrder = topUp ? Math.max(0L, amount - have - coming) : amount;
            if (toOrder <= 0L) {
                rows.add(new Row(index, STATE_STOCKED, have, coming, 0L, 0, Collections.<ItemKey, Long>emptyMap()));
                continue;
            }
            try {
                if (safeSource.recipesFor(key)
                    .isEmpty()) {
                    rows.add(
                        new Row(
                            index,
                            STATE_NORECIPE,
                            have,
                            coming,
                            toOrder,
                            0,
                            Collections.<ItemKey, Long>emptyMap()));
                    continue;
                }
                int amountInt = (int) Math.min(OrderBook.MAX_AMOUNT, toOrder);
                CraftPlan plan = OrderPlanning.planCraft(
                    key.toStack(1),
                    amountInt,
                    safeStock,
                    safeSource,
                    safeFluids,
                    FluidOption.AUTO,
                    safeStock,
                    machineTools == null ? Collections.<ItemKey>emptySet() : machineTools,
                    freeCircuitTypes == null ? Collections.<String>emptySet() : freeCircuitTypes,
                    safeChoices,
                    PlanEnvironment.DEFAULT,
                    safeRules,
                    tags,
                    null);
                if (plan.isPossible()) {
                    int steps = plan.getSteps()
                        .size();
                    if (steps > MAX_STEPS_PREVIEW) {
                        rows.add(
                            new Row(
                                index,
                                STATE_SLOW,
                                have,
                                coming,
                                toOrder,
                                steps,
                                Collections.<ItemKey, Long>emptyMap()));
                    } else {
                        rows.add(
                            new Row(
                                index,
                                STATE_CRAFT,
                                have,
                                coming,
                                toOrder,
                                steps,
                                Collections.<ItemKey, Long>emptyMap()));
                    }
                } else if (plan.isLimitReached()) {
                    rows.add(
                        new Row(index, STATE_SLOW, have, coming, toOrder, 0, Collections.<ItemKey, Long>emptyMap()));
                } else {
                    Map<ItemKey, Long> missing = new LinkedHashMap<ItemKey, Long>();
                    for (Map.Entry<ItemKey, Long> entry : plan.getMissingItems()
                        .entrySet()) {
                        if (missing.size() >= MAX_MISSING_PER_ROW) {
                            break;
                        }
                        if (entry.getKey() != null && entry.getValue() != null
                            && entry.getValue()
                                .longValue() > 0L) {
                            missing.put(entry.getKey(), entry.getValue());
                        }
                    }
                    rows.add(new Row(index, STATE_MISSING, have, coming, toOrder, 0, missing));
                }
            } catch (Throwable failure) {
                if (SccPort.LOG != null) {
                    SccPort.LOG.warn("Order list preview row failed for " + key, failure);
                }
                rows.add(
                    new Row(index, STATE_MISSING, have, coming, toOrder, 0, Collections.<ItemKey, Long>emptyMap()));
            }
        }
        return rows;
    }

    private static long valueOf(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    /** Handles one preview request on the server thread. */
    public static void request(final EntityPlayerMP player, final World world, final int x, final int y, final int z,
        final NetworkView view, final TileEntityCalculatorController controller, NBTTagCompound data) {
        if (player == null || world == null || view == null || controller == null || data == null) {
            return;
        }
        String id = data.getString("id");
        int from = data.getInteger("from");
        int count = data.getInteger("count");
        int nonce = data.getInteger("nonce");
        if (id.isEmpty() || id.length() > OrderBook.MAX_ID_CHARS
            || from < 0
            || count < 1
            || count > OrderBookPayload.MAX_PREVIEW_BATCH) {
            return;
        }
        OrderBook.OrderList list = controller.orderBook()
            .byId(id);
        if (list == null) {
            return;
        }
        List<OrderBook.Line> lines = list.lines();
        int end = Math.min(lines.size(), from + count);
        if (from >= lines.size() || end <= from) {
            sendRows(player, x, y, z, nonce, from, Collections.<Row>emptyList());
            return;
        }
        final List<Slice> slices = new ArrayList<Slice>();
        for (int i = from; i < end; i++) {
            OrderBook.Line line = lines.get(i);
            if (line != null && line.key() != null) {
                slices.add(new Slice(i, line));
            }
        }
        PreviewSnapshot snapshot = snapshot(world, view);
        RecipePreparer preparer = RecipePreparer.current();
        boolean ready = preparer != null && preparer.isReady();
        final RecipeSource source = ready ? snapshot.machines.source(preparer) : RecipeSource.empty();
        final Map<ItemKey, Long> stock = snapshot.stock;
        final Map<ItemKey, Long> onOrder = OrderInFlight.onOrder(world, view);
        final FluidStore fluids = snapshot.fluids;
        final RecipeRules rules = snapshot.rules;
        final NetworkTags tags = snapshot.tags;
        final RecipeChoices choices = OrderChoices.choicesFor(player);
        final boolean topUp = list.topUp();
        final Set<ItemKey> machineTools = snapshot.machines.heldTools();
        final Set<String> freeCircuitTypes = snapshot.machines.selectableCircuitTypes();
        worker().submit(new OrderWorker.Job<List<Row>>() {

            @Override
            public List<Row> run() {
                List<OrderBook.Line> batch = new ArrayList<OrderBook.Line>();
                int min = Integer.MAX_VALUE;
                for (Slice slice : slices) {
                    min = Math.min(min, slice.index);
                }
                if (min == Integer.MAX_VALUE) {
                    return Collections.emptyList();
                }
                // Fill gaps so the shared computeRows indexes match the real list indexes.
                OrderBook.Line empty = null;
                int last = slices.get(slices.size() - 1).index;
                for (int index = min; index <= last; index++) {
                    batch.add(empty);
                }
                for (Slice slice : slices) {
                    batch.set(slice.index - min, slice.line);
                }
                List<Row> computed = computeRows(
                    batch,
                    0,
                    topUp,
                    stock,
                    onOrder,
                    source,
                    fluids,
                    rules,
                    choices,
                    machineTools,
                    freeCircuitTypes,
                    tags);
                List<Row> fixed = new ArrayList<Row>(computed.size());
                for (Row row : computed) {
                    fixed.add(
                        new Row(
                            row.index() + min,
                            row.state(),
                            row.have(),
                            row.onOrder(),
                            row.toOrder(),
                            row.steps(),
                            row.missing()));
                }
                return fixed;
            }
        }, new OrderWorker.Done<List<Row>>() {

            @Override
            public void done(List<Row> result, Throwable error) {
                if (player == null) {
                    return;
                }
                ContainerTerminal container = OrderValidation.openTerminal(player, x, y, z);
                if (container == null) {
                    return;
                }
                if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.ORDER)) {
                    return;
                }
                if (error != null || result == null) {
                    if (error != null) {
                        SccPort.LOG.warn("Order list preview failed", error);
                    }
                    List<Row> failed = new ArrayList<Row>();
                    for (Slice slice : slices) {
                        failed.add(
                            new Row(
                                slice.index,
                                STATE_NORECIPE,
                                0L,
                                0L,
                                slice.line.amount(),
                                0,
                                Collections.<ItemKey, Long>emptyMap()));
                    }
                    sendRows(player, x, y, z, nonce, from, failed);
                    return;
                }
                sendRows(player, x, y, z, nonce, from, result);
            }
        });
    }

    private static PreviewSnapshot snapshot(World world, NetworkView view) {
        long now = world.getTotalWorldTime();
        if (cachedSnapshot != null && cachedWorld == world
            && cachedView == view
            && now >= cachedTick
            && now - cachedTick < SNAPSHOT_TICKS) {
            return cachedSnapshot;
        }
        Map<ItemKey, Long> stock = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(view.list()));
        FluidStore fluids = NetworkFluidStore.snapshot(new NetworkFluids(view));
        NetworkMachines.Info machines = NetworkMachines.scan(world, view);
        RecipeRules rules = ControllerRules.recipeRules(world, view);
        NetworkTags tags = ControllerRules.networkTags(world, view);
        PreviewSnapshot snapshot = new PreviewSnapshot(stock, fluids, machines, rules, tags);
        cachedWorld = world;
        cachedView = view;
        cachedTick = now;
        cachedSnapshot = snapshot;
        return snapshot;
    }

    private static void sendRows(EntityPlayerMP player, int x, int y, int z, int nonce, int from, List<Row> rows) {
        NBTTagCompound preview = new NBTTagCompound();
        preview.setInteger("nonce", nonce);
        preview.setInteger("from", from);
        NBTTagList list = new NBTTagList();
        for (Row row : rows) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("i", row.index());
            tag.setString("state", row.state());
            tag.setLong("have", row.have());
            tag.setLong("onOrder", row.onOrder());
            tag.setLong("toOrder", row.toOrder());
            tag.setInteger("steps", row.steps());
            NBTTagList missing = new NBTTagList();
            for (Map.Entry<ItemKey, Long> entry : row.missing()
                .entrySet()) {
                String encoded = TerminalItemCodec.encodeKey(entry.getKey());
                if (encoded == null || encoded.length() > 256) {
                    continue;
                }
                NBTTagCompound line = new NBTTagCompound();
                line.setString("k", encoded);
                line.setLong(
                    "n",
                    entry.getValue()
                        .longValue());
                missing.appendTag(line);
            }
            tag.setTag("missing", missing);
            list.appendTag(tag);
        }
        preview.setTag("rows", list);
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("preview", preview);
        OrderBookServer.sendEvent(player, x, y, z, event);
    }

    /** Test seam: resets the snapshot cache so changed fixtures are read again. */
    public static void clearSnapshot() {
        cachedWorld = null;
        cachedView = null;
        cachedTick = Long.MIN_VALUE;
        cachedSnapshot = null;
    }
}
