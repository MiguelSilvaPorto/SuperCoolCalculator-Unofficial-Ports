package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.inventories;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Regression tests for the choice rule and the missing-material report. */
class CraftPlanChoiceTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredientStacks) {
        Ingredient[] ingredients = new Ingredient[ingredientStacks.length];
        for (int i = 0; i < ingredientStacks.length; i++) {
            ingredients[i] = Ingredient.of(ingredientStacks[i]);
        }
        return CraftRecipe.of(output, ingredients);
    }

    @Test
    void possibleWayUsingLeastMaterialWinsEvenWhenMoreExpensiveIsFirst() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe expensive = recipe(stack(out, 1), stack(base, 1), stack(base, 1));
        CraftRecipe cheap = recipe(stack(out, 1), stack(base, 1));
        source.add(expensive)
            .add(cheap);

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, 5)), source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            cheap,
            plan.getSteps()
                .get(0)
                .getRecipe(),
            "one material unit must win over two");
        assertCount(plan.getItemsTaken(), stack(base, 1), 1L);
    }

    @Test
    void packedAndUnpackedPairReportsBaseItemInBothRecipeOrders() {
        Item base = TestItems.item();
        Item packed = TestItems.item();
        Item out = TestItems.item();
        for (int order = 0; order < 2; order++) {
            TestRecipeSource source = new TestRecipeSource();
            CraftRecipe pack = recipe(
                stack(packed, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1),
                stack(base, 1));
            CraftRecipe unpack = recipe(stack(base, 9), stack(packed, 1));
            if (order == 0) {
                source.add(pack)
                    .add(unpack);
            } else {
                source.add(unpack)
                    .add(pack);
            }
            source.add(recipe(stack(out, 1), stack(base, 1), stack(base, 1), stack(base, 1)));

            CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source);
            assertFalse(plan.isPossible());
            assertEquals(
                1,
                plan.getMissingItems()
                    .size(),
                "order " + order + " missing=" + plan.getMissingItems());
            assertCount(plan.getMissingItems(), stack(base, 1), 3L);
            assertEquals(0L, count(plan.getMissingItems(), stack(packed, 1)));
        }
    }

    @Test
    void severalCompressionLevelsStillReportTheBaseItemInBothRecipeOrders() {
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item c = TestItems.item();
        Item out = TestItems.item();
        for (int order = 0; order < 2; order++) {
            TestRecipeSource source = new TestRecipeSource();
            CraftRecipe packA = recipe(
                stack(b, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1),
                stack(a, 1));
            CraftRecipe packB = recipe(
                stack(c, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1),
                stack(b, 1));
            CraftRecipe unpackB = recipe(stack(b, 9), stack(c, 1));
            CraftRecipe unpackA = recipe(stack(a, 9), stack(b, 1));
            if (order == 0) {
                source.add(packA)
                    .add(packB)
                    .add(unpackB)
                    .add(unpackA);
            } else {
                source.add(unpackA)
                    .add(unpackB)
                    .add(packB)
                    .add(packA);
            }
            source.add(recipe(stack(out, 1), stack(a, 1), stack(a, 1), stack(a, 1)));

            CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source);
            assertFalse(plan.isPossible());
            assertEquals(
                1,
                plan.getMissingItems()
                    .size(),
                "order " + order + " missing=" + plan.getMissingItems());
            assertCount(plan.getMissingItems(), stack(a, 1), 3L);
            assertEquals(0L, count(plan.getMissingItems(), stack(b, 1)));
            assertEquals(0L, count(plan.getMissingItems(), stack(c, 1)));
        }
    }

    @Test
    void missingPlanKeepsStepsTakenAndMadeAndIsNeverExecuted() {
        Item logs = TestItems.item();
        Item planks = TestItems.item();
        Item flint = TestItems.item();
        Item gravel = TestItems.item();
        Item compressed = TestItems.item();
        Item chest = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe planksRecipe = recipe(stack(planks, 4), stack(logs, 1));
        CraftRecipe flintRecipe = recipe(stack(flint, 1), stack(gravel, 1), stack(gravel, 1), stack(gravel, 1));
        CraftRecipe pack = recipe(
            stack(compressed, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1),
            stack(gravel, 1));
        CraftRecipe unpack = recipe(stack(gravel, 9), stack(compressed, 1));
        CraftRecipe chestRecipe = recipe(
            stack(chest, 1),
            stack(logs, 1),
            stack(logs, 1),
            stack(logs, 1),
            stack(logs, 1),
            stack(planks, 1),
            stack(planks, 1),
            stack(planks, 1),
            stack(planks, 1),
            stack(flint, 1));
        source.add(planksRecipe)
            .add(flintRecipe)
            .add(pack)
            .add(unpack)
            .add(chestRecipe);

        CraftPlan plan = CraftPlanner.plan(stack(chest, 1), 1L, stock(stack(logs, 8)), source);
        assertFalse(plan.isPossible());
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertTrue(plan.hasMissing());
        assertCount(plan.getMissingItems(), stack(gravel, 1), 3L);
        assertEquals(
            1,
            plan.getMissingItems()
                .size());
        assertEquals(
            3,
            plan.getSteps()
                .size(),
            "planks, flint and chest steps must be kept");
        assertCount(plan.getItemsTaken(), stack(logs, 1), 5L);
        assertCount(plan.getItemsLeft(), stack(chest, 1), 1L);

        TestInventory inventory = new TestInventory(2);
        inventory.put(0, stack(logs, 8));
        Map<ItemKey, Long> before = contents(inventory);
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        assertEquals(before, contents(inventory), "a missing plan must never start");
    }

    private static long count(Map<ItemKey, Long> map, ItemStack prototype) {
        return CraftTestUtil.count(map, prototype);
    }
}
