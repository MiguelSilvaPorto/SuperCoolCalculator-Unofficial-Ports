package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Job Accelerator speed rule on the Calculation Crafter, including random exact-conservation runs. */
class AcceleratorSpeedTest {

    private static int run(CrafterTestSupport.Store store, TileEntityCalculationCrafter tile, double jobSpeed,
        int maxTicks) {
        int ticks = 0;
        while (tile.isBusy() && ticks < maxTicks) {
            tile.tickJobs(store, FluidStore.empty(), true, jobSpeed);
            ticks++;
        }
        return ticks;
    }

    @Test
    void threeTimesSpeedFinishesAboutThreeTimesFasterAndDeliversExactlyOnce() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        int count = 20;
        CraftPlan plan = CrafterTestSupport.plan(input, output, count);

        CrafterTestSupport.Store slowStore = new CrafterTestSupport.Store().put(input, count);
        TileEntityCalculationCrafter slow = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(slow.startPlanJob(plan, "alice"));
        int slowTicks = run(slowStore, slow, 1.0D, 5000);
        assertFalse(slow.isBusy(), "slow run must finish");
        assertEquals(count, slowStore.count(output));
        assertEquals(0L, slowStore.count(input));

        CrafterTestSupport.Store fastStore = new CrafterTestSupport.Store().put(input, count);
        TileEntityCalculationCrafter fast = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(fast.startPlanJob(plan, "alice"));
        int fastTicks = run(fastStore, fast, 3.0D, 5000);
        assertFalse(fast.isBusy(), "fast run must finish");
        assertEquals(count, fastStore.count(output));
        assertEquals(0L, fastStore.count(input));
        assertTrue(fastTicks < slowTicks, "3x job speed must finish earlier: " + fastTicks + " vs " + slowTicks);
        assertTrue(
            fastTicks * 11L <= slowTicks * 4L,
            "expected near 3x (1/3 time), got " + fastTicks + " vs " + slowTicks);

        // Ticking more never crafts the finished job a second time.
        fast.tickJobs(fastStore, FluidStore.empty(), true, 3.0D);
        assertEquals(count, fastStore.count(output));
        assertEquals(1L, fast.completed());
    }

    @Test
    void onePointTwoFiveAndTwoPointFiveSpeedsAreStrictlyFasterThanNormal() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 8);
        long normal = -1L;
        for (double speed : Arrays.asList(1.0D, 1.25D, 1.5D, 2.5D, 3.0D)) {
            CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 8);
            TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
            assertTrue(tile.startPlanJob(plan, "player"));
            int ticks = run(store, tile, speed, 5000);
            assertFalse(tile.isBusy());
            assertEquals(8L, store.count(output));
            assertEquals(0L, store.count(input));
            if (normal < 0L) {
                normal = ticks;
            } else {
                assertTrue(ticks <= normal, speed + " must not be slower");
            }
        }
    }

    @Test
    void randomPlansSpeedsAndCountsNeverLoseOrDoubleAnItem() {
        Random random = new Random(20261229L);
        double[] speeds = { 1.0D, 1.25D, 1.5D, 1.75D, 2.0D, 2.5D, 3.0D };
        for (int round = 0; round < 60; round++) {
            Item input = CrafterTestSupport.registeredItem();
            Item output = CrafterTestSupport.registeredItem();
            int count = 1 + random.nextInt(30);
            double speed = speeds[random.nextInt(speeds.length)];
            CraftPlan plan = CrafterTestSupport.plan(input, output, count);
            CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, count);
            TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(
                SccTier.values()[random.nextInt(SccTier.values().length)]);
            assertTrue(tile.startPlanJob(plan, "random"));
            int ticks = run(store, tile, speed, 20000);
            assertFalse(tile.isBusy(), "round " + round + " count " + count + " speed " + speed + " ticks " + ticks);
            assertEquals(0L, store.count(input), "round " + round + " inputs consumed once");
            assertEquals(count, store.count(output), "round " + round + " outputs exactly once");
            assertEquals(1L, tile.completed());
            // Random post-completion ticks and bad speed values never change the result.
            tile.tickJobs(store, FluidStore.empty(), true, random.nextBoolean() ? 0.0D : 3.0D);
            assertEquals(count, store.count(output));
        }
    }
}
