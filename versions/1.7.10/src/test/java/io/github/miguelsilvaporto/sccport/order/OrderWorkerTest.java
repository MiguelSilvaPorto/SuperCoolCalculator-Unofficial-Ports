package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.Test;

class OrderWorkerTest {

    @Test
    void planningRunsOnWorkerAndCompletionWaitsForDrain() throws Exception {
        OrderWorker worker = new OrderWorker("order-test", 1);
        try {
            final String caller = Thread.currentThread()
                .getName();
            final CountDownLatch started = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            final AtomicReference<String> jobThread = new AtomicReference<String>();
            final AtomicReference<String> doneThread = new AtomicReference<String>();
            final AtomicReference<Integer> result = new AtomicReference<Integer>();
            final AtomicReference<Throwable> error = new AtomicReference<Throwable>();

            long begin = System.nanoTime();
            worker.submit(new OrderWorker.Job<Integer>() {

                @Override
                public Integer run() throws Exception {
                    jobThread.set(
                        Thread.currentThread()
                            .getName());
                    started.countDown();
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                    return Integer.valueOf(7);
                }
            }, new OrderWorker.Done<Integer>() {

                @Override
                public void done(Integer value, Throwable failure) {
                    doneThread.set(
                        Thread.currentThread()
                            .getName());
                    result.set(value);
                    error.set(failure);
                }
            });
            long submitMillis = (System.nanoTime() - begin) / 1000000L;
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertTrue(submitMillis < 500L, "submit blocked the caller for " + submitMillis + " ms");
            assertNotEquals(caller, jobThread.get());
            assertEquals(OrderWorker.SERVER_SIDE, jobThread.get());
            assertEquals(0, worker.drain(), "nothing is ready before the job finishes");
            assertNull(doneThread.get());

            release.countDown();
            awaitCompletion(worker);
            assertEquals(1, worker.drain());
            assertEquals(caller, doneThread.get(), "completion runs on the draining server thread");
            assertEquals(Integer.valueOf(7), result.get());
            assertNull(error.get());
        } finally {
            worker.close();
        }
    }

    @Test
    void failuresReachTheCompletionCallback() throws Exception {
        OrderWorker worker = new OrderWorker("order-test-error", 1);
        try {
            final AtomicReference<Throwable> error = new AtomicReference<Throwable>();
            final AtomicBoolean done = new AtomicBoolean();
            worker.submit(new OrderWorker.Job<Void>() {

                @Override
                public Void run() {
                    throw new IllegalStateException("boom");
                }
            }, new OrderWorker.Done<Void>() {

                @Override
                public void done(Void value, Throwable failure) {
                    done.set(true);
                    error.set(failure);
                }
            });
            awaitCompletion(worker);
            worker.drain();
            assertTrue(done.get());
            assertNotNull(error.get());
            assertEquals(
                "boom",
                error.get()
                    .getMessage());
        } finally {
            worker.close();
        }
    }

    @Test
    void completionDrainStopsAtTheTickBudgetAndKeepsTheRest() throws Exception {
        OrderWorker worker = new OrderWorker("order-budget", 1);
        try {
            final AtomicInteger finished = new AtomicInteger();
            final AtomicLong clock = new AtomicLong(0L);
            for (int i = 0; i < 7; i++) {
                worker.submit(new OrderWorker.Job<Void>() {

                    @Override
                    public Void run() {
                        return null;
                    }
                }, new OrderWorker.Done<Void>() {

                    @Override
                    public void done(Void value, Throwable error) {
                        finished.incrementAndGet();
                        clock.addAndGet(1_000_000L);
                    }
                });
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (worker.pendingCompletions() < 7 && System.nanoTime() < deadline) {
                Thread.sleep(2L);
            }
            assertEquals(7, worker.pendingCompletions());
            final LongSupplier tickClock = new LongSupplier() {

                @Override
                public long getAsLong() {
                    return clock.get();
                }
            };
            // Each callback advances the clock by 1 ms; a 5 ms budget runs five of them.
            assertEquals(5, worker.drain(5_000_000L, tickClock));
            assertEquals(5, finished.get());
            assertEquals(2, worker.pendingCompletions(), "the rest waits for the next tick");
            assertEquals(2, worker.drain(5_000_000L, tickClock));
            assertEquals(7, finished.get());
            assertEquals(0, worker.pendingCompletions());
        } finally {
            worker.close();
        }
    }

    private static void awaitCompletion(OrderWorker worker) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (worker.pendingCompletions() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(2L);
        }
        assertTrue(worker.pendingCompletions() > 0, "worker did not finish in time");
    }
}
