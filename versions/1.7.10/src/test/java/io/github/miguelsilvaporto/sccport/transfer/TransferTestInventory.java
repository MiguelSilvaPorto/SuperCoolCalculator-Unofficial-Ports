package io.github.miguelsilvaporto.sccport.transfer;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** In-memory inventory with read/write counters and configurable failures for engine tests. */
class TransferTestInventory implements IInventory {

    final ItemStack[] slots;
    final int stackLimit;
    final Set<Integer> refusedSlots = new HashSet<Integer>();
    long reads;
    long writes;
    int markDirtyCalls;
    long throwReadAt = -1;
    long throwWriteAt = -1;
    long validityCalls;
    long throwValidityAt = -1;

    TransferTestInventory(int size) {
        this(size, 64);
    }

    TransferTestInventory(int size, int stackLimit) {
        this.slots = new ItemStack[size];
        this.stackLimit = stackLimit;
    }

    TransferTestInventory refuse(int slot) {
        refusedSlots.add(Integer.valueOf(slot));
        return this;
    }

    void put(int slot, ItemStack stack) {
        slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack.copy();
    }

    ItemStack[] snapshot() {
        ItemStack[] copy = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            copy[i] = slots[i] == null ? null : slots[i].copy();
        }
        return copy;
    }

    void resetCounters() {
        reads = 0;
        writes = 0;
        markDirtyCalls = 0;
        validityCalls = 0;
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        long call = reads++;
        if (throwReadAt >= 0 && call == throwReadAt) {
            throw new RuntimeException("read failure in test inventory");
        }
        return slots[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack stack = slots[slot];
        if (stack == null || count <= 0) {
            return null;
        }
        int taken = Math.min(count, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = taken;
        if (taken >= stack.stackSize) {
            slots[slot] = null;
        } else {
            ItemStack left = stack.copy();
            left.stackSize = stack.stackSize - taken;
            slots[slot] = left;
        }
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return slots[slot];
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        long call = writes++;
        if (throwWriteAt >= 0 && call == throwWriteAt) {
            throw new RuntimeException("write failure in test inventory");
        }
        slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack.copy();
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
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        long call = validityCalls++;
        if (throwValidityAt >= 0 && call == throwValidityAt) {
            throw new RuntimeException("validity failure in test inventory");
        }
        return !refusedSlots.contains(Integer.valueOf(slot));
    }
}
