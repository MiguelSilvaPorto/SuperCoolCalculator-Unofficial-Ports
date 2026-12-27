package io.github.miguelsilvaporto.sccport.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** {@link ControllerStorage} over the live items of a {@link NetworkView}. */
public final class NetworkStorage implements ControllerStorage {

    private final NetworkView view;

    public NetworkStorage(NetworkView view) {
        this.view = view;
    }

    static Map<ItemKey, Long> snapshotOf(NetworkView view) {
        if (view == null) {
            return new LinkedHashMap<ItemKey, Long>();
        }
        return new LinkedHashMap<ItemKey, Long>(view.list());
    }

    static long countOf(NetworkView view, ItemKey key) {
        if (view == null || key == null) {
            return 0L;
        }
        return Math.max(0L, view.count(key));
    }

    static boolean takeFrom(NetworkView view, ItemKey key, long amount) {
        if (view == null || key == null || amount <= 0L || amount > Integer.MAX_VALUE) {
            return false;
        }
        if (countOf(view, key) < amount) {
            return false;
        }
        ItemStack got = view.extract(key, (int) amount, false);
        if (got == null || got.stackSize <= 0) {
            return false;
        }
        if (got.stackSize < amount) {
            // A partial take is put back; the run must never silently lose a stone.
            view.insert(got.copy(), false);
            return false;
        }
        return true;
    }

    static boolean giveTo(NetworkView view, ItemKey key, long amount) {
        if (view == null || key == null || amount < 0L) {
            return false;
        }
        if (amount == 0L) {
            return true;
        }
        long remaining = amount;
        while (remaining > 0L) {
            int chunk = (int) Math.min(remaining, 64L * 64L);
            ItemStack stack = key.toStack(chunk);
            ItemStack simulated = view.insert(stack.copy(), true);
            if (simulated != null && simulated.stackSize > 0) {
                return false;
            }
            ItemStack left = view.insert(stack, false);
            if (left != null && left.stackSize > 0) {
                // Inserted at most chunk - left.stackSize; if some went in we report the rest as
                // failed rather than retrying and duplicating.
                return false;
            }
            remaining -= chunk;
        }
        return true;
    }

    @Override
    public Map<ItemKey, Long> snapshot() {
        return snapshotOf(view);
    }

    @Override
    public long count(ItemKey key) {
        return countOf(view, key);
    }

    @Override
    public boolean take(ItemKey key, long amount) {
        return takeFrom(view, key, amount);
    }

    @Override
    public boolean give(ItemKey key, long amount) {
        return giveTo(view, key, amount);
    }
}
