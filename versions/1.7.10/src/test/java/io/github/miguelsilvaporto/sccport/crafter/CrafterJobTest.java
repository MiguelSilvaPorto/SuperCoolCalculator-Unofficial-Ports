package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class CrafterJobTest {

    @Test
    void tiersGiveTheOriginalCapacityAndSpeed() {
        int[] capacities = { 1, 2, 4, 8, 16, 64 };
        int[] speeds = { 40, 20, 10, 5, 2, 1 };
        for (SccTier tier : SccTier.values()) {
            TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(tier);
            assertEquals(capacities[tier.ordinal()], tile.capacity(), tier.id());
            assertEquals(speeds[tier.ordinal()], tile.speed(), tier.id());
            assertEquals(tier, tile.tier(), tier.id());
            assertEquals(0L, tile.completed());
            assertFalse(tile.isBusy());
        }
    }

    @Test
    void startJobsRespectCapacityAndNeverMoveItemsUntilTheEnd() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        assertTrue(tile.isBusy());
        assertEquals(1, tile.busySlots());
        assertEquals(0, tile.freeSlots());
        assertFalse(tile.hasFreeSlot());
        assertFalse(tile.startPlanJob(plan, "bob"), "basic has only one job slot");
        assertEquals(4L, store.count(input), "starting a job consumes nothing");
        assertEquals(0L, store.count(output), "starting a job produces nothing yet");
        assertEquals(4L, tile.remaining());
    }

    @Test
    void jobFinishesExactlyOnceWithExactCounts() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
        assertTrue(tile.startPlanJob(plan, "alice"));
        for (int tick = 0; tick < 200 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy());
        assertEquals(1L, tile.completed());
        assertEquals(0L, store.count(input));
        assertEquals(4L, store.count(output));
        assertFalse(tile.tickJobs(store, FluidStore.empty(), true), "idle tiles do nothing");
        assertEquals(4L, store.count(output), "a finished job never runs twice");
    }

    @Test
    void fullOutputRollsBackInputsAndRetriesAfterSpaceReturns() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        store.refused = CrafterTestSupport.key(output);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.YELLOW_STAR);
        assertTrue(tile.startPlanJob(plan, "alice"));
        for (int tick = 0; tick < 200; tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertEquals(4L, store.count(input), "failed output must restore every input");
        assertEquals(0L, store.count(output));
        assertEquals(1, tile.busySlots());
        assertEquals(
            "storagefull",
            tile.views()
                .get(0)
                .status());

        store.refused = null;
        for (int tick = 0; tick < 100 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy());
        assertEquals(0L, store.count(input));
        assertEquals(4L, store.count(output));
        assertEquals(1L, tile.completed());
    }

    @Test
    void missingInputPausesAndResumesWhenStockReturns() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
        assertTrue(tile.startPlanJob(plan, "alice"));
        store.items.clear();
        for (int tick = 0; tick < 80; tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertTrue(tile.isBusy());
        assertEquals(
            "missing",
            tile.views()
                .get(0)
                .status());
        assertEquals(0L, store.count(output));

        store.put(input, 4);
        for (int tick = 0; tick < 100 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy());
        assertEquals(0L, store.count(input));
        assertEquals(4L, store.count(output));
    }

    @Test
    void jobSurvivesSaveAndReloadExactlyOnce() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 6);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 6);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
        assertTrue(tile.startPlanJob(plan, "alice"));
        for (int tick = 0; tick < 3; tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        long remainingBefore = tile.remaining();
        assertTrue(remainingBefore > 0L && remainingBefore < 6L, "job must be partway through: " + remainingBefore);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertEquals("red_dwarf", tag.getString("Tier"));

        // Reload into a tile built through the no-argument constructor, like chunk load.
        TileEntityCalculationCrafter loaded = new TileEntityCalculationCrafter();
        loaded.readFromNBT(tag);
        assertEquals(SccTier.RED_DWARF, loaded.tier());
        assertEquals(tile.capacity(), loaded.capacity());
        assertEquals(1, loaded.busySlots());
        assertEquals(remainingBefore, loaded.remaining());
        assertEquals(6L, store.count(input), "the stored item count is untouched until the end");

        for (int tick = 0; tick < 500 && loaded.isBusy(); tick++) {
            loaded.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(loaded.isBusy());
        assertEquals(0L, store.count(input));
        assertEquals(6L, store.count(output));
        assertEquals(1L, loaded.completed());

        // The old tile object is gone; ticking it must not craft anything a second time.
        tile.tickJobs(store, FluidStore.empty(), true);
        assertEquals(6L, store.count(output));
    }

    @Test
    void brokenBlockWithRunningJobKeepsStorageUntouched() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        for (int tick = 0; tick < 1; tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        // Simulate the block being removed: the tile is discarded and never ticked again.
        tile.cancelJobs();
        assertEquals(4L, store.count(input));
        assertEquals(0L, store.count(output));
        assertFalse(tile.isBusy());
    }

    @Test
    void jobNbtRejectsGarbageAndSerializesFluidUsage() {
        assertNull(CrafterJob.readFromNBT(new NBTTagCompound()));
        assertNull(CrafterJob.readFromNBT(null));
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 2);
        CrafterJob job = new CrafterJob(7L, "alice", plan);
        NBTTagCompound tag = new NBTTagCompound();
        job.writeToNBT(tag);
        CrafterJob loaded = CrafterJob.readFromNBT(tag);
        assertNotNull(loaded);
        assertEquals(7L, loaded.owner());
        assertEquals("alice", loaded.playerName());
        assertEquals(2, loaded.amount());
        assertEquals(job.total(), loaded.total());
        assertEquals(job.remaining(), loaded.remaining());
        assertEquals(plan.getItemsTaken(), loaded.taken());
        assertEquals(plan.getItemsLeft(), loaded.left());
    }

    @Test
    void conversionFromMoreWorkThanOneCraftShowsProgress() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 10);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 10);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        for (int tick = 0; tick < 40; tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        CrafterJobView view = tile.views()
            .get(0);
        assertEquals(10, view.amount());
        assertEquals(10L, view.totalCrafts());
        assertTrue(view.doneCrafts() > 0L && view.doneCrafts() < 10L);
        assertEquals(1, view.step());
        assertEquals(1, view.stepCount());
        assertEquals(1, view.stepIndex() + 1);
    }

    @Test
    void offlineNetworkPausesWithoutConsumingProgressAndResumes() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
        assertTrue(tile.startPlanJob(plan, "alice"));
        assertFalse(tile.tickJobs(store, FluidStore.empty(), false));
        assertEquals(4L, tile.remaining());
        assertEquals(4L, store.count(input));
        assertEquals(0L, store.count(output));
        for (int tick = 0; tick < 200 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy());
        assertEquals(4L, store.count(output));
    }

    @Test
    void singularityHorizonAllowanceIsCappedAt256PerTick() {
        assertEquals(256L, TileEntityCalculationCrafter.horizonCrafts(1000L, 0));
        assertEquals(10L, TileEntityCalculationCrafter.horizonCrafts(10L, 0));
        assertEquals(2L, TileEntityCalculationCrafter.horizonCrafts(10L, 254));
        assertEquals(0L, TileEntityCalculationCrafter.horizonCrafts(10L, 256));
        assertEquals(0L, TileEntityCalculationCrafter.horizonCrafts(0L, 0));
    }

    @Test
    void shouldRefreshReplacesTileOnlyWhenTheBlockChanges() {
        BlockCalculationCrafter basic = new BlockCalculationCrafter(SccTier.BASIC);
        BlockCalculationCrafter red = new BlockCalculationCrafter(SccTier.RED_DWARF);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertFalse(tile.shouldRefresh(basic, basic, 0, 0, null, 0, 0, 0));
        assertTrue(tile.shouldRefresh(basic, red, 0, 0, null, 0, 0, 0));
    }

    @Test
    void multiStepPlanCountsEveryStepCraft() {
        Item raw = CrafterTestSupport.registeredItem();
        final Item middle = CrafterTestSupport.registeredItem();
        final Item output = CrafterTestSupport.registeredItem();
        final ItemKey middleKey = CrafterTestSupport.key(middle);
        final ItemKey outputKey = CrafterTestSupport.key(output);
        final CraftRecipe stepMiddle = CraftRecipe
            .of(CrafterTestSupport.stack(middle, 1), Ingredient.of(CrafterTestSupport.stack(raw, 1)));
        final CraftRecipe stepOutput = CraftRecipe
            .of(CrafterTestSupport.stack(output, 1), Ingredient.of(CrafterTestSupport.stack(middle, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                if (middleKey.equals(key)) {
                    return java.util.Collections.singletonList(stepMiddle);
                }
                if (outputKey.equals(key)) {
                    return java.util.Collections.singletonList(stepOutput);
                }
                return java.util.Collections.<CraftRecipe>emptyList();
            }
        };
        CraftPlan plan = CraftPlanner
            .plan(CrafterTestSupport.stack(output, 1), 2, CrafterTestSupport.stock(raw, 2), source);
        assertTrue(plan.isPossible());
        assertTrue(
            plan.getSteps()
                .size() >= 2);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(raw, 2);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BLUE_GIANT);
        assertTrue(tile.startPlanJob(plan, "alice"));
        long expectedTotal = 0L;
        for (int step = 0; step < plan.getSteps()
            .size(); step++) {
            expectedTotal += plan.getSteps()
                .get(step)
                .getTimes();
        }
        assertEquals(
            expectedTotal,
            tile.views()
                .get(0)
                .totalCrafts());
        for (int tick = 0; tick < 300 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy());
        assertEquals(0L, store.count(raw));
        assertEquals(0L, store.count(middle));
        assertEquals(2L, store.count(output));
    }

    @Test
    void fluidPlanRollsBackOnFullOutputAndConsumesExactlyOnce() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        FluidKey fluid = FluidKey.of(new Fluid("crafter_test_water"), null);
        Map<ItemKey, Long> taken = new java.util.LinkedHashMap<ItemKey, Long>();
        taken.put(CrafterTestSupport.key(input), Long.valueOf(4L));
        Map<ItemKey, Long> left = new java.util.LinkedHashMap<ItemKey, Long>();
        left.put(CrafterTestSupport.key(output), Long.valueOf(4L));
        Map<FluidKey, Long> used = Collections.singletonMap(fluid, Long.valueOf(250L));
        CraftPlan plan = CraftPlan.deltas(CrafterTestSupport.key(output), 4L, taken, left, used);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        store.refused = CrafterTestSupport.key(output);
        CrafterTestSupport.FluidTank tank = new CrafterTestSupport.FluidTank().put(fluid, 250L);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
        assertTrue(tile.startPlanJob(plan, "alice"));
        tile.tickJobs(store, tank, true);
        assertTrue(tile.isBusy(), "output is full, job waits");
        assertEquals(250L, tank.amount(fluid), "fluid must be restored when output refuses the result");
        assertEquals(4L, store.count(input), "items must be restored when output refuses the result");
        assertEquals(0L, store.count(output));
        assertEquals(
            "storagefull",
            tile.views()
                .get(0)
                .status());

        store.refused = null;
        for (int tick = 0; tick < 100 && tile.isBusy(); tick++) {
            tile.tickJobs(store, tank, true);
        }
        assertFalse(tile.isBusy());
        assertEquals(0L, tank.amount(fluid), "fluid is consumed exactly once");
        assertEquals(0L, store.count(input));
        assertEquals(4L, store.count(output));
        assertEquals(4L, store.count(output), "double ticking after completion never doubles output");
    }
}
