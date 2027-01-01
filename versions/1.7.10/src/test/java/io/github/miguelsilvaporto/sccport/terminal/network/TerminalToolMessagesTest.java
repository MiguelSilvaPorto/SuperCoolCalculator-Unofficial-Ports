package io.github.miguelsilvaporto.sccport.terminal.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.MachineOverview;
import io.github.miguelsilvaporto.sccport.terminal.NetCheck;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TerminalToolMessagesTest {

    @Test
    void toolMessageRoundTripsEveryOperation() {
        TerminalToolMessage[] messages = { TerminalToolMessage.storeInventory(1, 2, 3),
            TerminalToolMessage.netCheck(4, 5, 6), TerminalToolMessage.machineOverview(7, 8, 9),
            TerminalToolMessage.holeAsk(10, 11, 12, TerminalTool.HOLE_NETWORK, "key-A"),
            TerminalToolMessage.holeDump(10, 11, 12, TerminalTool.HOLE_CARRIED, "", 7L) };
        for (TerminalToolMessage out : messages) {
            assertTrue(out.isValid());
            ByteBuf buf = Unpooled.buffer();
            out.toBytes(buf);
            assertTrue(NetworkMessageGuard.fits(out));
            TerminalToolMessage in = new TerminalToolMessage();
            in.fromBytes(buf);
            assertTrue(in.isValid());
            assertEquals(out.getX(), in.getX());
            assertEquals(out.getY(), in.getY());
            assertEquals(out.getZ(), in.getZ());
            assertEquals(out.getOp(), in.getOp());
            assertEquals(out.getSource(), in.getSource());
            assertEquals(out.getKey(), in.getKey());
            assertEquals(out.getAmount(), in.getAmount());
            assertEquals(0, buf.readableBytes());
        }
    }

    @Test
    void toolMessageRejectsImpossibleOperationsAndFields() {
        assertFalse(
            TerminalToolMessage.holeAsk(0, 0, 0, 9, "")
                .isValid());
        assertFalse(
            TerminalToolMessage.holeAsk(0, 0, 0, TerminalTool.HOLE_NETWORK, repeat('x', 3000))
                .isValid());
        assertFalse(
            TerminalToolMessage.holeDump(0, 0, 0, 9, null, 1L)
                .isValid());
        assertFalse(
            TerminalToolMessage.holeDump(0, 0, 0, TerminalTool.HOLE_CARRIED, "", 0L)
                .isValid());
        assertFalse(
            TerminalToolMessage.holeDump(0, 0, 0, TerminalTool.HOLE_CARRIED, "", -2L)
                .isValid());
        assertFalse(
            TerminalToolMessage.holeDump(0, 0, 0, TerminalTool.HOLE_CARRIED, "key", 1L)
                .isValid());
        assertFalse(
            TerminalToolMessage.holeDump(0, 0, 0, TerminalTool.HOLE_NETWORK, "", 1L)
                .isValid());

        ByteBuf empty = Unpooled.buffer();
        TerminalToolMessage message = new TerminalToolMessage();
        message.fromBytes(empty);
        assertFalse(message.isValid());

        ByteBuf valid = Unpooled.buffer();
        TerminalToolMessage.storeInventory(0, 0, 0)
            .toBytes(valid);
        ByteBuf truncated = Unpooled.buffer();
        truncated.writeBytes(valid.copy(), 0, valid.readableBytes() - 1);
        TerminalToolMessage cut = new TerminalToolMessage();
        cut.fromBytes(truncated);
        assertFalse(cut.isValid());

        ByteBuf wrongOp = Unpooled.buffer();
        wrongOp.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeByte(99)
            .writeByte(0)
            .writeLong(0L);
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(wrongOp, "");
        TerminalToolMessage badOp = new TerminalToolMessage();
        badOp.fromBytes(wrongOp);
        assertFalse(badOp.isValid());

        ByteBuf trailing = valid.copy();
        trailing.writeByte(1);
        TerminalToolMessage withTrailing = new TerminalToolMessage();
        withTrailing.fromBytes(trailing);
        assertFalse(withTrailing.isValid());
    }

    @Test
    void netCheckReplyRoundTripsFindingsAndRejectsBadEntries() {
        List<NetCheck.Entry> entries = new ArrayList<NetCheck.Entry>();
        entries.add(
            new NetCheck.Entry(
                NetCheck.WARN,
                "scc_unofficial:storage_connector",
                "scc.netcheck.full.head",
                "95",
                "scc.netcheck.full.why",
                new String[] { "95", "100" },
                "scc.netcheck.full.fix",
                true,
                12,
                64,
                -5,
                1));
        entries.add(
            new NetCheck.Entry(
                NetCheck.INFO,
                "",
                "scc.netcheck.extra.head",
                "",
                "scc.netcheck.extra.why",
                new String[0],
                "scc.netcheck.extra.fix",
                false,
                0,
                0,
                0,
                0));
        NetCheckReplyMessage out = new NetCheckReplyMessage(1, 2, 3, 42, entries);
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        NetCheckReplyMessage in = new NetCheckReplyMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(1, in.getX());
        assertEquals(2, in.getY());
        assertEquals(3, in.getZ());
        assertEquals(42, in.getNodes());
        assertEquals(
            2,
            in.getEntries()
                .size());
        NetCheck.Entry first = in.getEntries()
            .get(0);
        assertEquals(NetCheck.WARN, first.severity);
        assertTrue(first.hasPos);
        assertEquals(12, first.x);
        assertEquals(64, first.y);
        assertEquals(-5, first.z);
        assertEquals("95", first.detailArgs[0]);
        assertEquals("100", first.detailArgs[1]);
        assertFalse(
            in.getEntries()
                .get(1).hasPos);

        ByteBuf badCount = Unpooled.buffer();
        badCount.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeInt(10)
            .writeShort(NetCheck.MAX_ENTRIES + 1);
        NetCheckReplyMessage countMessage = new NetCheckReplyMessage();
        countMessage.fromBytes(badCount);
        assertFalse(countMessage.isValid());

        ByteBuf badSeverity = Unpooled.buffer();
        badSeverity.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeInt(10)
            .writeShort(1)
            .writeByte(9);
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(badSeverity, "");
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(badSeverity, "k");
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(badSeverity, "");
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(badSeverity, "k");
        badSeverity.writeByte(0);
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(badSeverity, "k");
        badSeverity.writeBoolean(false)
            .writeByte(0);
        NetCheckReplyMessage severityMessage = new NetCheckReplyMessage();
        severityMessage.fromBytes(badSeverity);
        assertFalse(severityMessage.isValid());
    }

    @Test
    void netCheckReplyTrimsToThePacketLimit() {
        List<NetCheck.Entry> entries = new ArrayList<NetCheck.Entry>();
        for (int i = 0; i < NetCheck.MAX_ENTRIES; i++) {
            entries.add(
                new NetCheck.Entry(
                    NetCheck.WARN,
                    "scc_unofficial:storage_connector",
                    repeat('h', 128),
                    repeat('a', 256),
                    repeat('d', 128),
                    new String[] { repeat('1', 256), repeat('2', 256), repeat('3', 256), repeat('4', 256) },
                    repeat('f', 128),
                    true,
                    i,
                    64,
                    -i,
                    1));
        }
        NetCheckReplyMessage message = NetCheckReplyMessage.of(1, 2, 3, 10, entries);
        assertTrue(message.isValid());
        assertTrue(NetworkMessageGuard.fits(message), "answer must fit the 1.7.10 custom payload limit");
        assertTrue(
            message.getEntries()
                .size() < entries.size());
        ByteBuf buf = Unpooled.buffer();
        message.toBytes(buf);
        NetCheckReplyMessage in = new NetCheckReplyMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(
            message.getEntries()
                .size(),
            in.getEntries()
                .size());
    }

    @Test
    void machineOverviewReplyTrimsToThePacketLimit() {
        List<MachineOverview.Row> rows = new ArrayList<MachineOverview.Row>();
        for (int i = 0; i < 400; i++) {
            rows.add(
                new MachineOverview.Row(
                    i % 4,
                    "scc_unofficial:processing_calculator",
                    repeat('n', 150),
                    i,
                    64,
                    -i,
                    "scc.machines.state.working",
                    "scc_processing.state.waiting_output",
                    repeat('o', 100),
                    3L,
                    10L));
        }
        MachineOverviewReplyMessage message = MachineOverviewReplyMessage.of(1, 2, 3, true, false, rows);
        assertTrue(message.isValid());
        assertTrue(NetworkMessageGuard.fits(message), "answer must fit the 1.7.10 custom payload limit");
        assertTrue(message.isTruncated());
        assertTrue(
            message.getRows()
                .size() < rows.size());

        ByteBuf buf = Unpooled.buffer();
        message.toBytes(buf);
        MachineOverviewReplyMessage in = new MachineOverviewReplyMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertTrue(in.isTruncated());
        assertEquals(
            message.getRows()
                .size(),
            in.getRows()
                .size());
        if (!message.getRows()
            .isEmpty()) {
            MachineOverview.Row row = in.getRows()
                .get(0);
            assertEquals(0, row.x);
            assertEquals(64, row.y);
            assertEquals(0, row.z);
            assertEquals(3L, row.runsDone);
            assertEquals(10L, row.runsPlanned);
        }
    }

    @Test
    void holeInfoRoundTripsAndRejectsNegativeNumbers() {
        HoleInfoMessage out = new HoleInfoMessage("abc", false, true, true, 120L, 3L, 40, 8L, 320L, "1 64 2", false);
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        HoleInfoMessage in = new HoleInfoMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals("abc", in.getKey());
        assertFalse(in.isCarried());
        assertTrue(in.isHole());
        assertTrue(in.isAllowed());
        assertEquals(120L, in.getFree());
        assertEquals(3L, in.getReserved());
        assertEquals(40, in.getPerItem());
        assertEquals(8L, in.getThrown());
        assertEquals(320L, in.getFe());
        assertEquals("1 64 2", in.getWhere());
        assertFalse(in.isCleared());

        assertFalse(new HoleInfoMessage("", false, true, true, -1L, 0L, 0, 0L, 0L, "", false).isValid());
        assertFalse(new HoleInfoMessage("", false, true, true, 0L, -1L, 0, 0L, 0L, "", false).isValid());
        assertFalse(new HoleInfoMessage("", false, true, true, 0L, 0L, -1, 0L, 0L, "", false).isValid());
        assertFalse(new HoleInfoMessage("", false, true, true, 0L, 0L, 0, -1L, 0L, "", false).isValid());
        assertFalse(new HoleInfoMessage("", false, true, true, 0L, 0L, 0, 0L, -1L, "", false).isValid());

        ByteBuf trailing = Unpooled.buffer();
        out.toBytes(trailing);
        trailing.writeByte(1);
        HoleInfoMessage withTrailing = new HoleInfoMessage();
        withTrailing.fromBytes(trailing);
        assertFalse(withTrailing.isValid());

        ByteBuf empty = Unpooled.buffer();
        HoleInfoMessage emptyIn = new HoleInfoMessage();
        emptyIn.fromBytes(empty);
        assertFalse(emptyIn.isValid());
    }

    private static String repeat(char c, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(c);
        }
        return builder.toString();
    }

}
