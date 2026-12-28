package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;

/** The first reading of a large network is shared and spread over small ticks. */
class NetworkDiscoveryTest {

    @Test
    void firstDiscoveryOf128ChestsReadsSmallTurnsReportsProgressAndFinishes() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        NetworkView view = fixture.view;
        long totalConnectors = fixture.chests.size();
        assertEquals(0L, view.discoveryTotalSlots(), "not started before the first tick");
        SpreadChestFixture.CountingChest.resetCounters();

        view.advanceRefresh(0L);
        assertTrue(view.discoveryTotalSlots() == totalConnectors, "every connector is accounted for");
        assertTrue(view.discoveryDoneSlots() > 0L, "the first turn read something");
        assertTrue(
            view.discoveryDoneSlots() < totalConnectors,
            "a bounded part was read: " + view.discoveryDoneSlots());
        assertTrue(view.isDiscovering(), "the network is not complete after one small turn");
        assertTrue(view.discoveryPercent() >= 0 && view.discoveryPercent() < 100);
        assertTrue(SpreadChestFixture.CountingChest.reads <= 4096L, "a small share of the slots was read");
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        Long partial = view.list()
            .get(logKey);
        assertTrue(partial == null || partial.longValue() < 1280L, "partial stock is not final");

        int ticks = 1;
        while (view.isDiscovering() && ticks < 100) {
            view.advanceRefresh(ticks);
            ticks++;
        }
        assertFalse(view.isDiscovering(), "discovery ended in " + ticks + " ticks");
        assertEquals(100, view.discoveryPercent());
        assertEquals(totalConnectors, view.discoveryDoneSlots());
        assertEquals(
            Long.valueOf(1280L),
            view.list()
                .get(logKey));
        assertTrue(ticks >= 2 && ticks < 30, "finished in bounded ticks: " + ticks);
    }

    @Test
    void anOrderExecutorDoesNotDecideWithHalfOfALargeStock() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(512);
        NetworkView view = fixture.view;
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "only a small share has been read so far");
        final Item log = fixture.log;
        final Item planks = fixture.planks;
        final CraftRecipe recipe = CraftRecipe.of(new ItemStack(planks, 4), Ingredient.of(new ItemStack(log, 1)));
        final ItemKey planksKey = ItemKey.of(new ItemStack(planks, 1));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                return planksKey.equals(key) ? Collections.singletonList(recipe) : Collections.<CraftRecipe>emptyList();
            }
        };
        ItemKey logKey = ItemKey.of(new ItemStack(log, 1));
        Map<ItemKey, Long> full = Collections.singletonMap(logKey, Long.valueOf(5120L));
        CraftPlan plan = CraftPlanner
            .plan(new ItemStack(planks, 1), 64, full, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible());
        SpreadChestFixture.CountingChest.resetCounters();
        ExecutionResult result = CraftExecutor.execute(plan, view, FluidStore.empty());
        assertFalse(result.isSuccess());
        assertTrue(
            result.getReason()
                .contains("network_reading"),
            "must wait for the full reading, not report missing stock: " + result.getReason());
        assertEquals(0L, SpreadChestFixture.CountingChest.writes, "nothing was taken or put");
    }

    @Test
    void firstDiscoveryReadsTheChestsNearestToTheWindowFirst() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        NetworkView view = fixture.view;
        SpreadChestFixture.ExternalChest far = fixture.spots.get(0);
        SpreadChestFixture.ExternalChest near = fixture.spots.get(fixture.spots.size() - 1);
        view.focus(near.x, 0, near.z);
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.ownReads = 0L;
        }
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "only the first share was read");
        assertTrue(near.chest.ownReads > 0L, "the chest beside the window was read first");
        assertEquals(0L, far.chest.ownReads, "the far chest waits for a later turn");
    }

    @Test
    void idleNetworkReadsOnlyItsCheapShareAfterDiscovery() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        NetworkView view = fixture.view;
        int tick = 0;
        view.advanceRefresh(tick);
        while (view.isDiscovering() && tick < 100) {
            tick++;
            view.advanceRefresh(tick);
        }
        assertFalse(view.isDiscovering());
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.ownReads = 0L;
        }
        long maxReads = 0L;
        for (int i = 0; i < 120; i++) {
            SpreadChestFixture.CountingChest.resetCounters();
            tick++;
            view.advanceRefresh(tick);
            view.list();
            maxReads = Math.max(maxReads, SpreadChestFixture.CountingChest.reads);
        }
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            assertTrue(spot.chest.ownReads > 0L, "the idle round reaches every storage");
        }
        assertTrue(maxReads <= NetworkView.IDLE_SLOT_BUDGET, "idle share per tick: " + maxReads);
    }

    @Test
    void aSecondConsumerOfTheSameNetworkAdvancesTheSameReading() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        NetworkView view = fixture.view;
        SpreadChestFixture.CountingChest.resetCounters();
        view.advanceRefresh(0L);
        long afterFirst = SpreadChestFixture.CountingChest.reads;
        view.advanceRefresh(0L);
        assertEquals(afterFirst, SpreadChestFixture.CountingChest.reads, "same tick is one shared turn");
        assertTrue(view.isDiscovering());
        boolean fresh = false;
        int guard = 0;
        while (!fresh && guard++ < 100) {
            fresh = view.readMissing();
        }
        assertTrue(fresh);
        assertFalse(view.isDiscovering());
    }
}
