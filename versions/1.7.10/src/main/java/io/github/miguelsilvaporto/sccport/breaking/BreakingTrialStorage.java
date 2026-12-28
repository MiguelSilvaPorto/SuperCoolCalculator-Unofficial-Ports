/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cumulative fit check for the Breaking Calculator output storage: every drop of a break is
 * inserted into a virtual overlay of the real storage, so multi-drop results and shared global
 * capacities are checked together before the first source block is consumed.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/** Virtual overlay of a BulkStorage used only to test whether a whole drop list fits. */
final class BreakingTrialStorage implements BulkStorage {

    private final BulkStorage delegate;
    private final Map<Integer, ItemKey> extraKeys = new HashMap<Integer, ItemKey>();
    private final Map<Integer, Long> extraCounts = new HashMap<Integer, Long>();
    private final Map<ItemKey, Long> extraByKey = new HashMap<ItemKey, Long>();
    private long totalExtra;

    BreakingTrialStorage(BulkStorage delegate) {
        this.delegate = delegate;
    }

    /** Tries to add every drop in order; returns false without mutating the delegate. */
    static boolean fits(BulkStorage output, List<ItemStack> drops) {
        if (output == null || drops == null) {
            return drops == null || drops.isEmpty();
        }
        BreakingTrialStorage trial = new BreakingTrialStorage(output);
        for (ItemStack drop : drops) {
            if (drop == null || drop.getItem() == null || drop.stackSize <= 0) {
                continue;
            }
            try {
                List<BulkStorage> one = new ArrayList<BulkStorage>(1);
                one.add(trial);
                ItemStack remaining = StorageLogic.insert(one, drop.copy(), false);
                if (remaining != null && remaining.stackSize > 0) {
                    return false;
                }
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    private long virtualInSlot(int slot) {
        Long value = extraCounts.get(Integer.valueOf(slot));
        return value == null ? 0L : value.longValue();
    }

    @Override
    public boolean isKeyed() {
        return delegate.isKeyed();
    }

    @Override
    public long countKey(ItemKey key) {
        if (key == null) {
            return 0L;
        }
        long total = delegate.countKey(key);
        Long extra = extraByKey.get(key);
        return total + (extra == null ? 0L : extra.longValue());
    }

    @Override
    public boolean containsKey(ItemKey key) {
        return key != null && (delegate.containsKey(key) || extraByKey.containsKey(key));
    }

    @Override
    public long roomKey(ItemKey key) {
        long room = delegate.roomKey(key);
        if (room < 0L) {
            return -1L;
        }
        if (delegate.totalCapacity() >= 0L) {
            return Math.max(0L, room - totalExtra);
        }
        return room;
    }

    @Override
    public long insertKey(ItemKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        long actual;
        try {
            actual = delegate.insertKey(key, amount, true);
        } catch (Throwable ignored) {
            return 0L;
        }
        long accepted;
        if (delegate.totalCapacity() >= 0L) {
            accepted = Math.min(amount, Math.max(0L, actual - totalExtra));
        } else {
            accepted = Math.min(amount, actual);
        }
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            Long old = extraByKey.get(key);
            extraByKey.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + accepted));
            totalExtra += accepted;
        }
        return accepted;
    }

    @Override
    public long extractKey(ItemKey key, long amount, boolean simulate) {
        return 0L;
    }

    @Override
    public int getSlotCount() {
        return delegate.getSlotCount();
    }

    @Override
    public ItemStack getPrototype(int slot) {
        Long extra = extraCounts.get(Integer.valueOf(slot));
        if (extra != null && extra.longValue() > 0L) {
            ItemKey key = extraKeys.get(Integer.valueOf(slot));
            if (key != null) {
                return key.toStack(1);
            }
        }
        return delegate.getPrototype(slot);
    }

    @Override
    public long getCount(int slot) {
        return delegate.getCount(slot) + virtualInSlot(slot);
    }

    @Override
    public boolean isOccupied(int slot) {
        return delegate.isOccupied(slot) || virtualInSlot(slot) > 0L;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return false;
        }
        Long extra = extraCounts.get(Integer.valueOf(slot));
        if (extra != null && extra.longValue() > 0L) {
            ItemKey virtual = extraKeys.get(Integer.valueOf(slot));
            if (virtual != null && !virtual.equals(key)) {
                return false;
            }
        }
        return delegate.canInsert(slot, stack);
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        long capacity = delegate.getCapacity(slot, stack);
        if (delegate.totalCapacity() >= 0L) {
            return Math.max(0L, capacity - totalExtra);
        }
        return capacity;
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (stack == null || stack.getItem() == null || amount <= 0L) {
            return 0L;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return 0L;
        }
        Long existingExtra = extraCounts.get(Integer.valueOf(slot));
        if (existingExtra != null && existingExtra.longValue() > 0L) {
            ItemKey occupied = extraKeys.get(Integer.valueOf(slot));
            if (occupied != null && !occupied.equals(key)) {
                return 0L;
            }
        }
        long actual = delegate.insert(slot, stack, amount, true);
        if (actual <= 0L) {
            return 0L;
        }
        long virtualScope;
        if (delegate.totalCapacity() >= 0L) {
            virtualScope = totalExtra;
        } else {
            virtualScope = virtualInSlot(slot);
        }
        long accepted = Math.min(amount, Math.max(0L, actual - virtualScope));
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            // Opening a new item in a slot that was empty in the real storage: keep the key.
            ItemKey current = extraKeys.get(Integer.valueOf(slot));
            if (current == null || virtualInSlot(slot) <= 0L) {
                extraKeys.put(Integer.valueOf(slot), key);
            }
            extraCounts.put(Integer.valueOf(slot), Long.valueOf(virtualInSlot(slot) + accepted));
            totalExtra += accepted;
        }
        return accepted;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        return 0L;
    }

    @Override
    public Iterable<Integer> slotsForInsert(ItemStack stack) {
        return delegate.slotsForInsert(stack);
    }

    @Override
    public Iterable<Integer> slotsForExtract(ItemStack prototype) {
        return delegate.slotsForExtract(prototype);
    }

    @Override
    public boolean isVoid(int slot) {
        return delegate.isVoid(slot);
    }

    @Override
    public boolean isCreative(int slot) {
        return delegate.isCreative(slot);
    }

    @Override
    public void contentChanged() {}

    @Override
    public Object getStorageIdentity() {
        return delegate.getStorageIdentity();
    }
}
