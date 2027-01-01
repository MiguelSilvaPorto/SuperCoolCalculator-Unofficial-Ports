package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.network.CraftingActionMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridRequestMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTransferMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class CraftingMessagesTest {

    @Test
    void aDragCarriesAllNineSlots() {
        for (int slots : new int[] { 0x003, 0x0FF, 0x100, 0x1FF }) {
            ByteBuf buf = Unpooled.buffer();
            CraftingActionMessage.spread(1, 2, 3, slots, 1)
                .toBytes(buf);
            CraftingActionMessage read = new CraftingActionMessage();
            read.fromBytes(buf);
            assertTrue(read.isValid());
            assertEquals(CraftingActionMessage.ACTION_SPREAD, read.getAction());
            assertEquals(slots, read.getSpreadSlots());
            assertEquals(1, read.getButton());
        }
    }

    @Test
    void actionMessageRoundTripsAllFields() {
        ByteBuf buf = Unpooled.buffer();
        new CraftingActionMessage(-4, 70, 9, CraftingActionMessage.ACTION_CLEAR, 5, 1, true).toBytes(buf);
        CraftingActionMessage read = new CraftingActionMessage();
        read.fromBytes(buf);
        assertTrue(read.isValid());
        assertEquals(-4, read.getX());
        assertEquals(70, read.getY());
        assertEquals(9, read.getZ());
        assertEquals(CraftingActionMessage.ACTION_CLEAR, read.getAction());
        assertEquals(5, read.getSlot());
        assertEquals(1, read.getButton());
        assertTrue(read.isShift());
    }

    @Test
    void actionMessageRejectsTruncatedAndTrailingBuffers() {
        ByteBuf valid = Unpooled.buffer();
        new CraftingActionMessage(1, 2, 3, CraftingActionMessage.ACTION_GRID, 0, 0, false).toBytes(valid);
        int bytes = valid.readableBytes();

        ByteBuf truncated = Unpooled.buffer();
        truncated.writeBytes(valid.copy(), 0, bytes - 1);
        CraftingActionMessage truncatedRead = new CraftingActionMessage();
        truncatedRead.fromBytes(truncated);
        assertFalse(truncatedRead.isValid());

        ByteBuf trailing = valid.copy();
        trailing.writeByte(1);
        CraftingActionMessage trailingRead = new CraftingActionMessage();
        trailingRead.fromBytes(trailing);
        assertFalse(trailingRead.isValid());

        CraftingActionMessage emptyRead = new CraftingActionMessage();
        emptyRead.fromBytes(Unpooled.buffer());
        assertFalse(emptyRead.isValid());
    }

    @Test
    void transferMessageRoundTripsNineEmptyTargetsAndRequiresAllSlots() {
        ByteBuf buf = Unpooled.buffer();
        new CraftingTransferMessage(2, 3, 4, null).toBytes(buf);
        CraftingTransferMessage read = new CraftingTransferMessage();
        read.fromBytes(buf);
        assertTrue(read.isValid());
        assertEquals(2, read.getX());
        assertEquals(3, read.getY());
        assertEquals(4, read.getZ());
        ItemStack[] targets = read.getTargets();
        assertEquals(CraftingGridState.SLOTS, targets.length);
        for (ItemStack target : targets) {
            assertNull(target);
        }

        ByteBuf shortBuf = Unpooled.buffer();
        shortBuf.writeInt(1);
        shortBuf.writeInt(2);
        shortBuf.writeInt(3);
        for (int i = 0; i < CraftingGridState.SLOTS - 1; i++) {
            shortBuf.writeShort(-1);
        }
        CraftingTransferMessage shortRead = new CraftingTransferMessage();
        shortRead.fromBytes(shortBuf);
        assertFalse(shortRead.isValid());
    }

    @Test
    void gridSyncMessageRoundTripsCoordinatesRevisionAndEmptyStacks() {
        ByteBuf buf = Unpooled.buffer();
        new CraftingGridSyncMessage(1, 2, 3, 99L, new ItemStack[CraftingGridState.SLOTS], null).toBytes(buf);
        CraftingGridSyncMessage read = new CraftingGridSyncMessage();
        read.fromBytes(buf);
        assertTrue(read.isValid());
        assertEquals(1, read.getX());
        assertEquals(2, read.getY());
        assertEquals(3, read.getZ());
        assertEquals(99L, read.getRevision());
        assertNull(read.getResult());
        for (int i = 0; i < CraftingGridState.SLOTS; i++) {
            assertNull(read.getGridStack(i));
        }
        assertNull(read.getGridStack(-1));
        assertNull(read.getGridStack(9));

        CraftingGridSyncMessage empty = new CraftingGridSyncMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());
    }

    @Test
    void gridRequestMessageRoundTripsAndValidates() {
        ByteBuf buf = Unpooled.buffer();
        new CraftingGridRequestMessage(5, 6, 7).toBytes(buf);
        CraftingGridRequestMessage read = new CraftingGridRequestMessage();
        read.fromBytes(buf);
        assertTrue(read.isValid());
        assertEquals(5, read.getX());
        assertEquals(6, read.getY());
        assertEquals(7, read.getZ());

        ByteBuf trailing = Unpooled.buffer();
        new CraftingGridRequestMessage(1, 2, 3).toBytes(trailing);
        trailing.writeByte(0);
        CraftingGridRequestMessage trailingRead = new CraftingGridRequestMessage();
        trailingRead.fromBytes(trailing);
        assertFalse(trailingRead.isValid());
    }
}
