package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;

/** Machine orders share the queue with table orders and run through ProcessingOrders with the same id. */
class OrderQueueMachineTest {

    @Test
    void queuedMachineOrderStartsThroughProcessingAndConservesItems() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport();
        Item machineOut = OrderTestSupport.registeredItem();
        support.addMachineRecipe(support.log, machineOut, 2);
        support.start();
        try {
            support.installMachine();
            support.setSlots(support.log, 60);
            support.invalidate();
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            support.requestOrder(support.table, 16);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            support.requestOrder(machineOut, 4);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
            assertEquals(2, queued.size());
            OrderQueue.Entry machineEntry = queued.get(1);
            long machineId = machineEntry.id();
            assertTrue(machineEntry.machine());
            JobView view = JobCatalog.find(support.world, support.view(), JobSource.PROCESSING, machineId);
            assertTrue(view != null && view.queued, "machine order is listed as a queued processing job");

            support.tickWorld(8000);
            assertEquals(20L, support.count(support.chestItem), "table order finished");
            assertEquals(16L, support.count(support.table), "queued table order finished");
            assertEquals(4L, support.count(machineOut), "machine order finished");
            assertEquals(2L, support.count(support.log), "60 - 40 - 16 - 2 logs consumed");
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
            assertTrue(
                ProcessingOrders.jobs(support.world)
                    .isEmpty(),
                "processing job finished");
            assertNull(JobCatalog.find(support.world, support.view(), JobSource.PROCESSING, machineId));
        } finally {
            support.close();
        }
    }
}
