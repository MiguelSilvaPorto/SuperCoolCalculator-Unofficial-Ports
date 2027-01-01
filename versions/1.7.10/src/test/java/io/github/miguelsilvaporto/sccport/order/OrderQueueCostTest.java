package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobDetails;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Measures the server work of one shared view with the queue full and twenty viewers reading it. */
class OrderQueueCostTest {

    @Test
    void thirtyTwoQueuedOrdersAndTwentyViewersStayBounded() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            for (int i = 0; i < OrderQueue.MAX_QUEUE; i++) {
                support.requestOrder(support.table, 16);
                assertEquals(
                    OrderResultData.Kind.ORDERED,
                    support.lastResult()
                        .getKind(),
                    "order " + i);
            }
            assertEquals(
                OrderQueue.MAX_QUEUE,
                OrderQueue.queued(support.world)
                    .size());
            long queuedId = OrderQueue.queued(support.world)
                .get(0)
                .id();

            for (int warm = 0; warm < 2; warm++) {
                support.view();
                support.world.time++;
                readOneViewer(support, queuedId);
            }

            long start = System.nanoTime();
            for (int viewer = 0; viewer < 20; viewer++) {
                // Each viewer asks on a later tick, so the per-view/tick overview cache is a miss.
                support.world.time++;
                support.view();
                readOneViewer(support, queuedId);
            }
            long elapsedNanos = System.nanoTime() - start;
            double totalMs = elapsedNanos / 1_000_000.0D;
            System.out.println(
                String.format(
                    java.util.Locale.ROOT,
                    "[measure] 32 queued orders x 20 viewers: %.2f ms total, %.2f ms per viewer",
                    Double.valueOf(totalMs),
                    Double.valueOf(totalMs / 20.0D)));
            assertTrue(totalMs < 4000.0D, "reading 32 queued orders for 20 viewers took " + totalMs + " ms");
        } finally {
            support.close();
        }
    }

    private static void readOneViewer(OrderQueueTestSupport support, long queuedId) {
        NetworkView view = support.view();
        List<JobView> list = JobCatalog.list(support.world, view, false);
        assertEquals(OrderQueue.MAX_QUEUE + 1, list.size());
        String overview = JobDetails.overview(support.world, view);
        int queuedLines = 0;
        for (String line : overview.split("\n")) {
            if (line.startsWith("q|")) {
                queuedLines++;
            }
        }
        assertEquals(OrderQueue.MAX_QUEUE, queuedLines);
        String detail = JobDetails.detail(support.world, view, JobSource.CRAFTER, queuedId);
        assertTrue(detail.startsWith("d|" + queuedId + "|"), detail);
    }
}
