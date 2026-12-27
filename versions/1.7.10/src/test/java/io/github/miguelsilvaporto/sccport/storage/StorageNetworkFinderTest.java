package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;

import org.junit.jupiter.api.Test;

class StorageNetworkFinderTest {

    @Test
    void excludesFurnacesAndOtherSidedInventories() {
        assertFalse(StorageNetworkFinder.isStorageInventory(new TileEntityFurnace()));
        assertFalse(StorageNetworkFinder.isStorageInventory(new SidedTileEntity()));
        assertFalse(StorageNetworkFinder.isStorageInventory(null));
    }

    @Test
    void includesPlainInventoriesAndChests() {
        assertTrue(StorageNetworkFinder.isStorageInventory(new TileEntityChest()));
        assertTrue(StorageNetworkFinder.isStorageInventory(new PlainTileEntity()));
    }

    private static class PlainTileEntity extends TileEntity implements IInventory {

        @Override
        public int getSizeInventory() {
            return 0;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return null;
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {}

        @Override
        public String getInventoryName() {
            return "plain";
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
            return false;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return false;
        }
    }

    private static class SidedTileEntity extends PlainTileEntity implements ISidedInventory {

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            return new int[0];
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return false;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return false;
        }
    }
}
