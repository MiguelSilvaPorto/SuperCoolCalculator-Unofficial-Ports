package io.github.miguelsilvaporto.sccport.iface;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** In-memory inventory with read/write counters and configurable failures for Interface tests. */
final class IfaceTestInventory implements IInventory {

    final ItemStack[] slots;
    final int stackLimit;
    final Set<Integer> refusedSlots = new HashSet<Integer>();
    long reads;
    long writes;
    long validityCalls;
    long throwReadAt = -1;
    long throwWriteAt = -1;
    long throwValidityAt = -1;
    boolean throwSize;
    int markDirtyCalls;

    IfaceTestInventory(int size) {
        this(size, 64);
    }

    IfaceTestInventory(int size, int stackLimit) {
        this.slots = new ItemStack[size];
        this.stackLimit = stackLimit;
    }

    IfaceTestInventory refuse(int slot) {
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
        validityCalls = 0;
    }

    void clearThrows() {
        throwReadAt = -1;
        throwWriteAt = -1;
        throwValidityAt = -1;
        throwSize = false;
    }

    @Override
    public int getSizeInventory() {
        if (throwSize) {
            throw new RuntimeException("size requested");
        }
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        reads++;
        if (reads == throwReadAt) {
            throw new RuntimeException("read " + slot);
        }
        ItemStack stack = slots[slot];
        return stack == null ? null : stack.copy();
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
        ItemStack stack = slots[slot];
        return stack == null ? null : stack.copy();
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        writes++;
        if (writes == throwWriteAt) {
            throw new RuntimeException("write " + slot);
        }
        slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack.copy();
    }

    @Override
    public String getInventoryName() {
        return "iface_test";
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
        validityCalls++;
        if (validityCalls == throwValidityAt) {
            throw new RuntimeException("validity " + slot);
        }
        return !refusedSlots.contains(Integer.valueOf(slot));
    }
}
