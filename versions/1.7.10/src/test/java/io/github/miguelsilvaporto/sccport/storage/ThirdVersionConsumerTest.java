package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.gear.GearNetworkDrops;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderHost;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;

/** Third-version-only consumers wait for the first reading instead of acting on half stock. */
class ThirdVersionConsumerTest {

    @BeforeEach
    @AfterEach
    void reset() {
        SpreadChestFixture.CountingChest.resetCounters();
    }

    private static int countInChests(SpreadChestFixture fixture, Item item) {
        int total = 0;
        for (SpreadChestFixture.CountingChest chest : fixture.chests) {
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                ItemStack stack = chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == item) {
                    total += stack.stackSize;
                }
            }
        }
        return total;
    }

    private static RecipeSource logToPlanks(final Item log, final Item planks) {
        final CraftRecipe recipe = CraftRecipe.of(new ItemStack(planks, 4), Ingredient.of(new ItemStack(log, 1)));
        final ItemKey planksKey = ItemKey.of(new ItemStack(planks, 1));
        return new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                return planksKey.equals(key) ? Collections.singletonList(recipe) : Collections.<CraftRecipe>emptyList();
            }
        };
    }

    @Test
    void aProcessingOrderWaitsForTheFirstReadingBeforeTakingItsItems() {
        final SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        final NetworkView view = fixture.view;
        final ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        CraftPlan plan = CraftPlanner.plan(
            new ItemStack(fixture.planks, 1),
            2304,
            Collections.singletonMap(logKey, Long.valueOf(1280L)),
            logToPlanks(fixture.log, fixture.planks),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "plan failed: " + plan.getProblem());
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "the first turn only read a share of the 128 chests");
        ProcessingOrderHost host = new ProcessingOrderHost() {

            @Override
            public int anchorX() {
                return 0;
            }

            @Override
            public int anchorY() {
                return 0;
            }

            @Override
            public int anchorZ() {
                return 0;
            }

            @Override
            public ItemStore storage() {
                return view;
            }

            @Override
            public List<MachineSlot> machines() {
                return Collections.emptyList();
            }

            @Override
            public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
                long target, long runsDone, long runsPlanned) {}

            @Override
            public void clearProgress(int x, int y, int z) {}
        };
        ProcessingOrderJob job = ProcessingOrderJob.create(1L, 0, 0, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host), "the order must wait for the whole reading, then take its 576 logs");
        assertFalse(view.isDiscovering(), "the bounded wait finished the whole 128-chest reading");
        assertEquals(1280 - 576, countInChests(fixture, fixture.log));
        assertEquals(
            576L,
            job.stock()
                .count(logKey));
    }

    @Test
    void gearNetworkDropsWaitForTheFirstReadingBeforePuttingIntoTheNetwork() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(512);
        NetworkView view = fixture.view;
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "the 512-chest network still needs more turns");
        Item kind = fixture.kinds.get(0);
        int before = countInChests(fixture, kind);
        List<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(new ItemStack(kind, 4));
        int moved = GearNetworkDrops.insertInto(view, drops);
        assertEquals(0, moved, "nothing may go into a half-read network");
        assertEquals(1, drops.size(), "the drop stays for the player");
        assertEquals(4, drops.get(0).stackSize);
        assertEquals(before, countInChests(fixture, kind));
    }
}
