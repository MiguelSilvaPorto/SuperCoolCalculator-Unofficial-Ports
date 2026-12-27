package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalPinsTest {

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

    private static final class TestCodec implements TerminalPins.KeyCodec {

        private final TestResolver resolver;

        private TestCodec(TestResolver resolver) {
            this.resolver = resolver;
        }

        @Override
        public String encode(ItemKey key) {
            return TerminalItemCodec.encodeKey(key, resolver);
        }

        @Override
        public ItemKey decode(String encoded) {
            return TerminalItemCodec.decodeKey(encoded, resolver);
        }
    }

    @Test
    void pinsKeepInsertionOrderShowTheLastColumnsAndDropTheOldestBeyond18() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item());
        TestCodec codec = new TestCodec(resolver);
        TerminalPins pins = new TerminalPins(codec);
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int damage = 0; damage < 20; damage++) {
            keys.add(ItemKey.of(new ItemStack(item, 1, damage)));
        }
        for (int i = 0; i < keys.size(); i++) {
            assertTrue(pins.toggle(keys.get(i)), "pinning item " + i);
        }
        assertEquals(
            TerminalPins.MAX,
            pins.getEncoded()
                .size());
        assertFalse(pins.contains(keys.get(0)));
        assertFalse(pins.contains(keys.get(1)));
        assertTrue(pins.contains(keys.get(2)));
        assertTrue(pins.contains(keys.get(19)));
        assertEquals(keys.subList(11, 20), pins.view(9), "the row shows the last columns in stored order");
        assertEquals(keys.subList(17, 20), pins.view(3));
        assertEquals(keys.subList(19, 20), pins.view(0), "at least one column is shown");
        assertEquals(keys.subList(2, 20), pins.decoded());

        assertFalse(pins.toggle(keys.get(5)), "toggling a pinned item unpins it");
        assertFalse(pins.contains(keys.get(5)));
        assertTrue(pins.toggle(keys.get(5)), "unpinned item pins at the end");
        assertEquals(
            keys.get(5),
            pins.view(1)
                .get(0));
    }

    @Test
    void setEncodedDropsDoublesKeepsOrderLimitsTo18AndSkipsBrokenEntries() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item());
        TestCodec codec = new TestCodec(resolver);
        List<String> raw = new ArrayList<String>();
        raw.add(null);
        raw.add("  ");
        for (int damage = 0; damage < 20; damage++) {
            raw.add(TerminalItemCodec.encodeKey(ItemKey.of(new ItemStack(item, 1, damage)), resolver));
        }
        raw.add(raw.get(3));
        raw.add("not-a-valid-key");
        TerminalPins pins = new TerminalPins(codec);
        pins.setEncoded(raw);
        assertEquals(
            18,
            pins.getEncoded()
                .size());
        assertEquals(
            18,
            pins.decoded()
                .size(),
            "invalid keys are skipped and the list is capped at 18");
        for (int damage = 0; damage < 18; damage++) {
            assertTrue(pins.contains(ItemKey.of(new ItemStack(item, 1, damage))));
        }
        assertFalse(pins.contains(ItemKey.of(new ItemStack(item, 1, 18))));
        assertFalse(pins.remove(null));
        assertTrue(pins.remove(ItemKey.of(new ItemStack(item, 1, 0))));
        assertFalse(pins.remove(ItemKey.of(new ItemStack(item, 1, 0))));
    }

    @Test
    void keyCodecRoundTripsDamageAndNbtAndRejectsBadInput() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item());
        ItemStack stack = new ItemStack(item, 1, 7);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("name", "a name with a comma, and unicode \u00e7");
        stack.stackTagCompound = tag;
        ItemKey key = ItemKey.of(stack);
        String encoded = TerminalItemCodec.encodeKey(key, resolver);
        assertNotNull(encoded);
        assertFalse(encoded.contains(","));
        assertEquals(key, TerminalItemCodec.decodeKey(encoded, resolver));
        assertEquals(key, new TestCodec(resolver).decode(encoded));

        ItemStack damaged = new ItemStack(item, 1, 8);
        damaged.stackTagCompound = (NBTTagCompound) tag.copy();
        assertFalse(key.equals(ItemKey.of(damaged)));
        assertNull(TerminalItemCodec.decodeKey("%%%not-base64%%%", resolver));
        assertNull(TerminalItemCodec.decodeKey("", resolver));
        assertNull(TerminalItemCodec.decodeKey(null, resolver));
        assertNull(TerminalItemCodec.decodeKey("aGVsbG8", resolver));
        assertNull(TerminalItemCodec.encodeKey(null, resolver));
        assertNull(TerminalItemCodec.encodeKey(key, null));

        TestResolver other = new TestResolver();
        other.register("test:other", new Item());
        assertNull(TerminalItemCodec.decodeKey(encoded, other));
    }

}
