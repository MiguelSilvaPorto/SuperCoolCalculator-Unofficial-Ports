/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Planning stock with what already admitted jobs will consume removed, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX) network/NetworkView.java reservedBefore/claimedAgainst and
 * network/CraftJob.java remainingNeeds. Nothing is reserved twice for two orders.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Live stock minus the item inputs still promised to accepted crafting jobs. */
public final class OrderReservations {

    private OrderReservations() {}

    public static Map<ItemKey, Long> stockForPlanning(World world, NetworkView view, Map<ItemKey, Long> live) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        if (live != null) {
            for (Map.Entry<ItemKey, Long> entry : live.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    stock.put(
                        entry.getKey(),
                        Long.valueOf(
                            entry.getValue()
                                .longValue()));
                }
            }
        }
        if (world == null || view == null) {
            return stock;
        }
        try {
            for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(world, view)) {
                if (tile == null) {
                    continue;
                }
                for (CrafterJob job : tile.rawJobs()) {
                    if (job == null) {
                        continue;
                    }
                    for (Map.Entry<ItemKey, Long> taken : job.taken()
                        .entrySet()) {
                        if (taken.getKey() == null || taken.getValue() == null) {
                            continue;
                        }
                        long left = stock.containsKey(taken.getKey()) ? stock.get(taken.getKey())
                            .longValue() : 0L;
                        long remain = Math.max(
                            0L,
                            left - taken.getValue()
                                .longValue());
                        if (remain <= 0L) {
                            stock.remove(taken.getKey());
                        } else {
                            stock.put(taken.getKey(), Long.valueOf(remain));
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // A broken network case keeps the plain stock.
        }
        return stock;
    }

    /** What accepted orders will still take out of this network, for the terminal. */
    public static Map<ItemKey, Long> promised(World world, NetworkView view) {
        Map<ItemKey, Long> promised = new LinkedHashMap<ItemKey, Long>();
        if (world == null || view == null) {
            return promised;
        }
        try {
            for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(world, view)) {
                for (CrafterJob job : tile == null ? java.util.Collections.<CrafterJob>emptyList() : tile.rawJobs()) {
                    if (job != null) {
                        add(promised, job.taken());
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // A broken network case shows nothing as reserved.
        }
        return promised;
    }

    static void add(Map<ItemKey, Long> sum, Map<ItemKey, Long> taken) {
        for (Map.Entry<ItemKey, Long> entry : taken.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                Long before = sum.get(entry.getKey());
                long more = entry.getValue()
                    .longValue();
                long total = before == null ? more : before.longValue() + more;
                sum.put(entry.getKey(), Long.valueOf(total < 0L ? Long.MAX_VALUE : total));
            }
        }
    }
}
