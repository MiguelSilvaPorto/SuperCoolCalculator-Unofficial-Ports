package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.controller.StandingOrders;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Standing orders submit through the shared queue and respect the standing limits. */
class OrderQueueStandingTest {

    @Test
    void standingRuleQueuesBehindACrafterAndRespectsItsMaxJobs() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            StandingOrders orders = new StandingOrders();
            String log = entry(support.log);
            String table = entry(support.table);
            assertNull(orders.apply("+" + log + "\t" + table + "\t1\t200\t2"));
            StandingOrders.Rule rule = orders.rules()
                .get(0);
            NetworkView view = support.view();
            RecipeRules rules = ControllerRules.recipeRules(support.world, view);
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            for (int i = 0; i < 4; i++) {
                assertTrue(orders.tick(support.world, view, support.controller, 100L + i, rules));
                support.drainStanding();
            }
            assertEquals("busy", rule.status());
            assertEquals(2, OrderQueue.jobsOfRule(support.world, view, rule.id()));
            List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
            assertEquals(2, queued.size());
            for (OrderQueue.Entry entry : queued) {
                assertEquals("standing", entry.origin());
                assertEquals(rule.id(), entry.rule());
                assertTrue(entry.standing());
                JobView job = JobCatalog.find(support.world, view, JobSource.CRAFTER, entry.id());
                assertNotNull(job, "standing queued order is visible");
                assertEquals("standing", job.origin);
            }
            support.tickWorld(12000);
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
            assertEquals(20L, support.count(support.chestItem));
            assertEquals(32L, support.count(support.table));
            assertEquals(184L, support.count(support.log), "256 - 40 - 16 - 16 logs consumed exactly");
        } finally {
            support.close();
        }
    }

    @Test
    void standingActiveLimitIsFourAndTheFifthWaitsInTheQueue() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.placeCrafter(SccTier.NEUTRON_STAR);
            support.invalidate();
            NetworkView view = support.view();
            ItemKey logKey = support.key(support.log);
            ItemKey tableKey = support.key(support.table);
            Map<ItemKey, Long> stock = Collections.singletonMap(logKey, Long.valueOf(256L));
            CraftPlan plan = CraftPlanner.plan(OrderTestSupport.stack(support.table, 1), 1L, stock, support.source());
            assertTrue(plan.isPossible(), plan.getProblemMessage());
            int started = 0;
            long waitingId = 0L;
            for (int i = 0; i < StandingOrders.MAX_RULE_JOBS + 1; i++) {
                OrderQueue.Request request = new OrderQueue.Request();
                request.x = 2;
                request.y = 64;
                request.z = 0;
                request.target = tableKey;
                request.amount = 1;
                request.ownerName = "Robot";
                request.origin = "standing";
                request.rule = "rule" + i;
                request.view = view;
                request.plan = plan;
                OrderQueue.Outcome outcome = OrderQueue.submit(support.world, request, plan);
                if (i < StandingOrders.MAX_RULE_JOBS) {
                    assertEquals(OrderQueue.Outcome.STARTED, outcome);
                    started++;
                } else {
                    assertEquals(OrderQueue.Outcome.QUEUED, outcome);
                    waitingId = request.assignedId;
                }
            }
            assertEquals(StandingOrders.MAX_RULE_JOBS, started);
            assertEquals(StandingOrders.MAX_RULE_JOBS, OrderQueue.standingActive(support.world, view));
            assertEquals(
                1,
                OrderQueue.queued(support.world)
                    .size());
            assertEquals(
                waitingId,
                OrderQueue.queued(support.world)
                    .get(0)
                    .id());
            support.tickWorld(100);
            assertTrue(
                OrderQueue.entries(support.world)
                    .isEmpty());
            assertEquals(5L, support.count(support.table));
            assertEquals(251L, support.count(support.log));
        } finally {
            support.close();
        }
    }

    @Test
    void standingQueuedLimitIsSixteen() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            StandingOrders orders = new StandingOrders();
            String log = entry(support.log);
            String table = entry(support.table);
            for (int i = 0; i < 3; i++) {
                assertNull(orders.apply("+" + log + "\t" + table + "\t1\t200\t8"));
            }
            NetworkView view = support.view();
            RecipeRules rules = ControllerRules.recipeRules(support.world, view);
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            // a slow computer finishes only some of the plans in one tick
            for (int i = 0; i < 24 && OrderQueue.queued(support.world)
                .size() < OrderQueue.MAX_STANDING_QUEUED; i++) {
                assertTrue(orders.tick(support.world, view, support.controller, 300L + i, rules));
                support.drainStanding();
            }
            orders.tick(support.world, view, support.controller, 400L, rules);
            support.drainStanding();
            assertEquals(
                OrderQueue.MAX_STANDING_QUEUED,
                OrderQueue.queued(support.world)
                    .size());
            for (OrderQueue.Entry entry : OrderQueue.queued(support.world)) {
                assertEquals("standing", entry.origin());
                assertTrue(entry.standing());
            }
            assertTrue(OrderQueue.standingActive(support.world, view) == 0, "queued standing jobs are not active");
        } finally {
            support.close();
        }
    }

    private static String entry(Item item) {
        return "i:" + Item.itemRegistry.getNameForObject(item);
    }
}
