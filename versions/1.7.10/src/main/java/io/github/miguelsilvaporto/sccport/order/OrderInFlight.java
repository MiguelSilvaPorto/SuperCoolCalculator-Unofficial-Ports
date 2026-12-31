/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Counts what the network still expects from running jobs and queued order list lines, so
 * "top up" only orders what is really missing. Written for this port.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Expected item amounts of one network: running jobs plus order list lines being planned. */
public final class OrderInFlight {

    private static final long CACHE_TICKS = 10L;
    private static final Map<String, Map<ItemKey, Long>> RESERVED = new LinkedHashMap<String, Map<ItemKey, Long>>();
    private static World cachedWorld;
    private static NetworkView cachedView;
    private static long cachedTick = Long.MIN_VALUE;
    private static Map<ItemKey, Long> cached;

    private OrderInFlight() {}

    /** Reserves an amount before an order list line is submitted. */
    public static synchronized void reserve(String networkKey, ItemKey key, long amount) {
        if (networkKey == null || networkKey.isEmpty() || key == null || amount <= 0L) {
            return;
        }
        Map<ItemKey, Long> map = RESERVED.get(networkKey);
        if (map == null) {
            map = new LinkedHashMap<ItemKey, Long>();
            RESERVED.put(networkKey, map);
        }
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        cachedView = null;
    }

    /** Releases a reservation after its plan finished, failed or was cancelled. */
    public static synchronized void release(String networkKey, ItemKey key, long amount) {
        if (networkKey == null || key == null || amount <= 0L) {
            return;
        }
        Map<ItemKey, Long> map = RESERVED.get(networkKey);
        if (map == null) {
            return;
        }
        Long current = map.get(key);
        if (current == null) {
            return;
        }
        long next = current.longValue() - amount;
        if (next <= 0L) {
            map.remove(key);
        } else {
            map.put(key, Long.valueOf(next));
        }
        if (map.isEmpty()) {
            RESERVED.remove(networkKey);
        }
        cachedView = null;
    }

    public static synchronized void clear() {
        RESERVED.clear();
        cachedWorld = null;
        cachedView = null;
        cachedTick = Long.MIN_VALUE;
        cached = null;
    }

    /** Map of items still on their way to the network; cached for a few ticks per view. */
    public static synchronized Map<ItemKey, Long> onOrder(World world, NetworkView view) {
        if (world == null || view == null) {
            return Collections.emptyMap();
        }
        long now = world.getTotalWorldTime();
        if (cached != null && cachedWorld == world
            && cachedView == view
            && now >= cachedTick
            && now - cachedTick < CACHE_TICKS) {
            return cached;
        }
        mapBuild(world, view, now);
        return cached;
    }

    private static void mapBuild(World world, NetworkView view, long now) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        String networkKey = WorldOrderHost.networkKeyOf(view);
        if (!networkKey.isEmpty()) {
            try {
                merge(result, ProcessingOrders.activeTargets(world, networkKey));
            } catch (RuntimeException | LinkageError ignored) {
                // A broken processing store must not stop previews or ordering.
            }
        }
        try {
            for (CrafterJobView job : CrafterNetwork.runningJobs(world, view)) {
                ItemKey key = job.resultKey();
                long remaining = Math.max(0L, (long) job.amount() - job.doneItems());
                if (key != null && remaining > 0L) {
                    add(result, key, remaining);
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Foreign crafters must not stop previews or ordering.
        }
        Map<ItemKey, Long> reserved = RESERVED.get(networkKey);
        if (reserved != null) {
            merge(result, reserved);
        }
        Map<ItemKey, Long> immutable = Collections.unmodifiableMap(result);
        cachedWorld = world;
        cachedView = view;
        cachedTick = now;
        cached = immutable;
    }

    private static void merge(Map<ItemKey, Long> target, Map<ItemKey, Long> source) {
        if (source == null) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                add(
                    target,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
    }

    private static void add(Map<ItemKey, Long> target, ItemKey key, long amount) {
        Long current = target.get(key);
        long total = (current == null ? 0L : current.longValue()) + amount;
        target.put(key, Long.valueOf(Math.min(OrderBook.MAX_AMOUNT * 4L, total)));
    }

    /** Test seam: reads the reserved table without building a network snapshot. */
    public static synchronized Map<ItemKey, Long> reserved(String networkKey) {
        Map<ItemKey, Long> map = RESERVED.get(networkKey);
        return map == null ? Collections.<ItemKey, Long>emptyMap()
            : Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(map));
    }
}
