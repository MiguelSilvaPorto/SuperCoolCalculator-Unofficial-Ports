/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Steps of an order that an ME network builds, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CraftJob.java (tickAe2). See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.HashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Hands the open steps of one order to an {@link OutsideCrafter} and takes the finished items out of the
 * storage. Only what was really taken counts as done, so nothing is counted that is not there. It lives
 * in memory only: after a restart AE2 drops the old work by itself and the rest is ordered again.
 */
final class OutsideSteps {

    /** Ticks until the next try after AE2 could not take the order. */
    static final int RETRY_TICKS = 100;

    /** Takes finished items out of the network into the order; returns how many there were. */
    interface Collector {

        long collect(ItemKey key, long amount);
    }

    private static final class Work {

        OutsideCrafter.Order order;
        long asked;
        long taken;
        long waitUntil;
        /** Set once no crafting processor was big enough; later orders are not bigger than this. */
        long limit;
        String message = "";
    }

    private final Map<Integer, Work> works = new HashMap<Integer, Work>();

    static boolean isOutside(String machineType) {
        return OutsideCrafter.AE2.equals(machineType);
    }

    /**
     * Moves one step on and returns the items that arrived for it.
     *
     * @param needed items the step still lacks
     */
    long tick(int step, ItemKey key, long needed, OutsideCrafter crafter, Collector collector, long now) {
        Work work = works.get(Integer.valueOf(step));
        if (work == null) {
            work = new Work();
            works.put(Integer.valueOf(step), work);
        }
        if (work.order == null) {
            begin(work, key, needed, crafter, now);
            return 0L;
        }
        OutsideCrafter.State state = work.order.poll();
        long got = takeFinished(work, key, needed, collector);
        switch (state) {
            case PLANNING:
            case RUNNING:
                work.message = Localized.key("scc_processing.msg.ae2_running");
                if (got >= needed) {
                    release(work);
                }
                break;
            case DONE:
                // The storage may show the last items a moment later than AE2 says it is done.
                if (got >= needed || work.taken >= work.asked) {
                    end(work, now);
                } else if (work.waitUntil == 0L) {
                    work.waitUntil = now + RETRY_TICKS;
                } else if (now >= work.waitUntil) {
                    end(work, now);
                }
                break;
            case MISSING:
                work.message = missingText(work.order.missing());
                retry(work, now);
                break;
            case NO_CPU:
                work.message = Localized.key("scc_processing.msg.ae2_no_cpu");
                retry(work, now);
                break;
            case TOO_SMALL:
                if (work.asked > 1L) {
                    work.limit = Math.max(1L, work.asked / 2L);
                    end(work, now);
                } else {
                    work.message = Localized.key("scc_processing.msg.ae2_no_cpu");
                    retry(work, now);
                }
                break;
            default:
                work.message = Localized.key("scc_processing.msg.ae2_failed");
                retry(work, now);
                break;
        }
        return got;
    }

    private static void begin(Work work, ItemKey key, long needed, OutsideCrafter crafter, long now) {
        if (now < work.waitUntil) {
            return;
        }
        work.asked = work.limit > 0L ? Math.min(work.limit, needed) : needed;
        work.taken = 0L;
        work.waitUntil = 0L;
        work.order = crafter == null ? null : crafter.begin(key, work.asked);
        if (work.order == null) {
            work.message = Localized.key("scc_processing.msg.ae2_gone");
            work.waitUntil = now + RETRY_TICKS;
        } else {
            work.message = Localized.key("scc_processing.msg.ae2_running");
        }
    }

    private static long takeFinished(Work work, ItemKey key, long needed, Collector collector) {
        long ready = Math.min(needed, work.order.delivered() - work.taken);
        if (ready <= 0L) {
            return 0L;
        }
        long got = Math.max(0L, collector.collect(key, ready));
        work.taken += got;
        return got;
    }

    /** The order is through; what is still missing is asked for at once. */
    private static void end(Work work, long now) {
        work.order = null;
        work.waitUntil = now;
    }

    private static void retry(Work work, long now) {
        release(work);
        work.waitUntil = now + RETRY_TICKS;
    }

    private static void release(Work work) {
        OutsideCrafter.Order order = work.order;
        work.order = null;
        if (order != null) {
            order.cancel();
        }
    }

    private static String missingText(Map<ItemKey, Long> missing) {
        for (Map.Entry<ItemKey, Long> entry : missing.entrySet()) {
            String name;
            try {
                name = entry.getKey()
                    .toStack(1)
                    .getDisplayName();
            } catch (RuntimeException foreign) {
                name = "?";
            }
            return Localized.key("scc_processing.msg.ae2_missing", String.valueOf(entry.getValue()), name);
        }
        return Localized.key("scc_processing.msg.ae2_missing_any");
    }

    /** True while AE2 works on something for this order. */
    boolean working() {
        for (Work work : works.values()) {
            if (work.order != null) {
                return true;
            }
        }
        return false;
    }

    /** Why the order waits, or an empty text. */
    String message() {
        for (Work work : works.values()) {
            if (!work.message.isEmpty()) {
                return work.message;
            }
        }
        return "";
    }

    void finished(int step) {
        Work work = works.remove(Integer.valueOf(step));
        if (work != null) {
            release(work);
        }
    }

    void cancelAll() {
        for (Work work : works.values()) {
            release(work);
        }
        works.clear();
    }
}
