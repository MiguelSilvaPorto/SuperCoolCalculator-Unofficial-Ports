package io.github.miguelsilvaporto.sccport.storage;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** Configurable sided inventory tile used by the side-rule and network tests. */
final class FakeSidedInventory extends TileEntity implements ISidedInventory {

    private final ItemStack[] slots;
    private final Map<Integer, int[]> accessible = new HashMap<Integer, int[]>();
    private final Map<Integer, Set<Integer>> deniedInsert = new HashMap<Integer, Set<Integer>>();
    private final Map<Integer, Set<Integer>> deniedExtract = new HashMap<Integer, Set<Integer>>();

    FakeSidedInventory(int size) {
        slots = new ItemStack[size];
    }

    FakeSidedInventory accessibleOn(int side, int... indices) {
        accessible.put(Integer.valueOf(side), indices);
        return this;
    }

    FakeSidedInventory denyInsert(int side, int... indices) {
        deniedInsert.computeIfAbsent(Integer.valueOf(side), k -> new HashSet<Integer>());
        for (int index : indices) {
            deniedInsert.get(Integer.valueOf(side))
                .add(Integer.valueOf(index));
        }
        return this;
    }

    FakeSidedInventory denyExtract(int side, int... indices) {
        deniedExtract.computeIfAbsent(Integer.valueOf(side), k -> new HashSet<Integer>());
        for (int index : indices) {
            deniedExtract.get(Integer.valueOf(side))
                .add(Integer.valueOf(index));
        }
        return this;
    }

    FakeSidedInventory put(int slot, ItemStack stack) {
        slots[slot] = stack;
        return this;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        int[] override = accessible.get(Integer.valueOf(side));
        if (override != null) {
            return override.clone();
        }
        int[] all = new int[slots.length];
        for (int i = 0; i < slots.length; i++) {
            all[i] = i;
        }
        return all;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        Set<Integer> denied = deniedInsert.get(Integer.valueOf(side));
        return denied == null || !denied.contains(Integer.valueOf(slot));
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        Set<Integer> denied = deniedExtract.get(Integer.valueOf(side));
        return denied == null || !denied.contains(Integer.valueOf(slot));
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
        return "fake_sided";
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
