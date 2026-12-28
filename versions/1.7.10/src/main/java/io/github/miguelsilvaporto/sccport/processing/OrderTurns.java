/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Decides which autocrafting orders of a world are looked at in this tick.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.load.WorkLoad;

/**
 * An order that works is looked at in every tick. One that waits for a machine or for room in the
 * storage is looked at every few ticks. When the time of a tick is used up, the next tick goes on
 * with the order after the last one, so every order gets its turn.
 */
final class OrderTurns {

    static final int WAITING_TICKS = 8;

    private final Map<Long, Long> nextLook = new HashMap<Long, Long>();
    private long lastId = Long.MIN_VALUE;
    private long lastNow = Long.MIN_VALUE;
    private long left;

    /** The orders to look at now, in turns; the caller reports each with {@link #done}. */
    Iterable<ProcessingOrderJob> due(List<ProcessingOrderJob> jobs, long now) {
        left = WorkLoad.slice(WorkLoad.Kind.ORDERS);
        boolean frozen = now <= lastNow;
        lastNow = now;
        Set<Long> ids = new HashSet<Long>();
        List<ProcessingOrderJob> after = new ArrayList<ProcessingOrderJob>();
        List<ProcessingOrderJob> before = new ArrayList<ProcessingOrderJob>();
        for (ProcessingOrderJob job : jobs) {
            Long id = Long.valueOf(job.id());
            ids.add(id);
            Long next = nextLook.get(id);
            if (!frozen && next != null && now < next.longValue() && next.longValue() - now <= longestPause()) {
                continue;
            }
            (job.id() > lastId ? after : before).add(job);
        }
        nextLook.keySet()
            .retainAll(ids);
        after.addAll(before);
        final List<ProcessingOrderJob> order = after;
        return () -> new java.util.Iterator<ProcessingOrderJob>() {

            private int index;

            @Override
            public boolean hasNext() {
                // One order is always looked at, or a single slow one would block all for ever.
                return index < order.size() && (index == 0 || left > 0L);
            }

            @Override
            public ProcessingOrderJob next() {
                return order.get(index++);
            }
        };
    }

    private static long longestPause() {
        return (long) WAITING_TICKS * WorkLoad.MAX_FACTOR;
    }

    /** {@code pause} is one tick, or more while the network needs too much time. */
    void done(ProcessingOrderJob job, long now, long pause, long nanos) {
        left -= nanos;
        lastId = job.id();
        boolean waits = job.isWaitingForMachine() || job.state() == ProcessingOrderJob.State.RETURNING;
        nextLook.put(Long.valueOf(job.id()), Long.valueOf(now + pause * (waits ? WAITING_TICKS : 1)));
    }
}
