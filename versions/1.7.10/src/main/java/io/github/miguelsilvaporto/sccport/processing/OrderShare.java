/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fair sharing of a machine kind between orders, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/MachineShare.java. The port divides machines per player first
 * and then among that player's orders, so one player cannot take every machine while another
 * waits, and rotates the remainder every ROTATE ticks so an old large order cannot keep the
 * extra machines forever.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Per-machine-kind fair quota between running orders, grouped by player. */
final class OrderShare {

    static final int STALE = 60;
    static final int ROTATE = 400;

    private static final class Demand {

        final ProcessingOrderJob job;
        final String player;

        Demand(ProcessingOrderJob job) {
            this.job = job;
            this.player = job.playerName();
        }
    }

    private static final Map<Long, ProcessingOrderJob> LIVE = new LinkedHashMap<Long, ProcessingOrderJob>();
    private static long clock;
    private static int version;
    private static String cachedKey;
    private static long cachedNow = Long.MIN_VALUE;
    private static int cachedMachines = -1;
    private static int cachedVersion = -1;
    private static boolean cachedSingle;
    private static Map<Long, Integer> cachedQuotas = Collections.emptyMap();

    private OrderShare() {}

    static void advanceClock() {
        clock++;
    }

    static void clear() {
        LIVE.clear();
        clock = 0L;
        version++;
        invalidateCache();
    }

    private static void invalidateCache() {
        cachedKey = null;
        cachedNow = Long.MIN_VALUE;
        cachedMachines = -1;
        cachedVersion = -1;
        cachedQuotas = Collections.emptyMap();
        cachedSingle = false;
    }

    static long clock() {
        return clock;
    }

    /** Adds a started order to the roster used for fair quotas. */
    static void start(ProcessingOrderJob job) {
        if (job == null) {
            return;
        }
        Long id = Long.valueOf(job.id());
        ProcessingOrderJob previous = LIVE.put(id, job);
        if (previous != job) {
            version++;
        }
        if (LIVE.size() > 512) {
            prune();
        }
    }

    static void forget(ProcessingOrderJob job) {
        if (job == null) {
            return;
        }
        if (LIVE.remove(Long.valueOf(job.id())) != null) {
            version++;
        }
        job.setShareKey("");
    }

    /** Registers that this job is actively trying to use machines of this kind. */
    static void ready(String key, ProcessingOrderJob job, String player, long now) {
        if (key != null && job != null) {
            job.setShareKey(key);
        }
    }

    /** True when another running order of this network has work for this kind of machine or waits for this tool. */
    static boolean wantedByOthers(ProcessingOrderJob job, String network, String machineType, ItemKey tool, long now) {
        for (ProcessingOrderJob other : LIVE.values()) {
            if (other == null || other == job || other.isFinished()) {
                continue;
            }
            if (machineType != null && other.wantsMachineType(network, machineType)
                || tool != null && other.wantsTool(network, tool, now)) {
                return true;
            }
        }
        return false;
    }

    /** Kept for the original call shape; idle jobs are filtered by their ready kinds. */
    static void idle(String key, ProcessingOrderJob job) {
        // Ready kinds are rebuilt on every tick by ProcessingOrderJob.
    }

