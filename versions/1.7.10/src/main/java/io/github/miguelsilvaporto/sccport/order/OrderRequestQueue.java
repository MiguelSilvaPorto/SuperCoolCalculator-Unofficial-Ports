package io.github.miguelsilvaporto.sccport.order;

import java.util.concurrent.ConcurrentLinkedQueue;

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

    public int size() {
        return queue.size();
    }

    public void clear() {
        queue.clear();
    }
}
