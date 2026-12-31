package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Common job view, detail text and the finished-order log. */
class JobViewsTest {

    @AfterEach
    void clearLog() {
        JobEndLog.clear();
        JobActivity.clear();
    }

    private static CraftPlan plan(Item input, Item output, int count) {
        final ItemKey inputKey = JobTestSupport.key(input);
        final ItemKey outputKey = JobTestSupport.key(output);
        final CraftRecipe recipe = CraftRecipe
            .of(JobTestSupport.stack(output, 1), Ingredient.of(JobTestSupport.stack(input, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                if (outputKey.equals(key)) {
                    return Collections.singletonList(recipe);
                }
                return inputKey.equals(key) ? Collections.<CraftRecipe>emptyList()
                    : Collections.<CraftRecipe>emptyList();
            }
        };
        CraftPlan plan = CraftPlanner.plan(
            JobTestSupport.stack(output, 1),
            count,
            Collections.singletonMap(inputKey, Long.valueOf(count)),
            source);
        assertTrue(plan.isPossible(), "plan possible");
        return plan;
    }

    @Test
    void crafterJobAppearsWithStepsMachinesStockAndOwner() {
        Item input = JobTestSupport.item();
        Item output = JobTestSupport.item();
        CraftPlan plan = plan(input, output, 20);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        CrafterJob job = tile.rawJobs()
            .get(0);
        assertTrue(tile.pauseJob(job.owner(), true));
        JobView view = JobCatalog.crafterView(null, null, tile, job);
        assertNotNull(view);
        assertEquals(JobSource.CRAFTER, view.source);
        assertEquals(20L, view.amount);
        assertEquals("alice", view.owner);
        assertEquals("paused", view.state);
        assertEquals("w|paused", view.eta);
        assertTrue(view.paused);
        assertEquals(1, view.stepCount);
        assertEquals("minecraft:crafting", view.stepType);

        String detail = JobDetails.detailText(view);
        assertTrue(detail.startsWith("d|"), detail);
        assertTrue(detail.contains("|paused|"), detail);
        assertTrue(detail.contains("s|0|"), detail);
        assertTrue(detail.contains("sm|0|c|"), detail);
        assertTrue(detail.contains("r|"), detail);
        assertTrue(detail.contains("|alice"), "owner is in the log detail metadata or view");
    }

    @Test
    void processingJobAppearsInTheSameCommonViewAndDetailText() {
        Item input = JobTestSupport.item();
        Item output = JobTestSupport.item();
        CraftPlan plan = plan(input, output, 2);
        io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob job = io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob
            .create(555L, 1, 2, 3, "alice", plan);
        assertNotNull(job, "table plan creates a processing job");
        job.setOrigin("order");
        job.setBorn(10L);
        JobView view = JobCatalog.processingView(null, null, job);
        assertNotNull(view);
        assertEquals(555L, view.id);
        assertEquals(JobSource.PROCESSING, view.source);
        assertEquals("order", view.origin);
        assertEquals("alice", view.owner);
        assertEquals(2L, view.amount);
        assertEquals(1, view.stepCount);
        String detail = JobDetails.detailText(view);
        assertTrue(detail.startsWith("d|555|"), detail);
        assertTrue(detail.contains("|alice"), detail);
        assertTrue(detail.contains("s|0|"), detail);
    }

    @Test
    void endLogKeepsNewestFinishedDetailForOwnerOnly() {
        DistributorTestWorld world = DistributorTestWorld.create();
        Item output = JobTestSupport.item();
        ItemKey key = JobTestSupport.key(output);
        JobView view = new JobView();
        view.id = 77L;
        view.source = JobSource.PROCESSING;
        view.origin = "order";
        view.target = key;
        view.amount = 4L;
        view.state = "done";
        view.owner = "alice";
        view.stepCount = 2;
        view.anchorX = 1;
        view.anchorY = 2;
        view.anchorZ = 3;
        view.networkKey = "net-a";
        JobEndLog.note(world, view, true, false, false, "done", "d|77|item|4|done|2|2|1|0|0|order\n");
        assertEquals(1L, JobEndLog.latest());
        assertNotNull(JobEndLog.find(77L, JobSource.PROCESSING));
        assertEquals(
            1,
            JobEndLog.recentForNetwork("net-a", world.getTotalWorldTime())
                .size());
        assertTrue(
            JobEndLog.recentForNetwork("other", world.getTotalWorldTime())
                .isEmpty());
        assertEquals("d|77|item|4|done|2|2|1|0|0|order\n", JobEndLog.detailFor("alice", 77L, JobSource.PROCESSING));
        assertNull(JobEndLog.detailFor("bob", 77L, JobSource.PROCESSING));
        assertNull(JobEndLog.detailFor("alice", 77L, JobSource.CRAFTER));
        assertNull(JobEndLog.detailFor("alice", 78L, JobSource.PROCESSING));

        JobView cancelled = new JobView();
        cancelled.id = 78L;
        cancelled.source = JobSource.ACTIVITY;
        cancelled.target = key;
        cancelled.owner = "alice";
        cancelled.networkKey = "net-a";
        JobEndLog.note(world, cancelled, false, true, true, "cancelled", "detail cancelled");
        assertNull(JobEndLog.detailFor("alice", 78L, JobSource.ACTIVITY), "cancelled detail is not shown");
        assertTrue(
            JobEndLog.find(78L, JobSource.ACTIVITY)
                .cancelled());
        assertTrue(
            JobEndLog.find(78L, JobSource.ACTIVITY)
                .quiet());
        JobEndLog.clear();
        assertEquals(0L, JobEndLog.latest());
        assertNull(JobEndLog.find(77L, JobSource.PROCESSING));
    }

    @Test
    void everyDirectSourceRecordsItsOwnOriginAndNetworkInTheEndLog() {
        DistributorTestWorld world = DistributorTestWorld.create();
        Item item = JobTestSupport.item();
        ItemKey key = JobTestSupport.key(item);
        for (String origin : new String[] { "order", "standing", "logic", "requester", "transfer" }) {
            JobNotices.direct(world, origin, 1, 2, 3, "net-" + origin, key, 2L, "alice", true, "done");
        }
        for (String origin : new String[] { "order", "standing", "logic", "requester", "transfer" }) {
            List<JobEndLog.End> ends = JobEndLog.recentForNetwork("net-" + origin, world.getTotalWorldTime());
            assertEquals(1, ends.size(), origin);
            assertEquals(
                origin,
                ends.get(0)
                    .origin());
            assertEquals(
                key,
                ends.get(0)
                    .item());
            assertEquals(
                2L,
                ends.get(0)
                    .count());
            assertTrue(
                ends.get(0)
                    .ok());
        }
    }

    @Test
    void activityListKeepsOriginAndCancelHookRunsOnce() {
        DistributorTestWorld world = DistributorTestWorld.create();
        Item output = JobTestSupport.item();
        ItemKey key = JobTestSupport.key(output);
        final int[] cancelled = { 0 };
        JobActivity.Entry entry = JobActivity.start(world, "requester", key, 3L, "alice", "net-a", 1, 2, 3)
            .onCancel(new Runnable() {

                @Override
                public void run() {
                    cancelled[0]++;
                }
            });
        assertEquals(
            1,
            JobActivity.list(world)
                .size());
        assertEquals("requester", entry.origin);
        assertTrue(JobActivity.cancel(world, entry.id));
        assertEquals(1, cancelled[0]);
        assertFalse(entry.cancelled() && JobActivity.cancel(world, entry.id));
        assertEquals(1, cancelled[0], "cancel hook runs once");
        entry.cancelAndNote(true);
        assertEquals(1, cancelled[0], "cancel hook still runs once");
        assertTrue(
            JobActivity.list(world)
                .isEmpty());
    }
}
