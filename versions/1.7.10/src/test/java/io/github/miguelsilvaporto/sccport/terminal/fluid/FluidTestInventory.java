package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** In-memory inventory for fluid terminal tests. */
class FluidTestInventory implements IInventory {

    private final ItemStack[] slots;
    private final Set<Integer> refusedSlots = new HashSet<Integer>();
    private final int stackLimit;
    boolean throwOnRead;
    boolean throwOnWrite;
    boolean throwOnMarkDirty;
    int throwAfterWrites;
    int writes;
    int markDirtyCalls;

    FluidTestInventory(int size) {
        this(size, 64);
    }

    FluidTestInventory(int size, int stackLimit) {
        this.slots = new ItemStack[size];
        this.stackLimit = stackLimit;
    }

    FluidTestInventory refuse(int slot) {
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

    int countNonEmpty() {
        int count = 0;
        for (ItemStack slot : slots) {
            if (slot != null && slot.getItem() != null && slot.stackSize > 0) {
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
        if (throwOnRead) {
            throw new IllegalStateException("read throws");
        }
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
        if (throwOnWrite || (throwAfterWrites > 0 && writes >= throwAfterWrites)) {
            writes++;
            throw new IllegalStateException("write throws");
        }
        writes++;
        slots[index] = stack;
    }

    @Override
    public String getInventoryName() {
        return "fluid_test";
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
        if (throwOnMarkDirty) {
            throw new IllegalStateException("markDirty throws");
        }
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
