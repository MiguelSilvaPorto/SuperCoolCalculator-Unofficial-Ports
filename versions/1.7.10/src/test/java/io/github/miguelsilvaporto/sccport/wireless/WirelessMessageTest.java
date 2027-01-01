package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.sky.QuarrySurveyMessage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;
import io.github.miguelsilvaporto.sccport.wireless.network.AntennaActionMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.RestockMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterActionMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterViewMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessToolMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class WirelessMessageTest {

    private static <T> T roundTrip(cpw.mods.fml.common.network.simpleimpl.IMessage out,
        cpw.mods.fml.common.network.simpleimpl.IMessage in, Class<T> type) {
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        in.fromBytes(buf);
        return type.cast(in);
    }

    @Test
    void restockMessageRoundTripsAndRejectsOversizedOrMalformedPayloads() {
        Item item = TerminalTestSupport.registeredItem(64);
        String encoded = new RestockConfig(
            java.util.Collections.singletonList(new RestockConfig.Entry(ItemKey.of(new ItemStack(item, 1, 0)), 42)),
            true,
            false,
            false,
            false,
            false,
            false,
            null,
            false,
            false,
            null,
            0).encode();
        RestockMessage in = roundTrip(new RestockMessage(encoded), new RestockMessage(), RestockMessage.class);
        assertTrue(in.isValid());
        assertEquals(encoded, in.config());

        RestockMessage tooLong = new RestockMessage(repeat('0', RestockConfig.MAX_ENCODED_CHARS + 1));
        assertFalse(tooLong.isValid());

        ByteBuf oversized = Unpooled.buffer();
        oversized.writeShort(RestockConfig.MAX_ENCODED_CHARS + 1);
        RestockMessage headerOnly = new RestockMessage();
        headerOnly.fromBytes(oversized);
        assertFalse(headerOnly.isValid());

        ByteBuf truncated = Unpooled.buffer();
        truncated.writeShort(10);
        truncated.writeBytes(new byte[] { 1, 2, 3 });
        RestockMessage cut = new RestockMessage();
        cut.fromBytes(truncated);
        assertFalse(cut.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new RestockMessage(encoded).toBytes(trailing);
        trailing.writeByte(7);
        RestockMessage extra = new RestockMessage();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        java.util.Arrays.fill(chars, c);
        return new String(chars);
    }

    @Test
    void toolMessageAcceptsOnlyTheKnownActions() {
        for (int action : new int[] { WirelessToolMessage.OPEN_RESTOCK, WirelessToolMessage.TOGGLE_MAGNET,
            WirelessToolMessage.TOGGLE_FEED, WirelessToolMessage.OPEN_CONTROLLER,
            WirelessToolMessage.REFRESH_CONTROLLER }) {
            WirelessToolMessage in = roundTrip(
                new WirelessToolMessage(action),
                new WirelessToolMessage(),
                WirelessToolMessage.class);
            assertTrue(in.isValid());
            assertEquals(action, in.action());
        }
        assertFalse(new WirelessToolMessage(-1).isValid());
        assertFalse(new WirelessToolMessage(5).isValid());
        ByteBuf trailing = Unpooled.buffer();
        new WirelessToolMessage(WirelessToolMessage.TOGGLE_MAGNET).toBytes(trailing);
        trailing.writeByte(0);
        WirelessToolMessage message = new WirelessToolMessage();
        message.fromBytes(trailing);
        assertFalse(message.isValid());
    }

    @Test
    void antennaAndTransmitterActionsCheckTheirRangeAndAction() {
        AntennaActionMessage link = roundTrip(
            new AntennaActionMessage(1, 64, -2, AntennaActionMessage.LINK),
            new AntennaActionMessage(),
            AntennaActionMessage.class);
        assertTrue(link.isValid());
        assertEquals(64, link.y());
        assertEquals(AntennaActionMessage.UNLINK, new AntennaActionMessage(1, 64, -2, 1).action());
        assertFalse(new AntennaActionMessage(1, 64, -2, 2).isValid());
        assertFalse(new AntennaActionMessage(0, -1, 0, 0).isValid());
        assertFalse(new AntennaActionMessage(0, 600, 0, 0).isValid());
        assertFalse(new AntennaActionMessage(40000000, 0, 0, 0).isValid());

        TransmitterActionMessage relink = roundTrip(
            new TransmitterActionMessage(5, 70, 9, TransmitterActionMessage.RELINK_ALL),
            new TransmitterActionMessage(),
            TransmitterActionMessage.class);
        assertTrue(relink.isValid());
        assertEquals(TransmitterActionMessage.RELINK_ALL, relink.action());
        assertFalse(new TransmitterActionMessage(5, 70, 9, 3).isValid());
        assertFalse(new TransmitterActionMessage(5, 70, 9, -1).isValid());
    }

    @Test
    void transmitterViewRoundTripsBoundRowsAndRejectsBadRows() {
        TransmitterViewMessage empty = roundTrip(
            new TransmitterViewMessage(0, 64, 0, 0, 64, false, false, false, true, null, 0, 0, null, false),
            new TransmitterViewMessage(),
            TransmitterViewMessage.class);
        assertTrue(empty.isValid(), "the 41-byte empty view must decode");
        assertTrue(
            empty.rows()
                .isEmpty());
        assertTrue(
            empty.result()
                .isEmpty());
        List<TransmitterViewMessage.Row> rows = new ArrayList<TransmitterViewMessage.Row>();
        for (int i = 0; i < 6; i++) {
            rows.add(new TransmitterViewMessage.Row(i % 3, WirelessLink.packPosition(i, 64, -i), i, i % 2 == 0));
        }
        List<TransmitterViewMessage.Row> result = new ArrayList<TransmitterViewMessage.Row>();
        result.add(new TransmitterViewMessage.Row(0, WirelessLink.packPosition(1, 2, 3), 10, true));
        result.add(new TransmitterViewMessage.Row(1, WirelessLink.packPosition(4, 5, 6), 12, true));
        TransmitterViewMessage out = new TransmitterViewMessage(
            10,
            70,
            -30,
            0,
            96,
            false,
            true,
            true,
            false,
            rows,
            3,
            2,
            result,
            true);
        TransmitterViewMessage in = roundTrip(out, new TransmitterViewMessage(), TransmitterViewMessage.class);
        assertTrue(in.isValid());
        assertEquals(10, in.x());
        assertEquals(-30, in.z());
        assertEquals(96, in.range());
        assertTrue(in.dimensional());
        assertTrue(in.isDefault());
        assertFalse(in.mayBuild());
        assertEquals(
            6,
            in.rows()
                .size());
        assertEquals(
            1,
            in.rows()
                .get(1)
                .code());
        assertEquals(
            1,
            in.rows()
                .get(1)
                .dim());
        assertTrue(
            in.rows()
                .get(2)
                .mine());
        assertEquals(3, in.movable());
        assertEquals(2, in.unknown());
        assertTrue(in.hasResult());
        assertEquals(
            2,
            in.result()
                .size());
        assertEquals(
            12,
            in.result()
                .get(1)
                .code());

        List<TransmitterViewMessage.Row> many = new ArrayList<TransmitterViewMessage.Row>();
        for (int i = 0; i < TransmitterViewMessage.MAX_ROWS; i++) {
            many.add(new TransmitterViewMessage.Row(0, i, 0, false));
        }
        TransmitterViewMessage full = new TransmitterViewMessage(
            0,
            0,
            0,
            0,
            64,
            false,
            false,
            false,
            true,
            many,
            0,
            0,
            many,
            false);
        assertTrue(full.isValid());
        ByteBuf buf = Unpooled.buffer();
        full.toBytes(buf);
        TransmitterViewMessage fullDecoded = new TransmitterViewMessage();
        fullDecoded.fromBytes(buf);
        assertTrue(fullDecoded.isValid());
        assertEquals(
            TransmitterViewMessage.MAX_ROWS,
            fullDecoded.rows()
                .size());
        assertEquals(
            TransmitterViewMessage.MAX_ROWS,
            fullDecoded.result()
                .size());
        assertTrue(NetworkMessageGuard.encodedSize(full) <= NetworkMessageGuard.MAX_BYTES);

        List<TransmitterViewMessage.Row> tooMany = new ArrayList<TransmitterViewMessage.Row>(many);
        tooMany.add(new TransmitterViewMessage.Row(0, 0, 0, false));
        assertFalse(
            new TransmitterViewMessage(0, 0, 0, 0, 64, false, false, false, true, tooMany, 0, 0, null, false)
                .isValid());
        List<TransmitterViewMessage.Row> badCode = new ArrayList<TransmitterViewMessage.Row>();
        badCode.add(new TransmitterViewMessage.Row(0, 0, 16, false));
        assertFalse(
            new TransmitterViewMessage(0, 0, 0, 0, 64, false, false, false, true, badCode, 0, 0, null, false)
                .isValid());

        ByteBuf crafted = Unpooled.buffer();
        crafted.writeInt(0);
        crafted.writeInt(0);
        crafted.writeInt(0);
        crafted.writeInt(0);
        crafted.writeInt(64);
        crafted.writeBoolean(false);
        crafted.writeBoolean(false);
        crafted.writeBoolean(false);
        crafted.writeBoolean(true);
        crafted.writeInt(1);
        crafted.writeInt(0);
        crafted.writeLong(0L);
        crafted.writeInt(99);
        crafted.writeBoolean(false);
        crafted.writeInt(0);
        crafted.writeInt(0);
        crafted.writeInt(0);
        crafted.writeBoolean(false);
        TransmitterViewMessage decoded = new TransmitterViewMessage();
        decoded.fromBytes(crafted);
        assertFalse(decoded.isValid(), "a code outside 0..15 is rejected on decode");

        ByteBuf trailing = Unpooled.buffer();
        out.toBytes(trailing);
        trailing.writeByte(1);
        TransmitterViewMessage extra = new TransmitterViewMessage();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());
    }

    @Test
    void quarrySurveyMessageNeedsExactlySixBoundedFields() {
        QuarrySurveyMessage in = roundTrip(
            new QuarrySurveyMessage(new int[] { 8, 8, 8, 1, -3, 0 }),
            new QuarrySurveyMessage(),
            QuarrySurveyMessage.class);
        assertTrue(in.isValid());
        assertEquals(6, in.fields().length);
        assertEquals(-3, in.fields()[4]);
        assertFalse(new QuarrySurveyMessage(new int[] { 1, 2, 3 }).isValid());
        assertFalse(
            new QuarrySurveyMessage(new int[] { 1, 2, 3, 4, 5, QuarrySurveyMessage.FIELD_LIMIT + 1 }).isValid());
        ByteBuf trailing = Unpooled.buffer();
        new QuarrySurveyMessage(new int[] { 1, 1, 1, 1, 1, 1 }).toBytes(trailing);
        trailing.writeInt(1);
        QuarrySurveyMessage extra = new QuarrySurveyMessage();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());
        ByteBuf empty = Unpooled.buffer();
        QuarrySurveyMessage none = new QuarrySurveyMessage();
        none.fromBytes(empty);
        assertFalse(none.isValid());
    }
}
