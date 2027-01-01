package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPins;

class TerminalPinRowTest {

    private static final class TestResolver implements TerminalItemCodec.ItemNameResolver {

        private final Map<Item, String> names = new IdentityHashMap<Item, String>();
        private final Map<String, Item> items = new HashMap<String, Item>();

        Item register(String name, Item item) {
            names.put(item, name);
            items.put(name, item);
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

    @Test
    void rowShowsTheLastColumnsAndHitTestsOnlyRealPinnedSlots() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item());
        TerminalPins.KeyCodec codec = new TerminalPins.KeyCodec() {

            @Override
            public String encode(ItemKey key) {
                return TerminalItemCodec.encodeKey(key, resolver);
            }

            @Override
            public ItemKey decode(String encoded) {
                return TerminalItemCodec.decodeKey(encoded, resolver);
            }
        };
        TerminalPins pins = new TerminalPins(codec);
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int damage = 0; damage < 5; damage++) {
            keys.add(ItemKey.of(new ItemStack(item, 1, damage)));
            pins.toggle(keys.get(damage));
        }
        TerminalPinRow row = new TerminalPinRow();
        row.update(pins, 3);
        assertEquals(3, row.size());
        assertEquals(3, row.columns());
        assertEquals(keys.get(2), row.keyAt(0));
        assertEquals(keys.get(4), row.keyAt(2));
        assertEquals(null, row.keyAt(3));
        assertEquals(keys.get(4), ItemKey.of(row.iconAt(2)));
        assertTrue(row.indexAt(50, 40, 50, 40) == 0);
        assertTrue(row.indexAt(68, 40, 50, 40) == 1);
        assertTrue(row.indexAt(86, 40, 50, 40) == 2);
        assertEquals(-1, row.indexAt(104, 40, 50, 40), "no slot beyond the pinned entries");
        assertEquals(-1, row.indexAt(49, 40, 50, 40));
        assertEquals(-1, row.indexAt(50, 58, 50, 40));

        row.update(new TerminalPins(codec), 9);
        assertTrue(row.isEmpty());
        assertEquals(-1, row.indexAt(50, 40, 50, 40));
    }

    @Test
    void pinnedCountIsShownForZeroAndMultipleStacks() {
        assertEquals("0", TerminalPinRow.countText(0L));
        assertEquals("", TerminalPinRow.countText(1L));
        assertEquals("2", TerminalPinRow.countText(2L));
        assertEquals("1K", TerminalPinRow.countText(1500L));
    }

    @Test
    void anOrderRisesIntoTheRowStaysAMinuteAndGoes() {
        TestResolver resolver = new TestResolver();
        ItemKey key = ItemKey.of(new ItemStack(resolver.register("test:item", new Item())));
        String code = TerminalItemCodec.encodeKey(key, resolver);
        TerminalPinRow row = new TerminalPinRow(resolver);
        assertTrue(row.orders("job|" + code + "|5|1|2|crafting|x|0|0|0\nstep|" + code + "|1|4|1|table", 1000L));
        row.update(null, 9);
        assertEquals(1, row.size());
        assertTrue(
            row.keys()
                .contains(key));
        assertEquals(5L, row.ordered(0));
        assertFalse(row.orders("job|" + code + "|5|1|2|crafting|x|0|0|0\nstep|" + code + "|1|4|1|table", 1100L));
        assertTrue(row.orders("end|" + code + "|5|1|done", 2000L));
        row.update(null, 9);
        assertEquals(1, row.size(), "finished, still there to take or to order again");
        assertFalse(row.orders("end|" + code + "|5|1|done", 61999L));
        assertTrue(row.orders("end|" + code + "|5|1|done", 62000L));
        row.update(null, 9);
        assertEquals(0, row.size());
        assertTrue(row.orders("q|" + code + "|7", 63000L));
        row.dismiss(key);
        row.update(null, 9);
        assertEquals(0, row.size(), "thrown out by hand");
        assertTrue(row.orders("job|" + code + "|7|1|1|crafting|x|0|0|0", 64000L));
        row.update(null, 9);
        assertEquals(0, row.size(), "and it stays out while it runs");
        row.orders("", 65000L);
        assertTrue(row.orders("job|" + code + "|7|1|1|crafting|x|0|0|0\nend|" + code + "|5|1|done", 66000L));
        row.update(null, 9);
        assertEquals(1, row.size(), "ordered again while the first order is still in the report");
    }
}
