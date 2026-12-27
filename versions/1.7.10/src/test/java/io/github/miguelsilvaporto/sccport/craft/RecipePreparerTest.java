package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RecipePreparerTest {

    @TempDir
    File tempDir;

    @Test
    void preparationRunsOnceOffMainThreadAndOrdersSayNotReadyUntilDone() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger matches = new AtomicInteger();
        AtomicInteger results = new AtomicInteger();
        AtomicReference<Thread> workerThread = new AtomicReference<Thread>();

        IRecipe blockingRecipe = new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1)) {

            @Override
            public boolean matches(InventoryCrafting inventory, World world) {
                matches.incrementAndGet();
                workerThread.set(Thread.currentThread());
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new AssertionError("release latch timed out");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                    throw new AssertionError(e);
                }
                return super.matches(inventory, world);
            }

            @Override
            public ItemStack getCraftingResult(InventoryCrafting inventory) {
                results.incrementAndGet();
                return super.getCraftingResult(inventory);
            }
        };
        RecipeSnapshot snapshot = RecipeSnapshot
            .read(Collections.singletonList(blockingRecipe), names, OreEntries.none());
        RecipePreparer preparer = new RecipePreparer(snapshot, new File(tempDir, "async.cache"), names, null).start();
        assertTrue(entered.await(5, TimeUnit.SECONDS), "worker never reached recipe confirmation");
        assertTrue(preparer.getState() == RecipePreparer.State.PREPARING);
        assertFalse(preparer.isReady());
        assertNotNull(preparer.getNotReadyReason());
        assertTrue(
            preparer.getNotReadyReason()
                .toLowerCase()
                .contains("prepar"),
            preparer.getNotReadyReason());
        assertTrue(
            !Thread.currentThread()
                .equals(workerThread.get()),
            "confirmation must run off the main thread");
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());

        CraftPlan whilePreparing = CraftPlanner.plan(stack(out, 1), 1L, CraftTestUtil.stock(stack(base, 1)), preparer);
        assertFalse(whilePreparing.isPossible());
        assertEquals(PlanProblem.RECIPES_NOT_READY, whilePreparing.getProblem());
        assertTrue(
            whilePreparing.getSteps()
                .isEmpty());

        // A second start call must not run the work again.
        preparer.start();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(250L);
        while (matches.get() == 1 && System.nanoTime() < deadline) {
            Thread.sleep(5L);
        }
        assertEquals(1, matches.get(), "second start must not confirm again");
        release.countDown();
        assertTrue(preparer.awaitReady(10_000L), "preparation did not finish");
        assertTrue(preparer.isReady());
        assertEquals(1, matches.get(), "recipe must be confirmed once");
        assertEquals(1, results.get());
        assertTrue(
            preparer.getReport()
                .contains("rebuilt"),
            preparer.getReport());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(out, 1)))
                .size());
        CraftPlan afterReady = CraftPlanner.plan(stack(out, 1), 1L, CraftTestUtil.stock(stack(base, 1)), preparer);
        assertTrue(afterReady.isPossible(), String.valueOf(afterReady.getProblem()));
        assertEquals(
            1,
            afterReady.getSteps()
                .size());

        // Starting again after ready is still a no-op.
        RecipeCache readyCache = preparer.getCache();
        String readyReport = preparer.getReport();
        preparer.start();
        assertEquals(1, matches.get());
        assertTrue(readyCache == preparer.getCache(), "second start must not prepare again");
        assertEquals(readyReport, preparer.getReport());
    }
}
