package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalSyncTest {

    @Test
    void compressedFullListRoundTripsThroughChunks() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item().setMaxStackSize(64));
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 500; i++) {
            ItemStack stack = new ItemStack(item, 1, i);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("label", "a fairly repetitive label " + (i % 5));
            stack.stackTagCompound = tag;
            items.put(ItemKey.of(stack), Long.valueOf(1000L + i));
        }
        byte[] raw = TerminalItemCodec.encode(items, resolver);
        byte[] compressed = TerminalItemCodec.compress(raw);
        assertTrue(compressed.length < raw.length, "compressed list should be smaller");
        List<byte[]> chunks = TerminalItemCodec.split(compressed, 200);
        assertTrue(chunks.size() > 1);
        TerminalListAssembler assembler = new TerminalListAssembler();
        TerminalListAssembler.Complete complete = null;
        for (int i = 0; i < chunks.size(); i++) {
            complete = assembler.accept(1, i, chunks.size(), true, false, chunks.get(i));
        }
        assertNotNull(complete);
        byte[] decompressed = TerminalItemCodec.decompress(complete.getData());
        assertEquals(items, TerminalItemCodec.decode(decompressed, resolver));
    }

    @Test
    void compressRejectsCorruptOrOversizedPayloads() {
        byte[] raw = new byte[10000];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) (i % 7);
        }
        byte[] compressed = TerminalItemCodec.compress(raw);
        assertEquals(10000, TerminalItemCodec.decompress(compressed).length);
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decompress(new byte[] { 1, 2, 3 }));
        assertThrows(
            IllegalArgumentException.class,
            () -> TerminalItemCodec.decompress(TerminalItemCodec.compress(new byte[1000]), 100));
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.compress(null));
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decompress(null));
    }

    @Test
    void oneUnencodableEntryIsSkippedAndReportedOnlyOnce() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item().setMaxStackSize(64));
        ItemStack good = new ItemStack(item, 1, 0);
        ItemStack bad = new ItemStack(item, 1, 5);
        NBTTagCompound huge = new NBTTagCompound();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 70000; i++) {
            builder.append('x');
        }
        huge.setString("huge", builder.toString());
        bad.stackTagCompound = huge;
        ItemKey badKey = ItemKey.of(bad);
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        items.put(ItemKey.of(good), Long.valueOf(12L));
        items.put(badKey, Long.valueOf(99L));
        items.put(ItemKey.of(new ItemStack(item, 1, 2)), Long.valueOf(5L));

        Set<ItemKey> knownBad = new HashSet<ItemKey>();
        TerminalItemCodec.EncodeResult first = TerminalItemCodec.encodeResult(items, resolver, false, knownBad);
        assertEquals(
            1,
            first.getFailures()
                .size());
        assertEquals(
            badKey,
            first.getFailures()
                .get(0)
                .getKey());
        assertEquals(
            2,
            first.getIncluded()
                .size());
        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(first.getData(), resolver);
        assertEquals(2, decoded.size());
        assertFalse(decoded.containsKey(badKey));
        assertEquals(Long.valueOf(12L), decoded.get(ItemKey.of(good)));
        assertTrue(knownBad.contains(badKey));

        TerminalItemCodec.EncodeResult second = TerminalItemCodec.encodeResult(items, resolver, false, knownBad);
        assertTrue(
            second.getFailures()
                .isEmpty());
        assertEquals(
            2,
            second.getIncluded()
                .size());
        assertEquals(decoded, TerminalItemCodec.decode(second.getData(), resolver));
    }

    @Test
    void deltaContainsAdditionsChangesAndRemovals() {
        TestResolver resolver = new TestResolver();
        Item item = resolver.register("test:item", new Item().setMaxStackSize(64));
        ItemKey a = ItemKey.of(new ItemStack(item, 1, 0));
        ItemKey b = ItemKey.of(new ItemStack(item, 1, 1));
        ItemKey c = ItemKey.of(new ItemStack(item, 1, 2));
        Map<ItemKey, Long> changes = new LinkedHashMap<ItemKey, Long>();
        changes.put(a, Long.valueOf(20L));
        changes.put(b, Long.valueOf(0L));
        changes.put(c, Long.valueOf(7L));
        byte[] encoded = TerminalItemCodec.encodeResult(changes, resolver, true, new HashSet<ItemKey>())
            .getData();
        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(encoded, resolver, true);
        assertEquals(changes, decoded);
        assertThrows(IllegalArgumentException.class, () -> TerminalItemCodec.decode(encoded, resolver));
    }

    @Test
    void fiveHundredRandomStepsWithRemovalsAndALostMessageAlwaysMatchTheFullList() {
        TestResolver resolver = new TestResolver();
        Item[] pool = new Item[8];
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int i = 0; i < pool.length; i++) {
            pool[i] = resolver.register("test:item_" + i, new Item().setMaxStackSize(64));
            for (int damage = 0; damage < 4; damage++) {
                ItemStack stack = new ItemStack(pool[i], 1, damage);
                if (damage % 2 == 1) {
                    NBTTagCompound tag = new NBTTagCompound();
                    tag.setInteger("variant", damage);
                    stack.stackTagCompound = tag;
                }
                keys.add(ItemKey.of(stack));
            }
        }
        Random random = new Random(0x173C0FFEEL);
        Map<ItemKey, Long> server = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 24; i++) {
            server.put(keys.get(random.nextInt(keys.size())), Long.valueOf(1L + random.nextInt(5000)));
        }
        TerminalDeltaTracker tracker = new TerminalDeltaTracker();
        TerminalListState client = new TerminalListState();
        TerminalListAssembler assembler = new TerminalListAssembler();

        TerminalDeltaTracker.Update first = tracker.next(server, true);
        assertEquals(TerminalDeltaTracker.Kind.FULL, first.getKind());
        deliverFull(first, resolver, client, assembler);
        assertEquals(positive(server), client.snapshot());

        int removals = 0;
        int additions = 0;
        int deltas = 0;
        int resyncs = 0;
        boolean droppedOne = false;
        for (int step = 0; step < 500; step++) {
            if (!server.isEmpty() && random.nextInt(100) < 36) {
                List<ItemKey> present = new ArrayList<ItemKey>(server.keySet());
                server.remove(present.get(random.nextInt(present.size())));
                removals++;
            } else {
                ItemKey key = keys.get(random.nextInt(keys.size()));
                long count = 1L + random.nextInt(100000);
                if (server.put(key, Long.valueOf(count)) == null) {
                    additions++;
                }
            }
            TerminalDeltaTracker.Update update = tracker.next(server, false);
            if (update.getKind() == TerminalDeltaTracker.Kind.NONE) {
                continue;
            }
            deltas++;
            if (!droppedOne && step >= 40 && update.getKind() == TerminalDeltaTracker.Kind.DELTA) {
                droppedOne = true;
                continue;
            }
            if (update.getKind() == TerminalDeltaTracker.Kind.FULL) {
                deliverFull(update, resolver, client, assembler);
            } else {
                byte[] encoded = TerminalItemCodec
                    .encodeResult(update.getEntries(), resolver, true, new HashSet<ItemKey>())
                    .getData();
                Map<ItemKey, Long> changes = TerminalItemCodec.decode(encoded, resolver, true);
                TerminalListState.ApplyResult result = client
                    .applyDelta(update.getBaseVersion(), update.getVersion(), changes);
                if (result == TerminalListState.ApplyResult.GAP) {
                    resyncs++;
                    TerminalDeltaTracker.Update full = tracker.next(server, true);
                    assertEquals(TerminalDeltaTracker.Kind.FULL, full.getKind());
                    deliverFull(full, resolver, client, assembler);
                }
            }
            assertEquals(positive(server), client.snapshot(), "mismatch at step " + step);
        }
        assertTrue(droppedOne);
        assertTrue(removals > 0);
        assertTrue(additions > 0);
        assertTrue(deltas > 0);
        assertTrue(resyncs >= 1);
        assertEquals(positive(server), client.snapshot());
        assertTrue(client.isSynced());
    }

    private static void deliverFull(TerminalDeltaTracker.Update update, TestResolver resolver, TerminalListState client,
        TerminalListAssembler assembler) {
        byte[] raw = TerminalItemCodec.encodeResult(update.getEntries(), resolver, false, new HashSet<ItemKey>())
            .getData();
        byte[] compressed = TerminalItemCodec.compress(raw);
        List<byte[]> chunks = TerminalItemCodec.split(compressed, 256);
        TerminalListAssembler.Complete complete = null;
        for (int i = 0; i < chunks.size(); i++) {
            complete = assembler.accept(update.getVersion(), i, chunks.size(), true, false, chunks.get(i));
        }
        assertNotNull(complete);
        byte[] joined = TerminalItemCodec.decompress(complete.getData());
        Map<ItemKey, Long> decoded = TerminalItemCodec.decode(joined, resolver);
        client.applyFull(complete.getSequence(), decoded);
    }

    private static Map<ItemKey, Long> positive(Map<ItemKey, Long> source) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
            if (entry.getValue() != null && entry.getValue()
                .longValue() > 0L) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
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
