package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TransferCalculatorWindowTest {

    private static TransferActionMessage roundTrip(TransferActionMessage message) {
        ByteBuf buffer = Unpooled.buffer();
        message.toBytes(buffer);
        TransferActionMessage loaded = new TransferActionMessage();
        loaded.fromBytes(buffer);
        buffer.release();
        return loaded;
    }

    @Test
    void actionMessageRoundTripsEveryFieldIncludingItemNbt() {
        Item item = stackable();
        ItemStack stack = tagged(stack(item, 4, 2), "kind", "x");
        TransferActionMessage message = new TransferActionMessage(
            10,
            64,
            -3,
            TransferActionMessage.SET_FILTER,
            1,
            7,
            -9,
            stack);
        TransferActionMessage loaded = roundTrip(message);
        assertTrue(loaded.isValid());
        assertEquals(10, loaded.x());
        assertEquals(64, loaded.y());
        assertEquals(-3, loaded.z());
        assertEquals(TransferActionMessage.SET_FILTER, loaded.action());
        assertEquals(1, loaded.a());
        assertEquals(7, loaded.b());
        assertEquals(-9, loaded.c());
        assertNotNull(loaded.stack());
        assertEquals(ItemKey.of(tagged(stack(item, 1, 2), "kind", "x")), ItemKey.of(loaded.stack()));
        assertEquals("x", loaded.stack().stackTagCompound.getString("kind"));
        assertEquals(1, loaded.stack().stackSize, "counts from the wire are clamped to one");
    }

    @Test
    void syncMessageRoundTripsNbtState() {
        NBTTagCompound state = new NBTTagCompound();
        state.setString("tier", "red_dwarf");
        state.setInteger("facing", 5);
        state.setString("state", "working");
        state.setString("targetBlock", "minecraft:chest");
        state.setInteger("revision", 42);
        TransferSyncMessage message = new TransferSyncMessage(7, 1, 2, 3, -1, state);
        ByteBuf buffer = Unpooled.buffer();
        message.toBytes(buffer);
        TransferSyncMessage loaded = new TransferSyncMessage();
        loaded.fromBytes(buffer);
        buffer.release();
        assertTrue(loaded.isValid());
        assertEquals(7, loaded.dimension());
        assertEquals(1, loaded.x());
        assertEquals(2, loaded.y());
        assertEquals(3, loaded.z());
        assertEquals(-1, loaded.side());
        assertEquals(
            "red_dwarf",
            loaded.state()
                .getString("tier"));
        assertEquals(
            "working",
            loaded.state()
                .getString("state"));
        assertEquals(
            42,
            loaded.state()
                .getInteger("revision"));
    }

    @Test
    void clientStateParsesSnapshotAndRemovesItByKey() {
        TransferClientState.clear();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.setRedstone(RedstoneMode.HIGH);
        settings.importList()
            .setFilter(4, stack(stackable(), 1));
        settings.importList()
            .setKeep(4, 12);
        NBTTagCompound state = settings.writeToNBT();
        state.setString("state", "idle");
        state.setString("tier", "blue_giant");
        state.setInteger("facing", 3);
        state.setString("targetBlock", "minecraft:furnace");
        TransferClientState.put(new TransferSyncMessage(2, 5, 6, 7, -1, state));
        TransferClientState.Snapshot snapshot = TransferClientState.get(2, 5, 6, 7, -1);
        assertNotNull(snapshot);
        assertEquals(
            TransferMode.BOTH,
            snapshot.settings()
                .mode());
        assertEquals(
            RedstoneMode.HIGH,
            snapshot.settings()
                .redstone());
        assertNotNull(
            snapshot.settings()
                .importList()
                .getFilter(4));
        assertEquals(
            12,
            snapshot.settings()
                .importList()
                .getKeep(4));
        assertEquals("idle", snapshot.status());
        assertEquals(SccTier.BLUE_GIANT, snapshot.tier());
        assertEquals(3, snapshot.facing());
        assertEquals("minecraft:furnace", snapshot.targetBlock());
        assertNull(TransferClientState.get(2, 5, 6, 8, -1));
        TransferClientState.clear();
        assertNull(TransferClientState.get(2, 5, 6, 7, -1));
    }

    @Test
    void invalidActionsAndArgumentsAreRejectedWithoutChangingSettings() {
        TileEntityTransferCalculator tile = new TileEntityTransferCalculator(SccTier.BASIC);
        int revision = tile.syncRevision();

        assertFalse(new TransferActionMessage(0, 0, 0, 999, 0, 0, 0, null).applyTo(tile));
        assertFalse(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 5, 0, 0, stack(stackable(), 1))
                .applyTo(tile));
        assertFalse(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, 27, 0, stack(stackable(), 1))
                .applyTo(tile));
        assertFalse(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, -1, 0, stack(stackable(), 1))
                .applyTo(tile));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_SIDE, 9, 0, 0, null).applyTo(tile));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_SIDE, 0, 9, 0, null).applyTo(tile));
        assertFalse(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_ALL_SIDES, -1, 0, 0, null).applyTo(tile));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.SIDES_OFF, 3, 0, 0, null).applyTo(tile));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.SIDES_AUTO, 3, 0, 0, null).applyTo(tile));
        assertFalse(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_EXACT, 0, 0, 0, null).applyTo(tile));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_DENY, 0, 0, 0, null).applyTo(tile));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.ADJUST_KEEP, 0, 0, 5, null).applyTo(tile));
        assertEquals(revision, tile.syncRevision());
        assertNull(
            tile.settings()
                .importList()
                .getFilter(0));
    }

    @Test
    void filterActionsNeverTouchTheCarriedStackAndRespectEveryLimit() {
        Item item = stackable();
        TileEntityTransferCalculator tile = new TileEntityTransferCalculator(SccTier.BASIC);
        ItemStack carried = stack(item, 7);
        TransferActionMessage set = new TransferActionMessage(
            0,
            0,
            0,
            TransferActionMessage.SET_FILTER,
            0,
            0,
            0,
            carried);
        int revision = tile.syncRevision();
        assertTrue(set.applyTo(tile));
        assertTrue(tile.syncRevision() > revision);
        assertEquals(7, carried.stackSize, "the ghost slot never takes the carried stack");
        assertNotNull(
            tile.settings()
                .importList()
                .getFilter(0));
        assertEquals(
            1,
            tile.settings()
                .importList()
                .getFilter(0).stackSize);
        assertFalse(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, 1, 0, stack(item, 1))
                .applyTo(tile));

        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_EXACT, 0, 0, 0, null).applyTo(tile));
        assertTrue(
            tile.settings()
                .importList()
                .isExact(0));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_EXACT, 0, 0, 0, null).applyTo(tile));
        assertFalse(
            tile.settings()
                .importList()
                .isExact(0));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_DENY, 0, 0, 0, null).applyTo(tile));
        assertTrue(
            tile.settings()
                .importList()
                .isDenied(0));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_DENY, 0, 0, 0, null).applyTo(tile));

        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.ADJUST_KEEP, 0, 0, 50, null).applyTo(tile));
        assertEquals(
            50,
            tile.settings()
                .importList()
                .getKeep(0));
        assertTrue(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.ADJUST_KEEP, 0, 0, 100000, null).applyTo(tile));
        assertEquals(
            FilterList.KEEP_MAX,
            tile.settings()
                .importList()
                .getKeep(0));
        assertTrue(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.ADJUST_KEEP, 0, 0, -100000, null).applyTo(tile));
        assertEquals(
            0,
            tile.settings()
                .importList()
                .getKeep(0));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.ADJUST_KEEP, 0, 0, 0, null).applyTo(tile));

        // Clearing keeps the carried stack untouched and clears every flag of the slot.
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, 0, 0, null).applyTo(tile));
        assertNull(
            tile.settings()
                .importList()
                .getFilter(0));
        assertFalse(new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, 0, 0, null).applyTo(tile));
        assertEquals(7, carried.stackSize);
    }

    @Test
    void modeRedstoneSidesAndTogglesApplyThroughTheServerMessage() {
        TileEntityTransferCalculator tile = new TileEntityTransferCalculator(SccTier.BASIC);
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_MODE, 0, 0, 0, null).applyTo(tile));
        assertEquals(
            TransferMode.EXPORT,
            tile.settings()
                .mode());
        assertTrue(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_REDSTONE, 0, 0, 0, null).applyTo(tile));
        assertEquals(
            RedstoneMode.HIGH,
            tile.settings()
                .redstone());
        assertTrue(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_BLACKLIST, 0, 0, 0, null).applyTo(tile));
        assertTrue(
            tile.settings()
                .importBlacklist());
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_CRAFT, 0, 0, 0, null).applyTo(tile));
        assertTrue(
            tile.settings()
                .craftExports());
        assertTrue(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_ENERGY, 0, 0, 0, null).applyTo(tile));
        assertTrue(
            tile.settings()
                .energyMode());
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_QUIET, 0, 0, 0, null).applyTo(tile));
        assertFalse(
            tile.settings()
                .quiet());

        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_SIDE, 0, 2, 0, null).applyTo(tile));
        assertEquals(
            SideModes.IN,
            tile.settings()
                .sides()
                .get(0, 2));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_SIDE, 0, 2, 0, null).applyTo(tile));
        assertEquals(
            SideModes.OUT,
            tile.settings()
                .sides()
                .get(0, 2));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_SIDE, 0, 2, 1, null).applyTo(tile));
        assertEquals(
            SideModes.IN,
            tile.settings()
                .sides()
                .get(0, 2));
        assertTrue(
            new TransferActionMessage(0, 0, 0, TransferActionMessage.CYCLE_ALL_SIDES, 1, 0, 0, null).applyTo(tile));
        assertTrue(
            tile.settings()
                .sides()
                .manual(1));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.SIDES_OFF, 1, 0, 0, null).applyTo(tile));
        assertEquals(
            SideModes.OFF,
            tile.settings()
                .sides()
                .get(1, 0));
        assertTrue(new TransferActionMessage(0, 0, 0, TransferActionMessage.SIDES_AUTO, 1, 0, 0, null).applyTo(tile));
        assertFalse(
            tile.settings()
                .sides()
                .manual(1));
    }

    @Test
    void fluidToggleActionOnlyChangesFluidContainers() {
        final Item bucket = stackable();
        final Item normal = stackable();
        FilterFluids.setLookup(stack -> {
            if (stack != null && stack.getItem() == bucket) {
                return io.github.miguelsilvaporto.sccport.fluid.FluidKey
                    .of(new net.minecraftforge.fluids.Fluid("window_test_fluid"), null);
            }
            return null;
        });
        try {
            TileEntityTransferCalculator tile = new TileEntityTransferCalculator(SccTier.BASIC);
            assertTrue(
                new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, 0, 0, stack(bucket, 1))
                    .applyTo(tile));
            assertTrue(
                new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_FLUID, 0, 0, 0, null).applyTo(tile));
            assertTrue(
                tile.settings()
                    .importList()
                    .isFluid(0));
            assertTrue(
                new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_FLUID, 0, 0, 0, null).applyTo(tile));
            assertFalse(
                tile.settings()
                    .importList()
                    .isFluid(0));
            assertTrue(
                new TransferActionMessage(0, 0, 0, TransferActionMessage.SET_FILTER, 0, 1, 0, stack(normal, 1))
                    .applyTo(tile));
            assertFalse(
                new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_FLUID, 0, 1, 0, null).applyTo(tile));
            assertFalse(
                new TransferActionMessage(0, 0, 0, TransferActionMessage.TOGGLE_FLUID, 0, 9, 0, null).applyTo(tile));
        } finally {
            FilterFluids.setLookup(null);
        }
    }

    @Test
    void truncatedWireMessageIsMarkedInvalidInsteadOfThrowing() {
        TransferActionMessage message = new TransferActionMessage();
        ByteBuf empty = Unpooled.buffer();
        message.fromBytes(empty);
        empty.release();
        assertFalse(message.isValid());
        assertNull(message.stack());
    }
}
