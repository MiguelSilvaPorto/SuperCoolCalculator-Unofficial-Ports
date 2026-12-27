package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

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

    private static final class RecordingNames implements ItemNames {

        private final RecipeCacheTestSupport.Names delegate = new RecipeCacheTestSupport.Names();
        final Set<Thread> nameThreads = Collections.synchronizedSet(new LinkedHashSet<Thread>());

        Item item(String name) {
            return delegate.item(name);
        }

        @Override
        public String nameOf(Item item) {
            nameThreads.add(Thread.currentThread());
            return delegate.nameOf(item);
        }

        @Override
        public Item itemOf(String name) {
            nameThreads.add(Thread.currentThread());
            return delegate.itemOf(name);
        }
    }

    @Test
    void preparationRunsOnceInStepsAndForeignCallsStayOnTheCallingThread() throws Exception {
        RecordingNames names = new RecordingNames();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        AtomicInteger matches = new AtomicInteger();
        AtomicInteger results = new AtomicInteger();
        Set<Thread> matchThreads = Collections.synchronizedSet(new LinkedHashSet<Thread>());
        Set<Thread> resultThreads = Collections.synchronizedSet(new LinkedHashSet<Thread>());
        Thread callingThread = Thread.currentThread();

        IRecipe recipe = new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1)) {

            @Override
            public boolean matches(InventoryCrafting inventory, World world) {
                matches.incrementAndGet();
                matchThreads.add(Thread.currentThread());
                return super.matches(inventory, world);
            }

            @Override
            public ItemStack getCraftingResult(InventoryCrafting inventory) {
                results.incrementAndGet();
                resultThreads.add(Thread.currentThread());
                return super.getCraftingResult(inventory);
            }
        };
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(recipe);
        RecipePreparer preparer = new RecipePreparer(input, new File(tempDir, "async.cache"), names, null, 0, 20);
        preparer.start();
        assertEquals(RecipePreparer.State.PREPARING, preparer.getState());
        assertFalse(preparer.isReady());
        assertNotNull(preparer.getNotReadyReason());
        assertTrue(
            preparer.getNotReadyReason()
                .toLowerCase()
                .contains("prepar"),
            preparer.getNotReadyReason());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());

        CraftPlan whilePreparing = CraftPlanner.plan(stack(out, 1), 1L, CraftTestUtil.stock(stack(base, 1)), preparer);
        assertFalse(whilePreparing.isPossible());
        assertEquals(PlanProblem.RECIPES_NOT_READY, whilePreparing.getProblem());
        assertNotNull(whilePreparing.getProblemMessage());
        assertTrue(
            whilePreparing.getProblemMessage()
                .toLowerCase()
                .contains("prepar"),
            whilePreparing.getProblemMessage());
        assertTrue(
            whilePreparing.getSteps()
                .isEmpty());

        // A second start call must not prepare again.
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady());
        assertEquals(1, matches.get(), "recipe must be confirmed once");
        assertEquals(1, results.get());
        assertEquals(
            Collections.singleton(callingThread),
            matchThreads,
            "IRecipe.matches must run only on the calling/main thread");
        assertEquals(
            Collections.singleton(callingThread),
            resultThreads,
            "getCraftingResult must run only on the calling/main thread");
        boolean backgroundSeen = false;
        for (Thread thread : names.nameThreads) {
            if (thread != callingThread) {
                backgroundSeen = true;
                break;
            }
        }
        assertTrue(backgroundSeen, "hashing/analysis/cache IO must run on the background worker");
        String report = preparer.getReport();
        assertNotNull(report);
        assertTrue(report.contains("rebuilt"), report);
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

        RecipeCache readyCache = preparer.getCache();
        String readyReport = preparer.getReport();
        preparer.start();
        preparer.tick();
        assertEquals(1, matches.get());
        assertTrue(readyCache == preparer.getCache(), "second start must not prepare again");
        assertEquals(readyReport, preparer.getReport());
    }

    private static final class RecordingContainerItem extends Item {

        final Set<Thread> containerThreads = Collections.synchronizedSet(new LinkedHashSet<Thread>());
        private final Item empty;

        RecordingContainerItem(Item empty) {
            this.empty = empty;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            containerThreads.add(Thread.currentThread());
            return new ItemStack(empty, 1);
        }
    }

    @Test
    void containerItemCallbackAlsoRunsOnTheCallingThread() throws Exception {
        RecordingNames names = new RecordingNames();
        Item empty = names.item("test:empty");
        Item container = new RecordingContainerItem(empty);
        Item output = names.item("test:out");
        IRecipe recipe = new ShapedRecipes(1, 1, new ItemStack[] { stack(container, 1) }, stack(output, 1));
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(recipe);
        RecipePreparer preparer = new RecipePreparer(input, new File(tempDir, "container.cache"), names, null, 0, 20);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        assertEquals(
            Collections.singleton(Thread.currentThread()),
            ((RecordingContainerItem) container).containerThreads,
            "getContainerItem must run only on the calling/main thread");
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(output, 1)))
                .size());
        assertEquals(
            ItemKey.of(stack(empty, 1)),
            ItemKey.of(
                preparer.recipesFor(ItemKey.of(stack(output, 1)))
                    .get(0)
                    .getLeftovers()
                    .get(0)));
    }
}
