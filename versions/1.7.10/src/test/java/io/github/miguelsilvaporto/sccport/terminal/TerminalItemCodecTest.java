package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalItemCodecTest {

    @Test
    void roundTripsItemsWithDamageNbtAndLongCounts() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item().setMaxStackSize(64));

        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        items.put(ItemKey.of(new ItemStack(item, 1, 0)), Long.valueOf(5L));
        items.put(ItemKey.of(new ItemStack(item, 1, 3)), Long.valueOf(70L));
        ItemStack tagged = new ItemStack(item, 1, 2);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("name", "special");
        NBTTagCompound nested = new NBTTagCompound();
        nested.setInteger("level", 7);
        tag.setTag("nested", nested);
        tagged.stackTagCompound = tag;
        items.put(ItemKey.of(tagged), Long.valueOf(123456789012L));

        byte[] encoded = TerminalItemCodec.encode(items, resolver);
        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(encoded, resolver);

        assertEquals(items, decoded);
        assertEquals(3, decoded.size());

        ItemStack decodedTagged = null;
        for (ItemKey key : decoded.keySet()) {
            if (key.getDamage() == 2) {
                decodedTagged = key.toStack(1);
            }
        }
        assertNotNull(decodedTagged);
        assertNotNull(decodedTagged.stackTagCompound);
        assertEquals("special", decodedTagged.stackTagCompound.getString("name"));
        assertEquals(
            7,
            decodedTagged.stackTagCompound.getCompoundTag("nested")
                .getInteger("level"));
        assertEquals(Long.valueOf(123456789012L), decoded.get(ItemKey.of(decodedTagged)));
    }

    @Test
    void emptyListRoundTrips() {
        TestResolver resolver = new TestResolver();
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        byte[] encoded = TerminalItemCodec.encode(items, resolver);
        List<byte[]> chunks = TerminalItemCodec.split(encoded, TerminalItemCodec.MAX_CHUNK_BYTES);
        assertEquals(1, chunks.size());
        assertEquals(encoded.length, chunks.get(0).length);
        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(TerminalItemCodec.join(chunks), resolver);
        assertTrue(decoded.isEmpty());
    }

    @Test
    void splitsAndJoins5000DifferentItemsWithNbt() {
        TestResolver resolver = new TestResolver();
        Item[] pool = new Item[10];
        for (int i = 0; i < pool.length; i++) {
            pool[i] = resolver.register("test:item_" + i, new Item().setMaxStackSize(64));
        }
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 5000; i++) {
            Item item = pool[i % pool.length];
            int damage = i / pool.length;
            ItemStack stack = new ItemStack(item, 1, damage);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("id", i);
            tag.setString("label", "stack-" + i);
            NBTTagCompound nested = new NBTTagCompound();
            nested.setLong("value", i * 7919L);
            tag.setTag("nested", nested);
            stack.stackTagCompound = tag;
            items.put(ItemKey.of(stack), Long.valueOf(1L + i * 1234567L));
        }
        assertEquals(5000, items.size());

        byte[] encoded = TerminalItemCodec.encode(items, resolver);
        assertTrue(encoded.length > TerminalItemCodec.MAX_CHUNK_BYTES);

        List<byte[]> chunks = TerminalItemCodec.split(encoded, TerminalItemCodec.MAX_CHUNK_BYTES);
        assertTrue(chunks.size() > 1);
        for (byte[] chunk : chunks) {
            assertTrue(chunk.length > 0);
            assertTrue(chunk.length <= TerminalItemCodec.MAX_CHUNK_BYTES);
        }
        byte[] joined = TerminalItemCodec.join(chunks);
        assertArrayEquals(encoded, joined);

        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(joined, resolver);
        assertEquals(5000, decoded.size());
        assertEquals(items, decoded);

        int verified = 0;
        for (Map.Entry<ItemKey, Long> entry : decoded.entrySet()) {
            ItemStack stack = entry.getKey()
                .toStack(1);
            int id = stack.stackTagCompound.getInteger("id");
            assertEquals(
                id * 7919L,
                stack.stackTagCompound.getCompoundTag("nested")
                    .getLong("value"));
            assertEquals(Long.valueOf(1L + id * 1234567L), entry.getValue());
            verified++;
        }
        assertEquals(5000, verified);
    }

    @Test
    void splitHonoursCustomChunkSize() {
        byte[] data = new byte[100];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) i;
        }
        List<byte[]> chunks = TerminalItemCodec.split(data, 30);
        assertEquals(4, chunks.size());
        assertEquals(30, chunks.get(0).length);
        assertEquals(30, chunks.get(1).length);
        assertEquals(30, chunks.get(2).length);
        assertEquals(10, chunks.get(3).length);
        assertArrayEquals(data, TerminalItemCodec.join(chunks));
        assertEquals(
            1,
            TerminalItemCodec.split(new byte[0], 30)
                .size());
        assertEquals(
            0,
            TerminalItemCodec.split(new byte[0], 30)
                .get(0).length);
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.split(data, 0));
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.split(null, 10));
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.join(null));
    }

    @Test
    void decodeRejectsCorruptData() {
        TestResolver resolver = new TestResolver();
        resolver.register("test:item", new Item());
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decode(new byte[0], resolver));
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decode("not a list".getBytes(), resolver));
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        items.put(ItemKey.of(new ItemStack(resolver.register("test:other", new Item()), 1)), Long.valueOf(3L));
        byte[] encoded = TerminalItemCodec.encode(items, resolver);
        byte[] truncated = new byte[encoded.length - 2];
        System.arraycopy(encoded, 0, truncated, 0, truncated.length);
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decode(truncated, resolver));
        byte[] trailing = new byte[encoded.length + 1];
        System.arraycopy(encoded, 0, trailing, 0, encoded.length);
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decode(trailing, resolver));
        byte[] badCount = encoded.clone();
        badCount[7] = (byte) 0xFF;
        badCount[6] = (byte) 0xFF;
        badCount[5] = (byte) 0xFF;
        badCount[4] = (byte) 0xFF;
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decode(badCount, resolver));
    }

    @Test
    void decodeSkipsItemsMissingFromResolver() {
        TestResolver encoder = new TestResolver();
        TestResolver decoder = new TestResolver();
        Item itemA = encoder.register("test:a", new Item());
        Item itemB = encoder.register("test:b", new Item());
        decoder.register("test:a", itemA);
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        items.put(ItemKey.of(new ItemStack(itemA, 1)), Long.valueOf(4L));
        items.put(ItemKey.of(new ItemStack(itemB, 1)), Long.valueOf(8L));
        byte[] encoded = TerminalItemCodec.encode(items, encoder);
        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(encoded, decoder);
        assertEquals(1, decoded.size());
        assertEquals(Long.valueOf(4L), decoded.get(ItemKey.of(new ItemStack(itemA, 1))));
    }

    @Test
    void assemblerJoinsChunksInAnyOrderAndIgnoresStaleOrDuplicateChunks() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item());
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 20; i++) {
            ItemStack stack = new ItemStack(item, 1, i);
            stack.stackTagCompound = new NBTTagCompound();
            stack.stackTagCompound.setInteger("i", i);
            items.put(ItemKey.of(stack), Long.valueOf(i + 1L));
        }
        byte[] encoded = TerminalItemCodec.encode(items, resolver);
        List<byte[]> chunks = TerminalItemCodec.split(encoded, 64);
        assertTrue(chunks.size() > 2);
        TerminalListAssembler assembler = new TerminalListAssembler();
        List<byte[]> reversed = new ArrayList<byte[]>(chunks);
        java.util.Collections.reverse(reversed);
        TerminalListAssembler.Complete complete = null;
        for (int i = 0; i < reversed.size(); i++) {
            int index = chunks.size() - 1 - i;
            TerminalListAssembler.Complete result = assembler
                .accept(7, index, chunks.size(), true, false, reversed.get(i));
            if (i < reversed.size() - 1) {
                assertNull(result);
            } else {
                assertNotNull(result);
                complete = result;
            }
            assertNull(assembler.accept(7, index, chunks.size(), true, false, reversed.get(i)));
        }
        assertNotNull(complete);
        assertEquals(7, complete.getSequence());
        assertTrue(complete.hasNetwork());
        assertFalse(complete.isLimitReached());
        assertArrayEquals(encoded, complete.getData());
    }

    @Test
    void assemblerCompletesOnceAndStartsANewSequence() {
        TerminalListAssembler assembler = new TerminalListAssembler();
        assertNull(assembler.accept(1, 0, 2, true, false, new byte[] { 1, 2 }));
        assertNull(assembler.accept(1, 0, 2, true, false, new byte[] { 1, 2 }));
        TerminalListAssembler.Complete complete = assembler.accept(1, 1, 2, true, false, new byte[] { 3, 4 });
        assertNotNull(complete);
        assertEquals(1, complete.getSequence());
        assertTrue(complete.hasNetwork());
        assertFalse(complete.isLimitReached());
        assertArrayEquals(new byte[] { 1, 2, 3, 4 }, complete.getData());
        assertNull(assembler.accept(1, 1, 2, true, false, new byte[] { 3, 4 }));

        TerminalListAssembler.Complete second = assembler.accept(2, 0, 1, false, true, new byte[0]);
        assertNotNull(second);
        assertEquals(2, second.getSequence());
        assertFalse(second.hasNetwork());
        assertTrue(second.isLimitReached());
        assertEquals(0, second.getData().length);
        assertNull(assembler.accept(2, 0, 1, false, true, new byte[0]));
    }

    @Test
    void assemblerRejectsInconsistentChunks() {
        TerminalListAssembler assembler = new TerminalListAssembler();
        assertNull(assembler.accept(1, 0, 2, true, false, new byte[] { 1 }));
        assertNull(assembler.accept(1, 1, 3, true, false, new byte[] { 2 }));
        assertNull(assembler.accept(1, 1, 2, false, false, new byte[] { 2 }));
        assertNull(assembler.accept(1, 1, 2, true, true, new byte[] { 2 }));
        assertNull(assembler.accept(1, 2, 2, true, false, new byte[] { 2 }));
        assertNull(assembler.accept(1, -1, 2, true, false, new byte[] { 2 }));
        assertNull(assembler.accept(1, 1, 0, true, false, new byte[] { 2 }));
        assertNull(assembler.accept(1, 1, 2, true, false, null));
        TerminalListAssembler.Complete complete = assembler.accept(1, 1, 2, true, false, new byte[] { 2 });
        assertNotNull(complete);
        assertArrayEquals(new byte[] { 1, 2 }, complete.getData());
    }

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
}
