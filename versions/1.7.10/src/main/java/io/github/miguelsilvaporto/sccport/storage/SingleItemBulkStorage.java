package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.item.ItemStack;

/** Adapts a single-item storage of arbitrary size to {@link BulkStorage}. */
final class SingleItemBulkStorage extends BulkInventory {

    private final SingleItemStorageAccess access;

    SingleItemBulkStorage(SingleItemStorageAccess access) {
        this.access = access;
    }

    @Override
    public int getSlotCount() {
        return 1;
    }

    @Override
    public ItemStack getPrototype(int slot) {
        ItemStack prototype = access.getPrototype();
        if (prototype == null || prototype.getItem() == null) {
            return null;
        }
        ItemStack copy = prototype.copy();
        if (copy.stackSize <= 0) {
            copy.stackSize = 1;
        }
        return copy;
    }

    @Override
    public long getCount(int slot) {
        if (access.getPrototype() == null) {
            return 0L;
        }
        return Math.max(0L, access.getCount());
    }

    @Override
    public boolean isOccupied(int slot) {
        return access.getPrototype() != null;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (access.isCreative() || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        if (!access.canInsert(stack)) {
            return false;
        }
        ItemStack prototype = access.getPrototype();
        if (prototype == null || prototype.getItem() == null) {
            return true;
        }
        ItemKey key = ItemKey.of(stack);
        return key != null && key.matches(prototype);
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return 0L;
        }
        return Math.max(0L, access.getCapacity(stack));
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (amount <= 0L || !canInsert(0, stack)) {
            return 0L;
        }
        ItemStack prototype = access.getPrototype();
        long current = prototype == null ? 0L : Math.max(0L, access.getCount());
        long capacity = getCapacity(0, stack);
        long room = capacity - current;
        if (room <= 0L) {
            return 0L;
        }
        long accepted = Math.min(amount, room);
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            ItemStack stored = prototype == null ? stack.copy() : prototype.copy();
            if (stored.stackSize <= 0) {
                stored.stackSize = 1;
            }
            access.setStoredItem(stored, current + accepted);
        }
        return accepted;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (amount <= 0L || prototype == null || prototype.getItem() == null) {
            return 0L;
        }
        ItemStack stored = access.getPrototype();
        if (stored == null || stored.getItem() == null) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null || !key.matches(stored)) {
            return 0L;
        }
        long available = Math.max(0L, access.getCount());
        long taken = Math.min(amount, available);
        if (taken <= 0L) {
            return 0L;
        }
        if (!simulate) {
            access.setStoredItem(stored.copy(), available - taken);
        }
        return taken;
    }

    @Override
    public boolean isVoid(int slot) {
        return access.isVoid();
    }

    @Override
    public boolean isCreative(int slot) {
        return access.isCreative();
    }

    @Override
    public void markDirty() {
        access.markDirty();
    }

    @Override
    public Object getStorageIdentity() {
        Object identity = access.getIdentity();
        return identity == null ? access : identity;
    }
}
