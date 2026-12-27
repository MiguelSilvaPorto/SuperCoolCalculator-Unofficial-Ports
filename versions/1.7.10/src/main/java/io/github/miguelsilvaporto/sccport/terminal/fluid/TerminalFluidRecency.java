/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recency tracking adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/StockRecency.java, translated to fluid keys.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** The order in which fluid rows last changed, used by the "Recently changed" sort. */
public final class TerminalFluidRecency {

    private static final int LIMIT = 20000;

    private final Map<TerminalFluidKey, Long> changed = new HashMap<TerminalFluidKey, Long>();
    private long round;

    public long nextRound() {
        round++;
        return round;
    }

    public void mark(TerminalFluidKey key, long order) {
        if (key == null) {
            return;
        }
        changed.put(key, Long.valueOf(order));
        if (changed.size() > LIMIT) {
            forgetOlderHalf();
        }
    }

    public long of(TerminalFluidKey key) {
        if (key == null) {
            return 0L;
        }
        Long order = changed.get(key);
        return order == null ? 0L : order.longValue();
    }

    public void markDiff(Map<TerminalFluidKey, Long> before, Map<TerminalFluidKey, Long> after) {
        if (before == null || before.isEmpty() || after == null) {
            return;
        }
        long order = nextRound();
        for (Map.Entry<TerminalFluidKey, Long> entry : after.entrySet()) {
            TerminalFluidKey key = entry.getKey();
            if (key == null) {
                continue;
            }
            Long oldAmount = before.get(key);
            Long newAmount = entry.getValue();
            if (newAmount == null ? oldAmount != null : !newAmount.equals(oldAmount)) {
                mark(key, order);
            }
        }
    }

    public void markChanges(Map<TerminalFluidKey, Long> changes) {
        if (changes == null || changes.isEmpty()) {
            return;
        }
        long order = nextRound();
        for (TerminalFluidKey key : changes.keySet()) {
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
        Iterator<Map.Entry<TerminalFluidKey, Long>> iterator = changed.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<TerminalFluidKey, Long> entry = iterator.next();
            Long value = entry.getValue();
            if (value != null && (inclusive ? value.longValue() <= middle : value.longValue() < middle)) {
                iterator.remove();
            }
        }
    }
}
