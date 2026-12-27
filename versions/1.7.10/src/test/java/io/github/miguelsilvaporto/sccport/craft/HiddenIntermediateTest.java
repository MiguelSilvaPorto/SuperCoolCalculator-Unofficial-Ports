package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import codechicken.nei.api.ItemInfo;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Items NEI hides on the client stay usable as intermediate products for the server planner. */
class HiddenIntermediateTest {

    private static Ingredient slot(ItemStack... accepted) {
        return Ingredient.of(accepted);
    }

    private static CraftRecipe recipe(ItemStack output, Ingredient... ingredients) {
        return CraftRecipe.of(output, ingredients);
    }

    @Test
    void hiddenIntermediateStaysUsableForAvailabilityAndPlanner() {
        ItemInfo.reset();
        try {
            Item ore = TestItems.item();
            Item ingot = TestItems.item();
            Item plate = TestItems.item();
            TestRecipeSource source = new TestRecipeSource();
            source.add(recipe(new ItemStack(ingot, 1), slot(new ItemStack(ore, 1))));
            source.add(recipe(new ItemStack(plate, 1), slot(new ItemStack(ingot, 1))));
            AvailabilityRecipes graph = AvailabilityRecipes.of(source);
            Map<ItemKey, Long> stock = CraftTestUtil.stock(new ItemStack(ore, 2));
            ItemInfo.hiddenItems.add(new ItemStack(ingot, 1));

            assertEquals(
                AvailabilityChecker.Verdict.YES,
                AvailabilityChecker.canMake(
                    graph,
                    new ItemStack(plate, 1),
                    1L,
                    stock,
                    FluidStore.empty(),
                    FluidOption.AUTO,
                    Collections.<ItemKey, Long>emptyMap(),
                    Collections.<ItemKey>emptySet()));

            CraftPlan plan = CraftPlanner.plan(
                new ItemStack(plate, 1),
                1L,
                stock,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                stock,
                Collections.<ItemKey>emptySet());
            assertTrue(plan.isPossible());
            assertFalse(plan.hasMissing());
            assertEquals(0, ItemInfo.calls.get(), "server planning never asks NEI");
        } finally {
            ItemInfo.reset();
        }
    }
}
