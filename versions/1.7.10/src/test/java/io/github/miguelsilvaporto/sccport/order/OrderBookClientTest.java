package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.client.OrderBookClient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

class OrderBookClientTest {

    private static final int X = 3;
    private static final int Y = 64;
    private static final int Z = 7;
    private static final UUID WATCHER = UUID.fromString("b0000000-0000-0000-0000-000000000001");

    @BeforeEach
    void setUp() {
        OrderBookClient.reset();
    }

    @AfterEach
    void tearDown() {
        OrderBookClient.reset();
    }

    private static ItemKey key() {
        return ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
    }

    private static NBTTagCompound previewEvent(int nonce, int from, int rowIndex, String state, long have, long onOrder,
        long toOrder, ItemKey missingKey, long missingAmount) {
        NBTTagCompound preview = new NBTTagCompound();
        preview.setInteger("nonce", nonce);
        preview.setInteger("from", from);
        net.minecraft.nbt.NBTTagList rows = new net.minecraft.nbt.NBTTagList();
        NBTTagCompound row = new NBTTagCompound();
        row.setInteger("i", rowIndex);
        row.setString("state", state);
        row.setLong("have", have);
        row.setLong("onOrder", onOrder);
        row.setLong("toOrder", toOrder);
        row.setInteger("steps", 4);
        if (missingKey != null) {
            net.minecraft.nbt.NBTTagList missing = new net.minecraft.nbt.NBTTagList();
            NBTTagCompound item = new NBTTagCompound();
            item.setString("k", TerminalItemCodec.encodeKey(missingKey));
            item.setLong("n", missingAmount);
            missing.appendTag(item);
            row.setTag("missing", missing);
        }
        rows.appendTag(row);
        preview.setTag("rows", rows);
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("preview", preview);
        return event;
    }

    @Test
    void reassemblesChunkedStateAndReadsListsAndWatches() {
        OrderBook book = new OrderBook();
        ItemKey key = key();
        book.put(new OrderBook.OrderList("", "Kit", false, Collections.singletonList(new OrderBook.Line(key, 1234L))));
        StockWatch watch = new StockWatch();
        String encodedKey = TerminalItemCodec.encodeKey(key);
        assertNull(watch.watch(encodedKey, true, WATCHER, 100L, 5L));
        byte[] encoded = OrderBookCodec.encodeState(book, watch, 2400, false, 200L);
        int half = Math.max(1, encoded.length / 2);
        byte[] first = Arrays.copyOfRange(encoded, 0, half);
        byte[] second = Arrays.copyOfRange(encoded, half, encoded.length);

        OrderBookClient.receive(OrderBookSyncPayload.chunk(X, Y, Z, 9, 1, 2, second));
        assertFalse(OrderBookClient.known(X, Y, Z), "partial transfer must not replace the old state");
        assertFalse(
            OrderBookClient.lists()
                .size() > 0,
            "partial transfer must not publish a list");
        OrderBookClient.receive(OrderBookSyncPayload.chunk(X, Y + 1, Z, 10, 0, 1, encoded));
        assertFalse(
            OrderBookClient.lists()
                .size() > 0,
            "state for another terminal is ignored");
        OrderBookClient.receive(OrderBookSyncPayload.chunk(X, Y, Z, 9, 0, 2, first));
        assertTrue(OrderBookClient.known(X, Y, Z));
        assertEquals(
            1,
            OrderBookClient.lists()
                .size());
        OrderBookClient.ListView list = OrderBookClient.lists()
            .get(0);
        assertEquals("L1", list.id());
        assertEquals("Kit", list.name());
        assertFalse(list.topUp());
        assertEquals(
            1,
            list.lines()
                .size());
        assertEquals(
            1234L,
            list.lines()
                .get(0)
                .amount());
        assertEquals(2400, OrderBookClient.ticksPerMinute());
        assertEquals(
            1,
            OrderBookClient.watches()
                .size());
        OrderBookClient.Watch watchView = OrderBookClient.watch(key);
        assertNotNull(watchView);
        assertEquals(5L, watchView.count());
        assertEquals(100L, watchView.sinceIn());
        assertTrue(OrderBookClient.revision() > 0);
    }

