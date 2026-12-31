package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.order.client.BlueprintStockFeed;
import io.github.miguelsilvaporto.sccport.order.client.OrderBookClient;
import io.github.miguelsilvaporto.sccport.order.client.PreviewRefresher;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

class OrderRefreshTest {

    private static final int X = 3;
    private static final int Y = 64;
    private static final int Z = 7;

    private static final class Capture extends SimpleNetworkWrapper {

        int sent;

        private Capture() {
            super("scc_order_refresh_test");
        }

        @Override
        public void sendToServer(IMessage message) {
            sent++;
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            sent++;
        }
    }

    private SimpleNetworkWrapper oldChannel;
    private Capture capture;

    @BeforeEach
    void setUp() throws Exception {
        oldChannel = channel();
        capture = (Capture) SecurityTestSupport.UNSAFE.allocateInstance(Capture.class);
        setChannel(capture);
        OrderBookClient.reset();
    }

    @AfterEach
    void tearDown() throws Exception {
        OrderBookClient.reset();
        setChannel(oldChannel);
    }

    private static SimpleNetworkWrapper channel() throws Exception {
        Field field = OrderBookNetwork.class.getDeclaredField("channel");
        field.setAccessible(true);
        return (SimpleNetworkWrapper) field.get(null);
    }

    private static void setChannel(SimpleNetworkWrapper wrapper) throws Exception {
        Field field = OrderBookNetwork.class.getDeclaredField("channel");
        field.setAccessible(true);
        field.set(null, wrapper);
    }

    private static ItemKey key() {
        Item item = OrderTestSupport.registeredItem();
        return ItemKey.of(OrderTestSupport.stack(item, 1));
    }

    @Test
    void previewRefresherRenewsOnlyAfterTheOriginalFiveSecondThrottle() {
        PreviewRefresher refresher = new PreviewRefresher();
        refresher.reset("L1", 2, 1000L);
        assertEquals(0, refresher.next(1000L, false, 1));
        assertEquals(1, refresher.next(1000L, false, 1));
        assertEquals(-1, refresher.next(1000L, false, 1), "the finished cycle must not repeat at once");
        assertEquals(-1, refresher.next(5999L, false, 1), "renewal before 5 seconds is not allowed");
        assertEquals(-1, refresher.next(5000L, true, 1), "a waiting request blocks the next batch");
        assertEquals(0, refresher.next(6000L, false, 1), "a new cycle starts after the throttle");
        assertEquals(-1, refresher.next(6000L, true, 1), "no second batch while one is waiting");
        assertEquals(1, refresher.next(6000L, false, 1));
        refresher.reset("L2", 1, 7000L);
        assertEquals(0, refresher.next(7000L, false, 1), "another list starts immediately");
    }

    @Test
    void renewedPreviewCarriesTheNewStockIntoTheClientRows() {
        ItemKey key = key();
        int nonce = OrderBookClient.previewNonce() + 1;
        OrderBookClient.requestPreview(X, Y, Z, "L1", 0, 1);
        assertEquals(nonce, OrderBookClient.previewNonce());
        NBTTagCompound before = previewEvent(OrderBookClient.previewNonce(), 0, 0, "craft", 0L, 0L, 1L);
        OrderBookClient.receive(OrderBookSyncPayload.event(X, Y, Z, before));
        assertEquals("craft", stateOf(OrderBookClient.previewRow(0)));
        assertEquals(
            0L,
            OrderBookClient.previewRow(0)
                .have());

        int next = OrderBookClient.previewNonce() + 1;
        OrderBookClient.requestPreview(X, Y, Z, "L1", 0, 1);
        assertEquals(next, OrderBookClient.previewNonce());
        NBTTagCompound after = previewEvent(next, 0, 0, "stocked", 6L, 0L, 0L);
        OrderBookClient.receive(OrderBookSyncPayload.event(X, Y, Z, after));
        assertEquals("stocked", stateOf(OrderBookClient.previewRow(0)));
        assertEquals(
            6L,
            OrderBookClient.previewRow(0)
                .have());
        assertEquals(2, capture.sent, "both preview requests went to the server");
        assertTrue(key != null);
    }

