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
}
