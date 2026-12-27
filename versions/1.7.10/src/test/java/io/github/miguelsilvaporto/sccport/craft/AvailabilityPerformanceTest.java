package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Measures the availability pass on a synthetic pack shape named in the task: 60000 recipes,
 * 40000 craftable outputs and 5000 stored kinds. Prints index build, cheap pass, candidate
 * count and exact check time for docs/research/available-craftables.md.
 */
class AvailabilityPerformanceTest {

    @Test
    void sixtyThousandRecipesAndFiveThousandStoredKinds() {
        final int storedKinds = 5000;
        final int poisonKinds = 5000;
        final int outputCount = 40000;
        final int recipeTarget = 60000;
        List<Item> storedItems = new ArrayList<Item>(storedKinds);
        for (int i = 0; i < storedKinds; i++) {
            storedItems.add(TestItems.item());
        }
        List<Item> poisonItems = new ArrayList<Item>(poisonKinds);
        for (int i = 0; i < poisonKinds; i++) {
            poisonItems.add(TestItems.item());
        }
        List<Item> outputItems = new ArrayList<Item>(outputCount);
        for (int i = 0; i < outputCount; i++) {
            outputItems.add(TestItems.item());
        }
        TestRecipeSource source = new TestRecipeSource();
        int recipes = 0;
        // 1000 directly craftable outputs from stored materials.
        for (int i = 0; i < 1000; i++) {
            source.add(
                CraftRecipe.of(
                    new ItemStack(outputItems.get(i), 1),
                    Ingredient.of(new ItemStack(storedItems.get(i % storedKinds), 1)),
                    Ingredient.of(new ItemStack(storedItems.get((i * 7 + 3) % storedKinds), 1))));
            recipes++;
        }
        // 1000 outputs that need one of the first 1000 intermediates (depth 2).
        for (int i = 1000; i < 2000; i++) {
            source.add(
                CraftRecipe.of(
                    new ItemStack(outputItems.get(i), 1),
                    Ingredient.of(new ItemStack(outputItems.get(i - 1000), 1)),
                    Ingredient.of(new ItemStack(storedItems.get((i * 11) % storedKinds), 1))));
            recipes++;
        }
        // 2000 outputs whose recipe needs ten copies of a stored item with only five stored.
        for (int i = 2000; i < 4000; i++) {
            Ingredient[] slots = new Ingredient[10];
            ItemStack base = new ItemStack(storedItems.get(i % storedKinds), 1);
            for (int s = 0; s < slots.length; s++) {
                slots[s] = Ingredient.of(base);
            }
            source.add(CraftRecipe.of(new ItemStack(outputItems.get(i), 1), slots));
            recipes++;
        }
        // Remaining outputs need an unreachable ingredient, so the cheap pass leaves them out.
        Random random = new Random(2026122702L);
        for (int i = 4000; i < outputCount; i++) {
            source.add(blockedRecipe(outputItems.get(i), storedItems, poisonItems, random));
            recipes++;
        }
        // Fill up to 60000 recipes with extra blocked variants of existing outputs.
        int extra = 0;
        while (recipes < recipeTarget) {
            int out = 4000 + (extra % (outputCount - 4000));
            source.add(blockedRecipe(outputItems.get(out), storedItems, poisonItems, random));
            recipes++;
            extra++;
        }
        Set<ItemKey> craftable = new LinkedHashSet<ItemKey>();
        for (Item item : outputItems) {
            craftable.add(ItemKey.of(new ItemStack(item, 1)));
        }
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (Item item : storedItems) {
            stock.put(ItemKey.of(new ItemStack(item, 1)), Long.valueOf(5L));
        }

        long indexStart = System.nanoTime();
        AvailabilityIndex index = AvailabilityIndex.of(source);
        long indexNanos = System.nanoTime() - indexStart;
        AvailabilityRecipes graph = AvailabilityRecipes.of(index);
        final AvailabilityChecker.Result[] results = new AvailabilityChecker.Result[2];
        final long[] computeNano = new long[1];
        final long[] warmNano = new long[1];
        final boolean[] workerName = new boolean[1];
        final Throwable[] workerError = new Throwable[1];
        OrderWorker worker = new OrderWorker("availability-perf", 1);
        try {
            worker.submit(new OrderWorker.Job<Object>() {

                @Override
                public Object run() {
                    workerName[0] = OrderWorker.SERVER_SIDE.equals(
                        Thread.currentThread()
                            .getName());
                    AvailabilityChecker.Cache passCache = new AvailabilityChecker.Cache();
                    long computeStart = System.nanoTime();
                    results[0] = AvailabilityChecker.compute(
                        graph,
                        stock,
                        FluidStore.empty(),
                        FluidOption.AUTO,
                        stock,
                        Collections.<ItemKey>emptySet(),
                        craftable,
                        Long.MAX_VALUE,
                        null,
                        passCache);
                    computeNano[0] = System.nanoTime() - computeStart;
                    long warmStart = System.nanoTime();
                    results[1] = AvailabilityChecker.compute(
                        graph,
                        stock,
                        FluidStore.empty(),
                        FluidOption.AUTO,
                        stock,
                        Collections.<ItemKey>emptySet(),
                        craftable,
                        Long.MAX_VALUE,
                        null,
                        passCache);
                    warmNano[0] = System.nanoTime() - warmStart;
                    return null;
                }
            }, new OrderWorker.Done<Object>() {

                @Override
                public void done(Object value, Throwable error) {
                    workerError[0] = error;
                }
            });
            long waitStarted = System.nanoTime();
            while (worker.pendingCompletions() == 0 && System.nanoTime() - waitStarted < 10_000_000_000L) {
                Thread.sleep(1L);
            }
            assertTrue(worker.drain() == 1, "worker completion should be queued");
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            throw new AssertionError(e);
        } finally {
            worker.close();
        }
        assertTrue(workerError[0] == null, "availability worker failed: " + workerError[0]);
        AvailabilityChecker.Result result = results[0];
        AvailabilityChecker.Result warm = results[1];
        long computeNanos = computeNano[0];
        long warmNanos = warmNano[0];
        assertTrue(workerName[0], "availability pass must run on the OrderWorker thread");
        System.out.println(
            "[available] recipes=" + index.recipeCount()
                + " storedKinds="
                + stock.size()
                + " outputs="
                + craftable.size()
                + " index="
                + (indexNanos / 1000000L)
                + " ms");
        System.out.println(
            "[available] cold cheap=" + (result.getCheapNanos() / 1000000L)
                + " ms, candidates="
                + result.getCandidateCount()
                + ", exactChecked="
                + result.getCheckedCount()
                + ", noConfirmed="
                + result.getConfirmedNoCount()
                + ", plannerChecks="
                + result.getPlannerCheckCount()
                + ", cacheHits="
                + result.getCacheHitCount()
                + ", exact="
                + (result.getExactNanos() / 1000000L)
                + " ms, total="
                + (computeNanos / 1000000L)
                + " ms, available="
                + result.getAvailable()
                    .size());
        System.out.println(
            "[available] warm cheap=" + (warm.getCheapNanos() / 1000000L)
                + " ms, candidates="
                + warm.getCandidateCount()
                + ", exactChecked="
                + warm.getCheckedCount()
                + ", noConfirmed="
                + warm.getConfirmedNoCount()
                + ", plannerChecks="
                + warm.getPlannerCheckCount()
                + ", cacheHits="
                + warm.getCacheHitCount()
                + ", exact="
                + (warm.getExactNanos() / 1000000L)
                + " ms, total="
                + (warmNanos / 1000000L)
                + " ms, available="
                + warm.getAvailable()
                    .size());

        assertTrue(result.getCandidateCount() < 10000, "cheap pass should leave few candidates");
        assertTrue(result.getCheckedCount() >= 2000, "expected the reachable candidates to be checked");
        assertTrue(result.getConfirmedNoCount() >= 2000, "expected the impossible candidates to be confirmed");
        assertEquals(2000, result.getPlannerCheckCount(), "only the NOs need the full planner confirmation");
        assertEquals(4000, result.getCheckedCount());
        assertEquals(0, result.getCacheHitCount());
        assertEquals(4000, warm.getCacheHitCount(), "the unchanged second pass reuses confirmed verdicts");
        assertEquals(0, warm.getCheckedCount(), "cached verdicts need no second confirmation");
        assertEquals(0, warm.getConfirmedNoCount());
        assertEquals(0, warm.getPlannerCheckCount());
        assertTrue(
            result.getAvailable()
                .size() == 2000,
            "expected 2000 available outputs, got " + result.getAvailable()
                .size());
        assertTrue(
            warm.getAvailable()
                .equals(result.getAvailable()),
            "cached warm pass returns the same set");
        assertTrue(warmNanos < 750_000_000L, "warm availability pass must stay below 0.75 s");
        assertTrue(computeNanos < 5_000_000_000L, "availability pass took too long");
    }

    private static CraftRecipe blockedRecipe(Item output, List<Item> stored, List<Item> poison, Random random) {
        ItemStack out = new ItemStack(output, 1);
        Ingredient first = Ingredient.of(new ItemStack(stored.get(random.nextInt(stored.size())), 1));
        Ingredient second = Ingredient.of(new ItemStack(poison.get(random.nextInt(poison.size())), 1));
        if (random.nextBoolean()) {
            Ingredient third = Ingredient.of(new ItemStack(stored.get(random.nextInt(stored.size())), 1));
            return CraftRecipe.of(out, first, second, third);
        }
        return CraftRecipe.of(out, first, second);
    }
}
