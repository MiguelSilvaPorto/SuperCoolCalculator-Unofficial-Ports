package io.github.miguelsilvaporto.sccport.craft;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Small in-memory inventory for the crafting tests. */
final class TestInventory implements IInventory {

    private final ItemStack[] slots;
    private final Set<Integer> refusedSlots = new HashSet<Integer>();
    private final int stackLimit;
    int markDirtyCalls;

    TestInventory(int size) {
        this(size, 64);
    }

    TestInventory(int size, int stackLimit) {
        this.slots = new ItemStack[size];
        this.stackLimit = stackLimit;
    }

    TestInventory refuse(int slot) {
        refusedSlots.add(Integer.valueOf(slot));
        return this;
    }

    void put(int slot, ItemStack stack) {
        slots[slot] = stack;
    }

    ItemStack[] snapshot() {
        ItemStack[] copy = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            copy[i] = slots[i] == null ? null : slots[i].copy();
        }
        return copy;
    }

    int emptySlots() {
        int count = 0;
        for (ItemStack slot : slots) {
            if (slot == null || slot.stackSize <= 0) {
                count++;
            }
        }
        return count;
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slots[slot];
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack stack = slots[index];
        if (stack == null) {
            return null;
        }
        ItemStack result;
        if (stack.stackSize <= count) {
            result = stack;
            slots[index] = null;
        } else {
            result = stack.splitStack(count);
            if (stack.stackSize <= 0) {
                slots[index] = null;
            }
        }
        markDirty();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = slots[index];
        slots[index] = null;
        return stack;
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
        return stackLimit;
    }

    @Override
    public void markDirty() {
        markDirtyCalls++;
    }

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
        return !refusedSlots.contains(Integer.valueOf(index));
    }
}
