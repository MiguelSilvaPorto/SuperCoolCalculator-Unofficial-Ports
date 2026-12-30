package io.github.miguelsilvaporto.sccport.storage;

import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;

/**
 * Bulk view of an ordinary {@link IInventory}. Each slot holds at most the inventory's stack limit;
 * an inventory that declares a limit above a normal stack (such as the Infinity Chest) is treated
 * as bulk storage up to {@link Integer#MAX_VALUE}.
 *
 * <p>
 * Every write is read back. Some mods merge into another slot, swap stack sizes or silently ignore
 * a write; the accepted amount is therefore taken from what really changed in the inventory, never
 * from the requested amount. A failing foreign call is caught, reconciled and recorded so the
 * storage is left out for the rest of the operation.
 */
final class InventoryBulkStorage extends BulkInventory implements GuardedStorage {

    private final IInventory inventory;
    private final Object identity;
    private final ISidedInventory sided;
    private final int side;
    private final FailureTracker failures;

    private boolean slotsInitialized;
    private boolean slotsValid;
    private int[] accessibleSlots;
    private int slotCount;

    private boolean stackLimitInitialized;
    private boolean stackLimitValid;
    private long stackLimit;

    private ItemKey trackedKey;
    private long trackedTotal;
    private boolean trackedValid;

    /** Slots whose stack was counted through another connector; null when nothing is left out. */
    private boolean[] countedElsewhere;
    private boolean[] countedChecked;
    private Set<Object> countedSeen;
    private StorageAccess.ItemVisibility countedVisibility;

    InventoryBulkStorage(IInventory inventory) {
        this(inventory, inventory, null, 0);
    }

    InventoryBulkStorage(IInventory inventory, Object identity) {
        this(inventory, identity, null, 0);
    }

    InventoryBulkStorage(IInventory inventory, int side) {
        this(inventory, inventory, inventory instanceof ISidedInventory ? (ISidedInventory) inventory : null, side);
    }

    private InventoryBulkStorage(IInventory inventory, Object identity, ISidedInventory sided, int side) {
        this.inventory = inventory;
        this.identity = identity;
        this.sided = sided;
        this.side = side;
        this.failures = new FailureTracker(
            inventory == null ? "unknown"
                : inventory.getClass()
                    .getName());
    }

    @Override
    public void beginOperation() {
        trackedValid = false;
        failures.clear();
        if (!slotsValid) {
            slotsInitialized = false;
        }
        if (!stackLimitValid) {
            stackLimitInitialized = false;
        }
    }

    @Override
    public Throwable takeFailure() {
        return failures.take();
    }

    @Override
    public String getStorageTypeName() {
        return failures.typeName();
    }

    private void fail(Throwable error) {
        failures.fail(error);
    }

    private boolean ensureSlots() {
        if (slotsInitialized) {
            return slotsValid;
        }
        slotsInitialized = true;
        slotsValid = false;
        accessibleSlots = null;
        slotCount = 0;
        if (inventory == null) {
            return false;
        }
        try {
            int size = inventory.getSizeInventory();
            if (size < 0) {
                size = 0;
            }
            if (sided == null) {
                slotCount = size;
                slotsValid = true;
                return true;
            }
            int[] accessible = sided.getAccessibleSlotsFromSide(side);
            if (accessible == null || accessible.length == 0) {
                accessibleSlots = new int[0];
                slotCount = 0;
                slotsValid = true;
                return true;
            }
            boolean[] seen = new boolean[size];
            int[] cleaned = new int[accessible.length];
            int count = 0;
            for (int value : accessible) {
                if (value >= 0 && value < size && !seen[value]) {
                    seen[value] = true;
                    cleaned[count++] = value;
                }
            }
            int[] result = new int[count];
            System.arraycopy(cleaned, 0, result, 0, count);
            accessibleSlots = result;
            slotCount = count;
            slotsValid = true;
            return true;
        } catch (RuntimeException e) {
            fail(e);
            return false;
        } catch (LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** Hides every stack that is already in {@code seen} and adds the others. For reading only. */
    void countOnce(Set<Object> seen) {
        countOnce(seen, null);
    }

    /**
     * Hides stacks rejected by the connector filter and slots already in {@code seen}, and adds
     * the visible ones to {@code seen} so another connector cannot count them twice.
     */
    void countOnce(Set<Object> seen, StorageAccess.ItemVisibility visibility) {
        countedSeen = seen;
        countedVisibility = visibility;
        int size = getSlotCount();
        countedElsewhere = new boolean[size];
        countedChecked = new boolean[size];
    }

    /** Frees the shared counting state once the reading of the network has finished. */
    void releaseCountOnce() {
        countedSeen = null;
        countedVisibility = null;
        countedElsewhere = null;
        countedChecked = null;
    }

    private static final class SlotKey {

        private final Object identity;
        private final int slot;

        private SlotKey(Object identity, int slot) {
            this.identity = identity;
            this.slot = slot;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof SlotKey)) {
                return false;
            }
            SlotKey other = (SlotKey) obj;
            return identity == other.identity && slot == other.slot;
        }

        @Override
        public int hashCode() {
            return 31 * System.identityHashCode(identity) + slot;
        }
    }

