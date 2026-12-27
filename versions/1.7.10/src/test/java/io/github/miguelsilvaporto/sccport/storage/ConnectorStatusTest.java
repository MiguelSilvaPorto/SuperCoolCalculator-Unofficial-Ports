package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConnectorStatusTest {

    private Item itemA;

    @BeforeEach
    void setUp() {
        StorageAccess.resetFailuresForTests();
        NetworkCache.clear();
        itemA = TestItems.item(64);
    }

    private static ConnectorRef ref(FakeStorageWorld world, int x, int y, int z, int facing) {
        ConnectorState state = new ConnectorState();
        state.setFacing(facing);
        return new ConnectorRef(world, x, y, z, -1, state, new ConnectorRef.Lifecycle() {

            @Override
            public boolean alive() {
                return true;
            }

            @Override
            public void changed() {}
        });
    }

    @Test
    void chestReportsUsedItemsAndCapacity() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        chest.setInventorySlotContents(5, TestItems.stack(itemA, 20));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, chest);
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.OK, result.reason());
        assertEquals(30L, result.fillUsed());
        assertEquals(27L * 64L, result.fillTotal());
    }

    @Test
    void emptyChestIsStillReady() {
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, new TileEntityChest());
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.OK, result.reason());
        assertEquals(0L, result.fillUsed());
        assertEquals(1728L, result.fillTotal());
    }

    @Test
    void targetWithoutInventoryIsNoContainer() {
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, new TileEntity());
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.NO_CONTAINER, result.reason());
        assertEquals(0L, result.fillUsed());
        assertEquals(0L, result.fillTotal());
    }

    @Test
    void targetInUnloadedChunkIsUnloaded() {
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, new TileEntityChest());
        world.unload(0, 0, 0);
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.UNLOADED, result.reason());
    }

    @Test
    void sideWithNoAccessibleSlotsIsRefused() {
        FakeSidedInventory target = new FakeSidedInventory(2);
        target.put(0, TestItems.stack(itemA, 5));
        // The connector at x=1 faces west, touching the east side (5) of the target.
        target.accessibleOn(ForgeDirection.EAST.ordinal());
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, target);
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.REFUSED, result.reason());
        assertEquals(0L, result.fillUsed());
        assertEquals(0L, result.fillTotal());
    }

    @Test
    void foreignInventoryThatThrowsIsForeignError() {
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, new ThrowingInventoryTile());
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.FOREIGN_ERROR, result.reason());
        assertEquals(0L, result.fillUsed());
        assertEquals(0L, result.fillTotal());
    }

    @Test
    void foreignInventoryThatThrowsWhileInspectingIsForeignError() {
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, new ThrowingSizeTile());
        ConnectorStatus.Result result = ConnectorStatus.inspect(ref(world, 1, 0, 0, ForgeDirection.WEST.ordinal()));
        assertEquals(ConnectorStatus.Reason.FOREIGN_ERROR, result.reason());
    }

    @Test
    void missingConnectorIsNoContainer() {
        ConnectorStatus.Result result = ConnectorStatus.inspect(null);
        assertEquals(ConnectorStatus.Reason.NO_CONTAINER, result.reason());
    }

    private static class InventoryTile extends TileEntity implements IInventory {

        protected final ItemStack[] slots = new ItemStack[2];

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
            return null;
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
            return "test";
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

    private static final class ThrowingInventoryTile extends InventoryTile {

        @Override
        public ItemStack getStackInSlot(int index) {
            throw new IllegalStateException("broken storage");
        }
    }

    private static final class ThrowingSizeTile extends InventoryTile {

        @Override
        public int getSizeInventory() {
            throw new IllegalStateException("broken storage");
        }
    }
}
