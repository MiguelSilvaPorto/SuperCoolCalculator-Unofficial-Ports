/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Subnet inventory rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SubnetPort.java and network/WholeNetworkItems.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * What a Storage Connector of another network sees when it faces an Interface: one slot per
 * remote item kind plus one insert-only slot. Reads and writes go to the remote real storages,
 * respect connector flow/filter rules and never recurse through a circle of two Interfaces.
 */
public final class SubnetBulkStorage implements BulkStorage {

    private static final ThreadLocal<Set<Object>> ACTIVE = new ThreadLocal<Set<Object>>() {

        @Override
        protected Set<Object> initialValue() {
            return Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        }
    };

    /** Source of the remote network inventories and its stable identity for the cycle guard. */
    public interface Remote {

        List<IInventory> inventories();

        Object identity();
    }

    private final Remote remote;
    private final Object seenKey = new Object();
    private List<IInventory> cachedRemote;
    private Map<ItemKey, Long> cachedRows;
    private boolean cacheValid;

    public SubnetBulkStorage(Remote remote) {
        if (remote == null) {
            throw new IllegalArgumentException("remote");
        }
        this.remote = remote;
    }

    /** Key used by {@code StorageAccess} when de-duplicating a read across connectors. */
    public Object seenKey() {
        return seenKey;
    }

    private Object guardKey() {
        Object id = remote.identity();
        return id == null ? this : id;
    }

    private boolean enter() {
        return ACTIVE.get()
            .add(guardKey());
    }

    private void leave() {
        ACTIVE.get()
            .remove(guardKey());
    }

    private boolean ensureCache() {
        if (cacheValid) {
            return true;
        }
        try {
            List<IInventory> raw = remote.inventories();
            List<IInventory> resolved = InterfaceEngine.resolveNetwork(raw, guardKey());
            Map<ItemKey, Long> rows = resolved.isEmpty() ? Collections.<ItemKey, Long>emptyMap()
                : new LinkedHashMap<ItemKey, Long>(StorageLogic.list(resolved));
            cachedRemote = Collections.unmodifiableList(new ArrayList<IInventory>(resolved));
            cachedRows = Collections.unmodifiableMap(rows);
            cacheValid = true;
            return true;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Subnet storage operation failed",
                ignored);
            cachedRemote = Collections.emptyList();
            cachedRows = Collections.emptyMap();
            cacheValid = true;
            return false;
        }
    }

    private void invalidate() {
        cacheValid = false;
        cachedRemote = null;
        cachedRows = null;
    }

    private ItemKey keyAt(int slot) {
        if (cachedRows == null || slot < 0 || slot >= cachedRows.size()) {
            return null;
        }
        int index = 0;
        for (ItemKey key : cachedRows.keySet()) {
            if (index == slot) {
                return key;
            }
            index++;
        }
        return null;
    }

    @Override
    public int getSlotCount() {
        if (!enter()) {
            return 0;
        }
        try {
            ensureCache();
            if (cachedRemote.isEmpty()) {
                return 0;
            }
            return cachedRows.size() + 1;
        } finally {
            leave();
        }
    }

    @Override
    public ItemStack getPrototype(int slot) {
        if (!enter()) {
            return null;
        }
        try {
            if (!ensureCache()) {
                return null;
            }
            ItemKey key = keyAt(slot);
            return key == null ? null : key.toStack(1);
        } finally {
            leave();
        }
    }

    @Override
    public long getCount(int slot) {
        if (!enter()) {
            return 0L;
        }
        try {
            if (!ensureCache()) {
                return 0L;
            }
            ItemKey key = keyAt(slot);
            Long count = key == null || cachedRows == null ? null : cachedRows.get(key);
            return count == null ? 0L : count.longValue();
        } finally {
            leave();
        }
    }

    @Override
    public boolean isOccupied(int slot) {
        if (!enter()) {
            return false;
        }
        try {
            ensureCache();
            return keyAt(slot) != null;
        } finally {
            leave();
        }
    }

    @Override
    public boolean isSlotHidden(int slot) {
        return false;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        if (!enter()) {
            return false;
        }
        try {
            ensureCache();
            return !cachedRemote.isEmpty();
        } finally {
            leave();
        }
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return 0L;
        }
        if (!enter()) {
            return 0L;
        }
        try {
            if (!ensureCache() || cachedRemote.isEmpty()) {
                return 0L;
            }
            ItemStack probe = stack.copy();
            ItemStack remainder = StorageLogic.insert(cachedRemote, probe, true);
            int accepted = stack.stackSize - (remainder == null ? 0 : remainder.stackSize);
            return Math.max(0L, accepted);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Subnet storage operation failed",
                ignored);
            return 0L;
        } finally {
            leave();
        }
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (stack == null || stack.getItem() == null || amount <= 0L) {
            return 0L;
        }
        if (!enter()) {
            return 0L;
        }
        try {
            if (!ensureCache() || cachedRemote.isEmpty()) {
                return 0L;
            }
            if (slot < 0 || slot > cachedRows.size()) {
                return 0L;
            }
            int request = (int) Math.min(amount, Integer.MAX_VALUE);
            ItemStack input = stack.copy();
            input.stackSize = request;
            ItemStack remainder = StorageLogic.insert(cachedRemote, input, simulate);
            int accepted = request - (remainder == null ? 0 : remainder.stackSize);
            if (accepted <= 0) {
                return 0L;
            }
            if (!simulate) {
                invalidate();
            }
            return Math.min(amount, accepted);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Subnet storage operation failed",
                ignored);
            return 0L;
        } finally {
            leave();
        }
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (prototype == null || prototype.getItem() == null || amount <= 0L) {
            return 0L;
        }
        if (!enter()) {
            return 0L;
        }
        try {
            if (!ensureCache() || cachedRemote.isEmpty()) {
                return 0L;
            }
            ItemKey wanted = ItemKey.of(prototype);
            ItemKey held = keyAt(slot);
            if (wanted == null || held == null || !wanted.equals(held)) {
                return 0L;
            }
            int maxStack = Math.max(1, prototype.getMaxStackSize());
            int firstRequest = (int) Math.min(amount, maxStack);
            ItemStack first = StorageLogic.extract(cachedRemote, prototype, firstRequest, simulate);
            if (first == null || first.stackSize <= 0) {
                return 0L;
            }
            long total = first.stackSize;
            if (simulate) {
                return total;
            }
            invalidate();
            while (total < amount) {
                if (!ensureCache() || cachedRemote.isEmpty()) {
                    break;
                }
                int chunk = (int) Math.min(amount - total, maxStack);
                ItemStack got = StorageLogic.extract(cachedRemote, prototype, chunk, false);
                if (got == null || got.stackSize <= 0) {
                    break;
                }
                total += got.stackSize;
                invalidate();
            }
            return total;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Subnet storage operation failed",
                ignored);
            return 0L;
        } finally {
            leave();
        }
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
    public void contentChanged() {
        invalidate();
    }

    @Override
    public Object getStorageIdentity() {
        Object id = remote.identity();
        return id == null ? this : id;
    }
}