    @Override
    public boolean isSlotHidden(int slot) {
        if (countedElsewhere == null || slot < 0 || slot >= countedElsewhere.length) {
            return false;
        }
        int real = realSlot(slot);
        if (real < 0) {
            return false;
        }
        if (!countedChecked[slot]) {
            readCounted(slot, real);
        }
        return countedElsewhere[slot];
    }

    private int realSlot(int slot) {
        if (slot < 0 || !ensureSlots() || slot >= slotCount) {
            return -1;
        }
        return accessibleSlots == null ? slot : accessibleSlots[slot];
    }

    private long readStackLimit() {
        if (stackLimitInitialized) {
            return stackLimitValid ? stackLimit : 0L;
        }
        stackLimitInitialized = true;
        stackLimitValid = false;
        stackLimit = 0L;
        if (inventory == null) {
            return 0L;
        }
        try {
            long limit = inventory.getInventoryStackLimit();
            if (limit < 0L) {
                limit = 0L;
            }
            if (limit > Integer.MAX_VALUE) {
                limit = Integer.MAX_VALUE;
            }
            stackLimit = limit;
            stackLimitValid = true;
            return limit;
        } catch (RuntimeException e) {
            fail(e);
            return 0L;
        } catch (LinkageError e) {
            fail(e);
            return 0L;
        }
    }

