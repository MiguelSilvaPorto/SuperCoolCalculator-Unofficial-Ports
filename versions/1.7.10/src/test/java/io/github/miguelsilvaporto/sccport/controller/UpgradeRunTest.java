package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class UpgradeRunTest {

    private ItemKey s0;
    private ItemKey s1;
    private ItemKey material;
    private ControllerEngineTestSupport.Stones stones;
    private ControllerEngineTestSupport.Storage storage;
    private ControllerEngineTestSupport.Crafting crafting;
    private ControllerEngineTestSupport.World world;
    private ItemCodec codec;

    @BeforeEach
    void setUp() {
        s0 = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        s1 = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        material = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        stones = new ControllerEngineTestSupport.Stones().put(ControllerTier.BASIC, s0)
            .put(ControllerTier.RED_DWARF, s1);
        storage = new ControllerEngineTestSupport.Storage();
        crafting = new ControllerEngineTestSupport.Crafting();
        world = new ControllerEngineTestSupport.World();
        codec = ControllerEngineTestSupport.codec();
        codec.encode(s0);
        codec.encode(s1);
        codec.encode(material);
    }

    private UpgradeSite site(String key) {
        return new UpgradeSite(key, UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0, "test:block");
    }

    private UpgradeSite site(String key, ControllerTier from) {
        return new UpgradeSite(key, UpgradeGroup.PROCESSING, from, 1.0, "test:block");
    }

    private UpgradePlan plan(List<UpgradeSite> sites, ControllerTier target, long s0Count, long s1Count) {
        ControllerEngineTestSupport.Storage planning = new ControllerEngineTestSupport.Storage();
        if (s0Count > 0) {
            planning.put(s0, s0Count);
        }
        if (s1Count > 0) {
            planning.put(s1, s1Count);
        }
        UpgradePlan plan = UpgradePlan.plan(sites, target, UpgradeSelection.defaults(), planning, crafting, stones);
        for (UpgradeSite site : sites) {
            world.add(site);
        }
        return plan;
    }

    private void advance(UpgradeRun run, int ticks) {
        for (int i = 0; i < ticks; i++) {
            run.tick();
        }
    }

    @Test
    void ordersMissingStonesWaitsThenUpgradesOneStepAtATime() {
        UpgradeSite site = site("basic");
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(site), ControllerTier.YELLOW_STAR, 1L, 1L);
        assertEquals(1, plan.chosenBlocks());
        storage.items.clear();
        crafting.recipe(s0, 10L, new LinkedHashMap<ItemKey, Long>())
            .recipe(s1, 10L, new LinkedHashMap<ItemKey, Long>());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);

        run.tick();
        assertEquals(UpgradeRun.Status.RUNNING, run.status());
        assertEquals(s0, run.waitingStone());
        assertEquals(1, crafting.orderCalls);
        assertEquals(0, world.upgradeCalls);
        assertEquals(0, run.done());

        // Deliver the first stone: the swap happens even while the order wait counts down.
        storage.put(s0, 1L);
        crafting.state(s0, Autocrafting.OrderState.DONE);
        run.tick();
        assertEquals(1, run.done(), "Basic -> Red Dwarf step");
        assertEquals(0, run.reached());
        assertEquals(0L, storage.count(s0));
        assertEquals(1, world.upgradeCalls);
        assertEquals(ControllerTier.RED_DWARF, world.sites.get("basic").tier);

        // After the wait expires, the next stone is ordered.
        advance(run, UpgradeRun.ORDER_WAIT_CALLS);
        assertEquals(2, crafting.orderCalls, "one order per needed stone");
        assertEquals(s1, run.waitingStone());
        assertEquals(1, run.done());

        storage.put(s1, 1L);
        crafting.state(s1, Autocrafting.OrderState.DONE);
        run.tick();
        assertEquals(UpgradeRun.Status.DONE, run.status());
        assertEquals("done", run.resultKind());
        assertEquals(2, run.done());
        assertEquals(1, run.reached());
        assertEquals(0, run.pendingCount());
        assertEquals(0L, storage.count(s1));
        assertEquals(
            2,
            world.upgradeCallsBySite.get("basic")
                .intValue());
        assertEquals(0, storage.giveCalls);
    }

    @Test
    void stoneIsSpentOnlyWhenBlockReallyChangedAndVanishedBlockGivesItBack() {
        UpgradeSite refused = site("refused");
        UpgradeSite vanished = site("vanished");
        storage.put(s0, 2L);
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(refused, vanished), ControllerTier.RED_DWARF, 2L, 0L);
        world.refuseOnSwap(refused);
        world.vanishOnSwap(vanished);
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);

        run.tick();

        assertEquals(UpgradeRun.Status.DONE, run.status());
        assertEquals(0, run.done());
        assertEquals(0, run.reached());
        assertEquals(2, run.skipped());
        assertEquals(2L, storage.count(s0), "both stones were given back");
        assertEquals(2, storage.takeCalls);
        assertEquals(2, storage.giveCalls);
        assertFalse(run.giveBackFailed());
        assertEquals(
            1,
            world.upgradeCallsBySite.get("refused")
                .intValue());
        assertEquals(
            1,
            world.upgradeCallsBySite.get("vanished")
                .intValue());

        int takeCalls = storage.takeCalls;
        run.tick();
        assertEquals(takeCalls, storage.takeCalls, "finished run does nothing");
    }

    @Test
    void refusedStoneIsRetriedUntilStorageTakesItBackAndSurvivesSave() {
        UpgradeSite refused = site("refused-giveback");
        storage.put(s0, 1L);
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(refused), ControllerTier.RED_DWARF, 1L, 0L);
        world.refuseOnSwap(refused);
        storage.refuseGive = true;
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);

        run.tick();

        assertTrue(run.giveBackFailed());
        assertEquals(0L, storage.count(s0), "storage refused the give back for now");

        NBTTagCompound saved = new NBTTagCompound();
        run.save(saved, codec);
        UpgradeRun loaded = UpgradeRun.load(saved, codec, world, storage, crafting, stones);
        assertNotNull(loaded);

        storage.refuseGive = false;
        loaded.tick();
        assertEquals(1L, storage.count(s0), "the held stone returns once storage accepts it");
    }

    @Test
    void changedBlockConsumesStoneAndAnAlreadyUpgradedBlockConsumesNothing() {
        UpgradeSite success = site("success");
        storage.put(s0, 1L);
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(success), ControllerTier.RED_DWARF, 1L, 0L);
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(UpgradeRun.Status.DONE, run.status());
        assertEquals(1, run.done());
        assertEquals(1, run.reached());
        assertEquals(0L, storage.count(s0));
        assertEquals(0, storage.giveCalls);
        assertEquals(1, world.upgradeCalls);

        UpgradeSite already = site("already");
        ControllerEngineTestSupport.Storage storage2 = new ControllerEngineTestSupport.Storage().put(s0, 1L);
        ControllerEngineTestSupport.World world2 = new ControllerEngineTestSupport.World().add(already);
        world2.setTier(already, ControllerTier.RED_DWARF);
        UpgradePlan plan2 = UpgradePlan.plan(
            ControllerEngineTestSupport.list(already),
            ControllerTier.RED_DWARF,
            UpgradeSelection.defaults(),
            storage2,
            crafting,
            stones);
        UpgradeRun run2 = UpgradeRun.start(plan2, world2, storage2, crafting, stones);
        run2.tick();
        assertEquals(UpgradeRun.Status.DONE, run2.status());
        assertEquals(0, run2.done());
        assertEquals(0, run2.reached());
        assertEquals(1L, storage2.count(s0), "already upgraded block never takes a stone");
        assertEquals(0, world2.upgradeCalls);
        assertEquals(0, storage2.takeCalls);
    }

    @Test
    void stopFreezesTheRunAndLeavesFinishedBlocksUpgraded() {
        List<UpgradeSite> sites = new ArrayList<UpgradeSite>();
        for (int i = 0; i < 6; i++) {
            sites.add(site("s" + i));
        }
        storage.put(s0, 6L);
        UpgradePlan plan = plan(sites, ControllerTier.RED_DWARF, 6L, 0L);
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(4, run.done(), "at most four swaps per call");
        assertEquals(2, run.pendingCount());
        assertEquals(2L, storage.count(s0));
        assertEquals(2L, storage.count(s0));

        assertTrue(run.stop());
        assertFalse(run.stop());
        assertEquals(UpgradeRun.Status.STOPPED, run.status());
        int upgrades = world.upgradeCalls;
        int takes = storage.takeCalls;
        advance(run, 10);
        assertEquals(UpgradeRun.Status.STOPPED, run.status());
        assertEquals(upgrades, world.upgradeCalls);
        assertEquals(takes, storage.takeCalls);
        assertEquals(4, run.reached());
        assertEquals(4, run.done());
        assertEquals(2L, storage.count(s0));
    }

    @Test
    void stopWhileWaitingForAnOrderStopsFurtherOrders() {
        UpgradeSite site = site("basic");
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(site), ControllerTier.RED_DWARF, 1L, 0L);
        storage.items.clear();
        crafting.recipe(s0, 5L, new LinkedHashMap<ItemKey, Long>());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(1, crafting.orderCalls);
        assertTrue(run.stop());
        advance(run, 100);
        assertEquals(1, crafting.orderCalls);
        assertEquals(0, world.upgradeCalls);
        assertEquals(UpgradeRun.Status.STOPPED, run.status());
    }

    @Test
    void tenThousandBlocksAreHandledWithBoundedWorkPerCall() {
        List<UpgradeSite> sites = new ArrayList<UpgradeSite>(10000);
        for (int i = 0; i < 10000; i++) {
            sites.add(site("s" + i));
        }
        storage.put(s0, 10000L);
        UpgradePlan plan = plan(sites, ControllerTier.RED_DWARF, 10000L, 0L);
        assertEquals(10000, plan.chosenBlocks());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);

        run.tick();
        assertEquals(UpgradeRun.MAX_SWAPS_PER_TICK, run.done());
        assertEquals(UpgradeRun.MAX_SWAPS_PER_TICK, world.upgradeCalls);
        assertEquals(UpgradeRun.MAX_SWAPS_PER_TICK, storage.takeCalls);
        assertTrue(world.probeCalls <= UpgradeRun.MAX_SITE_CHECKS_PER_TICK);

        int ticks = 1;
        int lastUpgrades = world.upgradeCalls;
        int lastProbes = world.probeCalls;
        int lastTakes = storage.takeCalls;
        while (run.status() == UpgradeRun.Status.RUNNING && ticks < 4000) {
            run.tick();
            ticks++;
            int upgradesNow = world.upgradeCalls;
            int probesNow = world.probeCalls;
            int takesNow = storage.takeCalls;
            assertTrue(
                upgradesNow - lastUpgrades <= UpgradeRun.MAX_SWAPS_PER_TICK,
                "per-call swaps bounded at tick " + ticks);
            assertTrue(
                probesNow - lastProbes <= UpgradeRun.MAX_SITE_CHECKS_PER_TICK,
                "per-call probes bounded at tick " + ticks);
            assertTrue(takesNow - lastTakes <= UpgradeRun.MAX_SWAPS_PER_TICK, "per-call takes bounded");
            lastUpgrades = upgradesNow;
            lastProbes = probesNow;
            lastTakes = takesNow;
        }
        assertEquals(UpgradeRun.Status.DONE, run.status());
        assertEquals(10000, run.done());
        assertEquals(10000, run.reached());
        assertEquals(0L, storage.count(s0));
        assertEquals(10000, world.upgradeCalls);
    }

    @Test
    void tenThousandWaitingBlocksDoNotProbeTheWorldInOneCall() {
        List<UpgradeSite> sites = new ArrayList<UpgradeSite>(10000);
        for (int i = 0; i < 10000; i++) {
            sites.add(site("s" + i));
        }
        UpgradePlan plan = plan(sites, ControllerTier.RED_DWARF, 10000L, 0L);
        storage.items.clear();
        crafting.recipe(s0, 10000L, new LinkedHashMap<ItemKey, Long>());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(0, world.probeCalls);
        assertEquals(0, world.upgradeCalls);
        assertEquals(1, crafting.orderCalls);
        assertTrue(storage.snapshotCalls <= 2);
        assertEquals(UpgradeRun.Status.RUNNING, run.status());
    }

    @Test
    void savedRunContinuesAfterRestartWithoutDoingAnythingTwice() {
        List<UpgradeSite> sites = new ArrayList<UpgradeSite>();
        for (int i = 0; i < 6; i++) {
            sites.add(site("s" + i));
        }
        storage.put(s0, 6L);
        UpgradePlan plan = plan(sites, ControllerTier.RED_DWARF, 6L, 0L);
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(4, run.done());
        assertEquals(2, run.pendingCount());

        NBTTagCompound tag = new NBTTagCompound();
        run.save(tag, codec);
        UpgradeRun loaded = UpgradeRun.load(tag, codec, world, storage, crafting, stones);
        assertNotNull(loaded);
        assertEquals(UpgradeRun.Status.RUNNING, loaded.status());
        assertEquals(4, loaded.done());
        assertEquals(2, loaded.pendingCount());
        assertEquals(2, loaded.remainingNeed(ControllerTier.BASIC));

        loaded.tick();
        assertEquals(UpgradeRun.Status.DONE, loaded.status());
        assertEquals(6, loaded.done());
        assertEquals(6, loaded.reached());
        assertEquals(0L, storage.count(s0));
        assertEquals(6, world.upgradeCalls);
        for (int i = 0; i < 6; i++) {
            assertEquals(
                1,
                world.upgradeCallsBySite.get("s" + i)
                    .intValue(),
                "site " + i + " upgraded exactly once");
        }
        assertNull(loaded.waitingStone());
    }

    @Test
    void savedWaitingRunKeepsWaitCountersAndOrders() {
        UpgradeSite site = site("basic");
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(site), ControllerTier.YELLOW_STAR, 1L, 1L);
        storage.items.clear();
        crafting.recipe(s0, 10L, new LinkedHashMap<ItemKey, Long>())
            .recipe(s1, 10L, new LinkedHashMap<ItemKey, Long>());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        advance(run, 5);
        assertEquals(s0, run.waitingStone());
        int wait = run.waitTicks();
        assertTrue(wait > 0 && wait < UpgradeRun.ORDER_WAIT_CALLS);

        NBTTagCompound tag = new NBTTagCompound();
        run.save(tag, codec);
        UpgradeRun loaded = UpgradeRun.load(tag, codec, world, storage, crafting, stones);
        assertNotNull(loaded);
        assertEquals(UpgradeRun.Status.RUNNING, loaded.status());
        assertEquals(s0, loaded.waitingStone());
        assertEquals(wait, loaded.waitTicks());
        assertEquals(1, loaded.pendingCount());
        assertEquals(1, crafting.orderCalls, "loading does not place an order");

        storage.put(s0, 1L);
        crafting.state(s0, Autocrafting.OrderState.DONE);
        loaded.tick();
        assertEquals(1, loaded.done());
        assertEquals(ControllerTier.RED_DWARF, world.sites.get("basic").tier);
    }

    @Test
    void noPlannerEndsAsNoPlannerWithoutOrdering() {
        UpgradeSite site = site("basic");
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(site), ControllerTier.RED_DWARF, 1L, 0L);
        storage.items.clear();
        crafting.planner = false;
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(UpgradeRun.Status.NOPLANNER, run.status());
        assertEquals("noplanner", run.resultKind());
        assertEquals(s0, run.resultStone());
        assertEquals(0, crafting.orderCalls);
        assertEquals(0, world.upgradeCalls);
        assertEquals(0, storage.takeCalls);
    }

    @Test
    void noRecipeEndsAsNoCraftWithMissingMaterialAndNoOrder() {
        UpgradeSite site = site("basic");
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(site), ControllerTier.RED_DWARF, 1L, 0L);
        storage.items.clear();
        Map<ItemKey, Long> recipe = new LinkedHashMap<ItemKey, Long>();
        recipe.put(material, 2L);
        crafting.recipe(s0, 10L, recipe);
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(UpgradeRun.Status.NOCRAFT, run.status());
        assertEquals("nocraft", run.resultKind());
        assertEquals(0, crafting.orderCalls);
        assertEquals(
            Long.valueOf(2L),
            run.missingItems()
                .get(material));
        assertEquals(0, world.upgradeCalls);
    }

    @Test
    void failedOrdersAreRetriedOnlyTwiceThenStop() {
        UpgradeSite site = site("basic");
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(site), ControllerTier.RED_DWARF, 1L, 0L);
        storage.items.clear();
        crafting.recipe(s0, 10L, new LinkedHashMap<ItemKey, Long>());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(1, crafting.orderCalls);
        crafting.state(s0, Autocrafting.OrderState.FAILED);
        int guard = 0;
        while (run.status() == UpgradeRun.Status.RUNNING && guard < 400) {
            run.tick();
            guard++;
            if (crafting.orderCalls == 2 && crafting.state(s0) == Autocrafting.OrderState.QUEUED) {
                crafting.state(s0, Autocrafting.OrderState.FAILED);
            }
        }
        assertEquals(UpgradeRun.Status.NOCRAFT, run.status());
        assertEquals(2, crafting.orderCalls, "original MAX_ATTEMPTS = 2");
        assertEquals(0, world.upgradeCalls);
        assertEquals(0, storage.takeCalls);
    }

    @Test
    void removedOrUnloadedBlocksAreLeftOutWithoutTakingStones() {
        UpgradeSite missing = site("missing");
        UpgradeSite unloaded = site("unloaded");
        storage.put(s0, 2L);
        UpgradePlan plan = plan(ControllerEngineTestSupport.list(missing, unloaded), ControllerTier.RED_DWARF, 2L, 0L);
        world.setPresence(missing, UpgradeWorld.Presence.MISSING);
        world.setPresence(unloaded, UpgradeWorld.Presence.UNLOADED);
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(UpgradeRun.Status.DONE, run.status());
        assertEquals(0, run.done());
        assertEquals(0, run.reached());
        assertEquals(2L, storage.count(s0));
        assertEquals(0, storage.takeCalls);
        assertEquals(0, world.upgradeCalls);
    }

    @Test
    void partialPlanOnlyUpgradesChosenBlocks() {
        UpgradeSite near = site("near");
        UpgradeSite middle = new UpgradeSite("middle", UpgradeGroup.TRANSFER, ControllerTier.BASIC, 2.0, "test:b");
        UpgradeSite far = new UpgradeSite("far", UpgradeGroup.ITEM_STORAGE, ControllerTier.BASIC, 3.0, "test:c");
        storage.put(s0, 2L);
        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(near, middle, far),
            ControllerTier.RED_DWARF,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);
        world.add(near);
        world.add(middle);
        world.add(far);
        assertEquals(2, plan.chosenBlocks());
        assertEquals(3, plan.totalBlocks());
        UpgradeRun run = UpgradeRun.start(plan, world, storage, crafting, stones);
        run.tick();
        assertEquals(UpgradeRun.Status.DONE, run.status());
        assertEquals(2, run.blocks());
        assertEquals(3, run.of());
        assertEquals(2, run.done());
        assertEquals(2, run.reached());
        assertFalse(world.upgradeCallsBySite.containsKey("far"));
        assertEquals(0L, storage.count(s0));
    }
}
