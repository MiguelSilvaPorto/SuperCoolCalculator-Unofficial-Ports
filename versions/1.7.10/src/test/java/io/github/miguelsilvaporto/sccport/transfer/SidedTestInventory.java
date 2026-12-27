package io.github.miguelsilvaporto.sccport.transfer;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;

/** Sided version of the test inventory with per-side access, insert and extract rules. */
class SidedTestInventory extends TransferTestInventory implements ISidedInventory {

    private final int[][] accessibleBySide = new int[6][];
    private final Set<Long> blockedInsert = new HashSet<Long>();
    private final Set<Long> blockedExtract = new HashSet<Long>();

    SidedTestInventory(int size) {
        super(size);
    }

    SidedTestInventory(int size, int stackLimit) {
        super(size, stackLimit);
    }

    SidedTestInventory setAccessible(int side, int... slots) {
        accessibleBySide[side] = slots.clone();
        return this;
    }

    SidedTestInventory blockInsert(int side, int slot) {
        blockedInsert.add(Long.valueOf(key(side, slot)));
        return this;
    }

    SidedTestInventory blockExtract(int side, int slot) {
        blockedExtract.add(Long.valueOf(key(side, slot)));
        return this;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        if (side < 0 || side >= 6 || accessibleBySide[side] == null) {
            int[] all = new int[slots.length];
            for (int i = 0; i < all.length; i++) {
                all[i] = i;
            }
            return all;
        }
        return accessibleBySide[side].clone();
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return !blockedInsert.contains(Long.valueOf(key(side, slot)));
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return !blockedExtract.contains(Long.valueOf(key(side, slot)));
    }

    private static long key(int side, int slot) {
        return (long) side * 10000L + slot;
    }
}
