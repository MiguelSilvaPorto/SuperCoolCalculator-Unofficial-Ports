package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** What a server sends to open terminals: in parts, only changes, compared once for all. */
class TerminalFeedTest {

    private static final class Names implements TerminalItemCodec.ItemNameResolver {

        private final Map<String, Item> items = new HashMap<String, Item>();
        private final Map<Item, String> names = new IdentityHashMap<Item, String>();

        Item add(String name) {
            Item item = new Item();
            items.put(name, item);
            names.put(item, name);
            return item;
        }

        @Override
        public String idOf(Item item) {
            return names.get(item);
        }

        @Override
        public Item itemFor(String id) {
            return items.get(id);
        }
    }

    /** One player's window: applies parts exactly as the client does. */
    private static final class Window {

        final TerminalFeed feed;
        final TerminalListState list = new TerminalListState();
        final Names names;
        int packets;
        long bytes;
        int largest;
        boolean gap;

        Window(Names names) {
            this.names = names;
            this.feed = new TerminalFeed(names);
        }

        /** One tick; true when a packet came. */
        boolean tick(StockLog log, boolean deliver) {
            feed.follow(log);
            TerminalFeed.Part part = feed.next(Long.MAX_VALUE, false);
            if (part == null) {
                return false;
            }
            byte[] data = TerminalItemCodec.pack(
                part.encoded()
                    .getData());
            packets++;
            bytes += data.length;
            largest = Math.max(largest, data.length);
            if (!deliver) {
                return true;
            }
            Map<ItemKey, Long> read = TerminalItemCodec.decode(TerminalItemCodec.unpack(data), names, !part.first());
            if (part.first()) {
                list.applyFull(part.version(), read);
            } else if (list.applyDelta(part.baseVersion(), part.version(), read) == TerminalListState.ApplyResult.GAP) {
                gap = true;
            }
            return true;
        }
    }

    private final Names names = new Names();
    private final Item sword = names.add("minecraft:iron_sword");
    private final Item stone = names.add("minecraft:stone");

    /** As a mob trap gives them: own damage and own enchantments. */
    private ItemKey loot(int number) {
        Random random = new Random(number);
        ItemStack stack = new ItemStack(sword, 1, random.nextInt(250));
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList enchantments = new NBTTagList();
        for (int i = 0; i < 1 + random.nextInt(3); i++) {
            NBTTagCompound one = new NBTTagCompound();
            one.setShort("id", (short) random.nextInt(60));
            one.setShort("lvl", (short) (1 + random.nextInt(5)));
            enchantments.appendTag(one);
        }
        tag.setTag("ench", enchantments);
        tag.setInteger("RepairCost", number);
        stack.stackTagCompound = tag;
        return ItemKey.of(stack);
    }

