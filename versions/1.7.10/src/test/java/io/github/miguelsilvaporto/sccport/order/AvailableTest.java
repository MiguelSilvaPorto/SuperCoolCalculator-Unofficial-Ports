package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class AvailableTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private ItemKey plain(Item item, int damage) {
        return ItemKey.of(OrderTestSupport.stack(item, 1, damage));
    }

    private ItemKey tagged(Item item, String value) {
        return ItemKey.of(OrderTestSupport.tagged(item, 1, 0, "k", value));
    }

    @Test
    void codecRoundTripsFullAndDeltaPayloads() {
        Item a = resolver.item();
        Item b = resolver.item();
        Set<ItemKey> full = new LinkedHashSet<ItemKey>(
            Arrays.asList(plain(a, 0), plain(a, 7), tagged(b, "one"), tagged(b, "two")));
        AvailableCodec.Payload fullPayload = new AvailableCodec.Payload(
            true,
            5,
            0,
            Collections.<ItemKey>emptySet(),
            full);
        byte[] encoded = AvailableCodec.encode(fullPayload, resolver);
        AvailableCodec.Payload decoded = AvailableCodec.decode(encoded, resolver);
        assertTrue(decoded.isFull());
        assertEquals(5, decoded.getVersion());
        assertEquals(0, decoded.getBaseVersion());
        assertTrue(
            decoded.getRemoved()
                .isEmpty());
        assertEquals(full, decoded.getAdded());

        Set<ItemKey> removed = new LinkedHashSet<ItemKey>(Arrays.asList(plain(a, 0), tagged(b, "one")));
        Set<ItemKey> added = new LinkedHashSet<ItemKey>(Arrays.asList(plain(b, 3), tagged(a, "new")));
        AvailableCodec.Payload deltaPayload = new AvailableCodec.Payload(false, 6, 5, removed, added);
        AvailableCodec.Payload delta = AvailableCodec.decode(AvailableCodec.encode(deltaPayload, resolver), resolver);
        assertFalse(delta.isFull());
        assertEquals(6, delta.getVersion());
        assertEquals(5, delta.getBaseVersion());
        assertEquals(removed, delta.getRemoved());
        assertEquals(added, delta.getAdded());

        assertThrows(IllegalArgumentException.class, () -> AvailableCodec.decode(new byte[] { 1, 2, 3 }, resolver));
        assertThrows(IllegalArgumentException.class, () -> AvailableCodec.decode(encoded, null));
        assertThrows(IllegalArgumentException.class, () -> AvailableCodec.encode(fullPayload, null));
        byte[] truncated = Arrays.copyOf(encoded, encoded.length - 1);
        assertThrows(IllegalArgumentException.class, () -> AvailableCodec.decode(truncated, resolver));
    }

    @Test
    void messageChunkAndRequestRoundTripAndValidation() {
        byte[] data = new byte[OrderAvailableMessage.MAX_CHUNK_BYTES + 1];
        ByteBuf buf = Unpooled.buffer();
        OrderAvailableMessage out = new OrderAvailableMessage(10, -64, 300, 42, 1, 3, new byte[] { 7, 8, 9 });
        out.toBytes(buf);
        OrderAvailableMessage in = new OrderAvailableMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(10, in.getX());
        assertEquals(-64, in.getY());
        assertEquals(300, in.getZ());
        assertEquals(42, in.getVersion());
        assertEquals(1, in.getChunkIndex());
        assertEquals(3, in.getChunkCount());
        assertArrayEquals(new byte[] { 7, 8, 9 }, in.getData());

        assertFalse(new OrderAvailableMessage(0, 0, 0, 1, 3, 3, new byte[1]).isValid());
        assertFalse(new OrderAvailableMessage(0, 0, 0, 1, 0, 0, new byte[1]).isValid());
        assertFalse(new OrderAvailableMessage(0, 0, 0, 1, 0, 1, data).isValid());
        OrderAvailableMessage broken = new OrderAvailableMessage();
        broken.fromBytes(Unpooled.wrappedBuffer(new byte[] { 1, 2 }));
        assertFalse(broken.isValid());

        ByteBuf requestBuf = Unpooled.buffer();
        new OrderAvailableRequestMessage(1, 2, 3).toBytes(requestBuf);
        OrderAvailableRequestMessage request = new OrderAvailableRequestMessage();
        request.fromBytes(requestBuf);
        assertTrue(request.isValid());
        assertEquals(1, request.getX());
        assertEquals(2, request.getY());
        assertEquals(3, request.getZ());
        assertEquals(0, requestBuf.readableBytes());
        OrderAvailableRequestMessage badRequest = new OrderAvailableRequestMessage();
        badRequest.fromBytes(Unpooled.wrappedBuffer(new byte[] { 1 }));
        assertFalse(badRequest.isValid());
    }

    @Test
    void deliverySendsFullThenOnlyChangesAndOneChunkPerTick() {
        Item a = resolver.item();
        Item b = resolver.item();
        Item c = resolver.item();
        ItemKey keyA = plain(a, 0);
        ItemKey keyB = plain(b, 1);
        ItemKey keyC = plain(c, 2);
        AvailableDelivery delivery = new AvailableDelivery(4, 5, 6, resolver);
        Set<ItemKey> first = new LinkedHashSet<ItemKey>(Arrays.asList(keyA, keyB));
        assertTrue(delivery.offer(first));
        AvailableDelivery.Outgoing outgoing = delivery.tick();
        assertNotNull(outgoing);
        assertEquals(4, outgoing.getX());
        assertEquals(5, outgoing.getY());
        assertEquals(6, outgoing.getZ());
        assertEquals(0, outgoing.getChunkIndex());
        assertNull(delivery.tick());
        assertFalse(delivery.offer(first), "same set sends nothing");
        assertNull(delivery.tick());

        AvailableCodec.Payload full = AvailableCodec.decode(outgoing.getData(), resolver);
        assertTrue(full.isFull());
        assertEquals(first, full.getAdded());
        assertTrue(delivery.hasDelivered());

        Set<ItemKey> second = new LinkedHashSet<ItemKey>(Arrays.asList(keyB, keyC));
        assertTrue(delivery.offer(second));
        AvailableDelivery.Outgoing deltaOut = delivery.tick();
        assertNotNull(deltaOut);
        AvailableCodec.Payload delta = AvailableCodec.decode(deltaOut.getData(), resolver);
        assertFalse(delta.isFull());
        assertEquals(full.getVersion(), delta.getBaseVersion());
        assertEquals(Collections.singleton(keyA), delta.getRemoved());
        assertEquals(Collections.singleton(keyC), delta.getAdded());
        assertTrue(
            delta.getAdded()
                .size()
                + delta.getRemoved()
                    .size()
                == 2);

        delivery.requestFull();
        assertTrue(delivery.offer(second));
        AvailableDelivery.Outgoing fullAgain = delivery.tick();
        assertNotNull(fullAgain);
        AvailableCodec.Payload replaced = AvailableCodec.decode(fullAgain.getData(), resolver);
        assertTrue(replaced.isFull());
        assertEquals(second, replaced.getAdded());
    }

    @Test
    void availabilityPassWaitsAboutASecondBetweenSchedules() {
        long start = 5_000_000_000L;
        assertTrue(AvailableServer.due(Long.MIN_VALUE, start));
        assertFalse(AvailableServer.due(start, start + 999_000_000L));
        assertFalse(AvailableServer.due(start, start + 500_000_000L));
        assertTrue(AvailableServer.due(start, start + AvailableServer.MIN_INTERVAL_NANOS));
        assertTrue(AvailableServer.due(start, start - 1L));
    }

    @Test
    void pendingTransferIsReplacedAndSplitChunksArriveOnePerTick() {
        Item item = resolver.item();
        LinkedHashSet<ItemKey> many = new LinkedHashSet<ItemKey>();
        for (int i = 0; i < 1200; i++) {
            many.add(ItemKey.of(OrderTestSupport.tagged(item, 1, 0, "payload", "unique-" + i + "-" + (i * 7919))));
        }
        AvailableDelivery whole = new AvailableDelivery(0, 0, 0, resolver);
        assertTrue(whole.offer(many));
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        int expectedIndex = 0;
        int chunkCount = 0;
        AvailableDelivery.Outgoing chunk;
        while ((chunk = whole.tick()) != null) {
            assertEquals(expectedIndex++, chunk.getChunkIndex());
            chunkCount = chunk.getChunkCount();
            joined.write(chunk.getData(), 0, chunk.getData().length);
        }
        assertTrue(chunkCount > 1, "large payload is split into chunks");
        assertEquals(chunkCount, expectedIndex, "one chunk per tick until complete");
        assertTrue(whole.hasDelivered());
        assertFalse(whole.hasPending());
        AvailableCodec.Payload full = AvailableCodec.decode(joined.toByteArray(), resolver);
        assertTrue(full.isFull());
        assertEquals(many, full.getAdded());
        assertFalse(whole.offer(many), "completed set sends nothing again");

        AvailableDelivery delivery = new AvailableDelivery(0, 0, 0, resolver);
        assertTrue(delivery.offer(many));
        AvailableDelivery.Outgoing firstChunk = delivery.tick();
        assertNotNull(firstChunk);
        assertTrue(delivery.hasPending());
        ItemKey singleKey = ItemKey.of(OrderTestSupport.stack(item, 1, 0));
        assertTrue(delivery.offer(Collections.singleton(singleKey)), "new target replaces pending transfer");
        AvailableDelivery.Outgoing replacement = delivery.tick();
        assertNotNull(replacement);
        assertEquals(0, replacement.getChunkIndex(), "new version starts from its first chunk");
        assertTrue(replacement.getVersion() != firstChunk.getVersion());
        AvailableCodec.Payload payload = AvailableCodec.decode(replacement.getData(), resolver);
        assertTrue(payload.isFull(), "nothing was completed before the replacement");
        assertEquals(Collections.singleton(singleKey), payload.getAdded());

        // assemble a multi-chunk payload manually using the split helper and verify reconstruction
        byte[] bytes = new byte[OrderAvailableMessage.MAX_CHUNK_BYTES * 2 + 5];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (i * 31);
        }
        List<byte[]> chunks = AvailableDelivery.split(bytes, OrderAvailableMessage.MAX_CHUNK_BYTES);
        assertEquals(3, chunks.size());
        ByteArrayOutputStream rebuilt = new ByteArrayOutputStream();
        for (byte[] part : chunks) {
            rebuilt.write(part, 0, part.length);
        }
        assertArrayEquals(bytes, rebuilt.toByteArray());
    }
}
