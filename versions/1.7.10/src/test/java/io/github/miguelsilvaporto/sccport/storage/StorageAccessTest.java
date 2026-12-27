package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StorageAccessTest {

    private static final int NORMAL_CHEST = 0;
    private static final int TRAPPED_CHEST = 1;

    private Item itemA;
    private Item itemB;

    @BeforeEach
    void setUp() {
        itemA = TestItems.item(64);
        itemB = TestItems.item(64);
    }

    @Test
    void readsDoubleChestAsOneStorageFromEitherHalf() {
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        second.setInventorySlotContents(5, TestItems.stack(itemA, 20));
        second.setInventorySlotContents(26, TestItems.stack(itemB, 7));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, NORMAL_CHEST, first)
            .chest(1, 0, 0, NORMAL_CHEST, second);

        StorageAccess.Storage fromFirst = StorageAccess.at(world, 0, 0, 0, 5);
        StorageAccess.Storage fromSecond = StorageAccess.at(world, 1, 0, 0, 4);
        assertNotNull(fromFirst);
        assertNotNull(fromSecond);
        assertEquals(54, fromFirst.slotCount());
        assertEquals(54, fromSecond.slotCount());
        assertEquals(fromFirst.key(), fromSecond.key());
        assertFalse(fromFirst.isSided());

        Map<ItemKey, Long> items = fromFirst.list();
        assertEquals(2, items.size());
        assertEquals(Long.valueOf(30L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(7L), items.get(ItemKey.of(TestItems.stack(itemB, 1))));

        ItemStack inserted = fromSecond.insert(TestItems.stack(itemA, 40), false);
        assertNull(inserted);
        assertEquals(10, first.getStackInSlot(0).stackSize);
        assertEquals(60, second.getStackInSlot(5).stackSize);

        ItemStack extracted = fromFirst.extract(ItemKey.of(TestItems.stack(itemA, 1)), 70, false);
        assertNotNull(extracted);
        assertEquals(70, extracted.stackSize);
        assertEquals(0L, fromFirst.count(ItemKey.of(TestItems.stack(itemA, 1))));
        assertNull(first.getStackInSlot(0));
        assertNull(second.getStackInSlot(5));
    }

    @Test
    void doubleChestOnlyWhenLoadedAndSameChestType() {
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 5));
        second.setInventorySlotContents(0, TestItems.stack(itemA, 7));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, NORMAL_CHEST, first)
            .chest(1, 0, 0, TRAPPED_CHEST, second);
        StorageAccess.Storage storage = StorageAccess.at(world, 0, 0, 0, 5);
        assertEquals(27, storage.slotCount());
        assertEquals(Long.valueOf(5L), storage.count(ItemKey.of(TestItems.stack(itemA, 1))));

        FakeStorageWorld unloadedHalf = new FakeStorageWorld().chest(0, 0, 0, NORMAL_CHEST, first)
            .chest(1, 0, 0, NORMAL_CHEST, second);
        unloadedHalf.unload(1, 0, 0);
        StorageAccess.Storage single = StorageAccess.at(unloadedHalf, 0, 0, 0, 5);
        assertEquals(27, single.slotCount());
        assertEquals(Long.valueOf(5L), single.count(ItemKey.of(TestItems.stack(itemA, 1))));

        assertNull(StorageAccess.at(world, 0, 1, 0, 0));
        assertNull(StorageAccess.at(unloadedHalf, 1, 0, 0, 0));
    }

    @Test
    void plainChestKeysIgnoreSideButSidedInventoryKeysKeepSide() {
        FakeStorageWorld chestWorld = new FakeStorageWorld().chest(0, 0, 0, NORMAL_CHEST, new TileEntityChest());
        StorageAccess.StorageKey east = StorageAccess.key(chestWorld, 0, 0, 0, 5);
        StorageAccess.StorageKey west = StorageAccess.key(chestWorld, 0, 0, 0, 4);
        assertNotNull(east);
        assertEquals(east, west);

        SidedInventoryTile sided = new SidedInventoryTile(itemA, itemB);
        FakeStorageWorld sidedWorld = new FakeStorageWorld().tile(0, 0, 0, sided);
        StorageAccess.StorageKey top = StorageAccess.key(sidedWorld, 0, 0, 0, 1);
        StorageAccess.StorageKey bottom = StorageAccess.key(sidedWorld, 0, 0, 0, 0);
        assertNotNull(top);
        assertNotNull(bottom);
        assertFalse(top.equals(bottom));
        assertEquals(top, StorageAccess.key(sidedWorld, 0, 0, 0, 1));
    }

    @Test
    void sidedInventoryRespectsAccessibleInsertAndExtractSlots() {
        SidedInventoryTile tile = new SidedInventoryTile(itemA, itemB);
        tile.slots[0] = TestItems.stack(itemA, 10);
        tile.slots[1] = TestItems.stack(itemB, 20);
        tile.slots[2] = TestItems.stack(itemA, 30);
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, tile);

        StorageAccess.Storage top = StorageAccess.at(world, 0, 0, 0, 1);
        assertNotNull(top);
        assertTrue(top.isSided());
        assertEquals(2, top.slotCount());
        Map<ItemKey, Long> topItems = top.list();
        assertEquals(Long.valueOf(10L), topItems.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(20L), topItems.get(ItemKey.of(TestItems.stack(itemB, 1))));

        assertNull(top.extract(ItemKey.of(TestItems.stack(itemA, 1)), 5, false));
        ItemStack extractedB = top.extract(ItemKey.of(TestItems.stack(itemB, 1)), 20, false);
        assertNotNull(extractedB);
        assertEquals(20, extractedB.stackSize);
        assertNull(tile.slots[1]);

        ItemStack remainderA = top.insert(TestItems.stack(itemA, 60), false);
        assertNotNull(remainderA);
        assertEquals(6, remainderA.stackSize);
        assertEquals(64, tile.slots[0].stackSize);
        assertEquals(30, tile.slots[2].stackSize);

        ItemStack remainderB = top.insert(TestItems.stack(itemB, 5), false);
        assertNotNull(remainderB);
        assertEquals(5, remainderB.stackSize);

        StorageAccess.Storage bottom = StorageAccess.at(world, 0, 0, 0, 0);
        assertEquals(1, bottom.slotCount());
        assertEquals(Long.valueOf(30L), bottom.count(ItemKey.of(TestItems.stack(itemA, 1))));
        ItemStack extractedAll = bottom.extract(ItemKey.of(TestItems.stack(itemA, 1)), 40, false);
        assertNotNull(extractedAll);
        assertEquals(30, extractedAll.stackSize);
        assertNull(tile.slots[2]);

        StorageAccess.Storage closedSide = StorageAccess.at(world, 0, 0, 0, 3);
        assertNotNull(closedSide);
        assertEquals(0, closedSide.slotCount());
        ItemStack refused = closedSide.insert(TestItems.stack(itemA, 4), false);
        assertNotNull(refused);
        assertEquals(4, refused.stackSize);
    }

    @Test
    void throwingStorageIsLeftOutWithoutCrashAndLoggedOncePerType() {
        StorageAccess.resetFailuresForTests();
        ThrowingInventoryTile bad = new ThrowingInventoryTile();
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, bad)
            .chest(2, 0, 0, NORMAL_CHEST, new TileEntityChest());
        ((TileEntityChest) world.getTileEntity(2, 0, 0)).setInventorySlotContents(0, TestItems.stack(itemA, 3));

        StorageAccess.Storage badStorage = StorageAccess.at(world, 1, 0, 0, 0);
        assertNotNull(badStorage);
        assertTrue(
            badStorage.list()
                .isEmpty());
        assertTrue(StorageAccess.failureLogged(ThrowingInventoryTile.class));
        assertEquals(1, StorageAccess.failureLogCount(ThrowingInventoryTile.class));
        assertNull(StorageAccess.at(world, 1, 0, 0, 0));
        assertEquals(1, StorageAccess.failureLogCount(ThrowingInventoryTile.class));

        StorageAccess.Storage good = StorageAccess.at(world, 2, 0, 0, 0);
        assertNotNull(good);
        assertEquals(Long.valueOf(3L), good.count(ItemKey.of(TestItems.stack(itemA, 1))));
    }

    @Test
    void writeFailureRollsBackSoNothingIsLostOrDuplicated() {
        StorageAccess.resetFailuresForTests();
        ThrowingSetTile bad = new ThrowingSetTile();
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, bad);
        StorageAccess.Storage storage = StorageAccess.at(world, 0, 0, 0, 0);
        assertNotNull(storage);

        ItemStack input = TestItems.stack(itemA, 100);
        ItemStack remainder = storage.insert(input, false);
        assertNotNull(remainder);
        assertEquals(100, remainder.stackSize);
        assertNull(bad.slots[0]);
        assertNull(bad.slots[1]);
        assertTrue(StorageAccess.failureLogged(ThrowingSetTile.class));
        assertEquals(1, StorageAccess.failureLogCount(ThrowingSetTile.class));
        assertNull(StorageAccess.at(world, 0, 0, 0, 0));

        StorageAccess.resetFailuresForTests();
        ThrowingExtractSetTile extractBad = new ThrowingExtractSetTile();
        extractBad.slots[0] = TestItems.stack(itemA, 10);
        extractBad.slots[1] = TestItems.stack(itemA, 10);
        FakeStorageWorld extractWorld = new FakeStorageWorld().tile(0, 0, 0, extractBad);
        StorageAccess.Storage extractStorage = StorageAccess.at(extractWorld, 0, 0, 0, 0);
        assertNotNull(extractStorage);
        assertNull(extractStorage.extract(ItemKey.of(TestItems.stack(itemA, 1)), 20, false));
        assertEquals(10, extractBad.slots[0].stackSize);
        assertEquals(10, extractBad.slots[1].stackSize);
        assertTrue(StorageAccess.failureLogged(ThrowingExtractSetTile.class));
    }

    @Test
    void nonInventoryAndUnloadedTargetsAreNull() {
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, new TileEntity());
        assertNull(StorageAccess.at(world, 0, 0, 0, 0));
        assertNull(StorageAccess.at(world, 0, 1, 0, 0));
        assertNull(StorageAccess.at(null, 0, 0, 0, 0));
    }

    private static final class SidedInventoryTile extends TileEntity implements IInventory, ISidedInventory {

        private final Item itemA;
        private final Item itemB;
        private final ItemStack[] slots = new ItemStack[3];

        private SidedInventoryTile(Item itemA, Item itemB) {
            this.itemA = itemA;
            this.itemB = itemB;
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            if (side == 1) {
                return new int[] { 0, 1 };
            }
            if (side == 0) {
                return new int[] { 2 };
            }
            return new int[0];
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            if (side == 1 && slot == 1) {
                return false;
            }
            return stack != null && stack.getItem() != null;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            if (side == 1 && slot == 0) {
                return false;
            }
            return stack != null && stack.getItem() != null;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= count) {
                slots[index] = null;
            } else {
                stack.stackSize -= count;
            }
            return stack;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return slots[index];
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "sided";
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
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }

    private static class SimpleTile extends TileEntity implements IInventory {

        protected ItemStack[] slots = new ItemStack[2];

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= count) {
                slots[index] = null;
            } else {
                stack.stackSize -= count;
            }
            return stack;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return slots[index];
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "simple";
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
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }

    private static final class ThrowingInventoryTile extends SimpleTile {

        @Override
        public ItemStack getStackInSlot(int index) {
            throw new IllegalStateException("broken storage");
        }
    }

    private static final class ThrowingSetTile extends SimpleTile {

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (index == 1) {
                throw new IllegalStateException("cannot write slot 1");
            }
            slots[index] = stack;
        }
    }

    private static final class ThrowingExtractSetTile extends SimpleTile {

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (index == 1) {
                throw new IllegalStateException("cannot clear slot 1");
            }
            slots[index] = stack;
        }
    }
}
