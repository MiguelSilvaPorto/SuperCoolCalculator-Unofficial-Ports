package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Orders that cannot run yet wait in the terminal queue instead of being refused. */
class OrderQueueTest {

    @Test
    void secondAndThirdOrdersWhileCrafterBusyWaitInTheQueue() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind(),
                "first order starts");
            assertEquals(
                1,
                support.crafter()
                    .busySlots(),
                "the basic crafter has one job");

            support.requestOrder(support.table, 16);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind(),
                "the second order waits instead of being refused");
            support.requestOrder(support.stick, 64);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind(),
                "the third order waits instead of being refused");
            assertEquals(
                1,
                support.crafter()
                    .busySlots(),
                "only the first order runs on the one crafter");

            support.tickCrafter(5000);
            assertEquals(20L, support.count(support.chestItem));
            support.tickWorld(5000);
            assertEquals(20L, support.count(support.chestItem), "the first order is not repeated");
            assertEquals(16L, support.count(support.table), "the second order finished after the first");
            assertEquals(64L, support.count(support.stick), "the third order finished in order");
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty(),
                "the queue is empty when every order ended");
        } finally {
            support.close();
        }
    }
}
