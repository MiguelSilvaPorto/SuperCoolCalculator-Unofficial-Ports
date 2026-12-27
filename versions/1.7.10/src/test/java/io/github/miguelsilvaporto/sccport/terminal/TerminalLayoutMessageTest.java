package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TerminalLayoutMessageTest {

    @Test
    void layoutRequestAndSyncRoundTripColumnsAndRows() {
        ByteBuf request = Unpooled.buffer();
        new TerminalLayoutMessage(1, 2, 3, 14, 9).toBytes(request);
        TerminalLayoutMessage decoded = new TerminalLayoutMessage();
        decoded.fromBytes(request);
        assertTrue(decoded.isValid());
        assertEquals(1, decoded.getX());
        assertEquals(2, decoded.getY());
        assertEquals(3, decoded.getZ());
        assertEquals(14, decoded.getColumns());
        assertEquals(9, decoded.getRows());

        ByteBuf sync = Unpooled.buffer();
        new TerminalLayoutSyncMessage(4, 5, 6, 18, 12).toBytes(sync);
        TerminalLayoutSyncMessage synced = new TerminalLayoutSyncMessage();
        synced.fromBytes(sync);
        assertTrue(synced.isValid());
        assertEquals(4, synced.getX());
        assertEquals(5, synced.getY());
        assertEquals(6, synced.getZ());
        assertEquals(18, synced.getColumns());
        assertEquals(12, synced.getRows());
    }

    @Test
    void truncatedOrExtraBytesMarkMessagesInvalid() {
        ByteBuf valid = Unpooled.buffer();
        new TerminalLayoutMessage(1, 2, 3, 9, 6).toBytes(valid);
        ByteBuf truncated = Unpooled.buffer();
        truncated.writeBytes(valid.copy(), 0, valid.readableBytes() - 1);
        TerminalLayoutMessage shortMessage = new TerminalLayoutMessage();
        shortMessage.fromBytes(truncated);
        assertFalse(shortMessage.isValid());

        ByteBuf extra = Unpooled.buffer();
        new TerminalLayoutSyncMessage(1, 2, 3, 9, 6).toBytes(extra);
        extra.writeByte(0);
        TerminalLayoutSyncMessage extraMessage = new TerminalLayoutSyncMessage();
        extraMessage.fromBytes(extra);
        assertFalse(extraMessage.isValid());
    }
}
