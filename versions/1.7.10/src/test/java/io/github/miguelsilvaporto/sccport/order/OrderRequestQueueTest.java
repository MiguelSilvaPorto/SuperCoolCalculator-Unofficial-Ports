package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.Test;

class OrderRequestQueueTest {

    @Test
    void requestDrainStopsAtTheTickBudgetAndKeepsTheRest() {
        OrderRequestQueue queue = new OrderRequestQueue();
        final AtomicInteger ran = new AtomicInteger();
        final AtomicLong clock = new AtomicLong(0L);
        for (int i = 0; i < 7; i++) {
            queue.add(new Runnable() {

                @Override
                public void run() {
                    ran.incrementAndGet();
                    clock.addAndGet(1_000_000L);
                }
            });
        }
        final LongSupplier tickClock = new LongSupplier() {

            @Override
            public long getAsLong() {
                return clock.get();
            }
        };
        assertEquals(5, queue.drain(5_000_000L, tickClock));
        assertEquals(5, ran.get());
        assertEquals(2, queue.size(), "tasks left over wait for the next tick");
        assertEquals(2, queue.drain(5_000_000L, tickClock));
        assertEquals(7, ran.get());
        assertEquals(0, queue.size());
    }
}
