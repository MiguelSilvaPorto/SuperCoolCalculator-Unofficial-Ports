package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.jobs.JobActions;
import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobDetails;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.terminal.client.JobStrip;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Queue visibility, actions, limits, re-planning, persistence, broken crafters and power. */
class OrderQueueBehaviourTest {

    private static OrderView view(OrderQueueTestSupport support, long id) {
        JobView found = JobCatalog.find(support.world, support.view(), JobSource.CRAFTER, id);
        return found == null ? null : new OrderView(found);
    }

    private static final class OrderView {

        final JobView view;

        OrderView(JobView view) {
            this.view = view;
        }
    }

    @Test
    void queuedOrdersAreListedInTheStripAndCanBeMovedPausedResumedAndCancelled() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.requestOrder(support.chestItem, 20);
            support.requestOrder(support.table, 16);
            support.requestOrder(support.stick, 64);
            List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
            assertEquals(2, queued.size());
            long tableId = queued.get(0)
                .id();
            long stickId = queued.get(1)
                .id();

            JobView table = JobCatalog.find(support.world, support.view(), JobSource.CRAFTER, tableId);
            assertNotNull(table, "queued order is in the common job list");
            assertTrue(table.queued);
            assertEquals("queued", table.state);
            assertEquals("Robot", table.owner);
            JobView running = null;
            for (JobView job : JobCatalog.list(support.world, support.view(), false)) {
                if (!job.queued) {
                    running = job;
                }
            }
            assertNotNull(running, "first order is running");
            assertTrue(running.id != tableId);

            String overview = JobDetails.overview(support.world, support.view());
            assertTrue(overview.contains("q|"), "overview has queued lines: " + overview);
            String detail = JobDetails.detail(support.world, support.view(), JobSource.CRAFTER, tableId);
            assertTrue(detail.startsWith("d|"), detail);
            assertTrue(detail.contains("|queued|"), detail);
            JobStrip strip = new JobStrip();
            strip.update(overview);
            assertEquals(3, strip.size(), "one running and two queued cells in the strip");

            assertTrue(
                JobActions
                    .act(support.world, support.view(), JobSource.CRAFTER, stickId, JobDetailRequestMessage.OP_UP));
            assertEquals(
                stickId,
                OrderQueue.queued(support.world)
                    .get(0)
                    .id());
            assertTrue(
                JobActions
                    .act(support.world, support.view(), JobSource.CRAFTER, stickId, JobDetailRequestMessage.OP_DOWN));
            assertEquals(
                tableId,
                OrderQueue.queued(support.world)
                    .get(0)
                    .id());

            assertTrue(
                JobActions
                    .act(support.world, support.view(), JobSource.CRAFTER, tableId, JobDetailRequestMessage.OP_PAUSE));
            assertTrue(
                OrderQueue.find(support.world, tableId)
                    .paused());
            assertTrue(JobCatalog.find(support.world, support.view(), JobSource.CRAFTER, tableId).paused);

            support.tickCrafter(5000);
            assertEquals(20L, support.count(support.chestItem), "the running first order is finished");
            support.tickWorld(5000);
            assertEquals(0L, support.count(support.table), "the paused queued order stays waiting");
            assertEquals(64L, support.count(support.stick), "the next unpaused queued order runs");
            assertTrue(
                OrderQueue.find(support.world, tableId)
                    .queued());

