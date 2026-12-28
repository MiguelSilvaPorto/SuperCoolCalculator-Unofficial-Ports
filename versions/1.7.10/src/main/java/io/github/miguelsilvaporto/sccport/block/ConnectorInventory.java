/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapter around a Storage Connector and its target storage, following the rules of
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorBlockEntity.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.BulkInventory;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.transfer.KeyedNetworkInventory;
import io.github.miguelsilvaporto.sccport.transfer.TransferNetworkInventory;

/**
 * One Storage Connector seen as an {@link net.minecraft.inventory.IInventory} for the Transfer
 * Engine. It keeps the connector rules: export-only storages never give items out, import-only
 * storages never take items, the insert filter and the hiding filter apply, and a connector that
 * does not accept a write can never lose items planned by a memory window.
 */
public final class ConnectorInventory extends BulkInventory implements TransferNetworkInventory, KeyedNetworkInventory {

    /** Shown at most of a huge pile, so that a plan can still add to it; the rest is never touched. */
    private static final int SHOWN = 1 << 30;

    private final ConnectorRef connector;
    private final BulkStorage bulk;
    private final Object identity = new Object();

    public ConnectorInventory(ConnectorRef connector) {
        this.connector = connector;
        StorageAccess.Storage storage = connector == null ? null : connector.storage();
        this.bulk = storage == null ? null : storage.bulk();
    }

    public ConnectorRef connector() {
        return connector;
    }

    private BulkStorage active() {
        if (connector == null || !connector.alive()) {
            return null;
        }
        return bulk;
    }

    @Override
    public boolean canImportInto() {
        return connector != null && connector.alive() && connector.writes();
    }

    @Override
    public boolean isKeyed() {
        BulkStorage storage = active();
        return storage != null && storage.isKeyed();
    }

    @Override
    public long countKey(ItemKey key) {
        BulkStorage storage = active();
        if (storage == null || key == null || connector.hidden(key)) {
            return 0L;
        }
        return storage.countKey(key);
    }

    @Override
    public boolean containsKey(ItemKey key) {
        BulkStorage storage = active();
        return storage != null && key != null && storage.isKeyed() && storage.containsKey(key);
    }

    @Override
    public long insertKey(ItemKey key, long amount, boolean simulate) {
        BulkStorage storage = active();
        if (storage == null || key == null || amount <= 0L || !storage.isKeyed() || !canImportInto()) {
            return 0L;
        }
        if (!connector.state()
            .filter()
            .acceptsKey(key)) {
            return 0L;
        }
        return storage.insertKey(key, amount, simulate);
    }

    @Override
    public long extractKey(ItemKey key, long amount, boolean simulate) {
        BulkStorage storage = active();
        if (storage == null || key == null
            || amount <= 0L
            || !storage.isKeyed()
            || !canExportFrom()
            || connector.hidden(key)) {
            return 0L;
        }
        return storage.extractKey(key, amount, simulate);
    }

    @Override
    public long contentVersion() {
        BulkStorage storage = active();
        return storage == null ? 0L : storage.contentVersion();
    }

    @Override
    public long roomKey(ItemKey key) {
        BulkStorage storage = active();
        if (storage == null || key == null || !storage.isKeyed() || !canImportInto()) {
            return 0L;
        }
        if (!connector.state()
            .filter()
            .acceptsKey(key)) {
            return 0L;
        }
        return storage.roomKey(key);
    }

    @Override
    public boolean visitKeys(final KeyVisitor visitor) {
        final BulkStorage storage = active();
        if (storage == null || visitor == null || !storage.isKeyed()) {
            return false;
        }
        final boolean hide = connector.state()
            .hidesFiltered();
        return storage.visitKeys(new KeyVisitor() {

            @Override
            public boolean accept(ItemKey key, long count) {
                if (key == null || count <= 0L) {
                    return true;
                }
                if (hide && connector.hidden(key)) {
                    return true;
                }
                return visitor.accept(key, count);
            }
        });
    }

    @Override
    public boolean canExportFrom() {
        return connector != null && connector.alive() && connector.reads();
    }

    private boolean hidden(BulkStorage storage, int slot) {
        if (connector == null || storage == null) {
            return false;
        }
        ItemStack prototype = storage.getPrototype(slot);
        if (prototype == null || prototype.getItem() == null) {
            return false;
        }
        ItemKey key = ItemKey.of(prototype);
        return key != null && connector.hidden(key);
    }

    @Override
    public int getSlotCount() {
        BulkStorage storage = active();
        return storage == null ? 0 : storage.getSlotCount();
    }

    @Override
    public ItemStack getPrototype(int slot) {
        BulkStorage storage = active();
        if (storage == null || slot < 0 || slot >= storage.getSlotCount() || hidden(storage, slot)) {
            return null;
        }
        return storage.getPrototype(slot);
    }

