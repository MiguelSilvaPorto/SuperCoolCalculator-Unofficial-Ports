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
import io.github.miguelsilvaporto.sccport.transfer.TransferNetworkInventory;

/**
 * One Storage Connector seen as an {@link net.minecraft.inventory.IInventory} for the Transfer
 * Engine. It keeps the connector rules: export-only storages never give items out, import-only
 * storages never take items, the insert filter and the hiding filter apply, and a connector that
 * does not accept a write can never lose items planned by a memory window.
 */
public final class ConnectorInventory extends BulkInventory implements TransferNetworkInventory {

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
        }
        return max > 0 ? max : 64;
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
