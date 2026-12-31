package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TransferOrdersTest {

    private static final class Backend implements TransferOrders.Backend {

        long now;
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        final TransferTestInventory store = new TransferTestInventory(9);
        final List<String> ordered = new ArrayList<String>();
        final List<String> failed = new ArrayList<String>();
        final Map<ItemKey, Long> homeless = new LinkedHashMap<ItemKey, Long>();
        RecipeSource source = output -> Collections.<CraftRecipe>emptyList();
        boolean terminal = true;
        boolean failExecution;
        boolean throwOnExecute;
        java.util.function.BooleanSupplier crafter;
        int executed;

        @Override
        public long now() {
            return now;
        }

        @Override
        public Map<ItemKey, Long> stockSnapshot() {
            return new LinkedHashMap<ItemKey, Long>(stock);
        }

        @Override
        public FluidStore fluidSnapshot() {
            return FluidStore.empty();
        }

        @Override
        public RecipeSource recipeSource() {
            return source;
        }

        @Override
        public boolean hasTerminal() {
            return terminal;
        }

        @Override
        public java.util.function.BooleanSupplier queue(ItemKey key, int amount, boolean quiet, CraftPlan plan) {
            return crafter;
        }

        @Override
        public ExecutionResult execute(CraftPlan plan) {
            executed++;
            if (throwOnExecute) {
                throw new IllegalStateException("execution failure");
            }
            if (failExecution) {
                return null;
            }
            return CraftExecutor.execute(
                plan,
                new InventoryStore(Collections.<net.minecraft.inventory.IInventory>singletonList(store)),
                FluidStore.empty());
        }

        @Override
        public void deliverHomeless(Map<ItemKey, Long> items) {
            homeless.putAll(items);
        }

        @Override
        public void ordered(ItemKey key, int amount) {
            ordered.add(key + "x" + amount);
        }

        @Override
        public void failed(ItemKey key, int amount, String reason) {
            failed.add(key + ":" + amount + ":" + reason);
        }
    }

    private static ItemStack targetWithRecipe(Backend backend, Item target, Item base) {
        ItemStack targetStack = stack(target, 1);
        ItemStack baseStack = stack(base, 1);
        backend.stock.put(ItemKey.of(baseStack), Long.valueOf(4L));
        backend.store.put(0, stack(base, 4));
        final ItemKey targetKey = ItemKey.of(targetStack);
        backend.source = output -> output.equals(targetKey)
            ? Collections.singletonList(CraftRecipe.of(stack(target, 1), Ingredient.of(baseStack)))
            : Collections.<CraftRecipe>emptyList();
        return targetStack;
    }

    private static void awaitCompletion(OrderWorker worker) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5L);
        while (worker.pendingCompletions() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(2L);
        }
        assertTrue(worker.pendingCompletions() > 0, "planning did not finish in time");
    }

    @Test
    void plansOnWorkerThreadCompletesOnlyOnTickAndOrdersOnce() throws Exception {
        final OrderWorker worker = new OrderWorker("transfer-order-test", 1);
        try {
            final Backend backend = new Backend();
            Item target = stackable();
            Item base = stackable();
            ItemStack targetStack = targetWithRecipe(backend, target, base);
            final ItemStack baseStack = stack(base, 1);
            final ItemStack targetRecipeStack = targetStack;
            final CountDownLatch started = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            final AtomicReference<String> planThread = new AtomicReference<String>();
            backend.source = new RecipeSource() {

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public List<CraftRecipe> recipesFor(ItemKey output) {
                    planThread.set(
                        Thread.currentThread()
                            .getName());
                    started.countDown();
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread()
                            .interrupt();
                    }
                    return output.equals(ItemKey.of(targetRecipeStack))
                        ? Collections.singletonList(CraftRecipe.of(targetRecipeStack, Ingredient.of(baseStack)))
                        : Collections.<CraftRecipe>emptyList();
                }
            };
            TransferOrders orders = new TransferOrders(worker);
            ItemKey key = ItemKey.of(targetStack);

            assertTrue(orders.request(key, 1, false, backend));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertFalse(
                "main".equals(planThread.get()) || Thread.currentThread()
                    .getName()
                    .equals(planThread.get()),
                "planning ran on the caller/server thread");
            assertTrue(orders.isInFlight(key));
            assertFalse(orders.request(key, 1, false, backend), "one order per item at a time");
            assertEquals(0, backend.ordered.size(), "completion waits for the server tick");
            release.countDown();
            awaitCompletion(worker);
            assertEquals(0, backend.ordered.size(), "completion still waits for tick()");
            assertEquals(1, orders.tick());
            assertEquals(1, backend.ordered.size());
            assertTrue(
                backend.ordered.get(0)
                    .endsWith("x1"));
            assertFalse(orders.isInFlight(key));

            backend.now = TransferOrders.SUCCESS_WAIT_TICKS - 1L;
            assertFalse(orders.request(key, 1, false, backend), "success waits 20 ticks");
            backend.now = TransferOrders.SUCCESS_WAIT_TICKS;
            assertTrue(orders.request(key, 1, false, backend), "after the wait it orders again");
            assertTrue(orders.isInFlight(key));
        } finally {
            worker.close();
        }
    }

    @Test
    void tableWorkWaitsForTheCrafterAndIsNotOrderedTwice() throws Exception {
        final OrderWorker worker = new OrderWorker("transfer-order-crafter", 1);
        try {
            Backend backend = new Backend();
            ItemKey key = ItemKey.of(targetWithRecipe(backend, stackable(), stackable()));
            final boolean[] working = { true };
            backend.crafter = () -> working[0];
            TransferOrders orders = new TransferOrders(worker);
            assertTrue(orders.request(key, 1, false, backend));
            awaitCompletion(worker);
            orders.tick();
            assertEquals(0, backend.executed, "nothing is made on the spot");
            assertEquals(1, backend.ordered.size());
            backend.now = 5000L;
            orders.prune(backend.now);
            assertFalse(orders.request(key, 1, false, backend), "the crafter still works on it");
            working[0] = false;
            assertTrue(orders.request(key, 1, false, backend));
            awaitCompletion(worker);
            orders.tick();
            assertEquals(1, backend.failed.size(), "a full queue refuses");
            assertEquals(0, backend.executed);
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void failureWaitsTwoHundredTicksAndQuietSuppressesNotices() throws Exception {
        final OrderWorker worker = new OrderWorker("transfer-order-failure", 1);
        try {
            Backend backend = new Backend();
            Item target = stackable();
            Item base = stackable();
            ItemStack targetStack = targetWithRecipe(backend, target, base);
            ItemKey key = ItemKey.of(targetStack);
            backend.failExecution = true;
            TransferOrders orders = new TransferOrders(worker);

            assertTrue(orders.request(key, 1, false, backend));
            awaitCompletion(worker);
            orders.tick();
            assertEquals(1, backend.failed.size());
            assertTrue(
                backend.failed.get(0)
                    .contains(OrderKeys.REASON_EXECUTION));
            backend.now = TransferOrders.FAILURE_WAIT_TICKS - 1L;
            assertFalse(orders.request(key, 1, false, backend), "failure waits 200 ticks");
            backend.now = TransferOrders.FAILURE_WAIT_TICKS;
            assertTrue(orders.request(key, 1, false, backend));
            // finish this one first, the next wait must not be ended by its result
            awaitCompletion(worker);
            orders.tick();

            // Quiet is the default: neither success nor failure produces a notice.
            Backend quiet = new Backend();
            Item quietTarget = stackable();
            Item quietBase = stackable();
            ItemStack quietStack = targetWithRecipe(quiet, quietTarget, quietBase);
            ItemKey quietKey = ItemKey.of(quietStack);
            TransferOrders quietOrders = new TransferOrders(worker);
            assertTrue(quietOrders.request(quietKey, 1, true, quiet));
            awaitCompletion(worker);
            quietOrders.tick();
            assertTrue(
                quiet.ordered.isEmpty() && quiet.failed.isEmpty(),
                "a quiet order must show no sound or message");
            assertEquals(Long.valueOf(1L), counts(quiet.store).get(ItemKey.of(quietStack)), "the craft really ran");
        } finally {
            worker.close();
        }
    }

    @Test
    void planningFailureAndMissingRecipeWaitAndReportFailure() throws Exception {
        OrderWorker worker = new OrderWorker("transfer-order-plan-fail", 1);
        try {
            Backend backend = new Backend();
            Item target = stackable();
            ItemStack targetStack = stack(target, 1);
            ItemKey key = ItemKey.of(targetStack);
            backend.source = output -> Collections.<CraftRecipe>emptyList();
            TransferOrders orders = new TransferOrders(worker);

            assertTrue(orders.request(key, 2, false, backend));
            awaitCompletion(worker);
            orders.tick();
            assertEquals(1, backend.failed.size());
            assertTrue(
                backend.failed.get(0)
                    .contains(OrderKeys.REASON_MISSING));
            backend.now = TransferOrders.FAILURE_WAIT_TICKS - 1L;
            assertFalse(orders.request(key, 2, false, backend));
            assertFalse(orders.request(key, 2, false, backend));
        } finally {
            worker.close();
        }
    }

    @Test
    void triggerOrdersOnlyMissingExportItemsWithRoomAndRightDirection() throws Exception {
        OrderWorker worker = new OrderWorker("transfer-order-trigger", 1);
        try {
            Item target = stackable();
            Item filler = stackable();
            ItemStack targetStack = stack(target, 1);
            Backend backend = new Backend();
            backend.source = output -> Collections.<CraftRecipe>emptyList();
            TransferOrders orders = new TransferOrders(worker);
            TransferSettings settings = new TransferSettings();
            settings.setMode(TransferMode.EXPORT);
            settings.setCraftExports(true);
            settings.exportList()
                .setFilter(0, targetStack);
            TransferTestInventory container = new TransferTestInventory(9);

            // Missing item and room: one order with at most batch / 512.
            assertTrue(TransferOrderTrigger.requestMissing(orders, backend, settings, 32, container, 2));
            assertTrue(orders.isInFlight(ItemKey.of(targetStack)));
            assertFalse(TransferOrderTrigger.requestMissing(orders, backend, settings, 32, container, 2));
            awaitCompletion(worker);
            orders.tick();

            // Present stock: no order.
            TransferOrders freshOrders = new TransferOrders(worker);
            backend.stock.put(ItemKey.of(targetStack), Long.valueOf(1L));
            assertFalse(TransferOrderTrigger.requestMissing(freshOrders, backend, settings, 32, container, 2));

            // No room in the container: no order.
            backend.stock.clear();
            TransferOrders fullOrders = new TransferOrders(worker);
            for (int slot = 0; slot < container.getSizeInventory(); slot++) {
                container.put(slot, stack(filler, 64));
            }
            assertFalse(TransferOrderTrigger.requestMissing(fullOrders, backend, settings, 32, container, 2));

            // Import mode never orders export filters.
            TransferOrders importOrders = new TransferOrders(worker);
            TransferSettings importing = new TransferSettings();
            importing.setMode(TransferMode.IMPORT);
            importing.setCraftExports(true);
            importing.exportList()
                .setFilter(0, targetStack);
            assertFalse(
                TransferOrderTrigger
                    .requestMissing(importOrders, backend, importing, 32, new TransferTestInventory(9), 2));

            // Keep caps the ordered amount to what is still missing below the target.
            TransferTestInventory empty = new TransferTestInventory(9);
            Backend keepBackend = new Backend();
            Item keepBase = stackable();
            targetWithRecipe(keepBackend, target, keepBase);
            keepBackend.store.put(1, stack(keepBase, 4));
            keepBackend.stock.put(ItemKey.of(stack(keepBase, 1)), Long.valueOf(8L));
            TransferOrders keepOrders = new TransferOrders(worker);
            TransferSettings keepSettings = new TransferSettings();
            keepSettings.setMode(TransferMode.EXPORT);
            keepSettings.setCraftExports(true);
            keepSettings.setOrderLoud(true);
            keepSettings.exportList()
                .setFilter(0, targetStack);
            keepSettings.exportList()
                .setKeep(0, 5);
            assertTrue(TransferOrderTrigger.requestMissing(keepOrders, keepBackend, keepSettings, 32, empty, 2));
            awaitCompletion(worker);
            keepOrders.tick();
            assertEquals(1, keepBackend.ordered.size());
            assertTrue(
                keepBackend.ordered.get(0)
                    .endsWith("x5"));
        } finally {
            worker.close();
        }
    }

    @Test
    void noTerminalMeansNoOrderAndCraftDisabledNeverOrders() {
        OrderWorker worker = new OrderWorker("transfer-order-terminal", 1);
        try {
            Item target = stackable();
            ItemStack targetStack = stack(target, 1);
            Backend backend = new Backend();
            backend.terminal = false;
            TransferOrders orders = new TransferOrders(worker);
            assertFalse(orders.request(ItemKey.of(targetStack), 1, false, backend));
            assertFalse(orders.isInFlight(ItemKey.of(targetStack)));
            backend.terminal = true;
            TransferSettings settings = new TransferSettings();
            settings.setMode(TransferMode.EXPORT);
            settings.exportList()
                .setFilter(0, targetStack);
            // craftExports defaults to false.
            assertFalse(
                TransferOrderTrigger.requestMissing(orders, backend, settings, 32, new TransferTestInventory(9), 2));
        } finally {
            worker.close();
        }
    }

    /** With sides set by hand the export uses only the touched face, so the room behind others is no reason. */
    @Test
    void nothingIsOrderedForAFaceThatTheSidesSetByHandDoNotAllow() {
        OrderWorker worker = new OrderWorker("transfer-order-sides", 1);
        try {
            Item target = stackable();
            Backend backend = new Backend();
            TransferSettings settings = new TransferSettings();
            settings.setMode(TransferMode.EXPORT);
            settings.setCraftExports(true);
            settings.exportList()
                .setFilter(0, stack(target, 1));
            settings.sides()
                .set(SideModes.ITEMS, 0, SideModes.IN);
            SidedTestInventory container = new SidedTestInventory(2);
            container.setAccessible(0, 0);
            container.blockInsert(0, 0);
            container.setAccessible(1, 1);
            TransferTestInventory source = new TransferTestInventory(2);
            source.put(0, stack(target, 5));
            assertEquals(
                0,
                new TransferEngine(settings)
                    .work(Collections.<net.minecraft.inventory.IInventory>singletonList(source), container, 0, false)
                    .getMoved(),
                "nothing can be exported here");
            assertFalse(
                TransferOrderTrigger.requestMissing(new TransferOrders(worker), backend, settings, 32, container, 0));
            settings.sides()
                .reset(SideModes.ITEMS);
            assertTrue(
                TransferOrderTrigger.requestMissing(new TransferOrders(worker), backend, settings, 32, container, 0));
        } finally {
            worker.close();
        }
    }
}
