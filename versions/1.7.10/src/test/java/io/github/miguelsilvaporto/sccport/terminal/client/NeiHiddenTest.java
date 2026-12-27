package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import codechicken.nei.ItemList;
import codechicken.nei.NEIClientConfig;
import codechicken.nei.api.ItemInfo;
import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.order.client.OrderTerminalList;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPins;

class NeiHiddenTest {

    @BeforeEach
    void resetNei() {
        ItemInfo.reset();
        ItemList.reset();
        NEIClientConfig.reset();
        NeiHidden.setAvailableForTesting(null);
    }

    @AfterEach
    void cleanNei() {
        ItemInfo.reset();
        ItemList.reset();
        NEIClientConfig.reset();
        NeiHidden.setAvailableForTesting(null);
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static Map<ItemKey, Long> zeroCount(ItemKey... keys) {
        Map<ItemKey, Long> entries = new LinkedHashMap<ItemKey, Long>();
        for (ItemKey key : keys) {
            entries.put(key, Long.valueOf(0L));
        }
        return entries;
    }

    private static Map<ItemKey, Long> stock(ItemKey key, long count) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key, Long.valueOf(count));
        return stock;
    }

    @Test
    void fakeNeiHidesOnlyUnstoredEntriesAndCachesEveryAnswer() {
        NeiHidden.setAvailableForTesting(Boolean.TRUE);
        Item hiddenItem = new Item();
        Item visibleItem = new Item();
        Item storedHiddenItem = new Item();
        ItemKey hidden = key(hiddenItem, 0);
        ItemKey visible = key(visibleItem, 0);
        ItemKey storedHidden = key(storedHiddenItem, 0);
        ItemInfo.hiddenItems.add(new ItemStack(hiddenItem, 1, 0));
        ItemInfo.hiddenItems.add(new ItemStack(storedHiddenItem, 1, 0));
        Map<ItemKey, Long> stock = stock(storedHidden, 9L);

        // Both craftable modes (show all and "only with ingredients") go through the same merge/filter.
        Map<ItemKey, Long> merged = OrderTerminalList.merge(stock, Arrays.asList(hidden, visible, storedHidden), true);
        Map<ItemKey, Long> filtered = NeiHidden.filterEntries(merged);
        assertEquals(2, filtered.size());
        assertFalse(filtered.containsKey(hidden));
        assertTrue(filtered.containsKey(visible));
        assertTrue(filtered.containsKey(storedHidden), "a stored item stays visible even when NEI hides it");
        assertEquals(2, ItemInfo.calls.get(), "only the two unstored entries are asked, each once");

        NeiHidden.filterEntries(OrderTerminalList.merge(stock, Arrays.asList(hidden, visible, storedHidden), true));
        NeiHidden.filterEntries(OrderTerminalList.merge(stock, Arrays.asList(hidden, visible), true));
        assertEquals(2, ItemInfo.calls.get(), "repeated list rebuilds in one NEI state ask nothing again");
        assertTrue(
            !NeiHidden.filterEntries(OrderTerminalList.merge(stock, new ArrayList<ItemKey>(), false))
                .containsKey(hidden));

        List<OrderRecentLine> recent = NeiHidden.filterRecent(
            Arrays.asList(
                new OrderRecentLine(hidden, 4L),
                new OrderRecentLine(visible, 2L),
                new OrderRecentLine(storedHidden, 7L)),
            stock);
        assertEquals(2, recent.size());
        assertEquals(
            visible,
            recent.get(0)
                .getKey());
        assertEquals(
            storedHidden,
            recent.get(1)
                .getKey());
        assertEquals(2, ItemInfo.calls.get(), "the recent row reuses the cached answers");

        List<ItemKey> pins = NeiHidden.filterPins(Arrays.asList(hidden, visible, storedHidden), stock);
        assertEquals(Arrays.asList(visible, storedHidden), pins);
        assertEquals(2, ItemInfo.calls.get(), "pins reuse the cached answers");
    }

    @Test
    void pinRowHidesUnstoredHiddenPinsBeforeTakingTheLastColumns() {
        NeiHidden.setAvailableForTesting(Boolean.TRUE);
        Item hiddenItem = new Item();
        Item visibleA = new Item();
        Item visibleB = new Item();
        Item storedHiddenItem = new Item();
        ItemKey hidden = key(hiddenItem, 0);
        ItemKey a = key(visibleA, 0);
        ItemKey b = key(visibleB, 0);
        ItemKey storedHidden = key(storedHiddenItem, 0);
        ItemInfo.hiddenItems.add(new ItemStack(hiddenItem, 1, 0));
        ItemInfo.hiddenItems.add(new ItemStack(storedHiddenItem, 1, 0));
        Codec codec = new Codec();
        TerminalPins pins = new TerminalPins(codec);
        pins.toggle(a);
        pins.toggle(b);
        pins.toggle(hidden);
        pins.toggle(storedHidden);
        TerminalPinRow row = new TerminalPinRow();
        row.update(pins, 3, stock(storedHidden, 3L));
        assertEquals(3, row.size());
        assertEquals(a, row.keyAt(0), "visible pins fill the columns after the hidden pin is left out");
        assertEquals(b, row.keyAt(1));
        assertEquals(storedHidden, row.keyAt(2), "a stored hidden pin stays visible");
        // The hidden pin must not be drawn or clickable in any column.
        for (int i = 0; i < row.size(); i++) {
            assertFalse(hidden.equals(row.keyAt(i)));
        }
    }

    @Test
    void asksAgainWhenNeiFinishesOrReloadsItsItemList() {
        NeiHidden.setAvailableForTesting(Boolean.TRUE);
        Item item = new Item();
        ItemKey key = key(item, 0);
        ItemInfo.hiddenItems.add(new ItemStack(item, 1, 0));
        assertTrue(NeiHidden.isHidden(key));
        assertEquals(1, ItemInfo.calls.get());
        assertTrue(NeiHidden.isHidden(key));
        assertEquals(1, ItemInfo.calls.get());

        ItemInfo.inverted = true;
        assertTrue(NeiHidden.isHidden(key), "the answer stays cached until the NEI state changes");
        assertEquals(1, ItemInfo.calls.get());
        ItemList.loadFinished = true;
        assertFalse(NeiHidden.isHidden(key), "finishing the NEI item list asks again");
        assertEquals(2, ItemInfo.calls.get());

        ItemInfo.inverted = false;
        assertFalse(NeiHidden.isHidden(key));
        assertEquals(2, ItemInfo.calls.get());
        ItemList.items = new ArrayList<ItemStack>();
        assertTrue(NeiHidden.isHidden(key), "a replaced NEI item list asks again");
        assertEquals(3, ItemInfo.calls.get());
    }

    @Test
    void asksAgainWhenNeiSettingsChange(@TempDir Path directory) throws IOException {
        NeiHidden.setAvailableForTesting(Boolean.TRUE);
        Item item = new Item();
        ItemKey key = key(item, 0);
        ItemInfo.hiddenItems.add(new ItemStack(item, 1, 0));
        assertTrue(NeiHidden.isHidden(key));
        assertEquals(1, ItemInfo.calls.get());

        Path clientConfig = directory.resolve("client.cfg");
        Files.write(clientConfig, "a".getBytes(StandardCharsets.UTF_8));
        NEIClientConfig.global.config.file = clientConfig.toFile();
        ItemInfo.inverted = true;
        assertFalse(NeiHidden.isHidden(key), "a changed NEI client config asks again");
        assertEquals(2, ItemInfo.calls.get());

        ItemInfo.inverted = false;
        Files.write(clientConfig, "a longer config value".getBytes(StandardCharsets.UTF_8));
        assertTrue(NeiHidden.isHidden(key), "every settings save resets the cache");
        assertEquals(3, ItemInfo.calls.get());

        NEIClientConfig.configDir = directory.toFile();
        Path hiddenConfig = directory.resolve("hiddenitems.cfg");
        Files.write(hiddenConfig, "item line".getBytes(StandardCharsets.UTF_8));
        ItemInfo.inverted = true;
        assertFalse(NeiHidden.isHidden(key), "hiddenitems.cfg changes also reset the cache");
        assertEquals(4, ItemInfo.calls.get());
    }

    @Test
    void missingNeiLeavesEverythingVisibleAndNeverTouchesItsClass() {
        Item item = new Item();
        ItemKey key = key(item, 0);
        ItemInfo.hiddenItems.add(new ItemStack(item, 1, 0));

        NeiHidden.setAvailableForTesting(null);
        assertTrue(
            NeiHidden.filterEntries(zeroCount(key))
                .containsKey(key));
        assertEquals(0, ItemInfo.calls.get(), "without NEI loaded the fake ItemInfo is not used");

        NeiHidden.setAvailableForTesting(Boolean.FALSE);
        assertTrue(
            NeiHidden.filterEntries(zeroCount(key))
                .containsKey(key));
        assertEquals(0, ItemInfo.calls.get());
    }

    @Test
    void missingNeiClassLeavesEverythingVisible() throws Exception {
        URL mainLocation = NeiHidden.class.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        try (BlockingLoader loader = new BlockingLoader(mainLocation)) {
            Class<?> bridge = loader.loadClass(NeiHidden.class.getName());
            Method setAvailable = bridge.getDeclaredMethod("setAvailableForTesting", Boolean.class);
            setAvailable.setAccessible(true);
            setAvailable.invoke(null, Boolean.TRUE);
            Class<?> keyType = loader.loadClass(ItemKey.class.getName());
            Object key = keyType.getMethod("of", ItemStack.class)
                .invoke(null, new ItemStack(new Item(), 1));
            Method isHidden = bridge.getMethod("isHidden", keyType);
            assertEquals(Boolean.FALSE, isHidden.invoke(null, key));
            assertTrue(loader.blocked.contains("codechicken.nei.api.ItemInfo"));
        }
    }

    @Test
    void errorFromNeiLeavesNothingOutAndCanRecoverAfterANewState() {
        NeiHidden.setAvailableForTesting(Boolean.TRUE);
        Item first = new Item();
        Item second = new Item();
        ItemKey firstKey = key(first, 0);
        ItemKey secondKey = key(second, 0);
        ItemInfo.hiddenItems.add(new ItemStack(first, 1, 0));
        ItemInfo.hiddenItems.add(new ItemStack(second, 1, 0));
        ItemInfo.failing = true;
        Map<ItemKey, Long> entries = zeroCount(firstKey, secondKey);
        Map<ItemKey, Long> filtered = NeiHidden.filterEntries(entries);
        assertEquals(2, filtered.size(), "an error in NEI must not leave any item out");
        assertEquals(1, ItemInfo.calls.get(), "a broken NEI state is not asked for every item");

        ItemInfo.failing = false;
        ItemList.loadFinished = true;
        Map<ItemKey, Long> recovered = NeiHidden.filterEntries(entries);
        assertEquals(0, recovered.size());
        assertEquals(3, ItemInfo.calls.get(), "a new NEI state tries again");
    }

    private static final class Codec implements TerminalPins.KeyCodec {

        private final List<ItemKey> keys = new ArrayList<ItemKey>();
        private final Map<ItemKey, String> encoded = new HashMap<ItemKey, String>();

        @Override
        public String encode(ItemKey key) {
            String value = encoded.get(key);
            if (value == null) {
                value = "k" + keys.size();
                keys.add(key);
                encoded.put(key, value);
            }
            return value;
        }

        @Override
        public ItemKey decode(String value) {
            if (value == null || !value.startsWith("k")) {
                return null;
            }
            try {
                int index = Integer.parseInt(value.substring(1));
                return index >= 0 && index < keys.size() ? keys.get(index) : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
    }

    private static final class BlockingLoader extends URLClassLoader {

        private final Set<String> blocked = new HashSet<String>();

        private BlockingLoader(URL mainLocation) {
            super(new URL[] { mainLocation }, NeiHiddenTest.class.getClassLoader());
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("codechicken.nei.")) {
                blocked.add(name);
                throw new ClassNotFoundException(name);
            }
            if (name.startsWith("io.github.miguelsilvaporto.sccport.")) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = findClass(name);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
            return super.loadClass(name, resolve);
        }
    }
}
