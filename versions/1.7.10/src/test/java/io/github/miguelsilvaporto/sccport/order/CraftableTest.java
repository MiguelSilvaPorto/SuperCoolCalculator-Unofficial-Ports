package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class CraftableTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    @Test
    void plainAndNbtOutputsAreHandledSeparately() {
        Item plain = resolver.item();
        Item tagged = resolver.item();
        Set<ItemKey> outputs = new LinkedHashSet<ItemKey>();
        outputs.add(ItemKey.of(OrderTestSupport.stack(plain, 1, 0)));
        outputs.add(ItemKey.of(OrderTestSupport.stack(plain, 1, 5)));
        outputs.add(ItemKey.of(OrderTestSupport.tagged(tagged, 1, 2, "potion", "strong")));
        CraftableIndex index = CraftableIndex.from(outputs, resolver);

        assertEquals(2, index.plainSize());
        assertEquals(1, index.taggedSize());
        assertTrue(index.isCraftable(ItemKey.of(OrderTestSupport.stack(plain, 1, 0)), resolver));
        assertTrue(index.isCraftable(ItemKey.of(OrderTestSupport.stack(plain, 1, 5)), resolver));
        assertFalse(index.isCraftable(ItemKey.of(OrderTestSupport.stack(plain, 1, 1)), resolver));

        // NBT stacks are never folded into a plain item+damage output.
        assertFalse(index.isCraftable(ItemKey.of(OrderTestSupport.tagged(plain, 1, 0, "foo", "bar")), resolver));
        ItemKey exactTagged = ItemKey.of(OrderTestSupport.tagged(tagged, 1, 2, "potion", "strong"));
        assertTrue(index.isCraftable(exactTagged, resolver));
        assertFalse(index.isCraftable(ItemKey.of(OrderTestSupport.tagged(tagged, 1, 2, "potion", "weak")), resolver));
        // A plain stack of an item whose only recipe output has NBT is not craftable.
        assertFalse(index.isCraftable(ItemKey.of(OrderTestSupport.stack(tagged, 1, 2)), resolver));

        List<ItemKey> keys = index.keys(resolver);
        assertEquals(3, keys.size());
        assertTrue(keys.contains(ItemKey.of(OrderTestSupport.stack(plain, 1, 5))));
        assertTrue(keys.contains(exactTagged));
    }

    @Test
    void codecRoundTripsPlainAndNbtEntries() {
        Item plain = resolver.item();
        Item tagged = resolver.item();
        Set<ItemKey> outputs = new LinkedHashSet<ItemKey>();
        outputs.add(ItemKey.of(OrderTestSupport.stack(plain, 1, 0)));
        outputs.add(ItemKey.of(OrderTestSupport.stack(plain, 1, 2)));
        ItemKey nbt = ItemKey.of(OrderTestSupport.tagged(tagged, 1, 1, "k", "v"));
        outputs.add(nbt);
        CraftableIndex index = CraftableIndex.from(outputs, resolver);
        byte[] encoded = CraftableCodec.encode(index, resolver);
        CraftableIndex decoded = CraftableCodec.decode(encoded, resolver);
        assertEquals(2, decoded.plainSize());
        assertEquals(1, decoded.taggedSize());
        assertTrue(decoded.isCraftable(ItemKey.of(OrderTestSupport.stack(plain, 1, 2)), resolver));
        assertTrue(decoded.isCraftable(nbt, resolver));
        assertFalse(decoded.isCraftable(ItemKey.of(OrderTestSupport.tagged(tagged, 1, 1, "k", "other")), resolver));
        assertEquals(CraftableCodec.versionOf(encoded), CraftableCodec.versionOf(encoded));
        assertTrue(CraftableCodec.versionOf(encoded) != 0);
        assertEquals(
            0,
            CraftableIndex.empty()
                .size());
    }

    @Test
    void malformedCraftableDataIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> CraftableCodec.decode(null, resolver));
        assertThrows(IllegalArgumentException.class, () -> CraftableCodec.decode(new byte[0], resolver));
        byte[] valid = CraftableCodec.encode(CraftableIndex.empty(), resolver);
        byte[] broken = new byte[valid.length - 1];
        System.arraycopy(valid, 0, broken, 0, broken.length);
        assertThrows(IllegalArgumentException.class, () -> CraftableCodec.decode(broken, resolver));
    }

    @Test
    void fortyThousandEntriesStayCompactAndRoundTrip() {
        Item[] items = new Item[100];
        for (int i = 0; i < items.length; i++) {
            items[i] = resolver.item();
        }
        Set<ItemKey> outputs = new LinkedHashSet<ItemKey>();
        for (Item item : items) {
            for (int damage = 0; damage < 400; damage++) {
                outputs.add(ItemKey.of(OrderTestSupport.stack(item, 1, damage)));
            }
        }
        assertEquals(40000, outputs.size());
        // Realistic extra NBT entries are rare; add a few to measure the tagged part too.
        Item taggedItem = resolver.item();
        for (int i = 0; i < 20; i++) {
            outputs.add(ItemKey.of(OrderTestSupport.tagged(taggedItem, 1, i, "id", "tag" + i)));
        }
        CraftableIndex index = CraftableIndex.from(outputs, resolver);
        long started = System.nanoTime();
        byte[] encoded = CraftableCodec.encode(index, resolver);
        long encodeNanos = System.nanoTime() - started;
        long decodeStart = System.nanoTime();
        CraftableIndex decoded = CraftableCodec.decode(encoded, resolver);
        long decodeNanos = System.nanoTime() - decodeStart;
        System.out.println(
            "[order-craftable] 40020 entries: compressed=" + encoded.length
                + " bytes, encode="
                + (encodeNanos / 1000000L)
                + " ms, decode="
                + (decodeNanos / 1000000L)
                + " ms");
        assertEquals(40000, decoded.plainSize());
        assertEquals(20, decoded.taggedSize());
        assertTrue(decoded.isCraftable(ItemKey.of(OrderTestSupport.stack(items[99], 1, 399)), resolver));
        assertTrue(decoded.isCraftable(ItemKey.of(OrderTestSupport.tagged(taggedItem, 1, 7, "id", "tag7")), resolver));
        assertTrue(encoded.length < 30000, "set must fit typical small packet budgets");
    }

    @Test
    void chunkMessageAndAssemblerCollectOutOfOrderChunks() {
        byte[] data = new byte[OrderCraftableMessage.MAX_CHUNK_BYTES + 10];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) i;
        }
        ByteBuf buf = Unpooled.buffer();
        OrderCraftableMessage out = new OrderCraftableMessage(9, 1, 2, new byte[] { 4, 5 });
        out.toBytes(buf);
        OrderCraftableMessage in = new OrderCraftableMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(9, in.getVersion());
        assertEquals(1, in.getChunkIndex());
        assertEquals(2, in.getChunkCount());
        assertArrayEquals(new byte[] { 4, 5 }, in.getData());

        assertFalse(new OrderCraftableMessage(1, 2, 2, new byte[1]).isValid());
        assertFalse(new OrderCraftableMessage(1, 0, 0, new byte[1]).isValid());
        assertFalse(new OrderCraftableMessage(1, 0, 1, new byte[OrderCraftableMessage.MAX_CHUNK_BYTES + 1]).isValid());

        CraftableAssembler assembler = new CraftableAssembler();
        assertNull(assembler.accept(9, 0, 2, new byte[] { 1, 2 }));
        assertNull(assembler.accept(9, 0, 2, new byte[] { 1, 2 }), "duplicate chunk ignored");
        byte[] joined = assembler.accept(9, 1, 2, new byte[] { 3, 4 });
        assertArrayEquals(new byte[] { 1, 2, 3, 4 }, joined);
        assertNull(assembler.accept(9, 1, 2, new byte[] { 3, 4 }), "completed version ignored");
        assertNull(assembler.accept(10, 1, 2, new byte[] { 6 }));
        assertArrayEquals(new byte[] { 5, 6 }, assembler.accept(10, 0, 2, new byte[] { 5 }));
        assertNull(assembler.accept(11, 0, 2, new byte[OrderCraftableMessage.MAX_CHUNK_BYTES + 1]));
    }

    @Test
    void assemblerReassemblesManyOutOfOrderChunks() {
        byte[] payload = new byte[OrderCraftableMessage.MAX_CHUNK_BYTES * 3 + 17];
        long state = 123456789L;
        for (int i = 0; i < payload.length; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            payload[i] = (byte) (state >>> 56);
        }
        int count = (payload.length + OrderCraftableMessage.MAX_CHUNK_BYTES - 1)
            / OrderCraftableMessage.MAX_CHUNK_BYTES;
        CraftableAssembler assembler = new CraftableAssembler();
        byte[] complete = null;
        for (int i = count - 1; i >= 0; i--) {
            int offset = i * OrderCraftableMessage.MAX_CHUNK_BYTES;
            int length = Math.min(OrderCraftableMessage.MAX_CHUNK_BYTES, payload.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(payload, offset, chunk, 0, length);
            fullChunkMessageRoundTrip(chunk, i, count);
            complete = assembler.accept(77, i, count, chunk);
        }
        assertArrayEquals(payload, complete);
    }

    private static void fullChunkMessageRoundTrip(byte[] chunk, int index, int count) {
        ByteBuf buf = Unpooled.buffer();
        new OrderCraftableMessage(77, index, count, chunk).toBytes(buf);
        OrderCraftableMessage decoded = new OrderCraftableMessage();
        decoded.fromBytes(buf);
        assertTrue(decoded.isValid());
        assertEquals(index, decoded.getChunkIndex());
        assertEquals(count, decoded.getChunkCount());
        assertEquals(chunk.length, decoded.getData().length);
    }
}
