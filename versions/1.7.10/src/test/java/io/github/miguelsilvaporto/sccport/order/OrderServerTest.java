package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import net.minecraft.entity.player.EntityPlayerMP;

import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

class OrderServerTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Test
    void closingTheWindowCancelsItsRunningPlan() throws Exception {
        OrderServer.serverStarted();
        try {
            final EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            final OrderPlanTracker.Search search = OrderServer.PLAN_TRACKER.begin(player, 1, 2, 3);
            final AtomicBoolean sawCancellation = new AtomicBoolean();
            final CountDownLatch searching = new CountDownLatch(1);
            OrderServer.submitAvailabilityJob(new OrderWorker.Job<Void>() {

                @Override
                public Void run() {
                    searching.countDown();
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                    while (!search.isCancelled() && System.nanoTime() < deadline) {
                        Thread.yield();
                    }
                    sawCancellation.set(search.isCancelled());
                    return null;
                }
            }, new OrderWorker.Done<Void>() {

                @Override
                public void done(Void result, Throwable error) {}
            });
            assertTrue(searching.await(5, TimeUnit.SECONDS));
            OrderServer.playerClosedTerminal(player, null, 1, 2, 3);
            assertTrue(search.isCancelled(), "closing the window cancels the search token");
            assertFalse(OrderServer.PLAN_TRACKER.isCurrent(search));
            assertNull(OrderServer.PLAN_TRACKER.current(player));
            assertEquals(0, OrderServer.PLAN_TRACKER.activeCount());
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (OrderServer.pendingCompletions() == 0 && System.nanoTime() < deadline) {
                Thread.sleep(2L);
            }
            OrderServer.tickServer();
            assertTrue(sawCancellation.get(), "the running search sees the close cancellation");
        } finally {
            OrderServer.serverStopping();
        }
    }

    @Test
    void serverTickSharesFiveMillisecondsBetweenRequestsAndFinishedPlans() throws Exception {
        OrderServer.serverStarted();
        try {
            final AtomicInteger finished = new AtomicInteger();
            final AtomicLong clock = new AtomicLong(0L);
            for (int i = 0; i < 7; i++) {
                OrderServer.submitAvailabilityJob(new OrderWorker.Job<Void>() {

                    @Override
                    public Void run() {
                        return null;
                    }
                }, new OrderWorker.Done<Void>() {

                    @Override
                    public void done(Void result, Throwable error) {
                        finished.incrementAndGet();
                        clock.addAndGet(1_000_000L);
                    }
                });
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (OrderServer.pendingCompletions() < 7 && System.nanoTime() < deadline) {
                Thread.sleep(2L);
            }
            assertEquals(7, OrderServer.pendingCompletions());
            final LongSupplier tickClock = new LongSupplier() {

                @Override
                public long getAsLong() {
                    return clock.get();
                }
            };
            OrderServer.tickServer(OrderServer.TICK_BUDGET_NANOS, tickClock);
            assertEquals(5, finished.get(), "the first tick uses the whole five milliseconds");
            assertEquals(2, OrderServer.pendingCompletions(), "the rest runs on later ticks");
            OrderServer.tickServer(OrderServer.TICK_BUDGET_NANOS, tickClock);
            assertEquals(7, finished.get());
            assertEquals(0, OrderServer.pendingCompletions());
        } finally {
            OrderServer.serverStopping();
        }
    }

    @Test
    void slowPlanDoesNotHoldTheServerTick() throws Exception {
        OrderServer.serverStarted();
        // Load the tick's classes once before timing the case with a busy worker.
        OrderServer.tickServer(0L, new LongSupplier() {

            @Override
            public long getAsLong() {
                return 0L;
            }
        });
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger finished = new AtomicInteger();
        try {
            OrderServer.submitAvailabilityJob(new OrderWorker.Job<Void>() {

                @Override
                public Void run() throws Exception {
                    started.countDown();
                    release.await(5, TimeUnit.SECONDS);
                    return null;
                }
            }, new OrderWorker.Done<Void>() {

                @Override
                public void done(Void result, Throwable error) {
                    finished.incrementAndGet();
                }
            });
            assertTrue(started.await(5, TimeUnit.SECONDS));
            long before = System.nanoTime();
            OrderServer.tickServer();
            long elapsed = System.nanoTime() - before;
            assertEquals(0, finished.get(), "the running plan has not finished yet");
            assertTrue(
                elapsed < 1_000_000_000L,
                "the tick returned while the worker was still busy: " + (elapsed / 1_000_000L) + " ms");
            release.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (OrderServer.pendingCompletions() == 0 && System.nanoTime() < deadline) {
                Thread.sleep(2L);
            }
            OrderServer.tickServer();
            assertEquals(1, finished.get());
        } finally {
            release.countDown();
            OrderServer.serverStopping();
        }
    }
}
