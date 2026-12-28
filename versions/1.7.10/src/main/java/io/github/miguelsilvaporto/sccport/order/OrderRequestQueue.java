package io.github.miguelsilvaporto.sccport.order;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.LongSupplier;

/**
 * Queue from packet threads (netty) to the server tick thread. 1.7.10 has no global server task
 * scheduler, so request validation and execution are drained at the start of the server tick.
 */
public final class OrderRequestQueue {

    private final ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<Runnable>();

    public void add(Runnable task) {
        if (task != null) {
            queue.add(task);
        }
    }

    /** Runs every queued task on the calling thread and returns how many ran. */
    public int drain() {
        int count = 0;
        Runnable task;
        while ((task = queue.poll()) != null) {
            task.run();
            count++;
        }
        return count;
    }

    /**
     * Runs queued tasks until the time since this call reaches the budget, leaving the rest for
     * the next tick. A single task cannot be interrupted, so the budget bounds when new work starts.
     */
    public int drain(long budgetNanos, LongSupplier clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock");
        }
        long start = clock.getAsLong();
        int count = 0;
        while (clock.getAsLong() - start < budgetNanos) {
            Runnable task = queue.poll();
            if (task == null) {
                break;
            }
            task.run();
            count++;
        }
        return count;
    }

    public int size() {
        return queue.size();
    }

    public void clear() {
        queue.clear();
    }
}
