package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * One running plan search per player. A newer request for the same player and terminal cancels
 * the old token; the old search checks the token inside the recipe search and in the max search.
 * The per-player lock makes sure two searches of the same player never run at the same time.
 */
final class OrderPlanTracker {

    private static final class Slot {

        final ReentrantLock lock = new ReentrantLock();
        volatile Search current;
    }

    static final class Search {

        final long id;
        final int x;
        final int y;
        final int z;
        final Slot slot;
        final ReentrantLock lock;
        private volatile boolean cancelled;

        Search(long id, Slot slot, int x, int y, int z) {
            this.id = id;
            this.slot = slot;
            this.lock = slot.lock;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void cancel() {
            cancelled = true;
        }

        boolean isCancelled() {
            return cancelled;
        }

        long getId() {
            return id;
        }

        int getX() {
            return x;
        }

        int getY() {
            return y;
        }

        int getZ() {
            return z;
        }
    }

    private final Map<Object, Slot> slots = new WeakHashMap<Object, Slot>();
    private long nextId;

    synchronized Search current(Object player) {
        if (player == null) {
            return null;
        }
        Slot slot = slots.get(player);
        if (slot == null || slot.current == null || slot.current.isCancelled()) {
            return null;
        }
        return slot.current;
    }

    /** Starts a new search for the player and cancels any older one, whatever terminal it used. */
    synchronized Search begin(Object player, int x, int y, int z) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        Slot slot = slots.get(player);
        if (slot == null) {
            slot = new Slot();
            slots.put(player, slot);
        }
        Search previous = slot.current;
        if (previous != null) {
            previous.cancel();
        }
        Search search = new Search(++nextId, slot, x, y, z);
        slot.current = search;
        return search;
    }

    boolean isCurrent(Search search) {
        if (search == null || search.isCancelled()) {
            return false;
        }
        synchronized (search.slot) {
            return search.slot.current == search;
        }
    }

    void finish(Search search) {
        if (search == null) {
            return;
        }
        synchronized (search.slot) {
            if (search.slot.current == search) {
                search.slot.current = null;
            }
        }
    }

    /** Cancels the player's running search, if any, because a choice changed. */
    synchronized void cancel(Object player) {
        if (player == null) {
            return;
        }
        Slot slot = slots.get(player);
        if (slot != null && slot.current != null) {
            slot.current.cancel();
        }
    }

    synchronized void clear() {
        for (Slot slot : new ArrayList<Slot>(slots.values())) {
            if (slot.current != null) {
                slot.current.cancel();
                slot.current = null;
            }
        }
        slots.clear();
        nextId = 0L;
    }

    synchronized int activeCount() {
        int count = 0;
        for (Slot slot : slots.values()) {
            if (slot.current != null && !slot.current.isCancelled()) {
                count++;
            }
        }
        return count;
    }

    synchronized List<Search> activeSearches() {
        List<Search> result = new ArrayList<Search>();
        for (Slot slot : slots.values()) {
            if (slot.current != null) {
                result.add(slot.current);
            }
        }
        return result;
    }
}
