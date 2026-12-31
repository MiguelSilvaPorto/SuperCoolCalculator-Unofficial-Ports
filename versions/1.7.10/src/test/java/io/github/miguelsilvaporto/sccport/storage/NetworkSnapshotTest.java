package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

class NetworkSnapshotTest {

    private static final class CountingInventory extends TileEntity implements IInventory {

        private final ItemStack[] slots;
        int reads;

        CountingInventory(int size) {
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
            return slots[slot] == null ? null : slots[slot].copy();
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack stack = slots[slot];
            if (stack == null) {
                return null;
            }
            ItemStack result = stack.copy();
            result.stackSize = Math.min(amount, stack.stackSize);
            stack.stackSize -= result.stackSize;
            if (stack.stackSize <= 0) {
                slots[slot] = null;
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            slots[slot] = stack == null ? null : stack.copy();
        }

        @Override
        public String getInventoryName() {
            return "counting";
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

    @Test
    void oneUnmodifiableSnapshotIsSharedAndItsVersionRisesOnEveryChange() {
        Item item = TestItems.item(64);
        CountingInventory chest = new CountingInventory(27);
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, chest)
            .cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(net.minecraftforge.common.util.ForgeDirection.EAST.ordinal(), new ConnectorState());
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        Map<ItemKey, Long> snapshot = view.list();
        for (int reader = 0; reader < 10; reader++) {
            assertSame(snapshot, view.list());
        }
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put(ItemKey.of(TestItems.stack(item, 1)), 1L));

        long version = view.version();
        chest.setInventorySlotContents(0, TestItems.stack(item, 7));
        assertEquals(
            Long.valueOf(7L),
            view.list()
                .get(ItemKey.of(TestItems.stack(item, 1))));
        assertSame(snapshot, view.list());
        assertTrue(view.version() > version, "external change did not raise the snapshot version");

        version = view.version();
        view.extract(ItemKey.of(TestItems.stack(item, 1)), 3, false);
        assertSame(snapshot, view.list());
        assertTrue(view.version() > version);
        assertEquals(Long.valueOf(4L), snapshot.get(ItemKey.of(TestItems.stack(item, 1))));
    }

    @Test
    void foreignStorageIsLookedAtWithABudgetInTurns() {
        Item item = TestItems.item(64);
        CountingInventory big = new CountingInventory(4000);
        big.put(3999, TestItems.stack(item, 1));
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, big)
            .cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(net.minecraftforge.common.util.ForgeDirection.EAST.ordinal(), new ConnectorState());
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        Map<ItemKey, Long> snapshot = view.list();
        assertEquals(Long.valueOf(1L), snapshot.get(key), "the first listing sees the chest");

        long version = view.version();
        big.reads = 0;
        big.put(3999, TestItems.stack(item, 5));
        view.list();
        int firstReads = big.reads;
        assertTrue(firstReads > 0, "one turn reads a bounded part of the foreign storage");
        assertTrue(
            firstReads <= 2 * NetworkView.REFRESH_SLOT_BUDGET,
            "one turn read " + firstReads + " slots, over the budget");
        assertTrue(firstReads < 4000, "the whole 4000-slot storage was scanned in one turn");

        boolean updated = false;
        for (int turn = 0; turn < 200 && !updated; turn++) {
            big.reads = 0;
            Map<ItemKey, Long> listed = view.list();
            assertTrue(big.reads <= 2 * NetworkView.REFRESH_SLOT_BUDGET);
            updated = Long.valueOf(5L)
                .equals(listed.get(key));
            assertSame(snapshot, listed);
        }
        assertTrue(updated, "the change at slot 3999 was never reached in turns");
        assertTrue(view.version() > version);
    }
}
