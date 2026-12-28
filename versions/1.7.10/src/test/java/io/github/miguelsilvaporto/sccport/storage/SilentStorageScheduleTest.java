package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

/** Storages that never announce changes are read in turns, learned per source. */
class SilentStorageScheduleTest {

    /** A tile entity whose markDirty does nothing, as many machines and modded storages do. */
    static final class SilentTile extends TileEntity implements IInventory {

        final ItemStack[] slots;
        long reads;

        SilentTile(int size) {
            slots = new ItemStack[size];
        }

        void put(int slot, ItemStack stack) {
            slots[slot] = stack;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            reads++;
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack stack = slots[slot];
            if (stack == null) {
                return null;
            }
            ItemStack result = stack.copy();
            int moved = Math.min(amount, stack.stackSize);
            result.stackSize = moved;
            stack.stackSize -= moved;
            if (stack.stackSize <= 0) {
                slots[slot] = null;
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            slots[slot] = stack;
        }

        @Override
        public String getInventoryName() {
            return "silent";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }

    private final Item item = new Item().setMaxStackSize(64);

    private static NetworkView viewWith(FakeStorageWorld world) {
        world.cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        return NetworkScanner.scan(world, 0, 0, 0);
    }

    @Test
    void silentStorageIsReadInCheapRoundsAndSoonWhileAWindowIsOpen() {
        SilentTile tile = new SilentTile(27);
        tile.put(0, new ItemStack(item, 5));
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, tile);
        NetworkView view = viewWith(world);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));
        tile.reads = 0L;

        view.advanceRefresh(1L);
        assertTrue(tile.reads > 0L, "the first idle round reads the source");
        long firstTurn = tile.reads;

        // No change: it rests between cheap rounds instead of being read every tick.
        tile.reads = 0L;
        for (int tick = 2; tick <= NetworkView.IDLE_REST_TICKS; tick++) {
            view.advanceRefresh(tick);
        }
        assertEquals(0L, tile.reads, "the idle round rests after finishing");

        tile.put(0, new ItemStack(item, 9));
        view.advanceRefresh(NetworkView.IDLE_REST_TICKS + 1L);
        assertTrue(tile.reads > 0L, "the next idle round reads the change");
        assertEquals(
            Long.valueOf(9L),
            view.list()
                .get(key));

        // Opening a window makes a silent storage be seen within one second.
        view.windowOpened("terminal");
        tile.reads = 0L;
        tile.put(0, new ItemStack(item, 11));
        int ticksToSee = 0;
        while (view.list()
            .get(key)
            .longValue() != 11L && ticksToSee < 20) {
            ticksToSee++;
            view.advanceRefresh(NetworkView.IDLE_REST_TICKS + 1L + ticksToSee);
        }
        assertTrue(ticksToSee <= 20, "window open read it within a second: " + ticksToSee);
        assertTrue(firstTurn > 0L);
    }

    @Test
    void aSourceThatAnnouncedAChangeIsStillReadOnTheIdleRoundAndWithinASecondOnDemand() {
        SilentTile tile = new SilentTile(27);
        tile.put(0, new ItemStack(item, 5));
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, tile);
        NetworkView view = viewWith(world);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));
        view.advanceRefresh(1L);
        tile.reads = 0L;

        // The notice arrives (a connector beside the source heard a change); reading it proves
        // that this source announces changes.
        tile.put(0, new ItemStack(item, 6));
        view.noticeAt(1, 0, 0);
        view.advanceRefresh(2L);
        assertTrue(tile.reads > 0L, "the announced change was read");
        assertEquals(
            Long.valueOf(6L),
            view.list()
                .get(key));
        tile.reads = 0L;

        int ticksToSee = 0;
        while (view.list()
            .get(key)
            .longValue() != 7L && ticksToSee < NetworkView.IDLE_REST_TICKS + 8L) {
            ticksToSee++;
            if (ticksToSee == 1) {
                tile.put(0, new ItemStack(item, 7));
            }
            view.advanceRefresh(2L + ticksToSee);
        }
        assertEquals(
            Long.valueOf(7L),
            view.list()
                .get(key),
            "a source that announced once is still read by the idle round");

        view.windowOpened("terminal");
        tile.reads = 0L;
        tile.put(0, new ItemStack(item, 9));
        int waited = 0;
        while (view.list()
            .get(key)
            .longValue() != 9L && waited < 20) {
            waited++;
            view.advanceRefresh(2L + NetworkView.IDLE_REST_TICKS + 8L + waited);
        }
        assertEquals(
            Long.valueOf(9L),
            view.list()
                .get(key),
            "an in-place change is read within one second while a window is open");
        assertTrue(waited <= 20, "seen after " + waited + " ticks");
    }
}
