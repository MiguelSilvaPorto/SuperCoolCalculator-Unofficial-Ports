package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

class StockWatchTest {

    private static final UUID WATCHER = UUID.fromString("90000000-0000-0000-0000-000000000001");

    private static String encoded(ItemKey key) {
        String value = TerminalItemCodec.encodeKey(key);
        assertNotNull(value);
        return value;
    }

    private static Map<ItemKey, Long> stock(ItemKey key, long count) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        map.put(key, Long.valueOf(count));
        return map;
    }

    private static boolean hasKey(IChatComponent component, String key) {
        if (component == null) {
            return false;
        }
        if (component instanceof ChatComponentTranslation
            && key.equals(((ChatComponentTranslation) component).getKey())) {
            return true;
        }
        for (Object sibling : component.getSiblings()) {
            if (sibling instanceof IChatComponent && hasKey((IChatComponent) sibling, key)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void watchEnforcesLimitValidationAndUpdatesWatcher() {
        StockWatch watch = new StockWatch();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        String key = encoded(item);
        assertNull(watch.watch(key, true, WATCHER, 0L, 0L));
        assertEquals(
            1,
            watch.entries()
                .size());
        assertNull(watch.watch(key, true, UUID.randomUUID(), 0L, 0L));
        assertEquals(
            1,
            watch.entries()
                .size(),
            "watching an item again keeps one entry");
        assertEquals("scc.msg.watch.bad", watch.watch("bad-key", true, WATCHER, 0L, 0L));
        assertNull(watch.watch("bad-key", false, WATCHER, 0L, 0L));

        for (int i = 1; i < StockWatch.MAX; i++) {
            ItemKey other = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
            assertNull(watch.watch(encoded(other), true, WATCHER, 0L, 0L));
        }
        assertEquals(
            StockWatch.MAX,
            watch.entries()
                .size());
        ItemKey extra = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        assertEquals("scc.msg.watch.full", watch.watch(encoded(extra), true, WATCHER, 0L, 0L));
        assertNull(watch.watch(key, false, WATCHER, 0L, 0L));
        assertEquals(
            StockWatch.MAX - 1,
            watch.entries()
                .size());
    }

    @Test
    void configureClampsAndResetsTheLowFlag() {
        StockWatch watch = new StockWatch();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        String key = encoded(item);
        assertFalse(watch.configure(key, true, 100L, 10, WATCHER));
        watch.watch(key, true, WATCHER, 0L, 0L);
        assertTrue(watch.configure(key, false, -5L, 9999, UUID.randomUUID()));
        StockWatch.Entry entry = watch.byKey(key);
        assertFalse(entry.alarm());
        assertEquals(0L, entry.threshold());
        assertEquals(1440, entry.stallMinutes());

        watch.configure(key, true, 5000000000L, 0, WATCHER);
        assertEquals(1000000000L, entry.threshold());
        assertEquals(1, entry.stallMinutes());
        watch.configure(key, true, 0L, 10, WATCHER);
        assertEquals(0L, entry.threshold());
    }

    @Test
    void tickSamplesCountsInflowAndHistoryWithoutBlockingBetweenChecks() {
        FakeWorld world = FakeWorld.create();
        StockWatch watch = new StockWatch();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        String key = encoded(item);
        assertFalse(watch.tick(world, Collections.<ItemKey, Long>emptyMap()), "empty watch has no work");
        watch.watch(key, true, WATCHER, 0L, 0L);

        world.time = 100L;
        assertTrue(watch.tick(world, stock(item, 5L)), "the first tick reads the starting stock");
        StockWatch.Entry entry = watch.byKey(key);
        assertEquals(5L, entry.lastCount());
        assertEquals(5L, entry.pendingInflow());
        assertTrue(entry.flowing());
        assertEquals(100L, entry.lastInflow());

        world.time = 150L;
        assertFalse(watch.tick(world, stock(item, 8L)), "the 100 tick check step throttles reads");
        assertEquals(5L, entry.lastCount());

        world.time = 200L;
        assertTrue(watch.tick(world, stock(item, 8L)));
        assertEquals(8L, entry.lastCount());
        assertEquals(8L, entry.pendingInflow());

        world.time = StockWatch.TICKS_PER_MINUTE;
        assertTrue(watch.tick(world, stock(item, 8L)));
        assertEquals(8L, entry.lastCount());
        assertEquals(8L, entry.fine()[StockWatch.FINE - 1]);
        assertEquals(8L, entry.inflow()[StockWatch.FINE - 1]);
        assertEquals(0L, entry.pendingInflow());
        assertEquals(0L, entry.fine()[StockWatch.FINE - 2], "the watch start sample stays one minute back");

        for (long minute = 2L; minute <= 14L; minute++) {
            world.time = minute * StockWatch.TICKS_PER_MINUTE;
            assertTrue(watch.tick(world, stock(item, 8L)), "minute " + minute);
        }
        assertEquals(8L, entry.coarse()[StockWatch.COARSE - 1], "one coarse point every 15 minutes");
    }

    @Test
    void restartsSendStopResumeAndLowMessagesOnlyWhileArmed() {
        FakeWorld world = FakeWorld.create();
        FakePlayer player = FakePlayer.create(world, "Watcher", WATCHER.toString(), false);
        world.players.put(WATCHER, player);
        StockWatch watch = new StockWatch();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        String key = encoded(item);
        watch.watch(key, true, WATCHER, 0L, 0L);
        watch.configure(key, true, 0L, 5, WATCHER);

        world.time = 100L;
        watch.tick(world, stock(item, 10L));
        assertTrue(
            watch.byKey(key)
                .flowing());
        assertTrue(
            watch.byKey(key)
                .watcher() != null);

        world.time = 100L + 5L * StockWatch.TICKS_PER_MINUTE;
        assertTrue(watch.tick(world, stock(item, 10L)));
        assertTrue(
            watch.byKey(key)
                .stalled());
        assertFalse(
            watch.byKey(key)
                .flowing());
        assertTrue(player.sent.size() >= 1);
        assertTrue(hasKey(player.sent.get(0), "scc.msg.watch.stopped"), "no stop message");
        assertTrue(hasKey(player.sent.get(0), "scc.msg.watch.prefix"), "missing watch prefix");

        int before = player.sent.size();
        world.time += 200L;
        watch.tick(world, stock(item, 10L));
        assertEquals(before, player.sent.size(), "a stopped farm is reported once");

        world.time += 100L;
        watch.tick(world, stock(item, 20L));
        assertFalse(
            watch.byKey(key)
                .stalled());
        assertTrue(
            watch.byKey(key)
                .flowing());
        assertEquals(before + 1, player.sent.size());
        assertTrue(hasKey(player.sent.get(before), "scc.msg.watch.resumed"));

        // Low threshold: 20 < 100.
        watch.configure(key, true, 100L, 5, WATCHER);
        int low = player.sent.size();
        world.time += 200L;
        watch.tick(world, stock(item, 20L));
        assertTrue(
            watch.byKey(key)
                .low());
        assertEquals(low + 1, player.sent.size());
        assertTrue(hasKey(player.sent.get(low), "scc.msg.watch.low"));
        world.time += 200L;
        watch.tick(world, stock(item, 20L));
        assertEquals(low + 1, player.sent.size(), "low is reported once");
        world.time += 200L;
        watch.tick(world, stock(item, 120L));
        assertFalse(
            watch.byKey(key)
                .low());

        // Alarm off: stop and low do not send, the histories still run.
        watch.configure(key, false, 100L, 5, WATCHER);
        int silent = player.sent.size();
        world.time = 50000L;
        watch.tick(world, stock(item, 130L));
        world.time += 5L * StockWatch.TICKS_PER_MINUTE;
        watch.tick(world, stock(item, 1L));
        assertEquals(silent, player.sent.size());
    }

    @Test
    void saveLoadAndClientShapeKeepValuesAndUnknownHistory() {
        StockWatch watch = new StockWatch();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 2));
        String key = encoded(item);
        watch.watch(key, true, WATCHER, 100L, 7L);
        watch.configure(key, false, 1234L, 30, WATCHER);
        NBTTagCompound tag = new NBTTagCompound();
        watch.save(tag);
        assertTrue(tag.hasKey("stockwatch"));
        NBTTagList client = watch.writeForClient(500L);
        assertEquals(1, client.tagCount());
        NBTTagCompound clientEntry = client.getCompoundTagAt(0);
        assertEquals(key, clientEntry.getString("k"));
        assertEquals(7L, clientEntry.getLong("count"));
        assertEquals(400L, clientEntry.getLong("sinceIn"));
        assertEquals(1234L, clientEntry.getLong("min"));
        assertEquals(30, clientEntry.getInteger("stall"));
        assertFalse(clientEntry.getBoolean("alarm"));

        StockWatch loaded = new StockWatch();
        loaded.load(tag);
        StockWatch.Entry entry = loaded.byKey(key);
        assertNotNull(entry);
        assertEquals(7L, entry.lastCount());
        assertEquals(100L, entry.lastInflow());
        assertEquals(1234L, entry.threshold());
        assertEquals(30, entry.stallMinutes());
        assertEquals(
            Collections.singletonList(WATCHER)
                .get(0),
            entry.watcher());
        assertEquals(StockWatch.UNKNOWN, entry.fine()[StockWatch.FINE - 2]);

        loaded.load(new NBTTagCompound());
        assertTrue(loaded.isEmpty(), "a tag without stockwatch clears the entries");

        NBTTagCompound corrupt = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        NBTTagCompound bad = new NBTTagCompound();
        bad.setString("k", "");
        list.appendTag(bad);
        NBTTagCompound good = new NBTTagCompound();
        good.setString("k", key);
        list.appendTag(good);
        corrupt.setTag("stockwatch", list);
        StockWatch bounded = new StockWatch();
        bounded.load(corrupt);
        assertEquals(
            1,
            bounded.entries()
                .size());
        assertEquals(
            10,
            bounded.entries()
                .get(0)
                .stallMinutes(),
            "old entries keep the original default stall");
    }

    @Test
    void controllerPersistsAndCopiesTheWatchWithSettings() {
        TileEntityCalculatorController source = new TileEntityCalculatorController();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        String key = encoded(item);
        source.stockWatch()
            .watch(key, true, WATCHER, 0L, 3L);
        source.stockWatch()
            .configure(key, true, 50L, 20, WATCHER);

        NBTTagCompound saved = new NBTTagCompound();
        source.writeToNBT(saved);
        TileEntityCalculatorController reloaded = new TileEntityCalculatorController();
        reloaded.readFromNBT(saved);
        assertNotNull(
            reloaded.stockWatch()
                .byKey(key));
        assertEquals(
            20,
            reloaded.stockWatch()
                .byKey(key)
                .stallMinutes());

        NBTTagCompound settings = source.captureSettings();
        assertTrue(settings.hasKey("stockwatch"));
        TileEntityCalculatorController target = new TileEntityCalculatorController();
        target.applySettings(settings);
        assertNotNull(
            target.stockWatch()
                .byKey(key));
        assertEquals(
            50L,
            target.stockWatch()
                .byKey(key)
                .threshold());
        target.applySettings(new NBTTagCompound());
        assertTrue(
            target.stockWatch()
                .isEmpty());
    }

    @Test
    void entriesAreAddedAtMost32DuringLoadAndWatcherCanBeMissing() {
        StockWatch watch = new StockWatch();
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int i = 0; i < StockWatch.MAX + 5; i++) {
            ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
            keys.add(item);
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("k", encoded(item));
            entry.setString("who", "not-a-uuid");
            entry.setLong("min", -10L);
            entry.setInteger("stall", -1);
            list.appendTag(entry);
        }
        tag.setTag("stockwatch", list);
        watch.load(tag);
        assertEquals(
            StockWatch.MAX,
            watch.entries()
                .size());
        StockWatch.Entry first = watch.entries()
            .get(0);
        assertNull(first.watcher());
        assertEquals(0L, first.threshold());
        assertEquals(1, first.stallMinutes());
        assertEquals(keys.get(0), first.stack());
    }

    @Test
    void nameHelperUsesTheItemAndFormatsNumbers() {
        assertEquals("1,234", StockWatch.num(1234L));
        assertEquals("0", StockWatch.num(0L));
    }
}
