package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TerminalMessageTest {

    @Test
    void clickMessageRoundTripsFields() {
        ByteBuf buf = Unpooled.buffer();
        TerminalClickMessage out = new TerminalClickMessage(
            10,
            64,
            -7,
            TerminalClick.AREA_STORAGE,
            TerminalClick.BUTTON_RIGHT,
            true,
            -1,
            null);
        out.toBytes(buf);
        TerminalClickMessage in = new TerminalClickMessage();
        in.fromBytes(buf);

        assertTrue(in.isValid());
        assertEquals(10, in.getX());
        assertEquals(64, in.getY());
        assertEquals(-7, in.getZ());
        assertEquals(TerminalClick.AREA_STORAGE, in.getArea());
        assertEquals(TerminalClick.BUTTON_RIGHT, in.getButton());
        assertTrue(in.isShift());
        assertEquals(-1, in.getSlot());
        assertNull(in.getTargetStack());
    }

    @Test
    void clickMessageKeepsAbsurdNumbersAndUnknownItemForHandlerValidation() {
        ItemStack unknown = new ItemStack(new Item(), 1, 3);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", "v");
        unknown.stackTagCompound = tag;
        ByteBuf buf = Unpooled.buffer();
        TerminalClickMessage out = new TerminalClickMessage(0, 0, 0, 77, 99, false, 500, unknown);
        out.toBytes(buf);
        TerminalClickMessage in = new TerminalClickMessage();
        in.fromBytes(buf);

        assertTrue(in.isValid());
        assertEquals(77, in.getArea());
        assertEquals(99, in.getButton());
        assertEquals(500, in.getSlot());
        // The test item is not registered, so the server cannot resolve it and sees no target.
        assertNull(in.getTargetStack());
    }

    @Test
    void clickMessageMarksMalformedBuffersInvalidInsteadOfThrowing() {
        TerminalClickMessage empty = new TerminalClickMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());

        ByteBuf valid = Unpooled.buffer();
        new TerminalClickMessage(1, 2, 3, 0, 0, false, -1, null).toBytes(valid);
        ByteBuf truncated = Unpooled.buffer();
        truncated.writeBytes(valid.copy(), 0, valid.readableBytes() - 1);
        TerminalClickMessage truncatedMessage = new TerminalClickMessage();
        truncatedMessage.fromBytes(truncated);
        assertFalse(truncatedMessage.isValid());

        ByteBuf trailing = valid.copy();
        trailing.writeByte(1);
        TerminalClickMessage trailingMessage = new TerminalClickMessage();
        trailingMessage.fromBytes(trailing);
        assertFalse(trailingMessage.isValid());
    }

    @Test
    void listMessageRoundTripsChunks() {
        byte[] data = new byte[] { 1, 2, 3, 4, 5 };
        ByteBuf buf = Unpooled.buffer();
        TerminalListMessage out = new TerminalListMessage(1, 2, 3, 9, 1, 3, true, true, data);
        out.toBytes(buf);
        TerminalListMessage in = new TerminalListMessage();
        in.fromBytes(buf);

        assertTrue(in.isValid());
        assertEquals(1, in.getX());
        assertEquals(2, in.getY());
        assertEquals(3, in.getZ());
        assertEquals(9, in.getSequence());
        assertEquals(1, in.getChunkIndex());
        assertEquals(3, in.getChunkCount());
        assertTrue(in.hasNetwork());
        assertTrue(in.isLimitReached());
        assertArrayEquals(data, in.getData());
    }

    @Test
    void listMessageRejectsInvalidChunkHeadersLengthsAndTrailingBytes() {
        TerminalListMessage empty = new TerminalListMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());

        ByteBuf badChunkCount = Unpooled.buffer();
        writeListHeader(badChunkCount, 0, 0, true, false, 0);
        TerminalListMessage badCountMessage = new TerminalListMessage();
        badCountMessage.fromBytes(badChunkCount);
        assertFalse(badCountMessage.isValid());

        ByteBuf badChunkIndex = Unpooled.buffer();
        writeListHeader(badChunkIndex, 3, 3, true, false, 0);
        TerminalListMessage badIndexMessage = new TerminalListMessage();
        badIndexMessage.fromBytes(badChunkIndex);
        assertFalse(badIndexMessage.isValid());

        ByteBuf negativeLength = Unpooled.buffer();
        writeListHeader(negativeLength, 0, 1, true, false, -1);
        TerminalListMessage negativeMessage = new TerminalListMessage();
        negativeMessage.fromBytes(negativeLength);
        assertFalse(negativeMessage.isValid());

        ByteBuf hugeLength = Unpooled.buffer();
        writeListHeader(hugeLength, 0, 1, true, false, TerminalListMessage.MAX_DATA_BYTES + 1);
        TerminalListMessage hugeMessage = new TerminalListMessage();
        hugeMessage.fromBytes(hugeLength);
        assertFalse(hugeMessage.isValid());

        ByteBuf shortData = Unpooled.buffer();
        writeListHeader(shortData, 0, 1, true, false, 10);
        shortData.writeByte(1);
        TerminalListMessage shortMessage = new TerminalListMessage();
        shortMessage.fromBytes(shortData);
        assertFalse(shortMessage.isValid());

        ByteBuf valid = Unpooled.buffer();
        new TerminalListMessage(0, 0, 0, 1, 0, 1, true, false, new byte[] { 7 }).toBytes(valid);
        valid.writeByte(1);
        TerminalListMessage trailingMessage = new TerminalListMessage();
        trailingMessage.fromBytes(valid);
        assertFalse(trailingMessage.isValid());
    }

    @Test
    void readingMessageRoundTripsProgressAndRejectsMalformedBuffers() {
        ByteBuf buf = Unpooled.buffer();
        new TerminalReadingMessage(1, 64, -2, true, 37).toBytes(buf);
        TerminalReadingMessage in = new TerminalReadingMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(1, in.getX());
        assertEquals(64, in.getY());
        assertEquals(-2, in.getZ());
        assertTrue(in.isReading());
        assertEquals(37, in.getPercent());

        ByteBuf badPercent = Unpooled.buffer();
        badPercent.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeBoolean(true)
            .writeInt(101);
        TerminalReadingMessage bad = new TerminalReadingMessage();
        bad.fromBytes(badPercent);
        assertFalse(bad.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new TerminalReadingMessage(0, 0, 0, true, 0).toBytes(trailing);
        trailing.writeByte(1);
        TerminalReadingMessage withTrailing = new TerminalReadingMessage();
        withTrailing.fromBytes(trailing);
        assertFalse(withTrailing.isValid());
    }

    private static void writeListHeader(ByteBuf buf, int chunkIndex, int chunkCount, boolean hasNetwork,
        boolean limitReached, int length) {
        buf.writeInt(0);
        buf.writeInt(0);
        buf.writeInt(0);
        buf.writeInt(1);
        buf.writeInt(chunkIndex);
        buf.writeInt(chunkCount);
        buf.writeBoolean(hasNetwork);
        buf.writeBoolean(limitReached);
        buf.writeInt(length);
    }
}
