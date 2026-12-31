package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class OrderBookMessageTest {

    private static OrderBook.OrderList list(String name, long amount) {
        ItemKey key = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        return new OrderBook.OrderList("", name, true, Collections.singletonList(new OrderBook.Line(key, amount)));
    }

    @Test
    void everyRequestOperationRoundTripsAndIsMarkedValid() {
        OrderBookPayload[] messages = { OrderBookPayload.open(1, 64, -3),
            OrderBookPayload.save(1, 64, -3, list("Kit", 16L)), OrderBookPayload.delete(1, 64, -3, "L4"),
            OrderBookPayload.order(1, 64, -3, "L4"), OrderBookPayload.preview(1, 64, -3, "L4", 8, 4, 99),
            OrderBookPayload.clipboard(1, 64, -3, "Checklist", "64 stone"), OrderBookPayload.blueprint(1, 64, -3),
            OrderBookPayload.watch(1, 64, -3, "key", true),
            OrderBookPayload.watchConfig(1, 64, -3, "key", false, 123L, 20),
            OrderBookPayload.stock(
                1,
                64,
                -3,
                17,
                java.util.Arrays.asList("minecraft:stone:0", "minecraft:dirt:0")) };
        for (OrderBookPayload out : messages) {
            assertTrue(out.isValid(), "op " + out.getOp() + " should be valid");
            ByteBuf buf = Unpooled.buffer();
            out.toBytes(buf);
            assertTrue(buf.readableBytes() <= 32765, "packet " + out.getOp() + " is too large");
            OrderBookPayload in = new OrderBookPayload();
            in.fromBytes(buf);
            assertTrue(in.isValid(), "op " + out.getOp() + " did not survive the wire");
            assertEquals(out.getX(), in.getX());
            assertEquals(out.getY(), in.getY());
            assertEquals(out.getZ(), in.getZ());
            assertEquals(out.getOp(), in.getOp());
            assertEquals(
                out.getData()
                    .toString(),
                in.getData()
                    .toString());
        }
    }

    @Test
    void malformedRequestBuffersAndOversizedDataAreRejected() {
        OrderBookPayload empty = new OrderBookPayload();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());

        ByteBuf valid = Unpooled.buffer();
        OrderBookPayload.open(0, 0, 0)
            .toBytes(valid);
        ByteBuf truncated = Unpooled.buffer();
        truncated.writeBytes(valid.copy(), 0, valid.readableBytes() - 1);
        OrderBookPayload cut = new OrderBookPayload();
        cut.fromBytes(truncated);
        assertFalse(cut.isValid());

        ByteBuf trailing = valid.copy();
        trailing.writeByte(7);
        OrderBookPayload extra = new OrderBookPayload();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());

        ByteBuf badOp = Unpooled.buffer();
        badOp.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeByte(OrderBookPayload.OP_COUNT)
            .writeInt(1)
            .writeByte(0);
        OrderBookPayload op = new OrderBookPayload();
        op.fromBytes(badOp);
        assertFalse(op.isValid());

        ByteBuf huge = Unpooled.buffer();
        huge.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeByte(OrderBookPayload.OP_OPEN)
            .writeInt(OrderBookCodec.MAX_DATA_BYTES + 1);
        OrderBookPayload tooBig = new OrderBookPayload();
        tooBig.fromBytes(huge);
        assertFalse(tooBig.isValid());

        // An NBT payload that is not a compound / corrupt compression is rejected.
        ByteBuf corrupt = Unpooled.buffer();
        corrupt.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeByte(OrderBookPayload.OP_OPEN)
            .writeInt(4)
            .writeBytes(new byte[] { 1, 2, 3, 4 });
        OrderBookPayload bad = new OrderBookPayload();
        bad.fromBytes(corrupt);
        assertFalse(bad.isValid());

        // The constructor refuses incompressible data that cannot fit the 1.7.10 custom payload limit.
        NBTTagCompound fat = new NBTTagCompound();
        byte[] random = new byte[50000];
        new java.util.Random(7L).nextBytes(random);
        fat.setByteArray("blob", random);
        OrderBookPayload refused = new OrderBookPayload(0, 0, 0, OrderBookPayload.OP_OPEN, fat);
        assertFalse(refused.isValid(), "oversized payload must not be marked valid");
    }

    @Test
    void syncEventsAndChunksRoundTripAndBoundsAreChecked() {
        NBTTagCompound event = new NBTTagCompound();
        event.setString("select", "L2");
        OrderBookSyncPayload out = OrderBookSyncPayload.event(1, 2, 3, event);
        assertTrue(out.isValid());
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        OrderBookSyncPayload in = new OrderBookSyncPayload();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(OrderBookSyncPayload.KIND_EVENT, in.getKind());
        assertEquals(
            "L2",
            in.getEvent()
                .getString("select"));

        byte[] data = new byte[1000];
        data[17] = 3;
        OrderBookSyncPayload chunk = OrderBookSyncPayload.chunk(1, 2, 3, 55, 1, 3, data);
        assertTrue(chunk.isValid());
        ByteBuf chunkBuf = Unpooled.buffer();
        chunk.toBytes(chunkBuf);
        OrderBookSyncPayload chunkIn = new OrderBookSyncPayload();
        chunkIn.fromBytes(chunkBuf);
        assertTrue(chunkIn.isValid());
        assertEquals(OrderBookSyncPayload.KIND_CHUNK, chunkIn.getKind());
        assertEquals(1, chunkIn.getX());
        assertEquals(2, chunkIn.getY());
        assertEquals(3, chunkIn.getZ());
        assertEquals(55, chunkIn.getTransferId());
        assertEquals(1, chunkIn.getIndex());
        assertEquals(3, chunkIn.getTotal());
        assertEquals(1000, chunkIn.getChunk().length);
        assertEquals((byte) 3, chunkIn.getChunk()[17]);

        assertFalse(
            OrderBookSyncPayload.chunk(0, 0, 0, 1, 3, 3, data)
                .isValid());
        assertFalse(
            OrderBookSyncPayload.chunk(0, 0, 0, 1, 0, 0, data)
                .isValid());
        assertFalse(
            OrderBookSyncPayload.chunk(0, 0, 0, 1, 0, OrderBookSyncPayload.MAX_CHUNKS + 1, data)
                .isValid());
        assertFalse(
            OrderBookSyncPayload.chunk(0, 0, 0, 1, 0, 1, new byte[OrderBookCodec.MAX_CHUNK_BYTES + 1])
                .isValid());

        ByteBuf badKind = Unpooled.buffer();
        badKind.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeByte(9);
        OrderBookSyncPayload kind = new OrderBookSyncPayload();
        kind.fromBytes(badKind);
        assertFalse(kind.isValid());

        ByteBuf trailing = chunkBuf.copy();
        trailing.writeByte(1);
        OrderBookSyncPayload extra = new OrderBookSyncPayload();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());
    }

    @Test
    void stateCodecCarriesListsWatchAndFlagsWithinBounds() {
        OrderBook book = new OrderBook();
        String id = book.put(list("Kit", 32L));
        assertNotNull(id);
        StockWatch watch = new StockWatch();
        ItemKey item = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
        String key = TerminalItemCodec.encodeKey(item);
        watch.watch(key, true, null, 50L, 9L);
        byte[] encoded = OrderBookCodec.encodeState(book, watch, 1200, false, 150L);
        assertTrue(encoded.length > 0 && encoded.length <= OrderBookCodec.MAX_STATE_BYTES);

        NBTTagCompound root = OrderBookCodec.decodeState(encoded);
        assertFalse(root.getBoolean("nocontroller"));
        assertEquals(1200, root.getInteger("tpm"));
        assertEquals(
            1,
            root.getTagList("lists", 10)
                .tagCount());
        assertEquals(
            "Kit",
            OrderBook.OrderList.read(
                root.getTagList("lists", 10)
                    .getCompoundTagAt(0))
                .name());
        NBTTagList watches = root.getTagList("watch", 10);
        assertEquals(1, watches.tagCount());
        assertEquals(
            key,
            watches.getCompoundTagAt(0)
                .getString("k"));
        assertEquals(
            9L,
            watches.getCompoundTagAt(0)
                .getLong("count"));
        assertEquals(
            100L,
            watches.getCompoundTagAt(0)
                .getLong("sinceIn"));

        byte[] noController = OrderBookCodec.encodeState(null, null, 0, true, 0L);
        NBTTagCompound empty = OrderBookCodec.decodeState(noController);
        assertTrue(empty.getBoolean("nocontroller"));
        assertEquals(1, empty.getInteger("tpm"));

        assertThrows(IllegalArgumentException.class, () -> OrderBookCodec.decodeState(new byte[] { 1, 2 }));
        assertThrows(
            IllegalArgumentException.class,
            () -> OrderBookCodec.decodeTag(
                new byte[OrderBookCodec.MAX_EVENT_BYTES + 1],
                OrderBookCodec.MAX_EVENT_BYTES,
                OrderBookCodec.MAX_EVENT_RAW));

        NBTTagCompound tooMany = new NBTTagCompound();
        NBTTagList lists = new NBTTagList();
        for (int i = 0; i < OrderBook.MAX_LISTS + 1; i++) {
            lists.appendTag(new NBTTagCompound());
        }
        tooMany.setTag("lists", lists);
        byte[] bad = OrderBookCodec.encodeTag(tooMany);
        assertThrows(IllegalArgumentException.class, () -> OrderBookCodec.decodeState(bad));
    }

    private static String repeat(char c, int count) {
        StringBuilder out = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            out.append(c);
        }
        return out.toString();
    }
}