    private static String stateOf(OrderBookClient.PreviewRow row) {
        assertNotNull(row);
        return row.state()
            .name()
            .toLowerCase(java.util.Locale.ROOT);
    }

    private static NBTTagCompound previewEvent(int nonce, int from, int index, String state, long have, long onOrder,
        long toOrder) {
        NBTTagCompound preview = new NBTTagCompound();
        preview.setInteger("nonce", nonce);
        preview.setInteger("from", from);
        NBTTagList rows = new NBTTagList();
        NBTTagCompound row = new NBTTagCompound();
        row.setInteger("i", index);
        row.setString("state", state);
        row.setLong("have", have);
        row.setLong("onOrder", onOrder);
        row.setLong("toOrder", toOrder);
        row.setInteger("steps", 1);
        rows.appendTag(row);
        preview.setTag("rows", rows);
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("preview", preview);
        return event;
    }

    @Test
    void blueprintStockFeedRenewsEveryTwoSecondsAndAppliesOnlyTheLatestNonce() {
        ItemKey key = key();
        final List<ItemKey> keys = Collections.singletonList(key);
        final int[] sentNonce = { 0 };
        final int[] requests = { 0 };
        BlueprintStockFeed feed = new BlueprintStockFeed();
        BlueprintStockFeed.Sender sender = new BlueprintStockFeed.Sender() {

            @Override
            public boolean request(java.util.Collection<ItemKey> requested, int nonce) {
                assertEquals(keys, new ArrayList<ItemKey>(requested));
                sentNonce[0] = nonce;
                requests[0]++;
                return true;
            }
        };
        assertTrue(feed.due(1000L));
        assertTrue(feed.renew(1000L, keys, sender));
        assertEquals(1, requests[0]);
        int first = sentNonce[0];
        assertFalse(feed.due(2500L), "the stock is not asked every tick");
        assertTrue(feed.due(3000L), "the stock is renewed after two seconds");
        assertTrue(feed.accept(stockAnswer(first, key, 0L)));
        assertEquals(0L, valueOf(feed.stock(), key));
        assertTrue(feed.renew(3000L, keys, sender));
        int second = sentNonce[0];
        assertTrue(second != first);
        assertTrue(feed.accept(stockAnswer(second, key, 6L)));
        assertEquals(6L, valueOf(feed.stock(), key));
        int revision = feed.revision();
        assertFalse(feed.accept(stockAnswer(first, key, 99L)), "a stale stock answer must be ignored");
        assertEquals(revision, feed.revision());
        assertEquals(6L, valueOf(feed.stock(), key));
        feed.expire();
        assertTrue(feed.due(3001L), "a changed plan asks for the stock at once");
    }

    private static long valueOf(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static NBTTagCompound stockAnswer(int nonce, ItemKey key, long count) {
        NBTTagCompound stock = new NBTTagCompound();
        stock.setInteger("nonce", nonce);
        NBTTagList items = new NBTTagList();
        NBTTagCompound item = new NBTTagCompound();
        item.setString("k", TerminalItemCodec.encodeKey(key));
        item.setLong("n", count);
        items.appendTag(item);
        stock.setTag("items", items);
        return stock;
    }

    @Test
    void clientStoresTheStockEventAndRequestsAStockSnapshot() {
        ItemKey key = key();
        NBTTagCompound event = new NBTTagCompound();
        event.setTag("stock", stockAnswer(11, key, 6L));
        OrderBookClient.receive(OrderBookSyncPayload.event(X, Y, Z, event));
        NBTTagCompound stock = OrderBookClient.takeStock();
        assertEquals(11, stock.getInteger("nonce"));
        assertEquals(
            TerminalItemCodec.encodeKey(key),
            stock.getTagList("items", 10)
                .getCompoundTagAt(0)
                .getString("k"));
        assertTrue(
            OrderBookClient.takeStock()
                .hasNoTags());
        int before = capture.sent;
        assertTrue(OrderBookClient.requestStock(X, Y, Z, Collections.singletonList(key), 12));
        assertEquals(before + 1, capture.sent);
    }

}
