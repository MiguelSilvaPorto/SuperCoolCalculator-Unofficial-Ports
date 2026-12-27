package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Adapter that makes a {@link BulkStorage} usable through the legacy {@link IInventory} API. */
public abstract class BulkInventory implements IInventory, BulkStorage {

    @Override
    public final void contentChanged() {
        markDirty();
    }

    @Override
    public int getSizeInventory() {
        return getSlotCount();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= getSlotCount() || isCreative(slot)) {
            return null;
        }
        ItemStack prototype = getPrototype(slot);
        long count = getCount(slot);
        if (prototype == null || prototype.getItem() == null || count <= 0) {
            return null;
        }
        ItemStack result = prototype.copy();
        result.stackSize = (int) Math.min(Integer.MAX_VALUE, count);
        return result;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= getSlotCount() || amount <= 0) {
            return null;
        }
        ItemStack prototype = getPrototype(slot);
        if (prototype == null || prototype.getItem() == null) {
            return null;
        }
        long moved = extract(slot, prototype, amount, false);
        if (moved <= 0) {
            return null;
        }
        markDirty();
        ItemStack result = prototype.copy();
        result.stackSize = (int) Math.min(Integer.MAX_VALUE, moved);
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return getStackInSlot(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSlotCount() || isCreative(slot)) {
            return;
        }
        ItemStack current = getPrototype(slot);
        long currentCount = getCount(slot);
        boolean changed = false;
        if (current != null && currentCount > 0) {
            changed = extract(slot, current, currentCount, false) > 0;
        }
        if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
            changed |= insert(slot, stack, stack.stackSize, false) > 0;
        }
        if (changed) {
            markDirty();
        }
    }

    @Override
    public String getInventoryName() {
        return "bulk";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return Integer.MAX_VALUE;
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
        return slot >= 0 && slot < getSlotCount() && canInsert(slot, stack);
    }
}
