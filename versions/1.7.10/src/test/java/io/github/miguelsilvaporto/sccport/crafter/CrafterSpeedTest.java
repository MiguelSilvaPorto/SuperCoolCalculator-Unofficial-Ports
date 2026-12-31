package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * The exact tick count of the reported 20-chest order (40 plank crafts + 20 chest crafts) on
 * one Basic Calculation Crafter. The original CalculationCrafterBlockEntity starts at pace 1.0
 * and adds jobSpeed/speed per server tick; in Java double arithmetic the 60 crafts finish on
 * tick 2360 (the 40th increment rounds just up to 1.0, the same as in the original).
 */
class CrafterSpeedTest {

    @Test
    void twentyChestsOnOneBasicCrafterTakeTheOriginal2360Ticks() {
        Item log = CrafterTestSupport.registeredItem();
        Item planks = CrafterTestSupport.registeredItem();
        Item chest = CrafterTestSupport.registeredItem();

        final CraftRecipe plankRecipe = CraftRecipe.of(
            CrafterTestSupport.stack(planks, 4),
            Ingredient.of(CrafterTestSupport.stack(log, 1)));
        List<Ingredient> chestInputs = new ArrayList<Ingredient>();
        for (int i = 0; i < 8; i++) {
            chestInputs.add(Ingredient.of(CrafterTestSupport.stack(planks, 1)));
        }
        final CraftRecipe chestRecipe = CraftRecipe.of(CrafterTestSupport.stack(chest, 1), chestInputs);
        final ItemKey plankKey = CrafterTestSupport.key(planks);
        final ItemKey chestKey = CrafterTestSupport.key(chest);
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                if (plankKey.equals(key)) {
                    return Collections.singletonList(plankRecipe);
                }
                if (chestKey.equals(key)) {
                    return Collections.singletonList(chestRecipe);
                }
                return Collections.emptyList();
            }
        };
        CraftPlan plan = CraftPlanner.plan(
            CrafterTestSupport.stack(chest, 1),
            20,
            CrafterTestSupport.stock(log, 40),
            source);
        assertTrue(plan.isPossible(), "chest plan possible: " + plan.getProblem());
        assertEquals(2, plan.getSteps()
            .size());
        long crafts = 0L;
        for (int i = 0; i < plan.getSteps()
            .size(); i++) {
            crafts += plan.getSteps()
                .get(i)
                .getTimes();
        }
        assertEquals(60L, crafts, "40 plank crafts + 20 chest crafts");

        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(log, 40);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        int ticks = 0;
        while (tile.isBusy() && ticks < 5000) {
            tile.tickJobs(store, FluidStore.empty(), true);
            ticks++;
        }
        assertFalse(tile.isBusy(), "job finishes");
        assertEquals(0L, store.count(log));
        assertEquals(20L, store.count(chest));
        assertEquals(2360, ticks, "60 crafts at 40 ticks per craft in Java double pace arithmetic");
    }

    @Test
    void failedCraftRetriesOnTheNextTickLikeTheOriginal() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 1);
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 1);
        store.refused = CrafterTestSupport.key(output);
        TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(tile.startPlanJob(plan, "alice"));
        for (int tick = 0; tick < 2; tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertEquals(
            "storagefull",
            tile.views()
                .get(0)
                .status());
        store.refused = null;
        for (int tick = 0; tick < 2 && tile.isBusy(); tick++) {
            tile.tickJobs(store, FluidStore.empty(), true);
        }
        assertFalse(tile.isBusy(), "the original retries a failed output on the next tick, without a 20 tick wait");
        assertEquals(1L, store.count(output));
    }
}