    private ItemStack readCounted(int slot, int realSlot) {
        if (countedElsewhere == null) {
            ItemStack stack = readRaw(realSlot);
            return isNonEmpty(stack) && !canExtract(realSlot, stack) ? null : stack;
        }
        if (slot < 0 || slot >= countedElsewhere.length) {
            return null;
        }
        if (countedChecked[slot]) {
            return countedElsewhere[slot] ? null : readRaw(realSlot);
        }
        // Decide this slot's dedupe/visibility state the first time it is reached; huge plain
        // inventories therefore never scan all slots just to prepare a read-only view.
        countedChecked[slot] = true;
        ItemStack stack = readRaw(realSlot);
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            countedElsewhere[slot] = countedSeen != null && !countedSeen.add(new SlotKey(identity, realSlot));
            return null;
        }
        if (countedVisibility != null && countedVisibility.hidden(stack)) {
            countedElsewhere[slot] = true;
            return null;
        }
        if (!canExtract(realSlot, stack)) {
            countedElsewhere[slot] = true;
            return null;
        }
        boolean newSlot = countedSeen == null || countedSeen.add(new SlotKey(identity, realSlot));
        boolean newStack = countedSeen == null || countedSeen.add(stack);
        boolean hidden = !newSlot || !newStack;
        countedElsewhere[slot] = hidden;
        return hidden ? null : stack;
    }

    private boolean canExtract(int realSlot, ItemStack stack) {
        if (sided == null || !isNonEmpty(stack)) {
            return true;
        }
        try {
            return sided.canExtractItem(realSlot, stack.copy(), side);
        } catch (RuntimeException e) {
            fail(e);
            return false;
        } catch (LinkageError e) {
            fail(e);
            return false;
        }
    }

    private ItemStack readRaw(int realSlot) {
        if (inventory == null) {
            return null;
        }
        try {
            return inventory.getStackInSlot(realSlot);
        } catch (RuntimeException e) {
            fail(e);
            return null;
        } catch (LinkageError e) {
            fail(e);
            return null;
        }
    }

    private long scanTotal(ItemKey key) {
        if (!ensureSlots()) {
            return Long.MIN_VALUE;
        }
        long total = 0L;
        for (int preview = 0; preview < slotCount; preview++) {
            int real = accessibleSlots == null ? preview : accessibleSlots[preview];
            ItemStack stack;
            try {
                stack = inventory.getStackInSlot(real);
            } catch (RuntimeException e) {
                fail(e);
                return Long.MIN_VALUE;
            } catch (LinkageError e) {
                fail(e);
                return Long.MIN_VALUE;
            }
            if (!isNonEmpty(stack) || !key.matches(stack) || !canExtract(real, stack)) {
                continue;
            }
            total += stack.stackSize;
            if (total < 0L) {
                return Long.MAX_VALUE;
            }
        }
        return total;
    }

    private boolean ensureTracked(ItemKey key) {
        if (trackedValid && key.equals(trackedKey)) {
            return true;
        }
        long total = scanTotal(key);
        if (total == Long.MIN_VALUE) {
            trackedValid = false;
            return false;
        }
        trackedKey = key;
        trackedTotal = total;
        trackedValid = true;
        return true;
    }

    @Override
    public int getSlotCount() {
        return ensureSlots() ? slotCount : 0;
    }

    /** One read for the snapshot: the raw stack and whether readers may see it right now. */
    SnapshotRead readForSnapshot(int slot) {
        int real = realSlot(slot);
        if (real < 0) {
            return new SnapshotRead(null, false);
        }
        if (countedElsewhere == null) {
            ItemStack stack = readRaw(real);
            return new SnapshotRead(stack, isNonEmpty(stack) && canExtract(real, stack));
        }
        if (slot < 0 || slot >= countedElsewhere.length) {
            return new SnapshotRead(null, false);
        }
        if (countedChecked[slot]) {
            ItemStack stack = readRaw(real);
            return new SnapshotRead(stack, !countedElsewhere[slot] && isNonEmpty(stack));
        }
        countedChecked[slot] = true;
        ItemStack stack = readRaw(real);
        if (!isNonEmpty(stack)) {
            countedElsewhere[slot] = countedSeen != null && !countedSeen.add(new SlotKey(identity, real));
            return new SnapshotRead(stack, false);
        }
        if (countedVisibility != null && countedVisibility.hidden(stack)) {
            countedElsewhere[slot] = true;
            return new SnapshotRead(stack, false);
        }
        if (!canExtract(real, stack)) {
            countedElsewhere[slot] = true;
            return new SnapshotRead(stack, false);
        }
        boolean newSlot = countedSeen == null || countedSeen.add(new SlotKey(identity, real));
        boolean newStack = countedSeen == null || countedSeen.add(stack);
        boolean hidden = !newSlot || !newStack;
        countedElsewhere[slot] = hidden;
        return new SnapshotRead(stack, !hidden);
    }

    static final class SnapshotRead {

        final ItemStack raw;
        final boolean offered;

        SnapshotRead(ItemStack raw, boolean offered) {
            this.raw = raw;
            this.offered = offered;
        }
    }

    @Override
    public ItemStack getPrototype(int slot) {
        int real = realSlot(slot);
        if (real < 0) {
            return null;
        }
        ItemStack stack = readCounted(slot, real);
        if (!isNonEmpty(stack)) {
            return null;
        }
        return stack.copy();
    }

    @Override
    public long getCount(int slot) {
        int real = realSlot(slot);
        if (real < 0) {
            return 0L;
        }
        ItemStack stack = readCounted(slot, real);
        return isNonEmpty(stack) ? stack.stackSize : 0L;
    }

    @Override
    public long getRawCount(int slot) {
        int real = realSlot(slot);
        if (real < 0) {
            return 0L;
        }
        ItemStack stack = readRaw(real);
        return isNonEmpty(stack) ? stack.stackSize : 0L;
    }

    @Override
    public ItemStack getRawPrototype(int slot) {
        int real = realSlot(slot);
        if (real < 0) {
            return null;
        }
        ItemStack stack = readRaw(real);
        if (!isNonEmpty(stack)) {
            return null;
        }
        return stack.copy();
    }

    @Override
    public boolean isOccupied(int slot) {
        int real = realSlot(slot);
        if (real < 0) {
            return false;
        }
        return isNonEmpty(readRaw(real));
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        int real = realSlot(slot);
        if (real < 0 || failures.hasFailure() || !isNonEmpty(stack)) {
            return false;
        }
        try {
            if (!inventory.isItemValidForSlot(real, stack.copy())) {
                return false;
            }
            if (sided != null && !sided.canInsertItem(real, stack.copy(), side)) {
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            fail(e);
            return false;
        } catch (LinkageError e) {
            fail(e);
            return false;
        }
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        int real = realSlot(slot);
        if (real < 0 || stack == null || stack.getItem() == null) {
            return 0L;
        }
        long limit = readStackLimit();
        if (limit <= 0L) {
            return 0L;
        }
        int itemLimit = stack.getMaxStackSize();
        if (itemLimit <= 0) {
            return 0L;
        }
        if (limit > 64L) {
            return Math.min(limit, (long) Integer.MAX_VALUE);
        }
        return Math.min(limit, (long) itemLimit);
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        int real = realSlot(slot);
        if (real < 0 || amount <= 0L || !isNonEmpty(stack) || failures.hasFailure()) {
            return 0L;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return 0L;
        }
        ItemStack existing = readRaw(real);
        if (failures.hasFailure()) {
            return 0L;
        }
        boolean occupied = isNonEmpty(existing);
        if (occupied && !key.matches(existing)) {
            return 0L;
        }
        if (!canInsert(slot, stack)) {
            return 0L;
        }
        long limit = getCapacity(slot, stack);
        if (limit <= 0L) {
            return 0L;
        }
        long current = occupied ? Math.max(0L, (long) existing.stackSize) : 0L;
        long room = limit - current;
        if (room <= 0L) {
            return 0L;
        }
        long moved = Math.min(amount, room);
        if (moved <= 0L) {
            return 0L;
        }
        if (simulate) {
            return moved;
        }
        if (!ensureTracked(key)) {
            return 0L;
        }
        long beforeTotal = trackedTotal;
        long expectedCount = current + moved;
        if (expectedCount > Integer.MAX_VALUE) {
            expectedCount = Integer.MAX_VALUE;
            moved = Math.max(0L, expectedCount - current);
            if (moved <= 0L) {
                return 0L;
            }
        }
        ItemStack updated = stack.copy();
        updated.stackSize = (int) expectedCount;

        Throwable caught = null;
        try {
            inventory.setInventorySlotContents(real, updated);
        } catch (RuntimeException e) {
            caught = e;
            fail(e);
        } catch (LinkageError e) {
            caught = e;
            fail(e);
        }

        ItemStack after = readRaw(real);
        boolean fast = caught == null && !failures.hasFailure()
            && isNonEmpty(after)
            && key.matches(after)
            && after.stackSize == (int) expectedCount;
        if (fast) {
            trackedTotal = beforeTotal + moved;
            return moved;
        }

        long afterTotal = scanTotal(key);
        if (afterTotal == Long.MIN_VALUE) {
            trackedValid = false;
            return 0L;
        }
        long delta = afterTotal - beforeTotal;
        trackedTotal = afterTotal;
        trackedValid = true;
        if (delta < 0L || delta > moved) {
            if (caught == null) {
                fail(new IllegalStateException("insert of " + moved + " changed " + delta + " items"));
            }
            if (delta < 0L) {
                return 0L;
            }
            return Math.min(delta, moved);
        }
        return delta;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        int real = realSlot(slot);
        if (real < 0 || amount <= 0L || prototype == null || prototype.getItem() == null) {
            return 0L;
        }
        if (failures.hasFailure()) {
            return 0L;
        }
        ItemStack existing = readRaw(real);
        if (failures.hasFailure() || !isNonEmpty(existing)) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null || !key.matches(existing)) {
            return 0L;
        }
        if (sided != null) {
            try {
                if (!sided.canExtractItem(real, existing.copy(), side)) {
                    return 0L;
                }
            } catch (RuntimeException e) {
                fail(e);
                return 0L;
            } catch (LinkageError e) {
                fail(e);
                return 0L;
            }
        }
        long available = Math.max(0L, (long) existing.stackSize);
        long taken = Math.min(amount, available);
        if (taken <= 0L) {
            return 0L;
        }
        if (simulate) {
            return taken;
        }
        if (!ensureTracked(key)) {
            return 0L;
        }
        long beforeTotal = trackedTotal;
        ItemStack replacement = null;
        int expectedRemaining = 0;
        if (taken < available) {
            replacement = existing.copy();
            replacement.stackSize = (int) (available - taken);
            expectedRemaining = replacement.stackSize;
        }

        Throwable caught = null;
        try {
            inventory.setInventorySlotContents(real, replacement);
        } catch (RuntimeException e) {
            caught = e;
            fail(e);
        } catch (LinkageError e) {
            caught = e;
            fail(e);
        }

        ItemStack after = readRaw(real);
        boolean fast;
        if (replacement == null) {
            fast = caught == null && !failures.hasFailure() && !isNonEmpty(after);
        } else {
            fast = caught == null && !failures.hasFailure()
                && isNonEmpty(after)
                && key.matches(after)
                && after.stackSize == expectedRemaining;
        }
        if (fast) {
            trackedTotal = beforeTotal - taken;
            return taken;
        }

        long afterTotal = scanTotal(key);
        if (afterTotal == Long.MIN_VALUE) {
            trackedValid = false;
            return 0L;
        }
        long removed = beforeTotal - afterTotal;
        trackedTotal = afterTotal;
        trackedValid = true;
        if (removed < 0L || removed > taken) {
            if (caught == null) {
                fail(new IllegalStateException("extract of " + taken + " changed " + removed + " items"));
            }
            if (removed < 0L) {
                return 0L;
            }
            return Math.min(removed, taken);
        }
        return removed;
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
        if (inventory == null) {
            return;
        }
        try {
            inventory.markDirty();
        } catch (RuntimeException e) {
            fail(e);
        } catch (LinkageError e) {
            fail(e);
        }
    }

    @Override
    public Object getStorageIdentity() {
        return identity;
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }
}
