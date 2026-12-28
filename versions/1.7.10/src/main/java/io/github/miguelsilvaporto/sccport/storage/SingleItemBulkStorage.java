package io.github.miguelsilvaporto.sccport.storage;

import java.util.Set;

import net.minecraft.item.ItemStack;

/** Adapts a single-item storage of arbitrary size to {@link BulkStorage}. */
final class SingleItemBulkStorage extends BulkInventory implements GuardedStorage {

    private final SingleItemStorageAccess access;
    private final FailureTracker failures;
    private boolean hidden;

    SingleItemBulkStorage(SingleItemStorageAccess access) {
        this.access = access;
        this.failures = new FailureTracker(
            access == null ? "single-item"
                : access.getClass()
                    .getName());
    }

    void countOnce(Set<Object> seen, StorageAccess.ItemVisibility visibility) {
        hidden = false;
        if (seen == null) {
            return;
        }
        ItemStack prototype = getPrototype(0);
        if (prototype != null && visibility != null && visibility.hidden(prototype)) {
            hidden = true;
            return;
        }
        Object identity = getStorageIdentity();
        if (identity != null && !seen.add(identity)) {
            hidden = true;
        }
    }

    @Override
    public boolean isSlotHidden(int slot) {
        return slot == 0 && hidden;
    }

    @Override
    public int getSlotCount() {
        return 1;
    }

    @Override
    public ItemStack getPrototype(int slot) {
        if (slot != 0 || hidden || failures.hasFailure()) {
            return null;
        }
        try {
            ItemStack prototype = access.getPrototype();
            if (prototype == null || prototype.getItem() == null) {
                return null;
            }
            ItemStack copy = prototype.copy();
            if (copy.stackSize <= 0) {
                copy.stackSize = 1;
            }
            return copy;
        } catch (RuntimeException e) {
            failures.fail(e);
            return null;
        } catch (LinkageError e) {
            failures.fail(e);
            return null;
        }
    }

    @Override
    public long getCount(int slot) {
        if (slot != 0 || hidden || failures.hasFailure()) {
            return 0L;
        }
        return rawCount();
    }

    @Override
    public long getRawCount(int slot) {
        if (slot != 0 || failures.hasFailure()) {
            return 0L;
        }
        return rawCount();
    }