    @Test
    void fiftyThousandKindsComeInSmallPartsAndTheFirstIsUsable() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 50000; i++) {
            stock.put(loot(i), Long.valueOf(1L + i % 3));
        }
        StockLog log = new StockLog();
        log.look(stock, 1L, 0L);
        Window window = new Window(names);
        assertTrue(window.tick(log, true));
        assertTrue(window.list.isSynced());
        int first = window.list.items()
            .size();
        assertTrue(first > 300 && first < 5000, "the first part has " + first);
        // The stock goes on changing while the list is on its way.
        int ticks = 1;
        int added = 50000;
        while (window.tick(log, true) && ticks < 1000) {
            ticks++;
            if (ticks % 5 == 0) {
                stock.put(loot(added++), Long.valueOf(1L));
                stock.remove(loot(ticks));
                stock.put(loot(ticks + 20000), Long.valueOf(9L));
                log.look(stock, 1L + ticks, ticks);
            }
        }
        assertFalse(window.gap);
        assertEquals(stock, window.list.items());
        assertTrue(ticks < 200, "took " + ticks + " ticks");
        assertTrue(window.largest < 100000, "largest packet " + window.largest);
        System.out.println(
            "50,000 kinds: " + ticks
                + " packets, together "
                + window.bytes / 1024
                + " KB, largest "
                + window.largest / 1024
                + " KB, first with "
                + first
                + " kinds");
    }

    @Test
    void tenWindowsCompareOnceAndNothingIsSentWithoutAChange() {
        final int[] walked = new int[1];
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>() {

            private static final long serialVersionUID = 1L;

            @Override
            public java.util.Set<Map.Entry<ItemKey, Long>> entrySet() {
                walked[0]++;
                return super.entrySet();
            }
        };
        for (int i = 0; i < 100; i++) {
            stock.put(loot(i), Long.valueOf(5L));
        }
        StockLog log = new StockLog();
        List<Window> windows = new ArrayList<Window>();
        for (int i = 0; i < 10; i++) {
            windows.add(new Window(names));
        }
        for (long tick = 0; tick < 200; tick++) {
            for (Window window : windows) {
                log.look(stock, 7L, tick);
                window.tick(log, true);
            }
        }
        assertEquals(1, log.comparisons());
        assertEquals(1, walked[0]);
        stock.put(loot(3), Long.valueOf(6L));
        for (Window window : windows) {
            log.look(stock, 8L, 200L);
            assertTrue(window.tick(log, true));
            assertFalse(window.tick(log, true));
        }
        assertEquals(2, log.comparisons());
        for (Window window : windows) {
            assertEquals(2, window.packets);
            assertEquals(stock, window.list.items());
        }
    }

    @Test
    void aMobTrapCostsAFewHundredBytesInASecond() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        StockLog log = new StockLog();
        log.look(stock, 0L, 0L);
        Window window = new Window(names);
        window.tick(log, true);
        window.bytes = 0L;
        int number = 0;
        int seconds = 60;
        for (int half = 1; half <= seconds * 2; half++) {
            for (int i = 0; i < 10; i++) {
                stock.put(loot(number++), Long.valueOf(1L));
            }
            log.look(stock, half, half * 10L);
            window.tick(log, true);
        }
        assertEquals(stock, window.list.items());
        long each = window.bytes / seconds;
        System.out.println("20 new kinds in a second: " + each + " bytes in a second for each window");
        assertTrue(each < 1000L, each + " bytes");
    }

    @Test
    void randomChangesOtherNetworksAndForgottenHistoryAlwaysEndEqual() {
        Random random = new Random(80L);
        List<Map<ItemKey, Long>> stocks = new ArrayList<Map<ItemKey, Long>>();
        List<StockLog> logs = new ArrayList<StockLog>();
        long[] versions = new long[2];
        for (int i = 0; i < 2; i++) {
            stocks.add(new LinkedHashMap<ItemKey, Long>());
            logs.add(new StockLog());
            logs.get(i)
                .look(stocks.get(i), 0L, 0L);
        }
        List<Window> windows = new ArrayList<Window>();
        for (int i = 0; i < 4; i++) {
            windows.add(new Window(names));
        }
        int network = 0;
        for (int step = 1; step < 3000; step++) {
            Map<ItemKey, Long> stock = stocks.get(network);
            int changes = step % 700 == 0 ? StockLog.REMEMBERED / 16 : random.nextInt(4);
            for (int i = 0; i < changes; i++) {
                ItemKey key = loot(random.nextInt(changes > 10 ? 6000 : 60));
                if (random.nextInt(3) == 0) {
                    stock.remove(key);
                } else {
                    stock.put(key, Long.valueOf(random.nextInt(4)));
                }
            }
            logs.get(network)
                .look(stock, ++versions[network], step);
            // Not every window looks in every tick.
            for (int i = 0; i < windows.size(); i++) {
                if (random.nextInt(i + 1) == 0) {
                    windows.get(i)
                        .tick(logs.get(network), true);
                }
            }
            if (random.nextInt(400) == 0) {
                network = 1 - network;
            }
            if (random.nextInt(300) == 0) {
                windows.get(2).feed.restart();
            }
        }
        Map<ItemKey, Long> expected = new LinkedHashMap<ItemKey, Long>(stocks.get(network));
        expected.values()
            .removeIf(count -> count.longValue() <= 0L);
        for (Window window : windows) {
            while (window.tick(logs.get(network), true)) {}
            assertFalse(window.gap);
            assertEquals(expected, window.list.items());
        }
    }

    @Test
    void midLoadChangesNeverEndTheLoadingMark() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        List<ItemKey> initial = new ArrayList<ItemKey>();
        for (int i = 0; i < 2000; i++) {
            ItemKey key = loot(1000 + i);
            initial.add(key);
            stock.put(key, Long.valueOf(1L));
        }
        StockLog log = new StockLog();
        log.look(stock, 1L, 0L);
        TerminalFeed feed = new TerminalFeed(names);
        feed.follow(log);
        TerminalFeed.Part part = feed.next(Long.MAX_VALUE, false);
        assertNotNull(part);
        assertTrue(part.loading());
        Set<ItemKey> received = new HashSet<ItemKey>(
            part.encoded()
                .getIncluded()
                .keySet());
        List<ItemKey> sent = new ArrayList<ItemKey>(
            part.encoded()
                .getIncluded()
                .keySet());
        assertTrue(sent.size() > 0);
        long version = 1L;
        long tick = 0L;
        int parts = 1;
        while (!received.containsAll(initial)) {
            tick++;
            version++;
            ItemKey changed = sent.get((int) (tick % sent.size()));
            stock.put(
                changed,
                Long.valueOf(
                    stock.get(changed)
                        .longValue() + 1L));
            log.look(stock, version, tick);
            feed.follow(log);
            part = feed.next(Long.MAX_VALUE, false);
            assertNotNull(part, "the loading list ended after " + parts + " parts");
            parts++;
            assertTrue(parts < 100, "the loading list did not end");
            assertTrue(part.loading(), "part " + parts + " was marked as a real change");
            received.addAll(
                part.encoded()
                    .getIncluded()
                    .keySet());
            sent.addAll(
                part.encoded()
                    .getIncluded()
                    .keySet());
        }
        assertTrue(parts > 1, "the test needs a loading list of several parts, was " + parts);
    }

    @Test
    void aWindowWhoseNetworkIsReplacedShowsTheNewOne() {
        Map<ItemKey, Long> old = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> now = new LinkedHashMap<ItemKey, Long>();
        old.put(loot(1), Long.valueOf(1L));
        old.put(loot(2), Long.valueOf(2L));
        now.put(loot(2), Long.valueOf(3L));
        StockLog first = new StockLog();
        StockLog second = new StockLog();
        first.look(old, 0L, 0L);
        second.look(now, 0L, 0L);
        // The new one has a longer history, so the old position would exist in it.
        for (int i = 3; i < 9; i++) {
            now.put(loot(i), Long.valueOf(i));
            second.look(now, i, i);
        }
        Window window = new Window(names);
        window.tick(first, true);
        window.tick(second, true);
        assertEquals(now, window.list.items());
    }

    @Test
    void moreChangesThanRememberedAreStillFound() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        ItemKey key = ItemKey.of(new ItemStack(stone, 1, 0));
        ItemKey early = ItemKey.of(new ItemStack(stone, 1, 1));
        stock.put(key, Long.valueOf(1L));
        StockLog log = new StockLog();
        log.look(stock, 0L, 0L);
        Window window = new Window(names);
        window.tick(log, true);
        stock.put(early, Long.valueOf(4L));
        for (int i = 1; i < StockLog.REMEMBERED + 10; i++) {
            stock.put(key, Long.valueOf(1L + i));
            log.look(stock, i, i);
        }
        assertFalse(log.changedSince(0L, new ArrayList<ItemKey>()));
        window.tick(log, true);
        assertEquals(stock, window.list.items());
    }

    @Test
    void anItemThatCannotBeSentIsLeftOutOnceAndTheRestArrives() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ItemKey.of(new ItemStack(new Item(), 1, 0)), Long.valueOf(3L));
        stock.put(ItemKey.of(new ItemStack(stone, 1, 0)), Long.valueOf(3L));
        StockLog log = new StockLog();
        log.look(stock, 0L, 0L);
        TerminalFeed feed = new TerminalFeed(names);
        feed.follow(log);
        TerminalFeed.Part part = feed.next(Long.MAX_VALUE, false);
        assertNotNull(part);
        assertEquals(
            1,
            part.encoded()
                .getFailures()
                .size());
        assertEquals(
            1,
            part.encoded()
                .getIncluded()
                .size());
        feed.follow(log);
        assertNull(feed.next(Long.MAX_VALUE, false));
        assertNotNull(feed.next(Long.MAX_VALUE, true), "news of the window head go out alone");
    }
}
