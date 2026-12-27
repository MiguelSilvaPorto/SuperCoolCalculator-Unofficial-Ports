package io.github.miguelsilvaporto.sccport.fluid;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Simple in-memory inventory for fluid container tests. */
final class TestInventory implements IInventory {

    private final ItemStack[] slots;
    private final int stackLimit;
    private final boolean[] refused;
    int markDirtyCalls;
    int setCalls;
    int failSetSlot = -1;
    boolean ignoreSet;
    boolean mergeIntoZero;

    TestInventory(int size) {
        this(size, 64);
    }

    TestInventory(int size, int stackLimit) {
        this.slots = new ItemStack[size];
        this.stackLimit = stackLimit;
        this.refused = new boolean[size];
    }

    TestInventory refuse(int slot) {
        refused[slot] = true;
        return this;
    }

    TestInventory put(int slot, ItemStack stack) {
        slots[slot] = stack;
        return this;
    }

    ItemStack get(int slot) {
        return slots[slot];
    }

    ItemStack[] snapshot() {
        ItemStack[] copy = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            copy[i] = slots[i] == null ? null : slots[i].copy();
        }
        return copy;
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
        setCalls++;
        if (index == failSetSlot) {
            throw new IllegalStateException("set failure");
        }
        if (ignoreSet) {
            return;
        }
        slots[index] = stack;
    }

    @Override
    public String getInventoryName() {
        return "test-fluid-inventory";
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
        return !refused[index];
    }
}
