package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Measures planning on a large synthetic recipe graph. The actual server sends this work to
 * {@link OrderWorker}; this test reports synchronous planner timings and the worker handoff time
 * so the numbers can be written down in docs/research/order-dialog.md.
 */
class OrderPerformanceTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private ItemStack buildChain(int depth, int alternatives, OrderTestSupport.TestRecipeSource source,
        Map<ItemKey, Long> stock) {
        Item base = resolver.item();
        stock.put(ItemKey.of(OrderTestSupport.stack(base, 1)), Long.valueOf(100000000L));
        Item current = base;
        for (int layer = 1; layer <= depth; layer++) {
            Item output = resolver.item();
            // A few missing alternatives make the planner try and reject recipes before finding
            // the one that is actually available.
            for (int alt = 1; alt < alternatives; alt++) {
                Item missing = resolver.item();
                source.add(
                    OrderTestSupport.recipe(OrderTestSupport.stack(output, 1), OrderTestSupport.stack(missing, 1)));
            }
            source.add(OrderTestSupport.recipe(OrderTestSupport.stack(output, 1), OrderTestSupport.stack(current, 1)));
            current = output;
        }
        return OrderTestSupport.stack(current, 1);
    }

    @Test
    void bigRecipeGraphMeasurements() {
        int depth = 24;
        int alternatives = 6;
        for (int warmup = 0; warmup < 3; warmup++) {
            OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            ItemStack target = buildChain(depth, alternatives, source, stock);
            CraftPlan plan = OrderPlanning.planCraft(target, 1000, stock, source, FluidStore.empty(), FluidOption.AUTO);
            assertTrue(
                plan.isPossible(),
                plan.getProblem() + " missing="
                    + plan.getMissingItems()
                        .keySet());
            assertTrue(
                plan.getSteps()
                    .size() >= depth);
        }

        long started = System.nanoTime();
        int runs = 5;
        for (int run = 0; run < runs; run++) {
            OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            ItemStack target = buildChain(depth, alternatives, source, stock);
            CraftPlan plan = OrderPlanning.planCraft(target, 1000, stock, source, FluidStore.empty(), FluidOption.AUTO);
            assertTrue(
                plan.isPossible(),
                plan.getProblem() + " missing="
                    + plan.getMissingItems()
                        .keySet());
        }
        long normalNanos = (System.nanoTime() - started) / runs;

        OrderTestSupport.TestRecipeSource hugeSource = new OrderTestSupport.TestRecipeSource();
        Map<ItemKey, Long> hugeStock = new LinkedHashMap<ItemKey, Long>();
        ItemStack hugeTarget = buildChain(depth, alternatives, hugeSource, hugeStock);
        long hugeStarted = System.nanoTime();
        CraftPlan huge = OrderPlanning
            .planCraft(hugeTarget, 1000000, hugeStock, hugeSource, FluidStore.empty(), FluidOption.AUTO);
        long hugeNanos = System.nanoTime() - hugeStarted;
        assertTrue(
            huge.isPossible(),
            huge.getProblem() + " missing="
                + huge.getMissingItems()
                    .keySet());

        // Server tick paths only snapshot the stock and submit; measure that work.
        long submitStarted = System.nanoTime();
        final CraftPlan[] holder = new CraftPlan[1];
        OrderWorker worker = new OrderWorker("perf-worker", 1);
        try {
            worker.submit(new OrderWorker.Job<CraftPlan>() {

                @Override
                public CraftPlan run() {
                    CraftPlan plan = OrderPlanning
                        .planCraft(hugeTarget, 1000000, hugeStock, hugeSource, FluidStore.empty(), FluidOption.AUTO);
                    holder[0] = plan;
                    return plan;
                }
            }, new OrderWorker.Done<CraftPlan>() {

                @Override
                public void done(CraftPlan result, Throwable error) {}
            });
            long submitNanos = System.nanoTime() - submitStarted;
            long waitStarted = System.nanoTime();
            while (worker.pendingCompletions() == 0 && System.nanoTime() - waitStarted < 5000000000L) {
                Thread.sleep(1L);
            }
            long waitNanos = System.nanoTime() - waitStarted;
            int drained = worker.drain();
            assertTrue(drained == 1, "worker completion should be queued");
            assertTrue(holder[0] != null && holder[0].isPossible());
            System.out.println(
                "[order-plan] depth=" + depth
                    + " alternatives="
                    + alternatives
                    + " normal(amount=1000) avg="
                    + (normalNanos / 1000000L)
                    + " ms, huge(amount=1,000,000)="
                    + (hugeNanos / 1000000L)
                    + " ms, worker submit(caller thread)="
                    + (submitNanos / 1000000L)
                    + " ms, worker wall="
                    + (waitNanos / 1000000L)
                    + " ms");
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            throw new AssertionError(e);
        } finally {
            worker.close();
        }
        assertTrue(normalNanos < 5000000000L, "normal plan should stay well under seconds");
    }
}