    @Override
    public long getCount(int slot) {
        BulkStorage storage = active();
        if (storage == null || slot < 0 || slot >= storage.getSlotCount() || hidden(storage, slot)) {
            return 0L;
        }
        return storage.getCount(slot);
    }

    @Override
    public boolean isOccupied(int slot) {
        BulkStorage storage = active();
        return storage != null && slot >= 0 && slot < storage.getSlotCount() && storage.isOccupied(slot);
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        BulkStorage storage = active();
        if (storage == null || stack == null || stack.getItem() == null || !canImportInto()) {
            return false;
        }
        if (!connector.state()
            .filter()
            .accepts(stack)) {
            return false;
        }
        return storage.canInsert(slot, stack);
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        BulkStorage storage = active();
        if (storage == null || stack == null || stack.getItem() == null || !canImportInto()) {
            return 0L;
        }
        if (!connector.state()
            .filter()
            .accepts(stack)) {
            return 0L;
        }
        return storage.getCapacity(slot, stack);
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (amount <= 0L || !canInsert(slot, stack)) {
            return 0L;
        }
        return active().insert(slot, stack, amount, simulate);
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        BulkStorage storage = active();
        if (storage == null || prototype == null || prototype.getItem() == null || amount <= 0L || !canExportFrom()) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key != null && connector.hidden(key)) {
            return 0L;
        }
        return storage.extract(slot, prototype, amount, simulate);
    }

    @Override
    public boolean isVoid(int slot) {
        BulkStorage storage = active();
        return storage != null && storage.isVoid(slot);
    }

    @Override
    public boolean isCreative(int slot) {
        BulkStorage storage = active();
        return storage != null && storage.isCreative(slot);
    }

    @Override
    public void markDirty() {
        BulkStorage storage = active();
        if (storage != null) {
            storage.contentChanged();
        }
    }

    @Override
    public Object getStorageIdentity() {
        return identity;
    }

    @Override
    public int getInventoryStackLimit() {
        BulkStorage storage = active();
        if (storage == null) {
            return 0;
        }
        ItemStack probe = new ItemStack(new Item(), 1);
        int max = 0;
        int slots = storage.getSlotCount();
        for (int slot = 0; slot < slots; slot++) {
            long capacity = storage.getCapacity(slot, probe);
            if (capacity > Integer.MAX_VALUE) {
                capacity = Integer.MAX_VALUE;
            }
            if (capacity > max) {
                max = (int) capacity;
            }
            if (max == Integer.MAX_VALUE) {
                break;
            }
        }
        return max > 0 ? max : 64;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        ItemStack shown = super.getStackInSlot(slot);
        if (shown == null || shown.stackSize <= SHOWN) {
            return shown;
        }
        BulkStorage storage = active();
        long count = storage == null ? 0L : storage.getCount(slot);
        long room = storage == null ? 0L : Math.max(0L, storage.getCapacity(slot, shown) - count);
        // Never show so little that the plan could add more than there is room for.
        long least = Math.max(SHOWN, Integer.MAX_VALUE - room);
        shown.stackSize = (int) Math.min(shown.stackSize, least);
        return shown;
    }

    @Override
    public void applyDifference(int slot, ItemStack seen, ItemStack wanted) {
        change(slot, seen, wanted, true);
    }

    @Override
    public void undoDifference(int slot, ItemStack seen, ItemStack wanted) {
        change(slot, wanted, seen, false);
    }

    private void change(int slot, ItemStack from, ItemStack to, boolean askConnector) {
        BulkStorage storage = active();
        if (storage == null) {
            throw new IllegalStateException("storage is gone");
        }
        ItemKey fromKey = from == null || from.stackSize <= 0 ? null : ItemKey.of(from);
        ItemKey toKey = to == null || to.stackSize <= 0 ? null : ItemKey.of(to);
        long take = fromKey == null ? 0L : from.stackSize;
        long add = toKey == null ? 0L : to.stackSize;
        if (fromKey != null && fromKey.equals(toKey)) {
            long both = Math.min(take, add);
            take -= both;
            add -= both;
        }
        if (askConnector && (take > 0L && (!canExportFrom() || connector.hidden(fromKey))
            || add > 0L && (!canImportInto() || !connector.state()
                .filter()
                .accepts(to)))) {
            throw new IllegalStateException("connector does not allow the planned change");
        }
        if (storage.isKeyed()) {
            long taken = take > 0L ? moveKeyed(storage, fromKey, take, false) : 0L;
            long added = taken == take && add > 0L ? moveKeyed(storage, toKey, add, true) : 0L;
            if (taken != take || added != add) {
                if (added > 0L) {
                    moveKeyed(storage, toKey, added, false);
                }
                if (taken > 0L) {
                    moveKeyed(storage, fromKey, taken, true);
                }
                throw new IllegalStateException(
                    "storage did not take the planned change at " + slot
                        + ": out "
                        + taken
                        + " of "
                        + take
                        + ", in "
                        + added
                        + " of "
                        + add);
            }
            if (taken > 0L || added > 0L) {
                storage.contentChanged();
            }
            return;
        }
        long taken = take > 0L ? move(storage, slot, from, fromKey, take, false) : 0L;
        long added = taken == take && add > 0L ? move(storage, slot, to, toKey, add, true) : 0L;
        if (taken != take || added != add) {
            if (added > 0L) {
                move(storage, slot, to, toKey, added, false);
            }
            if (taken > 0L) {
                move(storage, slot, from, fromKey, taken, true);
            }
            throw new IllegalStateException(
                "storage did not take the planned change at " + slot
                    + ": out "
                    + taken
                    + " of "
                    + take
                    + ", in "
                    + added
                    + " of "
                    + add);
        }
        if (taken > 0L || added > 0L) {
            storage.contentChanged();
        }
    }

    private static long moveKeyed(BulkStorage storage, ItemKey key, long amount, boolean in) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        long moved = in ? storage.insertKey(key, amount, false) : storage.extractKey(key, amount, false);
        return Math.max(0L, Math.min(amount, moved));
    }

    /** Moves one kind: first at the planned slot, then where else it lies, and for adding last in empty slots. */
    private static long move(BulkStorage storage, int first, ItemStack stack, ItemKey key, long amount, boolean in) {
        ItemStack one = stack.copy();
        one.stackSize = 1;
        long done = moveAt(storage, first, one, key, amount, in, true);
        for (int pass = 0; pass < (in ? 2 : 1) && done < amount; pass++) {
            // Downwards: taking the last of a kind moves only the slots behind it.
            for (int slot = storage.getSlotCount() - 1; slot >= 0 && done < amount; slot--) {
                done += moveAt(storage, slot, one, key, amount - done, in, pass == 1);
            }
        }
        return done;
    }

    private static long moveAt(BulkStorage storage, int slot, ItemStack one, ItemKey key, long amount, boolean in,
        boolean empty) {
        if (slot < 0 || slot >= storage.getSlotCount() || storage.isCreative(slot) || storage.isVoid(slot)) {
            return 0L;
        }
        ItemStack there = storage.getPrototype(slot);
        boolean nothing = there == null || there.getItem() == null || !storage.isOccupied(slot);
        if (nothing ? !(in && empty) : !key.equals(ItemKey.of(there))) {
            return 0L;
        }
        long moved = in ? storage.insert(slot, one, amount, false) : storage.extract(slot, one, amount, false);
        return Math.max(0L, Math.min(amount, moved));
    }

    /**
     * Writes the exact planned stack without ever taking items the connector may not give out.
     * The engine only raises a stack (import) or lowers the same stack (export) after planning it
     * against this inventory's limits, so a mismatch between the memory window and the live slot
     * can only come from another machine changing it; then nothing is changed.
     */
    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        BulkStorage storage = active();
        if (storage == null || slot < 0 || slot >= storage.getSlotCount() || storage.isCreative(slot)) {
            return;
        }
        ItemStack currentPrototype = storage.getPrototype(slot);
        long currentCount = currentPrototype == null || currentPrototype.getItem() == null ? 0L
            : Math.max(0L, storage.getCount(slot));
        ItemStack target = stack == null || stack.stackSize <= 0 || stack.getItem() == null ? null : stack;
        long targetCount = target == null ? 0L : target.stackSize;
        ItemKey currentKey = currentPrototype == null || currentPrototype.getItem() == null ? null
            : ItemKey.of(currentPrototype);
        ItemKey targetKey = target == null ? null : ItemKey.of(target);
        boolean sameKey = currentKey == null || targetKey == null || currentKey.equals(targetKey);
        if (!sameKey) {
            return;
        }
        if (targetCount > currentCount) {
            if (!canImportInto() || !connector.state()
                .filter()
                .accepts(target)) {
                return;
            }
            ItemStack added = target.copy();
            added.stackSize = (int) Math.min(Integer.MAX_VALUE, targetCount - currentCount);
            storage.insert(slot, added, added.stackSize, false);
        } else if (targetCount < currentCount) {
            if (currentPrototype == null) {
                return;
            }
            storage.extract(slot, currentPrototype, currentCount - targetCount, false);
        }
        ItemStack after = storage.getPrototype(slot);
        long afterCount = after == null || after.getItem() == null ? 0L : storage.getCount(slot);
        boolean ok = afterCount == targetCount
            && (targetKey == null ? after == null || after.getItem() == null : targetKey.equals(ItemKey.of(after)));
        if (!ok) {
            // A silent refusal of a foreign storage must roll the whole transfer back, never lose items.
            throw new IllegalStateException(
                "storage did not keep the planned stack at " + slot
                    + ": expected "
                    + targetCount
                    + ", got "
                    + afterCount);
        }
        storage.contentChanged();
    }
}
