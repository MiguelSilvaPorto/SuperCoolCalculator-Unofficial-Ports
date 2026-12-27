package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TerminalSyncMessageTest {

    @Test
    void deltaMessageRoundTripsFields() {
        ByteBuf buf = Unpooled.buffer();
        byte[] data = new byte[] { 4, 5, 6 };
        TerminalDeltaMessage out = new TerminalDeltaMessage(1, 2, 3, 7, 8, true, false, data);
        out.toBytes(buf);
        TerminalDeltaMessage in = new TerminalDeltaMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(1, in.getX());
        assertEquals(2, in.getY());
        assertEquals(3, in.getZ());
        assertEquals(7, in.getBaseVersion());
        assertEquals(8, in.getVersion());
        assertTrue(in.hasNetwork());
        assertFalse(in.isLimitReached());
        assertArrayEquals(data, in.getData());
    }

    @Test
    void deltaMessageRejectsMalformedBuffers() {
        TerminalDeltaMessage empty = new TerminalDeltaMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());

        ByteBuf tooLong = Unpooled.buffer();
        new TerminalDeltaMessage(0, 0, 0, 1, 2, true, false, new byte[] { 1 }).toBytes(tooLong);
        tooLong.clear();
        tooLong.writeInt(0);
        tooLong.writeInt(0);
        tooLong.writeInt(0);
        tooLong.writeInt(1);
        tooLong.writeInt(2);
        tooLong.writeBoolean(true);
        tooLong.writeBoolean(false);
        tooLong.writeBoolean(false);
        tooLong.writeInt(TerminalDeltaMessage.MAX_DATA_BYTES + 1);
        TerminalDeltaMessage tooLongMessage = new TerminalDeltaMessage();
        tooLongMessage.fromBytes(tooLong);
        assertFalse(tooLongMessage.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new TerminalDeltaMessage(0, 0, 0, 1, 2, true, false, new byte[] { 1 }).toBytes(trailing);
        trailing.writeByte(9);
        TerminalDeltaMessage trailingMessage = new TerminalDeltaMessage();
        trailingMessage.fromBytes(trailing);
        assertFalse(trailingMessage.isValid());
    }

    @Test
    void resyncMessageRoundTripsAndRejectsExtraBytes() {
        ByteBuf buf = Unpooled.buffer();
        new TerminalResyncMessage(10, 64, -7).toBytes(buf);
        TerminalResyncMessage in = new TerminalResyncMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(10, in.getX());
        assertEquals(64, in.getY());
        assertEquals(-7, in.getZ());

        ByteBuf trailing = Unpooled.buffer();
        new TerminalResyncMessage(0, 0, 0).toBytes(trailing);
        trailing.writeByte(1);
        TerminalResyncMessage bad = new TerminalResyncMessage();
        bad.fromBytes(trailing);
        assertFalse(bad.isValid());

        TerminalResyncMessage empty = new TerminalResyncMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());
    }
}