    @Test
    void stateWithoutControllerClearsListsAndEventsAreConsumedOnce() {
        OrderBook book = new OrderBook();
        book.put(new OrderBook.OrderList("", "One", true, Collections.<OrderBook.Line>emptyList()));
        OrderBookClient.receive(
            OrderBookSyncPayload.chunk(X, Y, Z, 1, 0, 1, OrderBookCodec.encodeState(book, null, 1200, false, 0L)));
        assertEquals(
            1,
            OrderBookClient.lists()
                .size());
        OrderBookClient.receive(
            OrderBookSyncPayload.chunk(X, Y, Z, 2, 0, 1, OrderBookCodec.encodeState(null, null, 1200, true, 0L)));
        assertTrue(OrderBookClient.noController());
        assertTrue(
            OrderBookClient.lists()
                .isEmpty());

        NBTTagCompound event = new NBTTagCompound();
        event.setString("select", "L4");
        NBTTagCompound clip = new NBTTagCompound();
        clip.setString("r", "done");
        clip.setInteger("n", 3);
        event.setTag("clip", clip);
        NBTTagCompound status = new NBTTagCompound();
        status.setString("kind", "done");
        status.setInteger("sent", 2);
        event.setTag("status", status);
        OrderBookClient.receive(OrderBookSyncPayload.event(X, Y, Z, event));
        assertEquals("L4", OrderBookClient.takeSelect());
        assertEquals("", OrderBookClient.takeSelect());
        NBTTagCompound takenClip = OrderBookClient.takeClip();
        assertEquals("done", takenClip.getString("r"));
        assertEquals(3, takenClip.getInteger("n"));
        assertTrue(
            OrderBookClient.takeClip()
                .hasNoTags());
        assertEquals(
            2,
            OrderBookClient.takeStatus()
                .getInteger("sent"));
        assertTrue(
            OrderBookClient.takeStatus()
                .hasNoTags());
    }

    @Test
    void previewReplacesRowsOnlyForTheCurrentNonceAndFromAndClampsValues() {
        ItemKey missing = key();
        int nonce = OrderBookClient.previewNonce();
        int from = OrderBookClient.previewFrom();
        OrderBookClient.receive(
            OrderBookSyncPayload.event(X, Y, Z, previewEvent(nonce, from, 4, "missing", -5L, 7L, -1L, missing, 9L)));
        OrderBookClient.PreviewRow row = OrderBookClient.previewRow(4);
        assertNotNull(row);
        assertEquals(OrderBookClient.State.MISSING, row.state());
        assertEquals(0L, row.have());
        assertEquals(7L, row.onOrder());
        assertEquals(0L, row.toOrder());
        assertEquals(4, row.steps());
        assertEquals(
            Long.valueOf(9L),
            row.missing()
                .get(missing));

        // Same nonce but another from is stale and ignored.
        OrderBookClient.receive(
            OrderBookSyncPayload.event(X, Y, Z, previewEvent(nonce, from + 1, 5, "stocked", 1L, 0L, 0L, null, 0L)));
        assertNull(OrderBookClient.previewRow(5));
        // Old nonce is ignored as well.
        OrderBookClient.receive(
            OrderBookSyncPayload.event(X, Y, Z, previewEvent(nonce - 1, from, 6, "stocked", 1L, 0L, 0L, null, 0L)));
        assertNull(OrderBookClient.previewRow(6));
        // Unknown states fall back to no recipe.
        OrderBookClient
            .receive(OrderBookSyncPayload.event(X, Y, Z, previewEvent(nonce, from, 7, "weird", 0L, 0L, 1L, null, 0L)));
        assertEquals(
            OrderBookClient.State.NORECIPE,
            OrderBookClient.previewRow(7)
                .state());
    }

    @Test
    void watchRateUsesKnownMinuteInflowsAndEncodeRespectsListLimits() {
        long[] inflow = new long[StockWatch.FINE];
        Arrays.fill(inflow, StockWatch.UNKNOWN);
        inflow[0] = 10L;
        inflow[1] = 20L;
        inflow[2] = 30L;
        OrderBookClient.Watch watch = new OrderBookClient.Watch(
            key(),
            true,
            42L,
            10,
            9L,
            new long[StockWatch.FINE],
            inflow,
            new long[StockWatch.COARSE],
            0L,
            true,
            false,
            false);
        assertEquals(1200L, watch.ratePerHour(), "average 20 per minute times 60");
        OrderBookClient.Watch unknown = new OrderBookClient.Watch(
            key(),
            false,
            0L,
            1,
            0L,
            new long[StockWatch.FINE],
            null,
            null,
            -1L,
            false,
            false,
            false);
        assertEquals(-1L, unknown.ratePerHour());

        List<OrderBookClient.Line> lines = new ArrayList<OrderBookClient.Line>();
        ItemKey one = key();
        for (int i = 0; i < OrderBook.MAX_LINES + 5; i++) {
            lines.add(new OrderBookClient.Line(one, 5L));
        }
        OrderBook.OrderList encoded = OrderBookClient.encode("L9", "Name", true, lines);
        assertEquals(
            OrderBook.MAX_LINES,
            encoded.lines()
                .size());
        assertEquals("L9", encoded.id());
        assertEquals(
            5L,
            encoded.lines()
                .get(0)
                .amount());
    }
}