            assertTrue(
                JobActions
                    .act(support.world, support.view(), JobSource.CRAFTER, tableId, JobDetailRequestMessage.OP_PAUSE));
            support.tickWorld(5000);
            assertEquals(16L, support.count(support.table), "resumed order finishes");
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
        } finally {
            support.close();
        }
    }

    @Test
    void cancelQueuedAndStopAllRemoveOrdersWithoutTakingItems() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.requestOrder(support.chestItem, 20);
            support.requestOrder(support.table, 16);
            long tableId = OrderQueue.queued(support.world)
                .get(0)
                .id();
            assertTrue(
                JobActions
                    .act(support.world, support.view(), JobSource.CRAFTER, tableId, JobDetailRequestMessage.OP_CANCEL));
            assertNull(OrderQueue.find(support.world, tableId));
            assertNull(JobCatalog.find(support.world, support.view(), JobSource.CRAFTER, tableId));
            assertEquals(256L, support.count(support.log), "nothing was taken for the queued order");

            assertTrue(JobActions.stopAll(support.world, support.view(), support.player) >= 1);
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
            assertTrue(
                JobCatalog.list(support.world, support.view(), false)
                    .isEmpty());
            assertEquals(256L, support.count(support.log), "cancelling the running order takes nothing either");
            assertEquals(0L, support.count(support.table));
            assertEquals(0L, support.count(support.chestItem));
        } finally {
            support.close();
        }
    }

    @Test
    void aboveThirtyTwoQueuedOrdersIsRefusedWithTheOriginalMessage() throws Exception {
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
                    "order " + i + " accepted");
            }
            assertEquals(
                OrderQueue.MAX_QUEUE,
                OrderQueue.queued(support.world)
                    .size());
            support.requestOrder(support.table, 16);
            OrderResultData result = support.lastResult();
            assertEquals(OrderResultData.Kind.BUSY, result.getKind());
            assertEquals(OrderKeys.REASON_QUEUE_FULL, result.getReasonKey());
            assertEquals(
                OrderQueue.MAX_QUEUE,
                OrderQueue.queued(support.world)
                    .size());
        } finally {
            support.close();
        }
    }

    @Test
    void queuedOrderIsPlannedAgainAtStartShowsMissingAndDoesNotVanish() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.setSlots(support.log, 56);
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
                    .getKind(),
                "queued with 16 logs left");
            long tableId = OrderQueue.queued(support.world)
                .get(0)
                .id();

            support.setSlots(support.log, 40);
            support.invalidate();
            support.tickCrafter(5000);
            assertEquals(20L, support.count(support.chestItem));
            assertEquals(0L, support.count(support.log), "the player took the logs needed later");

            support.tickWorld(3);
            OrderQueue.Entry entry = OrderQueue.find(support.world, tableId);
            assertNotNull(entry, "the order does not vanish when its items are missing");
            assertEquals("missing", entry.state());
            assertFalse(entry.queued());
            JobView missing = JobCatalog.find(support.world, support.view(), JobSource.CRAFTER, tableId);
            assertNotNull(missing);
            assertEquals("missing", missing.state);
            assertFalse(missing.missing.isEmpty());
            assertEquals(support.key(support.log), missing.missing.get(0).item);
            String overview = JobDetails.overview(support.world, support.view());
            assertTrue(overview.contains("|missing|"), overview);
            assertTrue(overview.contains("miss|"), overview);
            JobStrip strip = new JobStrip();
            strip.update(overview);
            assertEquals(2, strip.size(), "the finished first order and the missing order are in the strip");

            support.tickWorld(100);
            assertNotNull(OrderQueue.find(support.world, tableId), "still visible while missing");
            assertEquals(0L, support.count(support.table));

            support.setSlots(support.log, 16);
            support.invalidate();
            support.tickWorld(3000);
            assertEquals(16L, support.count(support.table), "it starts when the items are back");
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
        } finally {
            support.close();
        }
    }

    @Test
    void secondDirectOrderOnTwoSlotsDoesNotPlanTheSameLogsTwice() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.placeCrafter(SccTier.RED_DWARF);
            support.setSlots(support.log, 40);
            support.invalidate();
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            assertEquals(
                1,
                support.crafter()
                    .busySlots());
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.PLAN_FAILED,
                support.lastResult()
                    .getKind(),
                "the logs are already promised to the running order");
            assertEquals(
                OrderKeys.REASON_MISSING,
                support.lastResult()
                    .getReasonKey());
            assertEquals(
                1,
                support.crafter()
                    .busySlots());
            support.tickWorld(3000);
            assertEquals(20L, support.count(support.chestItem));
            assertEquals(0L, support.count(support.log), "items are neither lost nor doubled");
        } finally {
            support.close();
        }
    }

    @Test
    void queueSurvivesSaveLoadChunkUnloadAndBrokenCrafter() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.requestOrder(support.chestItem, 20);
            support.requestOrder(support.table, 16);
            long tableId = OrderQueue.queued(support.world)
                .get(0)
                .id();

            OrderQueue.SavedData saved = (OrderQueue.SavedData) support.world.perWorldStorage
                .loadData(OrderQueue.SavedData.class, "scc_order_queue");
            assertNotNull(saved);
            NBTTagCompound tag = new NBTTagCompound();
            saved.writeToNBT(tag);
            OrderQueue.SavedData loaded = new OrderQueue.SavedData("scc_order_queue");
            loaded.readFromNBT(tag);
            support.world.perWorldStorage.setData("scc_order_queue", loaded);
            assertNotNull(OrderQueue.find(support.world, tableId), "queued order survives save and load");
            assertTrue(
                OrderQueue.find(support.world, tableId)
                    .queued());

            TileEntityCalculationCrafter tile = support.crafter();
            NBTTagCompound tileTag = new NBTTagCompound();
            tile.writeToNBT(tileTag);
            support.world.forceUnloaded = true;
            support.tickWorld(50);
            assertTrue(
                OrderQueue.find(support.world, tableId)
                    .queued(),
                "unloaded chunk waits");
            TileEntityCalculationCrafter reloaded = new TileEntityCalculationCrafter();
            reloaded.readFromNBT(tileTag);
            support.world.put(
                1,
                64,
                1,
                new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(SccTier.BASIC),
                0,
                reloaded);
            support.world.forceUnloaded = false;
            support.tickWorld(6000);
            assertEquals(20L, support.count(support.chestItem));
            assertEquals(16L, support.count(support.table), "queue starts after the chunk reloads");
        } finally {
            support.close();
        }

        OrderQueueTestSupport broken = new OrderQueueTestSupport().start();
        try {
            broken.requestOrder(broken.chestItem, 20);
            broken.requestOrder(broken.table, 16);
            broken.breakCrafter();
            assertEquals(
                2,
                OrderQueue.entries(broken.world)
                    .size(),
                "running and queued orders both wait");
            assertTrue(
                OrderQueue.entries(broken.world)
                    .get(0)
                    .queued());
            broken.placeCrafter(SccTier.BASIC);
            broken.tickWorld(6000);
            assertEquals(20L, broken.count(broken.chestItem), "the interrupted order runs again");
            assertEquals(16L, broken.count(broken.table), "the queued order follows");
            assertEquals(200L, broken.count(broken.log), "256 - 40 - 16 logs consumed exactly once");
            assertTrue(
                OrderQueue.entries(broken.world)
                    .isEmpty());
        } finally {
            broken.close();
        }
    }

    @Test
    void admissionSlotsFullQueuesTheThirteenthOrderWithoutRefusingIt() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.placeCrafter(SccTier.NEUTRON_STAR);
            support.invalidate();
            for (int i = 0; i < OrderQueue.MAX_ACTIVE; i++) {
                support.requestOrder(support.table, 1);
                assertEquals(
                    OrderResultData.Kind.ORDERED,
                    support.lastResult()
                        .getKind(),
                    "order " + i);
            }
            assertEquals(
                OrderQueue.MAX_ACTIVE,
                support.crafter()
                    .busySlots());
            assertTrue(
                OrderQueue.queued(support.world)
                    .isEmpty());
            support.requestOrder(support.table, 1);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
            assertEquals(1, queued.size(), "the thirteenth order waits in the queue");
            assertTrue(
                JobCatalog.find(
                    support.world,
                    support.view(),
                    JobSource.CRAFTER,
                    queued.get(0)
                        .id()).queued);
            support.tickWorld(200);
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
            assertEquals(13L, support.count(support.table));
            assertEquals(243L, support.count(support.log));
        } finally {
            support.close();
        }
    }

    @Test
    void queuedOrderSurvivesANetworkWithoutPower() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.setOnline(false);
            support.invalidate();
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            assertEquals(
                1,
                OrderQueue.queued(support.world)
                    .size());
            assertEquals(
                0,
                support.crafter()
                    .busySlots());
            support.tickWorld(30);
            assertEquals(
                1,
                OrderQueue.queued(support.world)
                    .size(),
                "no power keeps the order queued");
            assertEquals(0L, support.count(support.chestItem));

            support.setOnline(true);
            support.invalidate();
            support.tickWorld(6000);
            assertEquals(20L, support.count(support.chestItem));
            assertEquals(216L, support.count(support.log));
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
        } finally {
            support.close();
        }
    }
}
