package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** View of the 36 main player inventory slots (hotbar and backpack, without armor or cursor). */
public final class PlayerMainInventory implements IInventory {

    public static final int SIZE = 36;

    private final InventoryPlayer inventory;

    public PlayerMainInventory(InventoryPlayer inventory) {
        if (inventory == null) {
            throw new IllegalArgumentException("inventory");
        }
        this.inventory = inventory;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= SIZE) {
            throw new IndexOutOfBoundsException("player inventory slot " + index);
        }
    }

    @Override
    public int getSizeInventory() {
        return SIZE;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        checkIndex(index);
        return inventory.mainInventory[index];
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        checkIndex(index);
        ItemStack stack = inventory.mainInventory[index];
        if (stack == null) {
            return null;
        }
        ItemStack result;
        if (stack.stackSize <= count) {
            result = stack;
            inventory.mainInventory[index] = null;
        } else {
            result = stack.splitStack(count);
            if (stack.stackSize <= 0) {
                inventory.mainInventory[index] = null;
            }
        }
        inventory.markDirty();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        checkIndex(index);
        ItemStack stack = inventory.mainInventory[index];
        inventory.mainInventory[index] = null;
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        checkIndex(index);
        if (stack != null && stack.stackSize <= 0) {
            stack = null;
        }
        inventory.mainInventory[index] = stack;
        inventory.markDirty();
    }

    @Override
    public String getInventoryName() {
        return inventory.getInventoryName();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return inventory.getInventoryStackLimit();
    }

    @Override
    public void markDirty() {
        inventory.markDirty();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return inventory.isUseableByPlayer(player);
    }

    @Override
    public void openInventory() {
        inventory.openInventory();
    }

    @Override
    public void closeInventory() {
        inventory.closeInventory();
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        checkIndex(index);
        return inventory.isItemValidForSlot(index, stack);
    }
}
