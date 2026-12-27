package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Bulk view of an ordinary {@link IInventory}; each slot holds at most the usual stack limit. */
final class InventoryBulkStorage implements BulkStorage {

    private final IInventory inventory;

    InventoryBulkStorage(IInventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public int getSlotCount() {
        return inventory.getSizeInventory();
    }

    @Override
    public ItemStack getPrototype(int slot) {
        ItemStack stack = inventory.getStackInSlot(slot);
        if (!isNonEmpty(stack)) {
            return null;
        }
        return stack.copy();
    }

    @Override
    public long getCount(int slot) {
        ItemStack stack = inventory.getStackInSlot(slot);
        return isNonEmpty(stack) ? stack.stackSize : 0L;
    }

    @Override
    public boolean isOccupied(int slot) {
        return isNonEmpty(inventory.getStackInSlot(slot));
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSlotCount() || !isNonEmpty(stack)) {
            return false;
        }
        return inventory.isItemValidForSlot(slot, stack.copy());
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSlotCount() || stack == null || stack.getItem() == null) {
            return 0L;
        }
        return Math.max(0, Math.min(inventory.getInventoryStackLimit(), stack.getMaxStackSize()));
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (slot < 0 || slot >= getSlotCount() || amount <= 0 || !isNonEmpty(stack)) {
            return 0L;
        }
        ItemStack existing = inventory.getStackInSlot(slot);
        boolean occupied = isNonEmpty(existing);
        if (occupied) {
            ItemKey key = ItemKey.of(stack);
            if (key == null || !key.matches(existing)) {
                return 0L;
            }
        }
        int limit = (int) getCapacity(slot, stack);
        if (limit <= 0) {
            return 0L;
        }
        int current = occupied ? existing.stackSize : 0;
        if (current >= limit) {
            return 0L;
        }
        if (!inventory.isItemValidForSlot(slot, stack.copy())) {
            return 0L;
        }
        long moved = Math.min(amount, (long) limit - current);
        if (moved <= 0) {
            return 0L;
        }
        if (!simulate) {
            if (occupied) {
                ItemStack updated = existing.copy();
                updated.stackSize = current + (int) moved;
                inventory.setInventorySlotContents(slot, updated);
            } else {
                ItemStack placed = stack.copy();
                placed.stackSize = (int) moved;
                inventory.setInventorySlotContents(slot, placed);
            }
        }
        return moved;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (slot < 0 || slot >= getSlotCount() || amount <= 0 || prototype == null || prototype.getItem() == null) {
            return 0L;
        }
        ItemStack existing = inventory.getStackInSlot(slot);
        if (!isNonEmpty(existing)) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null || !key.matches(existing)) {
            return 0L;
        }
        long taken = Math.min(amount, (long) existing.stackSize);
        if (taken <= 0) {
            return 0L;
        }
        if (!simulate) {
            if (taken == existing.stackSize) {
                inventory.setInventorySlotContents(slot, null);
            } else {
                ItemStack reduced = existing.copy();
                reduced.stackSize = existing.stackSize - (int) taken;
                inventory.setInventorySlotContents(slot, reduced);
            }
        }
        return taken;
    }

    @Override
    public boolean isVoid(int slot) {
        return false;
    }

    @Override
    public boolean isCreative(int slot) {
        return false;
    }

    @Override
    public void markDirty() {
        inventory.markDirty();
    }

    @Override
    public Object getStorageIdentity() {
        return inventory;
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }
}