    private long rawCount() {
        try {
            if (access.getPrototype() == null) {
                return 0L;
            }
            return Math.max(0L, access.getCount());
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
    }

    @Override
    public ItemStack getRawPrototype(int slot) {
        if (slot != 0 || failures.hasFailure()) {
            return null;
        }
        return rawPrototype();
    }

    private ItemStack rawPrototype() {
        try {
            ItemStack prototype = access.getPrototype();
            if (prototype == null || prototype.getItem() == null) {
                return null;
            }
            ItemStack copy = prototype.copy();
            if (copy.stackSize <= 0) {
                copy.stackSize = 1;
            }
            return copy;
        } catch (RuntimeException e) {
            failures.fail(e);
            return null;
        } catch (LinkageError e) {
            failures.fail(e);
            return null;
        }
    }

    @Override
    public boolean isOccupied(int slot) {
        return slot == 0 && !hidden && getPrototype(0) != null;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (slot != 0 || hidden
            || failures.hasFailure()
            || stack == null
            || stack.getItem() == null
            || stack.stackSize <= 0) {
            return false;
        }
        try {
            if (access.isCreative()) {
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
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (slot != 0 || stack == null || stack.getItem() == null) {
            return 0L;
        }
        try {
            return Math.max(0L, access.getCapacity(stack));
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (slot != 0 || amount <= 0L || failures.hasFailure() || !canInsert(0, stack)) {
            return 0L;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return 0L;
        }
        ItemStack prototype;
        long current;
        long capacity;
        try {
            prototype = access.getPrototype();
            current = prototype == null ? 0L : Math.max(0L, access.getCount());
            capacity = getCapacity(0, stack);
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
        if (failures.hasFailure()) {
            return 0L;
        }
        long room = capacity - current;
        if (room <= 0L) {
            return 0L;
        }
        long accepted = Math.min(amount, room);
        if (accepted <= 0L) {
            return 0L;
        }
        if (simulate) {
            return accepted;
        }
        long beforeTotal = prototype != null && prototype.getItem() != null && key.matches(prototype) ? current : 0L;
        ItemStack stored = prototype == null ? stack.copy() : prototype.copy();
        if (stored.stackSize <= 0) {
            stored.stackSize = 1;
        }
        long expected = current + accepted;
        Throwable caught = null;
        try {
            access.setStoredItem(stored, expected);
        } catch (RuntimeException e) {
            caught = e;
            failures.fail(e);
        } catch (LinkageError e) {
            caught = e;
            failures.fail(e);
        }
        long afterTotal;
        try {
            ItemStack afterPrototype = access.getPrototype();
            afterTotal = afterPrototype != null && afterPrototype.getItem() != null && key.matches(afterPrototype)
                ? Math.max(0L, access.getCount())
                : 0L;
        } catch (RuntimeException e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        } catch (LinkageError e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        }
        if (caught == null && !failures.hasFailure() && afterTotal == beforeTotal + accepted) {
            return accepted;
        }
        long delta = afterTotal - beforeTotal;
        if (delta < 0L || delta > accepted) {
            if (caught == null) {
                failures.fail(new IllegalStateException("single-item insert changed " + delta + " items"));
            }
            return delta < 0L ? 0L : Math.min(delta, accepted);
        }
        return delta;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (slot != 0 || amount <= 0L || prototype == null || prototype.getItem() == null || failures.hasFailure()) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return 0L;
        }
        ItemStack stored;
        long available;
        try {
            stored = access.getPrototype();
            if (stored == null || stored.getItem() == null || !key.matches(stored)) {
                return 0L;
            }
            available = Math.max(0L, access.getCount());
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
        long taken = Math.min(amount, available);
        if (taken <= 0L) {
            return 0L;
        }
        if (simulate) {
            return taken;
        }
        Throwable caught = null;
        try {
            access.setStoredItem(stored.copy(), available - taken);
        } catch (RuntimeException e) {
            caught = e;
            failures.fail(e);
        } catch (LinkageError e) {
            caught = e;
            failures.fail(e);
        }
        long afterTotal;
        try {
            ItemStack afterPrototype = access.getPrototype();
            afterTotal = afterPrototype != null && afterPrototype.getItem() != null && key.matches(afterPrototype)
                ? Math.max(0L, access.getCount())
                : 0L;
        } catch (RuntimeException e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        } catch (LinkageError e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        }
        long removed = available - afterTotal;
        if (caught == null && !failures.hasFailure() && removed == taken) {
            return taken;
        }
        if (removed < 0L || removed > taken) {
            if (caught == null) {
                failures.fail(new IllegalStateException("single-item extract changed " + removed + " items"));
            }
            return removed < 0L ? 0L : Math.min(removed, taken);
        }
        return removed;
    }

    @Override
    public boolean isVoid(int slot) {
        try {
            return access.isVoid();
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public boolean isCreative(int slot) {
        try {
            return access.isCreative();
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public void markDirty() {
        try {
            access.markDirty();
        } catch (RuntimeException e) {
            failures.fail(e);
        } catch (LinkageError e) {
            failures.fail(e);
        }
    }

    @Override
    public Object getStorageIdentity() {
        try {
            Object identity = access.getIdentity();
            return identity == null ? access : identity;
        } catch (RuntimeException e) {
            failures.fail(e);
            return access;
        } catch (LinkageError e) {
            failures.fail(e);
            return access;
        }
    }

    @Override
    public void beginOperation() {
        failures.clear();
    }

    @Override
    public Throwable takeFailure() {
        return failures.take();
    }

    @Override
    public String getStorageTypeName() {
        return failures.typeName();
    }
}
