package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparerTestSupport;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.storage.FakeStorageWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import sun.misc.Unsafe;

class StandingOrdersAsyncTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @TempDir
    File tempDir;

    @Test
    void tickPlansOnWorkerAndExecutesOnlyWhenTheCompletionDrains() throws Exception {
        Scenario scenario = scenario();
        OrderWorker worker = new OrderWorker("standing-worker", 1);
        RecipePreparer previous = RecipePreparer.current();
        RecipePreparer installed = null;
        try {
            installed = RecipePreparerTestSupport.installReady(new File(tempDir, "worker.cache"), scenario.recipe);
            CountDownLatch release = blockWorker(worker);
            StandingOrders orders = scenario.orders(worker);
            long begin = System.nanoTime();
            assertTrue(orders.tick(scenario.world, scenario.view, scenario.controller, 100L, RecipeRules.EMPTY));
            long elapsedMs = (System.nanoTime() - begin) / 1_000_000L;
            assertTrue(elapsedMs < 1000L, "standing order tick blocked for " + elapsedMs + " ms");
            StandingOrders.Rule rule = orders.rules()
                .get(0);
            assertEquals("busy", rule.status());
            assertEquals(4L, scenario.view.count(scenario.inputKey), "nothing may be crafted before the drain");
            assertEquals(0L, scenario.view.count(scenario.outputKey));
            release.countDown();
            awaitPending(worker, 2);
            worker.drain();
            assertEquals("ok", rule.status());
            assertEquals(0L, scenario.view.count(scenario.inputKey));
            assertEquals(4L, scenario.view.count(scenario.outputKey));
            assertEquals(4L, rule.total());
            assertTrue(installed.isReady());
        } finally {
            RecipePreparerTestSupport.install(previous);
            if (installed != null) {
                installed.stop();
            }
            worker.close();
        }
    }

    @Test
    void changedRuleThrowsTheWorkerAnswerAway() throws Exception {
        Scenario scenario = scenario();
        OrderWorker worker = new OrderWorker("standing-stale", 1);
        RecipePreparer previous = RecipePreparer.current();
        RecipePreparer installed = null;
        try {
            installed = RecipePreparerTestSupport.installReady(new File(tempDir, "stale.cache"), scenario.recipe);
            CountDownLatch release = blockWorker(worker);
            StandingOrders orders = scenario.orders(worker);
            assertTrue(orders.tick(scenario.world, scenario.view, scenario.controller, 100L, RecipeRules.EMPTY));
            StandingOrders.Rule rule = orders.rules()
                .get(0);
            assertEquals("busy", rule.status());
            // The player disables the rule while its plan is still on the worker thread.
            assertNull(orders.apply("!" + rule.id()));
            release.countDown();
            awaitPending(worker, 2);
            worker.drain();
            assertEquals(4L, scenario.view.count(scenario.inputKey), "stale answer must not consume inputs");
            assertEquals(0L, scenario.view.count(scenario.outputKey), "stale answer must not create output");
            assertEquals(0L, rule.total());
        } finally {
            RecipePreparerTestSupport.install(previous);
            if (installed != null) {
                installed.stop();
            }
            worker.close();
        }
    }

    @Test
    void repeatedTicksWhilePlanningSubmitOnlyOnePlan() throws Exception {
        Scenario scenario = scenario();
        OrderWorker worker = new OrderWorker("standing-duplicate", 1);
        RecipePreparer previous = RecipePreparer.current();
        RecipePreparer installed = null;
        try {
            installed = RecipePreparerTestSupport.installReady(new File(tempDir, "duplicate.cache"), scenario.recipe);
            CountDownLatch release = blockWorker(worker);
            StandingOrders orders = scenario.orders(worker);
            assertTrue(orders.tick(scenario.world, scenario.view, scenario.controller, 100L, RecipeRules.EMPTY));
            assertTrue(orders.tick(scenario.world, scenario.view, scenario.controller, 120L, RecipeRules.EMPTY));
            StandingOrders.Rule rule = orders.rules()
                .get(0);
            assertEquals("busy", rule.status());
            release.countDown();
            awaitPending(worker, 2);
            assertEquals(2, worker.pendingCompletions(), "only the blocker and one standing-order plan finished");
            worker.drain();
            assertEquals(0L, scenario.view.count(scenario.inputKey));
            assertEquals(4L, scenario.view.count(scenario.outputKey), "the rule ran once, not twice");
            assertEquals(4L, rule.total());
        } finally {
            RecipePreparerTestSupport.install(previous);
            if (installed != null) {
                installed.stop();
            }
            worker.close();
        }
    }

    @Test
    void withoutACrafterNothingIsMadeOrTaken() throws Exception {
        Scenario scenario = scenario();
        ((NoMachinesWorld) scenario.world).crafter = null;
        OrderWorker worker = new OrderWorker("standing-no-crafter", 1);
        RecipePreparer previous = RecipePreparer.current();
        RecipePreparer installed = null;
        try {
            installed = RecipePreparerTestSupport.installReady(new File(tempDir, "nocrafter.cache"), scenario.recipe);
            StandingOrders orders = scenario.orders(worker);
            assertTrue(orders.tick(scenario.world, scenario.view, scenario.controller, 100L, RecipeRules.EMPTY));
            awaitPending(worker, 1);
            worker.drain();
            assertEquals(
                "rejected",
                orders.rules()
                    .get(0)
                    .status());
            assertEquals(4L, scenario.view.count(scenario.inputKey));
            assertEquals(0L, scenario.view.count(scenario.outputKey));
        } finally {
            RecipePreparerTestSupport.install(previous);
            if (installed != null) {
                installed.stop();
            }
            worker.close();
        }
    }

    private static final class Scenario {

        final Item input;
        final Item output;
        final ItemKey inputKey;
        final ItemKey outputKey;
        final IRecipe recipe;
        final NetworkView view;
        final World world;
        final TileEntityCalculatorController controller;

        Scenario(Item input, Item output, IRecipe recipe, NetworkView view, World world,
            TileEntityCalculatorController controller) {
            this.input = input;
            this.output = output;
            this.inputKey = ItemKey.of(new ItemStack(input, 1));
            this.outputKey = ItemKey.of(new ItemStack(output, 1));
            this.recipe = recipe;
            this.view = view;
            this.world = world;
            this.controller = controller;
        }

        StandingOrders orders(OrderWorker worker) {
            StandingOrders orders = new StandingOrders(worker);
            assertNull(
                orders.apply(
                    "+" + StandingOrdersTest.body(
                        StandingOrdersTest.entry(input),
                        StandingOrdersTest.entry(output),
                        StandingOrders.MODE_OVERFLOW,
                        0L,
                        1)));
            return orders;
        }
    }

    private static Scenario scenario() {
        Item input = StandingOrdersTest.registeredItem();
        Item output = StandingOrdersTest.registeredItem();
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, new ItemStack(input, 4));
        FakeStorageWorld storage = new FakeStorageWorld().chest(1, 0, 0, 0, chest);
        NetworkView view = storage.connected();
        IRecipe recipe = new ShapedRecipes(1, 1, new ItemStack[] { new ItemStack(input, 1) }, new ItemStack(output, 1));
        NoMachinesWorld world = NoMachinesWorld.create();
        world.crafter = new io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter(
            io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC);
        TileEntityCalculatorController controller = new TestController(world, view);
        return new Scenario(input, output, recipe, view, world, controller);
    }

    private static CountDownLatch blockWorker(OrderWorker worker) throws Exception {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        worker.submit(new OrderWorker.Job<Void>() {

            @Override
            public Void run() throws Exception {
                started.countDown();
                release.await(5L, TimeUnit.SECONDS);
                return null;
            }
        }, null);
        assertTrue(started.await(5L, TimeUnit.SECONDS), "worker did not start");
        return release;
    }

    private static void awaitPending(OrderWorker worker, int expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (worker.pendingCompletions() < expected && System.nanoTime() < deadline) {
            Thread.sleep(1L);
        }
        assertTrue(
            worker.pendingCompletions() >= expected,
            "expected at least " + expected + " completions, got " + worker.pendingCompletions());
    }

    private static final class TestController extends TileEntityCalculatorController {

        private final NetworkView view;

        TestController(World world, NetworkView view) {
            this.view = view;
            setWorldObj(world);
        }

        @Override
        public NetworkView networkView() {
            return view;
        }

        @Override
        public boolean isOnline() {
            return true;
        }
    }

    private static final class NoMachinesWorld extends World {

        private NoMachinesWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static NoMachinesWorld create() {
            try {
                return (NoMachinesWorld) UNSAFE.allocateInstance(NoMachinesWorld.class);
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        /** Stands on every place of the network, or nowhere when null. */
        private net.minecraft.tileentity.TileEntity crafter;

        @Override
        public boolean blockExists(int x, int y, int z) {
            return crafter != null;
        }

        @Override
        public net.minecraft.tileentity.TileEntity getTileEntity(int x, int y, int z) {
            return crafter;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public long getTotalWorldTime() {
            return 0L;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }
}