    /**
     * Quota of machines of this kind this order may use at once. {@code machines} is the number
     * of distinct machines of this kind on the network, busy or free. Returns
     * {@link Integer#MAX_VALUE} when this order is the only demander.
     */
    static int quota(String key, ProcessingOrderJob job, String player, int machines, long now) {
        if (key == null || job == null || machines <= 0) {
            return Integer.MAX_VALUE;
        }
        start(job);
        if (key.equals(cachedKey) && now == cachedNow && machines == cachedMachines && version == cachedVersion) {
            if (cachedSingle) {
                return Integer.MAX_VALUE;
            }
            Integer cached = cachedQuotas.get(Long.valueOf(job.id()));
            return cached == null ? 0 : cached.intValue();
        }
        int split = key.lastIndexOf('|');
        String network = split < 0 ? "" : key.substring(0, split);
        String type = split < 0 ? key : key.substring(split + 1);
        List<Demand> active = new ArrayList<Demand>();
        java.util.Iterator<Map.Entry<Long, ProcessingOrderJob>> iterator = LIVE.entrySet()
            .iterator();
        boolean removed = false;
        while (iterator.hasNext()) {
            Map.Entry<Long, ProcessingOrderJob> entry = iterator.next();
            ProcessingOrderJob other = entry.getValue();
            if (other == null || other.isFinished()) {
                iterator.remove();
                if (other != null) {
                    other.setShareKey("");
                }
                removed = true;
                continue;
            }
            if (other == job || other.wantsMachineType(network, type)) {
                active.add(new Demand(other));
            }
        }
        if (removed) {
            version++;
        }
        if (active.size() <= 1) {
            cachedKey = key;
            cachedNow = now;
            cachedMachines = machines;
            cachedVersion = version;
            cachedSingle = true;
            cachedQuotas = Collections.emptyMap();
            return Integer.MAX_VALUE;
        }
        Collections.sort(active, new Comparator<Demand>() {

            @Override
            public int compare(Demand first, Demand second) {
                return Long.compare(first.job.id(), second.job.id());
            }
        });
        Map<String, List<Demand>> byPlayer = new LinkedHashMap<String, List<Demand>>();
        for (Demand demand : active) {
            List<Demand> list = byPlayer.get(demand.player);
            if (list == null) {
                list = new ArrayList<Demand>();
                byPlayer.put(demand.player, list);
            }
            list.add(demand);
        }
        List<String> players = new ArrayList<String>(byPlayer.keySet());
        Collections.sort(players);
        Map<String, Integer> playerShares = allocate(players, machines, now, 0L);
        Map<Long, Integer> result = new LinkedHashMap<Long, Integer>();
        for (Map.Entry<String, List<Demand>> entry : byPlayer.entrySet()) {
            Integer playerShare = playerShares.get(entry.getKey());
            int shareTotal = playerShare == null ? 0 : playerShare.intValue();
            List<Demand> ownOrders = entry.getValue();
            if (ownOrders.size() <= 1) {
                result.put(Long.valueOf(ownOrders.get(0).job.id()), Integer.valueOf(shareTotal));
                continue;
            }
            Map<Long, Integer> jobShares = allocateJobs(ownOrders, shareTotal, now);
            for (Map.Entry<Long, Integer> jobShare : jobShares.entrySet()) {
                result.put(jobShare.getKey(), jobShare.getValue());
            }
        }
        cachedKey = key;
        cachedNow = now;
        cachedMachines = machines;
        cachedVersion = version;
        cachedSingle = false;
        cachedQuotas = result;
        Integer share = result.get(Long.valueOf(job.id()));
        return share == null ? 0 : share.intValue();
    }

    private static void prune() {
        List<Long> remove = new ArrayList<Long>();
        for (Map.Entry<Long, ProcessingOrderJob> entry : LIVE.entrySet()) {
            ProcessingOrderJob job = entry.getValue();
            if (job == null || job.isFinished()) {
                remove.add(entry.getKey());
            }
        }
        if (!remove.isEmpty()) {
            for (Long id : remove) {
                LIVE.remove(id);
            }
            version++;
        }
        if (LIVE.size() > 512) {
            Long oldest = LIVE.keySet()
                .iterator()
                .next();
            LIVE.remove(oldest);
        }
    }

    private static <T> Map<T, Integer> allocate(List<T> items, int total, long now, long salt) {
        Map<T, Integer> result = new LinkedHashMap<T, Integer>();
        if (items == null || items.isEmpty()) {
            return result;
        }
        int count = items.size();
        if (count == 1) {
            result.put(items.get(0), Integer.valueOf(total));
            return result;
        }
        int base = total / count;
        int remainder = total % count;
        int rotation = (int) (((now + salt) / ROTATE) % count);
        for (int i = 0; i < count; i++) {
            T item = items.get((i + rotation) % count);
            result.put(item, Integer.valueOf(base + (i < remainder ? 1 : 0)));
        }
        return result;
    }

    private static Map<Long, Integer> allocateJobs(List<Demand> demands, int total, long now) {
        List<Long> ids = new ArrayList<Long>(demands.size());
        for (Demand demand : demands) {
            ids.add(Long.valueOf(demand.job.id()));
        }
        Collections.sort(ids);
        return allocate(ids, total, now, ROTATE / 2L);
    }
}
