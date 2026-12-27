/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Craftable list merge adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;

/** Merges craftable items that are not in stock into the terminal list counts. */
public final class OrderTerminalList {

    private OrderTerminalList() {}

    public static Map<ItemKey, Long> merge(Map<ItemKey, Long> stock, List<ItemKey> craftables, boolean showCraftable) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        if (stock != null) {
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                if (entry != null && entry.getKey() != null) {
                    result.put(entry.getKey(), entry.getValue() == null ? Long.valueOf(0L) : entry.getValue());
                }
            }
        }
        if (showCraftable && craftables != null) {
            for (ItemKey key : craftables) {
                if (key != null && !result.containsKey(key)) {
                    result.put(key, Long.valueOf(0L));
                }
            }
        }
        return result;
    }

    /** Entries shown without any stored amount are the craftable-only ones. */
    public static boolean isCraftableOnly(TerminalEntry entry) {
        return entry != null && entry.getCount() <= 0L;
    }
}
