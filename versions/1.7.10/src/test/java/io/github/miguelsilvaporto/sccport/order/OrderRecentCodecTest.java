package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderTestSupport.TestResolver;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderRecentCodecTest {

    private final TestResolver resolver = new TestResolver();

    @Test
    void recentListRoundTripsWithNbtAndBoundedBytes() {
        Item item = resolver.item();
        ItemKey plain = ItemKey.of(OrderTestSupport.stack(item, 1, 2));
        ItemKey tagged = ItemKey.of(OrderTestSupport.tagged(item, 1, 2, "name", "special"));
        List<OrderRecentLine> lines = Arrays.asList(new OrderRecentLine(tagged, 7L), new OrderRecentLine(plain, 12L));
        byte[] encoded = OrderRecentCodec.encode(lines, resolver);
        assertTrue(encoded.length <= OrderLimits.MAX_RECENT_BYTES);
        List<OrderRecentLine> decoded = OrderRecentCodec.decode(encoded, resolver);
        assertEquals(2, decoded.size());
        assertEquals(
            tagged,
            decoded.get(0)
                .getKey());
        assertEquals(
            "special",
            decoded.get(0)
                .getKey()
                .getTag()
                .getString("name"));
        assertEquals(
            7L,
            decoded.get(0)
                .getAmount());
        assertEquals(
            plain,
            decoded.get(1)
                .getKey());
        assertEquals(
            12L,
            decoded.get(1)
                .getAmount());
    }

    @Test
    void emptyListRoundTripsAndOverlongListIsTrimmedToThePacketLimit() {
        byte[] empty = OrderRecentCodec.encode(new ArrayList<OrderRecentLine>(), resolver);
        assertTrue(
            OrderRecentCodec.decode(empty, resolver)
                .isEmpty());

        List<OrderRecentLine> lines = new ArrayList<OrderRecentLine>();
        for (int i = 0; i < OrderRecentHistory.MAX; i++) {
            Item item = resolver.item();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("blob", randomText(i * 7919L, 5000));
            ItemKey key = ItemKey.of(OrderTestSupport.tagged(item, 1, 0, "blob", tag.getString("blob")));
            lines.add(new OrderRecentLine(key, i + 1L));
        }
        byte[] encoded = OrderRecentCodec.encode(lines, resolver);
        assertTrue(encoded.length <= OrderLimits.MAX_RECENT_BYTES, "encoded=" + encoded.length);
        List<OrderRecentLine> decoded = OrderRecentCodec.decode(encoded, resolver);
        assertTrue(decoded.size() > 0 && decoded.size() < OrderRecentHistory.MAX, "trimmed count=" + decoded.size());
        for (int i = 0; i < decoded.size(); i++) {
            assertEquals(lines.get(i), decoded.get(i), "newest entries are kept");
        }
    }

    @Test
    void badBytesVersionsCountsAndAmountsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.decode(new byte[0], resolver));
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.decode(null, resolver));
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.encode(null, null));
        byte[] encoded = OrderRecentCodec.encode(Arrays.asList(new OrderRecentLine(key(), 1L)), resolver);
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.decode(encoded, null));

        // A hand-built payload with count 19 is above the 18 entry limit.
        byte[] tooMany = raw(new byte[] { 1, 19 });
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.decode(tooMany, resolver));

        // Version 2 is unknown.
        byte[] wrongVersion = raw(new byte[] { 2, 0 });
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.decode(wrongVersion, resolver));

        // Amount 0 is invalid.
        byte[] zeroAmount = raw(new byte[] { 1, 1, 0 });
        assertThrows(IllegalArgumentException.class, () -> OrderRecentCodec.decode(zeroAmount, resolver));
    }

    @Test
    void playerHistoryPersistsThroughNbtWithPerPlayerIsolationAndLimit() throws Exception {
        RecentOrdersData.KeyCodec wireCodec = wireKeyCodec();
        RecentOrdersData data = new RecentOrdersData("test", wireCodec);
        Item item = resolver.item();
        ItemKey key = ItemKey.of(OrderTestSupport.tagged(item, 1, 0, "who", "one"));
        data.record("player-a", key, 5L);
        data.record("player-a", OrderRecentLineKey.of(resolver, 3), 9L);
        data.record("player-b", key, 2L);

        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        RecentOrdersData loaded = new RecentOrdersData("test", wireCodec);
        loaded.readFromNBT(tag);

        assertEquals(
            2,
            loaded.lines("player-a")
                .size());
        assertEquals(
            3,
            loaded.lines("player-a")
                .get(0)
                .getKey()
                .getDamage());
        assertEquals(
            9L,
            loaded.lines("player-a")
                .get(0)
                .getAmount());
        assertEquals(
            key,
            loaded.lines("player-a")
                .get(1)
                .getKey());
        assertEquals(
            "one",
            loaded.lines("player-a")
                .get(1)
                .getKey()
                .getTag()
                .getString("who"));
        assertEquals(
            5L,
            loaded.lines("player-a")
                .get(1)
                .getAmount());
        assertEquals(
            1,
            loaded.lines("player-b")
                .size());
        assertTrue(
            loaded.lines("nobody")
                .isEmpty());

        loaded.forget("player-b", key);
        assertTrue(
            loaded.lines("player-b")
                .isEmpty());
        NBTTagCompound emptyTag = new NBTTagCompound();
        loaded.writeToNBT(emptyTag);
        RecentOrdersData reloaded = new RecentOrdersData("test", wireCodec);
        reloaded.readFromNBT(emptyTag);
        assertTrue(
            reloaded.lines("player-b")
                .isEmpty());
        assertEquals(
            2,
            reloaded.lines("player-a")
                .size());
    }

    private static final class OrderRecentLineKey {

        static ItemKey of(TestResolver resolver, int index) {
            return ItemKey.of(OrderTestSupport.stack(resolver.item(), 1, index));
        }
    }

    private ItemKey key() {
        return ItemKey.of(OrderTestSupport.stack(resolver.item(), 1));
    }

    private static byte[] raw(byte[] decompressed) {
        return io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec.compress(decompressed);
    }

    private static String randomText(long seed, int length) {
        StringBuilder builder = new StringBuilder(length);
        long state = seed == 0L ? 0x9E3779B97F4A7C15L : seed;
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        for (int i = 0; i < length; i++) {
            state ^= state << 13;
            state ^= state >>> 7;
            state ^= state << 17;
            builder.append(alphabet.charAt((int) Math.floorMod(state, (long) alphabet.length())));
        }
        return builder.toString();
    }

    private RecentOrdersData.KeyCodec wireKeyCodec() {
        return new RecentOrdersData.KeyCodec() {

            @Override
            public String encode(ItemKey key) {
                try {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(bytes);
                    OrderWire.writeKey(out, key, resolver);
                    out.flush();
                    return Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(bytes.toByteArray());
                } catch (Exception e) {
                    return null;
                }
            }

            @Override
            public ItemKey decode(String encoded) {
                try {
                    ByteArrayInputStream bytes = new ByteArrayInputStream(
                        Base64.getUrlDecoder()
                            .decode(encoded));
                    return OrderWire.readKey(new DataInputStream(bytes), resolver);
                } catch (Exception e) {
                    return null;
                }
            }
        };
    }
}
