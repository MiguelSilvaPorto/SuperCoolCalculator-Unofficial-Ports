package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.ItemTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;
import io.github.miguelsilvaporto.sccport.transfer.RedstoneMode;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;

class ControllerJoinTest {

    static {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityTransferCalculator.class, "scc_test_transfer_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the same test mapping first.
        }
    }

    private static final int[] RAW_COST = { 100, 150, 200, 300, 400, 600 };
    private static final AtomicInteger NEXT_ITEM_ID = new AtomicInteger(20000);

    private static Item registeredItem() {
        Item item = new Item();
        int id = NEXT_ITEM_ID.getAndIncrement();
        String name = "scc_controller_join_test:" + id;
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item", e);
        }
        return item;
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemKey key(Item item) {
        return ItemKey.of(stack(item, 1));
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... inputs) {
        Ingredient[] ingredients = new Ingredient[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            ingredients[i] = Ingredient.of(inputs[i]);
        }
        return CraftRecipe.of(output, ingredients);
    }

    private static final class Source implements RecipeSource {

        final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        final Set<Thread> recipeThreads = Collections.synchronizedSet(new HashSet<Thread>());
        boolean ready = true;
        int recipeCalls;

        Source add(CraftRecipe recipe) {
            ItemKey output = recipe.getOutputKey();
            List<CraftRecipe> list = recipes.get(output);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                recipes.put(output, list);
            }
            list.add(recipe);
            return this;
        }

        @Override
        public boolean isReady() {
            return ready;
        }

        @Override
        public String getNotReadyReason() {
            return ready ? null : "recipes are still preparing";
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            recipeCalls++;
            recipeThreads.add(Thread.currentThread());
            List<CraftRecipe> list = recipes.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : Collections.unmodifiableList(list);
        }
    }

    private static final class Store implements ItemStore {

        final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        final Set<ItemKey> rejectInsert = new HashSet<ItemKey>();
        ItemKey rejectOnce;
        int insertCalls;
        int extractCalls;
        int listCalls;

        Store put(ItemKey item, long amount) {
            items.put(item, Long.valueOf(amount));
            return this;
        }

        Store reject(ItemKey item) {
            rejectInsert.add(item);
            return this;
        }

        Store rejectOnce(ItemKey item) {
            rejectOnce = item;
            return this;
        }

        @Override
        public Map<ItemKey, Long> list() {
            listCalls++;
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey item) {
            Long value = item == null ? null : items.get(item);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            insertCalls++;
            if (input == null || input.getItem() == null || input.stackSize <= 0) {
                return null;
            }
            ItemKey item = ItemKey.of(input);
            boolean reject = rejectInsert.contains(item) || item.equals(rejectOnce);
            if (item.equals(rejectOnce)) {
                rejectOnce = null;
            }
            if (reject) {
                return input.copy();
            }
            if (!simulate) {
                items.put(item, Long.valueOf(count(item) + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey item, int amount, boolean simulate) {
            extractCalls++;
            long have = count(item);
            if (item == null || have <= 0L || amount <= 0) {
                return null;
            }
            int taken = (int) Math.min(amount, have);
            if (!simulate) {
                long left = have - taken;
                if (left > 0L) {
                    items.put(item, Long.valueOf(left));
                } else {
                    items.remove(item);
                }
            }
            return item.toStack(taken);
        }
    }

    private static final class StoreStorage implements ControllerStorage {

        private final Store store;

        StoreStorage(Store store) {
            this.store = store;
        }

        @Override
        public Map<ItemKey, Long> snapshot() {
            return store.list();
        }

        @Override
        public long count(ItemKey key) {
            return store.count(key);
        }

        @Override
        public boolean take(ItemKey key, long amount) {
            if (amount <= 0L || store.count(key) < amount) {
                return false;
            }
            ItemStack got = store.extract(key, (int) amount, false);
            if (got == null || got.stackSize != amount) {
                if (got != null && got.stackSize > 0) {
                    store.insert(got, false);
                }
                return false;
            }
            return true;
        }

        @Override
        public boolean give(ItemKey key, long amount) {
            if (amount < 0L) {
                return false;
            }
            long left = amount;
            while (left > 0L) {
                int chunk = (int) Math.min(left, 64L);
                ItemStack stack = key.toStack(chunk);
                ItemStack refused = store.insert(stack, false);
                if (refused != null && refused.stackSize > 0) {
                    return false;
                }
                left -= chunk;
            }
            return true;
        }
    }

    private static final class PlainBlock extends Block {

        PlainBlock() {
            super(Material.rock);
        }
    }

    private static final class OtherUpgradable extends Block implements Upgradable {

        OtherUpgradable() {
            super(Material.rock);
        }

        @Override
        public SccTier tier() {
            return SccTier.BASIC;
        }

        @Override
        public Block upgradedBlock(SccTier target) {
            return null;
        }
    }

    private static final class Sink implements ControllerJoin.HomelessSink {

        final Map<ItemKey, Long> dropped = new LinkedHashMap<ItemKey, Long>();

        @Override
        public void drop(ItemKey item, long amount) {
            Long previous = dropped.get(item);
            dropped.put(item, Long.valueOf((previous == null ? 0L : previous.longValue()) + amount));
        }
    }

    @Test
    void registrationConnectsTierCostsGroupsAndStones() {
        ControllerJoin.register();
        for (SccTier tier : SccTier.values()) {
            BlockTransferCalculator block = new BlockTransferCalculator(tier);
            assertEquals(RAW_COST[tier.ordinal()], ControllerHooks.rawCost(block));
            assertNull(ControllerJoin.toController(null));
            assertNull(ControllerJoin.toPort(null));
            assertEquals(tier, ControllerJoin.toPort(ControllerJoin.toController(tier)));
            assertEquals(tier, ControllerJoin.toPort(ControllerTier.byId(tier.id())));
            if (tier != SccTier.SINGULARITY) {
                Item expected = TierUpgrades.stepStone(tier);
                assertNotNull(expected);
                assertEquals(ItemKey.of(stack(expected, 1)), ControllerHooks.stoneFor(ControllerTier.byId(tier.id())));
            }
        }
        assertNull(ControllerHooks.stoneFor(ControllerTier.SINGULARITY));
        assertNull(ControllerHooks.stoneFor(null));
        assertEquals(
            ItemKey.of(stack(TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR, 1)),
            ControllerHooks.stoneFor(ControllerTier.RED_DWARF));
        assertEquals(UpgradeGroup.TRANSFER, ControllerJoin.groupFor(new BlockTransferCalculator(SccTier.BASIC)));
        assertEquals(
            UpgradeGroup.CRAFTER,
            ControllerJoin
                .groupFor(new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(SccTier.BASIC)));
        assertEquals(
            200,
            ControllerHooks
                .rawCost(new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(SccTier.BASIC)));
        assertEquals(
            1200,
            ControllerHooks
                .rawCost(new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(SccTier.SINGULARITY)));
        assertEquals(UpgradeGroup.OTHER, ControllerJoin.groupFor(new OtherUpgradable()));
        assertNull(ControllerJoin.groupFor(new PlainBlock()));
    }

    @Test
    void planReadsOnlyTheGivenStockAndReportsPartialCrafting() {
        Item stoneItem = new Item();
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        Store store = new Store().put(material, 10L);
        Sink sink = new Sink();
        Autocrafting crafting = ControllerJoin.autocrafting(store, source, FluidStore.empty(), sink);
        assertTrue(crafting.hasPlanner());

        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(material, 2L);
        stock.put(stone, 5L);
        Autocrafting.CraftProbe probe = crafting.plan(stone, 4L, stock);
        assertEquals(2L, probe.craftable());
        assertEquals(
            Long.valueOf(2L),
            probe.consumed()
                .get(material));
        assertEquals(
            Long.valueOf(2L),
            probe.missing()
                .get(material));
        assertEquals(0, store.insertCalls, "planning never inserts");
        assertEquals(0, store.extractCalls, "planning never extracts");
        assertTrue(source.recipeCalls > 0);
        assertEquals(Long.valueOf(5L), Long.valueOf(stock.get(stone)), "planning never changes its input");
        assertEquals(Long.valueOf(2L), Long.valueOf(stock.get(material)));

        Autocrafting.CraftProbe all = crafting.plan(stone, 2L, stock);
        assertEquals(2L, all.craftable());
        assertTrue(
            all.missing()
                .isEmpty());
        Autocrafting.CraftProbe none = crafting.plan(stone, 1L, Collections.<ItemKey, Long>emptyMap());
        assertEquals(0L, none.craftable());
        assertFalse(none.plannable());
        assertNotNull(none.missing());

        source.ready = false;
        assertFalse(crafting.hasPlanner());
        Autocrafting.CraftProbe notReady = crafting.plan(stone, 1L, stock);
        assertEquals(0L, notReady.craftable());
        assertTrue(
            notReady.reason()
                .contains("preparing"));
    }

    @Test
    void fiveBlocksWithStonesForTwoAndMaterialForTwoMoreUpgradeFourAndLeaveOne() throws Exception {
        ControllerJoin.register();
        Item stoneItem = TierItems.UPGRADE_BASIC_TO_RED_DWARF;
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        Store store = new Store().put(stone, 2L)
            .put(material, 2L);
        Sink sink = new Sink();
        OrderWorker worker = new OrderWorker("join-test-five", 1);
        try {
            Autocrafting crafting = ControllerJoin.autocrafting(store, source, FluidStore.empty(), sink, null, worker);
            TierStones stones = ControllerHooks.stones();
            ControllerStorage storage = new StoreStorage(store);

            List<UpgradeSite> sites = new ArrayList<UpgradeSite>();
            ControllerEngineTestSupport.World world = new ControllerEngineTestSupport.World();
            for (int i = 0; i < 5; i++) {
                UpgradeSite site = new UpgradeSite(
                    "site" + i,
                    UpgradeGroup.TRANSFER,
                    ControllerTier.BASIC,
                    i + 1,
                    "scc_unofficial:transfer_calculator");
                sites.add(site);
                world.add(site);
            }
            UpgradePlan plan = UpgradePlan
                .plan(sites, ControllerTier.RED_DWARF, UpgradeSelection.defaults(), storage, crafting, stones);
            assertEquals(5, plan.totalBlocks());
            assertEquals(5, plan.selectedBlocks());
            assertEquals(
                4,
                plan.chosenBlocks(),
                "only four blocks are covered by stones plus craftable stones");
            UpgradePlan.StepRow row = plan.row(ControllerTier.BASIC);
            assertNotNull(row);
            assertEquals(5L, row.needed());
            assertEquals(2L, row.stored());
            assertEquals(2L, row.craftable());
            assertEquals(1L, row.missing());
            assertEquals(0, store.insertCalls);
            assertEquals(0, store.extractCalls);
            assertEquals(2L, store.count(stone));
            assertEquals(2L, store.count(material));

            UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
            for (int tick = 0; tick < 20 && run.isRunning(); tick++) {
                run.tick();
                settle(crafting, worker, stone);
            }
            assertEquals(UpgradeRun.Status.DONE, run.status(), "reason: " + run.resultKind());
            assertEquals(4, run.reached());
            assertEquals(4, run.done());
            assertEquals(4, run.blocks());
            assertEquals(5, run.of());
            int upgraded = 0;
            for (int i = 0; i < 5; i++) {
                ControllerTier tier = world.sites.get("site" + i).tier;
                boolean reached = tier == ControllerTier.RED_DWARF;
                assertEquals(i < 4, reached, "nearest four blocks are upgraded, site " + i);
                if (reached) {
                    upgraded++;
                }
            }
            assertEquals(4, upgraded);
            assertEquals(ControllerTier.BASIC, world.sites.get("site4").tier);
            assertEquals(0L, store.count(stone), "every crafted stone was consumed by an upgrade");
            assertEquals(0L, store.count(material), "every material was consumed to craft the two stones");
            assertTrue(sink.dropped.isEmpty(), "nothing was lost or dropped: " + sink.dropped);
            assertEquals(Autocrafting.OrderState.DONE, crafting.state(stone));
            assertTrue(source.recipeCalls > 0);
            assertTrue(store.extractCalls > 0);
            assertTrue(store.insertCalls > 0);
        } finally {
            worker.close();
        }
    }

    private static void settle(Autocrafting crafting, OrderWorker worker, ItemKey item) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            worker.drain();
            Autocrafting.OrderState state = crafting.state(item);
            if (state != Autocrafting.OrderState.QUEUED && state != Autocrafting.OrderState.RUNNING
                && worker.pendingCompletions() == 0) {
                return;
            }
            Thread.sleep(1L);
        }
        throw new AssertionError("order did not finish in time, state=" + crafting.state(item));
    }

    @Test
    void successfulOrderUsesTheLiveNetworkAndReportsDone() throws Exception {
        Item stoneItem = new Item();
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        Store store = new Store().put(material, 2L);
        Sink sink = new Sink();
        OrderWorker worker = new OrderWorker("join-test-success", 1);
        try {
            Autocrafting crafting = ControllerJoin.autocrafting(store, source, FluidStore.empty(), sink, null, worker);
            assertEquals(Autocrafting.OrderState.NONE, crafting.state(stone));
            assertTrue(crafting.order(stone, 2L));
            assertEquals(Autocrafting.OrderState.QUEUED, crafting.state(stone));
            settle(crafting, worker, stone);
            assertEquals(Autocrafting.OrderState.DONE, crafting.state(stone));
            assertEquals(2L, store.count(stone));
            assertEquals(0L, store.count(material));
            assertTrue(sink.dropped.isEmpty());
            // Existing target stock is not mistaken for newly crafted items: one more material
            // yields exactly one more stone even though two stones are already stored.
            store.put(material, 1L);
            assertTrue(crafting.order(stone, 1L));
            settle(crafting, worker, stone);
            assertEquals(3L, store.count(stone));
            assertEquals(0L, store.count(material));
            assertEquals(Autocrafting.OrderState.DONE, crafting.state(stone));
        } finally {
            worker.close();
        }
    }

    @Test
    void orderPlansOnWorkerAndExecutesOnlyOnTheServerThreadDrain() throws Exception {
        Item stoneItem = new Item();
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        Store store = new Store().put(material, 2L);
        Sink sink = new Sink();
        OrderWorker worker = new OrderWorker("join-test-worker", 1);
        try {
            CountDownLatch release = blockWorker(worker);
            Autocrafting crafting = ControllerJoin.autocrafting(store, source, FluidStore.empty(), sink, null, worker);
            long begin = System.nanoTime();
            assertTrue(crafting.order(stone, 2L));
            long elapsedMs = (System.nanoTime() - begin) / 1_000_000L;
            assertTrue(elapsedMs < 1000L, "ordering blocked the caller for " + elapsedMs + " ms");
            assertEquals(Autocrafting.OrderState.QUEUED, crafting.state(stone));
            assertEquals(0L, store.count(stone), "nothing may be crafted before the completion drains");
            assertEquals(0, store.insertCalls);
            assertEquals(0, store.extractCalls);
            release.countDown();
            settle(crafting, worker, stone);
            assertEquals(Autocrafting.OrderState.DONE, crafting.state(stone));
            assertEquals(2L, store.count(stone));
            assertEquals(0L, store.count(material));
            boolean plannedOnWorker = false;
            for (Thread thread : source.recipeThreads) {
                if (OrderWorker.SERVER_SIDE.equals(
                    thread.getName())) {
                    plannedOnWorker = true;
                }
            }
            assertTrue(plannedOnWorker, "planning must run on an OrderWorker thread");
        } finally {
            worker.close();
        }
    }

    @Test
    void duplicateOrderWhilePlanningRunsOnlyOnce() throws Exception {
        Item stoneItem = new Item();
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        Store store = new Store().put(material, 2L);
        OrderWorker worker = new OrderWorker("join-test-duplicate", 1);
        try {
            CountDownLatch release = blockWorker(worker);
            Autocrafting crafting = ControllerJoin.autocrafting(store, source, FluidStore.empty(), new Sink(), null,
                worker);
            assertTrue(crafting.order(stone, 2L));
            assertFalse(crafting.order(stone, 2L), "a second order while the first is in flight must be refused");
            assertEquals(Autocrafting.OrderState.QUEUED, crafting.state(stone));
            release.countDown();
            settle(crafting, worker, stone);
            assertEquals(Autocrafting.OrderState.DONE, crafting.state(stone));
            assertEquals(2L, store.count(stone), "the two requested stones were crafted once, never twice");
            assertEquals(0L, store.count(material));
        } finally {
            worker.close();
        }
    }

    @Test
    void staleAnswerIsDiscardedWhenStockChangesWhilePlanning() throws Exception {
        Item stoneItem = new Item();
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        Store store = new Store().put(material, 2L);
        OrderWorker worker = new OrderWorker("join-test-stale", 1);
        try {
            CountDownLatch release = blockWorker(worker);
            Autocrafting crafting = ControllerJoin.autocrafting(store, source, FluidStore.empty(), new Sink(), null,
                worker);
            assertTrue(crafting.order(stone, 2L));
            // Another stone arrives before the worker answer is drained: the old shortfall is stale.
            store.put(stone, 1L);
            release.countDown();
            settle(crafting, worker, stone);
            assertEquals(Autocrafting.OrderState.NONE, crafting.state(stone));
            assertEquals(1L, store.count(stone), "the stale plan must not add anything");
            assertEquals(2L, store.count(material), "the stale plan must not take materials");
            assertEquals(0, store.extractCalls);
            assertEquals(0, store.insertCalls);
        } finally {
            worker.close();
        }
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

    @Test
    void homelessItemsAreFirstReturnedToTheNetworkAndOtherwiseDroppedAtTheController() throws Exception {
        Item stoneItem = new Item();
        Item materialItem = new Item();
        ItemKey stone = key(stoneItem);
        ItemKey material = key(materialItem);
        Source source = new Source().add(recipe(stack(stoneItem, 1), stack(materialItem, 1)));
        OrderWorker worker = new OrderWorker("join-test-homeless", 1);
        try {
            // First material rollback is refused, the adapter's retry succeeds: returned to network.
            Store retryStore = new Store().put(material, 2L)
                .reject(stone)
                .rejectOnce(material);
            Sink retrySink = new Sink();
            Autocrafting retry = ControllerJoin.autocrafting(retryStore, source, FluidStore.empty(), retrySink, null,
                worker);
            assertTrue(retry.order(stone, 1L));
            settle(retry, worker, stone);
            assertEquals(Autocrafting.OrderState.FAILED, retry.state(stone));
            assertEquals(2L, retryStore.count(material), "homeless material went back into the network");
            assertEquals(0L, retryStore.count(stone));
            assertTrue(retrySink.dropped.isEmpty());

            // The network refuses the material again: it is dropped, never swallowed.
            Store dropStore = new Store().put(material, 2L)
                .reject(stone)
                .reject(material);
            Sink dropSink = new Sink();
            Autocrafting drop = ControllerJoin.autocrafting(dropStore, source, FluidStore.empty(), dropSink, null,
                worker);
            assertTrue(drop.order(stone, 1L));
            settle(drop, worker, stone);
            assertEquals(Autocrafting.OrderState.FAILED, drop.state(stone));
            assertEquals(1L, dropStore.count(material), "the unused extra material is still in the network");
            assertEquals(Long.valueOf(1L), dropSink.dropped.get(material));
            assertEquals(1, dropSink.dropped.size());
            assertEquals(
                2L,
                dropStore.count(material) + dropSink.dropped.get(material)
                    .longValue());

            // No recipe: no order starts and state stays NONE.
            Source noRecipe = new Source();
            Store empty = new Store();
            Autocrafting none = ControllerJoin.autocrafting(empty, noRecipe, FluidStore.empty(), new Sink(), null,
                worker);
            assertFalse(none.order(stone, 1L));
            assertEquals(Autocrafting.OrderState.NONE, none.state(stone));
            assertEquals(0, empty.extractCalls);
        } finally {
            worker.close();
        }
    }

    @Test
    void transferCalculatorSettingsSurviveTheTierSwap() {
        Item filterItem = registeredItem();
        Item filterOther = registeredItem();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.setRedstone(RedstoneMode.LOW);
        settings.setImportBlacklist(true);
        settings.setCraftExports(true);
        settings.setEnergyMode(true);
        settings.setOrderLoud(true);
        settings.importList()
            .setFilter(2, stack(filterItem, 1));
        settings.importList()
            .setExact(2, true);
        settings.importList()
            .setDeny(2, true);
        settings.importList()
            .setKeep(2, 42);
        settings.exportList()
            .setFilter(7, stack(filterOther, 1));
        settings.exportList()
            .setKeep(7, 9);
        settings.sides()
            .set(SideModes.ITEMS, 2, SideModes.BOTH);
        settings.sides()
            .set(SideModes.FLUIDS, 3, SideModes.OUT);

        TileEntityTransferCalculator source = new TileEntityTransferCalculator(SccTier.BASIC);
        ItemTransferCalculator item = new ItemTransferCalculator(new BlockTransferCalculator(SccTier.BASIC));
        source.readSettingsFromStack(ItemTransferCalculator.stackFor(item, settings));
        TileEntityTransferCalculator target = new TileEntityTransferCalculator(SccTier.RED_DWARF);
        assertTrue(TierUpgrades.copyTileData(source, target));
        assertEquals(SccTier.RED_DWARF, target.tier());

        assertEquals(
            TransferMode.BOTH,
            target.settings()
                .mode());
        assertEquals(
            RedstoneMode.LOW,
            target.settings()
                .redstone());
        assertTrue(
            target.settings()
                .importBlacklist());
        assertTrue(
            target.settings()
                .craftExports());
        assertTrue(
            target.settings()
                .energyMode());
        assertTrue(
            target.settings()
                .orderLoud());
        assertEquals(
            ItemKey.of(stack(filterItem, 1)),
            ItemKey.of(
                target.settings()
                    .importList()
                    .getFilter(2)));
        assertTrue(
            target.settings()
                .importList()
                .isExact(2));
        assertTrue(
            target.settings()
                .importList()
                .isDenied(2));
        assertEquals(
            42,
            target.settings()
                .importList()
                .getKeep(2));
        assertEquals(
            ItemKey.of(stack(filterOther, 1)),
            ItemKey.of(
                target.settings()
                    .exportList()
                    .getFilter(7)));
        assertEquals(
            9,
            target.settings()
                .exportList()
                .getKeep(7));
        assertEquals(
            SideModes.BOTH,
            target.settings()
                .sides()
                .get(SideModes.ITEMS, 2));
        assertEquals(
            SideModes.OUT,
            target.settings()
                .sides()
                .get(SideModes.FLUIDS, 3));
        assertTrue(
            target.settings()
                .sides()
                .manual(SideModes.ITEMS));
        assertEquals(
            source.settings()
                .writeToNBT()
                .toString(),
            target.settings()
                .writeToNBT()
                .toString());
    }
}
