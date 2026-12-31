package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class CalcSettingsRuntimeTest {

    private ControllerConfig previous;

    @BeforeEach
    void rememberGlobal() {
        previous = ControllerConfig.get();
    }

    @AfterEach
    void restoreGlobal() {
        ControllerConfig.setGlobal(previous == null ? new ControllerConfig() : previous);
    }

    @Test
    void tooltipAndWindowNumbersFollowLiveTierSettings() {
        ControllerConfig config = new ControllerConfig();
        config.setCalcParallelJobs(SccTier.BASIC, 5);
        config.setCalcTicksPerOperation(SccTier.BASIC, 3);
        ControllerConfig.setGlobal(config);

        BlockCalculationCrafter calcBlock = new BlockCalculationCrafter(SccTier.BASIC);
        BlockGreatCrafter greatBlock = new BlockGreatCrafter(SccTier.BASIC, BlockGreatCrafter.BIG_SIZE);
        assertEquals(
            5,
            calcBlock.tier()
                .parallelJobs());
        assertEquals(
            3,
            calcBlock.tier()
                .ticksPerOperation());
        assertEquals(
            5,
            greatBlock.tier()
                .parallelJobs());
        assertEquals(
            3,
            greatBlock.tier()
                .ticksPerOperation());

        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertEquals(5, tile.capacity());
        assertEquals(3, tile.speed());

        TileEntityGreatCrafter great = new TileEntityGreatCrafter(SccTier.BASIC, BlockGreatCrafter.BIG_SIZE);
        assertEquals(5 * 9, great.fullCapacity());
        assertEquals(0, great.capacity(), "an unformed multiblock has no capacity yet");

        config.setCalcParallelJobs(SccTier.BASIC, 2);
        config.setCalcTicksPerOperation(SccTier.BASIC, 11);
        ControllerConfig.setGlobal(config);
        assertEquals(2 * 9, great.fullCapacity());
        assertEquals(2, tile.capacity());
        assertEquals(11, tile.speed());
    }

    @Test
    void runningCrafterPicksUpAChangedSpeedSettingImmediately() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 4);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        assertEquals(4L, tile.remaining());

        tile.tickJobs(store, FluidStore.empty(), true);
        assertEquals(3L, tile.remaining(), "the built-in Basic speed advances one item in the first tick");
        tile.tickJobs(store, FluidStore.empty(), true);
        assertEquals(3L, tile.remaining(), "a second tick is too soon at 40 ticks per operation");

        ControllerConfig config = new ControllerConfig();
        config.setCalcTicksPerOperation(SccTier.BASIC, 1);
        ControllerConfig.setGlobal(config);
        for (int tick = 0; tick < 5 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy(), "the running job uses the new speed without restarting");
        assertEquals(4L, store.count(output));
        assertEquals(0L, store.count(input));
    }

    @Test
    void runningCrafterPicksUpAChangedParallelSettingImmediately() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 8);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 8);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        assertFalse(tile.startPlanJob(plan, "bob"), "basic has one job slot");

        ControllerConfig config = new ControllerConfig();
        config.setCalcParallelJobs(SccTier.BASIC, 2);
        ControllerConfig.setGlobal(config);
        assertEquals(2, tile.capacity());
        assertTrue(tile.hasFreeSlot());
        assertTrue(tile.startPlanJob(plan, "bob"), "the new slot is usable at once");
        assertEquals(2, tile.busySlots());
    }
}
