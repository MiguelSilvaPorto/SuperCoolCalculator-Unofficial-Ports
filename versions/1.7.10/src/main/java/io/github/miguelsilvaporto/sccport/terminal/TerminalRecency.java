/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recency tracking adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/StockRecency.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * The order in which item kinds last changed in the terminal list, used by the original
 * "Recently changed" sort.
 */
public final class TerminalRecency {

    private static final int LIMIT = 20000;

    private final Map<ItemKey, Long> changed = new HashMap<ItemKey, Long>();
    private long round;

    public long nextRound() {
        round++;
        return round;
    }

    public void mark(ItemKey key, long order) {
        if (key == null) {
            return;
        }
        changed.put(key, Long.valueOf(order));
        if (changed.size() > LIMIT) {
            forgetOlderHalf();
        }
    }

    public long of(ItemKey key) {
        if (key == null) {
            return 0L;
        }
        Long order = changed.get(key);
        return order == null ? 0L : order.longValue();
    }

    /**
     * Marks the keys whose count changed between two full lists. As in the original, an empty
     * previous list (the first list after opening the screen) marks nothing.
     */
    public void markDiff(Map<ItemKey, Long> before, Map<ItemKey, Long> after) {
        if (before == null || before.isEmpty() || after == null) {
            return;
        }
        long order = nextRound();
        for (Map.Entry<ItemKey, Long> entry : after.entrySet()) {
            ItemKey key = entry.getKey();
            if (key == null) {
                continue;
            }
            Long oldCount = before.get(key);
            Long newCount = entry.getValue();
            if (newCount == null ? oldCount != null : !newCount.equals(oldCount)) {
                mark(key, order);
            }
        }
    }

    /** Marks every item mentioned by a delta as changed in the same round. */
    public void markChanges(Map<ItemKey, Long> changes) {
        if (changes == null || changes.isEmpty()) {
            return;
        }
        long order = nextRound();
        for (ItemKey key : changes.keySet()) {
            mark(key, order);
        }
    }

    public void clear() {
        changed.clear();
        round = 0L;
    }

    private void forgetOlderHalf() {
        List<Long> orders = new ArrayList<Long>(changed.values());
        Collections.sort(orders);
        long middle = orders.get(orders.size() / 2)
            .longValue();
        removeOlderThan(middle, false);
        if (changed.size() > LIMIT) {
            removeOlderThan(middle, true);
        }
    }

    private void removeOlderThan(long middle, boolean inclusive) {
        java.util.Iterator<Map.Entry<ItemKey, Long>> iterator = changed.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<ItemKey, Long> entry = iterator.next();
            Long value = entry.getValue();
            if (value != null && (inclusive ? value.longValue() <= middle : value.longValue() < middle)) {
                iterator.remove();
            }
        }
    }
}
