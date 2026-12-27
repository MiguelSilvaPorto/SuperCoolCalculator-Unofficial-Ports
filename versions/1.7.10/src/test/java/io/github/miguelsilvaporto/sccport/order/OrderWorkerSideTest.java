/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order planning asks items of other mods; they must see the server side, never the player's.
 */
package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class OrderWorkerSideTest {

    @Test
    void otherModsSeeTheServerSideWhileAnOrderIsPlanned() throws Exception {
        final AtomicReference<String> seen = new AtomicReference<String>();
        final CountDownLatch ready = new CountDownLatch(1);
        OrderWorker worker = new OrderWorker("side-test", 1);
        try {
            worker.submit(new OrderWorker.Job<Object>() {

                @Override
                public Object run() {
                    seen.set(
                        Thread.currentThread()
                            .getName());
                    ready.countDown();
                    return null;
                }
            }, null);
            ready.await(10, TimeUnit.SECONDS);
        } finally {
            worker.close();
        }
        // FMLCommonHandler.getEffectiveSide() knows the server side by this start of the name.
        assertEquals("Netty Server IO side-test-1", seen.get());
    }
}
