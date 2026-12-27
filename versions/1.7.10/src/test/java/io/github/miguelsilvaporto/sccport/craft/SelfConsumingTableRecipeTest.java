package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Report 180: table recipes that consume their own output use the seed and net-gain path. */
class SelfConsumingTableRecipeTest {

    @Test
    void tableRecipeSeedAndNetGainWorkInPlannerAvailabilityTreeAndCrafter() {
        Item product = TestItems.item();
        Item base = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        ingredients.add(Ingredient.of(TestItems.stack(product, 1)));
        for (int i = 0; i < 8; i++) {
            ingredients.add(Ingredient.of(TestItems.stack(base, 1)));
        }
        CraftRecipe table = CraftRecipe.of(TestItems.stack(product, 4), ingredients);
        source.add(table);
        assertTrue(table.isSelfConsuming(), "4 out, 1 in is self-consuming");
        assertEquals(3L, table.netGainPerRun());

        Map<ItemKey, Long> live = stock(TestItems.stack(product, 1), TestItems.stack(base, 24));
        Map<ItemKey, Long> planning = stock(TestItems.stack(base, 24));
        Map<ItemKey, Long> seeds = stock(TestItems.stack(product, 1));
        CraftPlan plan = CraftPlanner.plan(
            TestItems.stack(product, 1),
            7,
            planning,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            seeds,
            Collections.<ItemKey>emptySet());
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        CraftStep step = plan.getSteps()
            .get(0);
        assertEquals(3L, step.getTimes(), "ceil(7 / net gain 3) = 3 runs");
        assertEquals(
            24L,
            plan.getItemsTaken()
                .get(ItemKey.of(TestItems.stack(base, 1)))
                .longValue());
        assertFalse(
            plan.getItemsTaken()
                .containsKey(ItemKey.of(TestItems.stack(product, 1))),
            "the seed stays in stock as the returned seed");
        assertEquals(
            9L,
            plan.getItemsLeft()
                .get(ItemKey.of(TestItems.stack(product, 1)))
                .longValue(),
            "3 runs gain 9 net products");

        TestInventory inventory = new TestInventory(6);
        putStock(inventory, TestItems.stack(product, 1), TestItems.stack(base, 24));
        ExecutionResult executed = CraftExecutor.execute(plan, CraftTestUtil.inventories(inventory));
        assertTrue(executed.isSuccess(), executed.getReason());
        assertEquals(10L, CraftTestUtil.count(inventory, TestItems.stack(product, 1)), "one seed plus 9 net products");
        assertEquals(0L, CraftTestUtil.count(inventory, TestItems.stack(base, 1)));

        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                TestItems.stack(product, 1),
                1L,
                live,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                TestItems.stack(product, 1),
                1L,
                stock(TestItems.stack(base, 24)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));

        CrafterJob job = new CrafterJob(1L, "tester", plan);
        CraftPlan deltas = job.toPlan();
        TestInventory crafterInventory = new TestInventory(6);
        putStock(crafterInventory, TestItems.stack(product, 1), TestItems.stack(base, 24));
        ExecutionResult craftResult = CraftExecutor.execute(deltas, CraftTestUtil.inventories(crafterInventory));
        assertTrue(craftResult.isSuccess(), craftResult.getReason());
        assertEquals(10L, CraftTestUtil.count(crafterInventory, TestItems.stack(product, 1)));
        assertEquals(0L, CraftTestUtil.count(crafterInventory, TestItems.stack(base, 1)));
    }

    private static void putStock(TestInventory inventory, ItemStack... stacks) {
        int slot = 0;
        for (ItemStack stack : stacks) {
            inventory.setInventorySlotContents(slot++, stack.copy());
        }
    }
}
