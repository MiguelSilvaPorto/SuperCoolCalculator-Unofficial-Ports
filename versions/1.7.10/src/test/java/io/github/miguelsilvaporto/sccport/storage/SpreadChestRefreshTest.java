package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

/**
 * Measures how many bounded refresh turns (one per tick) a spread network needs to notice an
 * outside change, and checks that a small network is seen inside a second.
 */
class SpreadChestRefreshTest {

    @Test
    void readingTheMissingPartOf128ChestsFinishesInsideOneClick() {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        for (int turn = 0; turn < 6; turn++) {
            fixture.view.list();
        }
        SpreadChestFixture.CountingChest.resetCounters();
        long start = System.nanoTime();
        boolean fresh = fixture.view.readMissing();
        long elapsed = System.nanoTime() - start;
        System.out.println(
            "READ128 slots=" + fixture.totalSlots()
                + " reads="
                + SpreadChestFixture.CountingChest.reads
                + " ms="
                + String.format(java.util.Locale.ROOT, "%.3f", Double.valueOf(elapsed / 1_000_000.0D)));
        assertTrue(fresh, "128 chests fit into one click");
    }

    /** A trial while the chests are still being read once counted the same items twice: "half of 15" was all 15. */
    @Test
    void aTrialWhileTheNetworkRefreshesCountsNothingTwice() {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        long stock = 10L * 128;
        boolean refreshing = false;
        for (int turn = 0; turn < 40; turn++) {
            fixture.view.list();
            refreshing |= fixture.view.isRefreshing();
            ItemStack trial = fixture.view.extractFresh(logKey, 5000, true);
            assertEquals(stock, trial.stackSize, "turn " + turn);
        }
        assertTrue(refreshing, "the test must meet a refreshing network");
    }

    @Test
    void outsideChangesIn128512And2000ChestsAreSeenWithinBoundedTicks() {
        int[] chestCounts = { 128, 512, 2000 };
        for (int chests : chestCounts) {
            SpreadChestFixture fixture = chests == 128 ? SpreadChestFixture.logsToPlanks(chests)
                : SpreadChestFixture.logsAndKindsToPlanks(chests, chests);
            ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
            long before = 10L * chests;
            SpreadChestFixture.ExternalChest last = fixture.spots.get(fixture.spots.size() - 1);
            last.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 5));
            long changed = before - 5L;
            int turns = 0;
            long seen = before;
            SpreadChestFixture.CountingChest.resetCounters();
            long start = System.nanoTime();
            while (seen == before && turns < 1000) {
                Long value = fixture.view.list()
                    .get(logKey);
                seen = value == null ? 0L : value.longValue();
                turns++;
            }
            long elapsed = System.nanoTime() - start;
            long reads = SpreadChestFixture.CountingChest.reads;
            long expectedTurns = (fixture.totalSlots() + NetworkView.REFRESH_SLOT_BUDGET - 1)
                / NetworkView.REFRESH_SLOT_BUDGET;
            System.out.println(
                "REFRESH chests=" + chests
                    + " slots="
                    + fixture.totalSlots()
                    + " turns="
                    + turns
                    + " expected="
                    + expectedTurns
                    + " reads="
                    + reads
                    + " ms="
                    + String.format(java.util.Locale.ROOT, "%.3f", Double.valueOf(elapsed / 1_000_000.0D)));
            assertEquals(changed, seen, "the outside change in " + chests + " chests was seen");
            assertTrue(turns >= expectedTurns, "changed the last chest before the pass reached it");
            if (chests == 128) {
                assertTrue(turns <= 20, "128 chests took " + turns + " ticks, over a second");
            } else {
                assertTrue(turns <= 2L * expectedTurns, "bounded turns for " + chests + " chests: " + turns);
            }
        }
    }
}
