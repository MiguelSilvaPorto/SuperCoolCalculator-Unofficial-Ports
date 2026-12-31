package io.github.miguelsilvaporto.sccport.processing;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** A machine of another mod: every face reaches its own slots, every slot has its own rule. */
class SidedTestMachine extends TileEntity implements ISidedInventory {

    enum Slot {
        /** Takes what the machine works on; pipes may also take it out again, like many machines allow. */
        INPUT,
        /** Only the machine fills it. */
        OUTPUT,
        /** Neither filled nor emptied by pipes, but reachable: an upgrade or a battery. */
        CLOSED
    }

    final ItemStack[] slots;
    final Slot[] kinds;
    final int[][] faces = new int[6][];
    final Set<Item> accepted = new HashSet<Item>();
    boolean throwsOnNull;
    boolean throwsAlways;

    SidedTestMachine(Slot... kinds) {
        this.kinds = kinds;
        this.slots = new ItemStack[kinds.length];
        int[] all = new int[kinds.length];
        for (int i = 0; i < all.length; i++) {
            all[i] = i;
        }
        for (int face = 0; face < 6; face++) {
            faces[face] = all;
        }
    }

    SidedTestMachine accept(Item... items) {
        for (Item item : items) {
            accepted.add(item);
        }
        return this;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return faces[side];
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return kinds[slot] == Slot.INPUT && accepted.contains(stack.getItem());
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        if (throwsAlways || throwsOnNull && stack == null) {
            throw new NullPointerException("stack");
        }
        return kinds[slot] != Slot.CLOSED;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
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
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack current = slots[slot];
        if (current == null) {
            return null;
        }
        if (current.stackSize <= count) {
            slots[slot] = null;
            return current;
        }
        return current.splitStack(count);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        slots[slot] = stack;
    }

    @Override
    public String getInventoryName() {
        return "sided_test_machine";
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
}
