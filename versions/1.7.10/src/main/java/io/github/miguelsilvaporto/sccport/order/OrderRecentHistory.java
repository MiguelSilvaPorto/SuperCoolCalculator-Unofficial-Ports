/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recent order list rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files network/RecentOrders.java and client/RecentOrdersClient.java (max 18, newest first).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Pure rules of the recent orders row: newest first, one line per item, at most 18 lines and
 * amounts clamped to the order range.
 */
public final class OrderRecentHistory {

    public static final int MAX = 18;

    private OrderRecentHistory() {}

    /** Returns a normalized newest first copy; null or invalid entries are skipped. */
    public static List<OrderRecentLine> normalize(List<OrderRecentLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return new ArrayList<OrderRecentLine>();
        }
        List<OrderRecentLine> result = new ArrayList<OrderRecentLine>();
        Set<ItemKey> seen = new HashSet<ItemKey>();
        for (OrderRecentLine line : lines) {
            if (line == null || result.size() >= MAX) {
                continue;
            }
            ItemKey key = line.getKey();
            long amount = line.getAmount();
            if (key == null || amount < 1L || !seen.add(key)) {
                continue;
            }
            if (amount > OrderLimits.MAX_AMOUNT) {
                amount = OrderLimits.MAX_AMOUNT;
            }
            result.add(new OrderRecentLine(key, amount));
        }
        return result;
    }

    /** Puts the item at the front with the new amount, moving or adding its existing line. */
    public static List<OrderRecentLine> record(List<OrderRecentLine> current, ItemKey key, long amount) {
        if (key == null || amount < 1L) {
            return normalize(current);
        }
        long clamped = Math.min(OrderLimits.MAX_AMOUNT, amount);
        List<OrderRecentLine> result = new ArrayList<OrderRecentLine>(MAX);
        result.add(new OrderRecentLine(key, clamped));
        if (current != null) {
            for (OrderRecentLine line : current) {
                if (line == null || line.getKey() == null || result.size() >= MAX) {
                    continue;
                }
                if (key.equals(line.getKey())) {
                    continue;
                }
                if (containsKey(result, line.getKey())) {
                    continue;
                }
                long existing = Math.min(OrderLimits.MAX_AMOUNT, line.getAmount());
                if (existing >= 1L) {
                    result.add(new OrderRecentLine(line.getKey(), existing));
                }
            }
        }
        return result;
    }

    /** Removes the item from the recent list, keeping the remaining order. */
    public static List<OrderRecentLine> forget(List<OrderRecentLine> current, ItemKey key) {
        List<OrderRecentLine> normalized = normalize(current);
        if (key == null) {
            return normalized;
        }
        List<OrderRecentLine> result = new ArrayList<OrderRecentLine>(normalized.size());
        for (OrderRecentLine line : normalized) {
            if (!key.equals(line.getKey())) {
                result.add(line);
            }
        }
        return result;
    }

    public static OrderRecentLine find(List<OrderRecentLine> lines, ItemKey key) {
        if (lines == null || key == null) {
            return null;
        }
        for (OrderRecentLine line : lines) {
            if (line != null && key.equals(line.getKey())) {
                return line;
            }
        }
        return null;
    }

    private static boolean containsKey(List<OrderRecentLine> lines, ItemKey key) {
        for (OrderRecentLine line : lines) {
            if (line != null && key.equals(line.getKey())) {
                return true;
            }
        }
        return false;
    }
}
