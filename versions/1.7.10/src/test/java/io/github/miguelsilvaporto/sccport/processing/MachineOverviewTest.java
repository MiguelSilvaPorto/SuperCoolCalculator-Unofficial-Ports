package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Machine overview request/reply packets and the client cache. */
class MachineOverviewTest {

    @Test
    void requestRoundTripsAndRejectsTrailingOrShortBuffers() {
        ByteBuf good = Unpooled.buffer();
        new MachineOverviewRequestMessage(4, 64, -9).toBytes(good);
        MachineOverviewRequestMessage read = new MachineOverviewRequestMessage();
        read.fromBytes(good);
        assertTrue(read.isValid());

        MachineOverviewRequestMessage shortBuffer = new MachineOverviewRequestMessage();
        shortBuffer.fromBytes(Unpooled.buffer(4));
        assertFalse(shortBuffer.isValid());

        ByteBuf trailing = Unpooled.buffer();
        trailing.writeInt(1);
        trailing.writeInt(2);
        trailing.writeInt(3);
        trailing.writeByte(0);
        MachineOverviewRequestMessage extra = new MachineOverviewRequestMessage();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());
    }

    @Test
    void replyRoundTripsCachesEntriesAndStaysInsideThePayloadLimit() {
        MachineOverviewClient.clear();
        List<MachineOverviewClient.Entry> entries = new ArrayList<MachineOverviewClient.Entry>();
        entries.add(new MachineOverviewClient.Entry(1, 64, 2, 1, 64, 3, 1, "test:press", "Test press", "busy"));
        entries.add(new MachineOverviewClient.Entry(4, 64, 5, 4, 64, 6, 2, "", "", "nomachine"));
        MachineOverviewReplyMessage message = new MachineOverviewReplyMessage(1, 64, 2, true, false, entries);
        assertTrue(NetworkMessageGuard.fits(message));
        ByteBuf buffer = Unpooled.buffer();
        message.toBytes(buffer);
        MachineOverviewReplyMessage read = new MachineOverviewReplyMessage();
        read.fromBytes(buffer);
        assertTrue(read.isValid());
        new MachineOverviewReplyMessage.Handler().onMessage(read, null);
        assertTrue(MachineOverviewClient.answered());
        assertTrue(MachineOverviewClient.online());
        assertFalse(MachineOverviewClient.truncated());
        assertEquals(1, MachineOverviewClient.requestX());
        assertEquals(64, MachineOverviewClient.requestY());
        assertEquals(2, MachineOverviewClient.requestZ());
        assertEquals(
            2,
            MachineOverviewClient.entries()
                .size());
        MachineOverviewClient.Entry first = MachineOverviewClient.entries()
            .get(0);
        assertEquals(1, first.px);
        assertEquals(3, first.mz);
        assertEquals(1, first.state);
        assertEquals("test:press", first.machineType);
        assertEquals("Test press", first.machineName);
        assertEquals("busy", first.statusKey);
        assertEquals(
            "",
            MachineOverviewClient.entries()
                .get(1).machineName);

        List<MachineOverviewClient.Entry> max = new ArrayList<MachineOverviewClient.Entry>();
        String longText = "";
        for (int i = 0; i < 200; i++) {
            longText += "x";
        }
        for (int i = 0; i < 100; i++) {
            max.add(new MachineOverviewClient.Entry(i, 64, i, i, 64, i + 1, 0, longText, longText, longText));
        }
        MachineOverviewReplyMessage full = new MachineOverviewReplyMessage(0, 64, 0, true, true, max);
        assertTrue(NetworkMessageGuard.fits(full), "encoded size " + NetworkMessageGuard.encodedSize(full));
        ByteBuf fullBuffer = Unpooled.buffer();
        full.toBytes(fullBuffer);
        MachineOverviewReplyMessage fullRead = new MachineOverviewReplyMessage();
        fullRead.fromBytes(fullBuffer);
        assertTrue(fullRead.isValid());
        new MachineOverviewReplyMessage.Handler().onMessage(fullRead, null);
        assertEquals(
            100,
            MachineOverviewClient.entries()
                .size());
        assertTrue(MachineOverviewClient.truncated());
        assertEquals(
            96,
            MachineOverviewClient.entries()
                .get(0).machineName.length(),
            "long text is bounded by the packet codec");

        MachineOverviewReplyMessage oversized = new MachineOverviewReplyMessage();
        oversized.fromBytes(Unpooled.buffer(40000));
        assertFalse(oversized.isValid());

        ByteBuf malformed = Unpooled.buffer();
        malformed.writeInt(1);
        malformed.writeInt(2);
        malformed.writeInt(3);
        malformed.writeBoolean(true);
        malformed.writeBoolean(false);
        malformed.writeShort(1);
        malformed.writeInt(0);
        malformed.writeInt(0);
        malformed.writeInt(0);
        malformed.writeInt(0);
        malformed.writeInt(0);
        malformed.writeInt(0);
        malformed.writeByte(0);
        malformed.writeShort(100);
        MachineOverviewReplyMessage broken = new MachineOverviewReplyMessage();
        broken.fromBytes(malformed);
        assertFalse(broken.isValid());
        MachineOverviewClient.clear();
    }
}
