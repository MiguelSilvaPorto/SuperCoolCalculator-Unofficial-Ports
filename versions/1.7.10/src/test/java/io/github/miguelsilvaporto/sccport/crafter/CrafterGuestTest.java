package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The crafting-table steps of an order with machines take the time of the crafter, not none at all. */
class CrafterGuestTest {

    private static int ticksFor(SccTier tier, long crafts, int orders) {
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(tier);
        long[] left = new long[orders];
        java.util.Arrays.fill(left, crafts);
        for (int tick = 1; tick < 10000; tick++) {
            tile.tickJobs(null, FluidStore.empty(), true, 1.0D);
            long open = 0L;
            for (int order = 0; order < orders; order++) {
                left[order] -= tile.craftFor(order, left[order]);
                open += left[order];
            }
            if (open == 0L) {
                return tick - 1;
            }
        }
        return -1;
    }

    @Test
    void everyTierKeepsItsPace() {
        assertEquals(40, ticksFor(SccTier.BASIC, 1L, 1));
        assertEquals(400, ticksFor(SccTier.BASIC, 10L, 1));
        assertEquals(100, ticksFor(SccTier.RED_DWARF, 10L, 1));
        assertEquals(30, ticksFor(SccTier.YELLOW_STAR, 10L, 1));
        assertEquals(10, ticksFor(SccTier.BLUE_GIANT, 10L, 1));
        assertEquals(2, ticksFor(SccTier.NEUTRON_STAR, 10L, 1));
        assertEquals(2, ticksFor(SccTier.SINGULARITY, 100L, 1));
    }

    @Test
    void twoOrdersShareTheCrafterAndNoPowerMeansNoCraft() {
        assertEquals(800, ticksFor(SccTier.BASIC, 10L, 2));
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.SINGULARITY);
        for (int tick = 0; tick < 100; tick++) {
            assertEquals(0L, tile.craftFor(1L, 5L));
            tile.tickJobs(null, FluidStore.empty(), false, 1.0D);
        }
    }

    @Test
    void anOrderThatIsGoneBlocksNothing() {
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        tile.craftFor(1L, 1000L);
        for (int tick = 0; tick < 10; tick++) {
            tile.tickJobs(null, FluidStore.empty(), true, 1.0D);
        }
        assertEquals(false, tile.isActive());
    }

    /** Ticks for one order of ten crafts when so many crafters stand there from the given tick on. */
    private static int shared(int crafters, int from) {
        net.minecraft.item.Item input = CrafterTestSupport.registeredItem();
        net.minecraft.item.Item output = CrafterTestSupport.registeredItem();
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 10);
        java.util.List<TileEntityCalculationCrafter> all = new java.util.ArrayList<TileEntityCalculationCrafter>();
        all.add(new TileEntityCalculationCrafter(SccTier.BASIC));
        assertEquals(
            true,
            all.get(0)
                .startPlanJob(CrafterTestSupport.plan(input, output, 10), "alice"));
        for (int tick = 1; tick < 5000; tick++) {
            while (tick >= from && all.size() < crafters) {
                all.add(new TileEntityCalculationCrafter(SccTier.BASIC));
            }
            for (TileEntityCalculationCrafter tile : all) {
                tile.workWith(all);
                tile.tickJobs(store, FluidStore.empty(), true, 1.0D);
            }
            if (!all.get(0)
                .isBusy()) {
                assertEquals(10L, store.count(output), "exactly what was ordered");
                assertEquals(0L, store.count(input));
                return tick;
            }
        }
        return -1;
    }

    @Test
    void allCraftersOfTheNetworkShareAnOrder() {
        int alone = shared(1, 1);
        int two = shared(2, 1);
        int four = shared(4, 1);
        int late = shared(2, alone / 2);
        assertEquals(true, two <= alone * 6 / 10, alone + " alone, " + two + " with two");
        assertEquals(true, four < two, two + " with two, " + four + " with four");
        assertEquals(true, late < alone && late > two, "one placed later helps: " + late);
    }
}
