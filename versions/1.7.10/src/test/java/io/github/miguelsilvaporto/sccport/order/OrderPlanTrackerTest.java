package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class OrderPlanTrackerTest {

    @Test
    void newerRequestCancelsTheOldTokenForTheSamePlayer() {
        OrderPlanTracker tracker = new OrderPlanTracker();
        Object player = new Object();
        OrderPlanTracker.Search first = tracker.begin(player, 1, 2, 3);
        assertTrue(tracker.isCurrent(first));
        assertTrue(tracker.current(player) == first);

        OrderPlanTracker.Search second = tracker.begin(player, 1, 2, 3);
        assertTrue(first.isCancelled());
        assertFalse(tracker.isCurrent(first));
        assertTrue(tracker.isCurrent(second));
        assertSame(first.lock, second.lock, "the old and new search share one per-player lock");

        tracker.finish(first);
        assertTrue(tracker.isCurrent(second), "finishing an old search must not clear the newer one");
        tracker.finish(second);
        assertEquals(0, tracker.activeCount());
        assertTrue(tracker.current(player) == null);
    }

    @Test
    void changingAChoiceCancelsTheRunningSearchForThatPlayer() {
        OrderPlanTracker tracker = new OrderPlanTracker();
        Object player = new Object();
        OrderPlanTracker.Search search = tracker.begin(player, 4, 5, 6);
        tracker.cancel(player);
        assertTrue(search.isCancelled());
        assertFalse(tracker.isCurrent(search));
        org.junit.jupiter.api.Assertions.assertNull(tracker.current(player));
        tracker.finish(search);
        assertEquals(0, tracker.activeCount());
        tracker.clear();
    }

    @Test
    void searchesOfOnePlayerNeverOverlapEvenIfTheOldOneIsCancelledLate() throws Exception {
        final OrderPlanTracker tracker = new OrderPlanTracker();
        final Object player = new Object();
        final OrderPlanTracker.Search first = tracker.begin(player, 0, 0, 0);
        final CountDownLatch firstRunning = new CountDownLatch(1);
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger maxRunning = new AtomicInteger();
        OrderWorker worker = new OrderWorker("tracker-test", 2);
        try {
            worker.submit(new OrderWorker.Job<Integer>() {

                @Override
                public Integer run() {
                    first.lock.lock();
                    try {
                        int now = running.incrementAndGet();
                        maxRunning.accumulateAndGet(now, Math::max);
                        firstRunning.countDown();
                        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                        while (!first.isCancelled() && System.nanoTime() < deadline) {
                            Thread.yield();
                        }
                        running.decrementAndGet();
                        return first.isCancelled() ? 1 : 0;
                    } finally {
                        first.lock.unlock();
                    }
                }
            }, null);
            assertTrue(firstRunning.await(5, TimeUnit.SECONDS));

            final OrderPlanTracker.Search second = tracker.begin(player, 0, 0, 0);
            worker.submit(new OrderWorker.Job<Integer>() {

                @Override
                public Integer run() {
                    second.lock.lock();
                    try {
                        if (second.isCancelled()) {
                            return 0;
                        }
                        int now = running.incrementAndGet();
                        maxRunning.accumulateAndGet(now, Math::max);
                        running.decrementAndGet();
                        return 1;
                    } finally {
                        second.lock.unlock();
                    }
                }
            }, null);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (worker.pendingCompletions() < 2 && System.nanoTime() < deadline) {
                Thread.sleep(2L);
            }
            assertEquals(2, worker.drain());
            assertEquals(1, maxRunning.get(), "only one search of the player runs at a time");
            assertEquals(0, running.get());
        } finally {
            worker.close();
            tracker.clear();
        }
    }
}
