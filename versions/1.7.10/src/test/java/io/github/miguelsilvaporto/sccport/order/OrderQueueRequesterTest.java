package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.parts.BlockRequester;
import io.github.miguelsilvaporto.sccport.parts.RequesterOrders;
import io.github.miguelsilvaporto.sccport.parts.RequesterRow;
import io.github.miguelsilvaporto.sccport.parts.TileEntityRequester;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Requester rows place their order in the shared queue and follow its id to the end. */
class OrderQueueRequesterTest {

    @Test
    void requesterOrderWaitsInTheSharedQueueAndIsFollowedToDone() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            TileEntityRequester requester = new TileEntityRequester();
            support.world.put(0, 64, 1, new BlockRequester(), 0, requester);
            support.invalidate();
            support.view();
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());

            requester.setItem(0, ItemKey.of(new ItemStack(support.table, 1)));
            requester.setAmount(0, 16L);
            requester.setBatch(0, 0);
            requester.toggle(0);
            requester.updateEntity();
            RequesterRow row = requester.row(0);
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (row.jobId == 0L && System.nanoTime() < deadline) {
                RequesterOrders.tickServer();
                if (row.jobId != 0L) {
                    break;
                }
                Thread.sleep(2L);
            }
            assertTrue(row.jobId != 0L, "requester submitted an order, state=" + row.state);
            assertEquals("order", row.state);
            OrderQueue.Entry queued = OrderQueue.find(support.world, row.jobId);
            assertNotNull(queued, "requester order is visible in the shared queue");
            assertTrue(queued.queued());
            assertEquals("requester", queued.origin());
            JobView view = JobCatalog.find(support.world, support.view(), JobSource.CRAFTER, row.jobId);
            assertNotNull(view);
            assertTrue(view.queued);
            assertEquals("requester", view.origin);

            support.tickWorld(12000);
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
            assertEquals(20L, support.count(support.chestItem));
            assertEquals(16L, support.count(support.table));
            assertEquals(200L, support.count(support.log), "256 - 40 - 16 logs consumed exactly");
            support.world.time++;
            requester.updateEntity();
            assertEquals("ok", row.state);
            assertEquals(0L, row.jobId);
            assertEquals(16L, row.have);
        } finally {
            RequesterOrders.shutdown();
            support.close();
        }
    }
}
