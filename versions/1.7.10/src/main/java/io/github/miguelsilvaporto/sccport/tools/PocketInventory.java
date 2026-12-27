/*
 * Part of Super Cool Calculator (Unofficial Port).
 * IInventory view that reads and writes the pocket stack's NBT directly, with no cache.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Inventory slots of one Stellar Pocket item, always backed by its ItemStack NBT. */
public final class PocketInventory implements IInventory {

    private final ItemStack pocket;

    public PocketInventory(ItemStack pocket) {
        this.pocket = pocket;
    }

    public ItemStack pocket() {
        return pocket;
    }

    @Override
    public int getSizeInventory() {
        return StellarPocket.size(pocket);
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return StellarPocket.getSlot(pocket, index);
    }

    @Override
    public ItemStack decrStackSize(int index, int amount) {
        int size = getSizeInventory();
        if (index < 0 || index >= size || amount <= 0) {
            return null;
        }
        ItemStack stack = StellarPocket.getSlot(pocket, index);
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        int remaining = stack.stackSize - take;
        if (remaining <= 0) {
            StellarPocket.setSlot(pocket, index, null);
        } else {
            ItemStack rest = stack.copy();
            rest.stackSize = remaining;
            StellarPocket.setSlot(pocket, index, rest);
        }
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        // Closing the window must never remove items from the pocket.
        return null;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= getSizeInventory()) {
            return;
        }
        if (stack == null || stack.stackSize <= 0) {
            StellarPocket.setSlot(pocket, index, null);
            return;
        }
        ItemStack copy = stack.copy();
        if (StellarPocket.setSlot(pocket, index, copy)) {
            return;
        }
        // Keep the caller's stack untouched when the pocket refuses it.
    }

    @Override
    public String getInventoryName() {
        return "container.stellar_pocket";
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
        return StellarPocket.isPocket(pocket);
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return index >= 0 && index < getSizeInventory() && StellarPocket.fits(stack);
    }
}
