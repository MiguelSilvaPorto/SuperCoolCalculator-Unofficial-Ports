package io.github.miguelsilvaporto.sccport.order;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.function.LongSupplier;

/**
 * Small daemon worker pool for order planning. Planning runs on a worker thread on immutable
 * snapshots; its completion callback is queued and only runs when {@link #drain()} is called from
 * the server thread.
 */
public final class OrderWorker {

    public interface Job<T> {

        T run() throws Exception;
    }

    public interface Done<T> {

        void done(T result, Throwable error);
    }

    /**
     * Forge tells the sides apart by this exact thread name, and everything here is server work. With another name
     * a tool that is asked for its container item takes us for the player's side and plays its sound from this
     * thread, which breaks the sound engine of the game.
     */
    public static final String SERVER_SIDE = "Server thread";

    private final ExecutorService executor;
    private final ConcurrentLinkedQueue<Runnable> completed = new ConcurrentLinkedQueue<Runnable>();

    public OrderWorker(String name) {
        this(name, 1);
    }

    /** The name only documents the caller; see {@link #SERVER_SIDE} for the name of the threads. */
    public OrderWorker(String name, int threads) {
        this.executor = Executors.newFixedThreadPool(Math.max(1, threads), new ThreadFactory() {

            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, SERVER_SIDE);
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    public <T> void submit(final Job<T> job, final Done<T> done) {
        if (job == null) {
            throw new IllegalArgumentException("job");
        }
        final Done<T> callback = done;
        executor.execute(new Runnable() {

            @Override
            public void run() {
                T result = null;
                Throwable error = null;
                try {
                    result = job.run();
                } catch (Throwable failure) {
                    error = failure;
                }
                final T finished = result;
                final Throwable failed = error;
                completed.add(new Runnable() {

                    @Override
                    public void run() {
                        if (callback != null) {
                            callback.done(finished, failed);
                        }
                    }
                });
            }
        });
    }

    /** Runs every queued completion on the calling thread and returns how many ran. */
    public int drain() {
        int count = 0;
        Runnable task;
        while ((task = completed.poll()) != null) {
            task.run();
            count++;
        }
        return count;
    }

    /**
     * Runs queued completions until the time since this call reaches the budget, leaving the rest
     * for the next tick. A completion cannot be interrupted, so the budget bounds when one starts.
     */
    public int drain(long budgetNanos, LongSupplier clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock");
        }
        long start = clock.getAsLong();
        int count = 0;
        while (clock.getAsLong() - start < budgetNanos) {
            Runnable task = completed.poll();
            if (task == null) {
                break;
            }
            task.run();
            count++;
        }
        return count;
    }

    public int pendingCompletions() {
        return completed.size();
    }

    public void close() {
        executor.shutdownNow();
    }
}
