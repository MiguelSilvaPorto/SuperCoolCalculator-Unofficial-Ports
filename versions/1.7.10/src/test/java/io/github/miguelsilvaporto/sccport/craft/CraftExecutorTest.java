package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertStackEquals;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.inventories;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftExecutorTest {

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

    private static void assertSnapshot(ItemStack[] expected, TestInventory inventory) {
        ItemStack[] actual = inventory.snapshot();
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertStackEquals(expected[i], actual[i]);
        }
    }

    @Test
    void executorTakesInputsAndInsertsOutputsExactlyOnce() {
        Item base = TestItems.item();
        Item out = TestItems.singleItem();
        Item unrelated = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 2), stack(base, 1)));

        TestInventory inventory = new TestInventory(4);
        inventory.put(0, stack(base, 3));
        inventory.put(1, stack(unrelated, 5));
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 2L, stock(stack(base, 3), stack(unrelated, 5)), source);
        assertTrue(plan.isPossible());
        int marksBefore = inventory.markDirtyCalls;
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(base, 1), 2L);
        assertCount(after, stack(out, 1), 2L);
        assertCount(after, stack(unrelated, 1), 5L);
        assertTrue(inventory.markDirtyCalls > marksBefore);
    }

    @Test
    void failsAndChangesNothingWhenStockChangedBetweenPlanAndExecution() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 3L, stock(stack(base, 3)), source);
        assertTrue(plan.isPossible());

        TestInventory inventory = new TestInventory(3);
        inventory.put(0, stack(base, 2));
        ItemStack[] before = inventory.snapshot();
        int marksBefore = inventory.markDirtyCalls;
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        assertNotNull(result.getReason());
        assertTrue(
            result.getReason()
                .contains("missing item"));
        assertSnapshot(before, inventory);
        assertEquals(marksBefore, inventory.markDirtyCalls);
    }

    @Test
    void failsAndChangesNothingWhenOutputDoesNotFit() {
        Item base = TestItems.item();
        Item out = TestItems.singleItem();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, 1)), source);
        assertTrue(plan.isPossible());

        TestInventory inventory = new TestInventory(1);
        inventory.put(0, stack(base, 64));
        ItemStack[] before = inventory.snapshot();
        int marksBefore = inventory.markDirtyCalls;
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        assertTrue(
            result.getReason()
                .contains("no space"));
        assertSnapshot(before, inventory);
        assertEquals(marksBefore, inventory.markDirtyCalls);
    }

    @Test
    void failsAndChangesNothingWhenFluidIsMissing() {
        Fluid fluid = new Fluid("test_executor_fluid");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), container.filled(1000, null)));

        ItemStack filled = container.filled(1000, null);
        ItemStack filler = stack(TestItems.item(), 64);
        TestInventory inventory = new TestInventory(2);
        inventory.put(0, filled);
        inventory.put(1, filler);
        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, stock(filled, filler), source, new MapFluidStore(), FluidOption.FLUID_ONLY);
        // Without fluid in the store the fluid-only plan is impossible.
        assertFalse(plan.isPossible());
        assertTrue(
            plan.getMissingFluids()
                .size() == 1);

        // Same plan with AUTO uses the real container, so make it need fluid via a FLUID_ONLY plan that is
        // possible on a store and then execute without that store.
        MapFluidStore store = new MapFluidStore().set(FluidKey.of(TestFluids.stack(fluid, 1000, null)), 1000L);
        CraftPlan fluidPlan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertTrue(fluidPlan.isPossible());
        ItemStack[] before = inventory.snapshot();
        int marksBefore = inventory.markDirtyCalls;
        Map<FluidKey, Long> fluidBefore = store.snapshot();
        ExecutionResult result = CraftExecutor.execute(fluidPlan, inventories(inventory), new MapFluidStore());
        assertFalse(result.isSuccess());
        assertTrue(
            result.getReason()
                .contains("mB"));
        assertSnapshot(before, inventory);
        assertEquals(marksBefore, inventory.markDirtyCalls);
        assertEquals(fluidBefore, store.snapshot());
    }

    @Test
    void failureAfterItemAndFluidChecksChangesNeitherItemsNorFluid() {
        Item base = TestItems.item();
        Item out = TestItems.singleItem();
        Fluid fluid = new Fluid("test_rollback_fluid");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), Ingredient.of(stack(base, 1)), Ingredient.of(filled)));

        MapFluidStore store = new MapFluidStore().set(FluidKey.of(TestFluids.stack(fluid, 1000, null)), 1000L);
        // Target uses base (stock) and fluid from the fluid container (FLUID_ONLY plan).
        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, stock(stack(base, 1)), source, store, FluidOption.FLUID_ONLY);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));

        TestInventory inventory = new TestInventory(1);
        inventory.put(0, stack(base, 64));
        ItemStack[] before = inventory.snapshot();
        Map<FluidKey, Long> fluidBefore = store.snapshot();
        int marksBefore = inventory.markDirtyCalls;
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory), store);
        assertFalse(result.isSuccess());
        assertTrue(
            result.getReason()
                .contains("no space"));
        assertSnapshot(before, inventory);
        assertEquals(marksBefore, inventory.markDirtyCalls);
        assertEquals(fluidBefore, store.snapshot());
    }

    @Test
    void executesFluidPlanTogetherWithItemsAndReturnsNoBucket() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        Fluid fluid = new Fluid("test_bucket_fluid");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), Ingredient.of(filled), Ingredient.of(stack(base, 1))));

        FluidKey fluidKey = FluidKey.of(TestFluids.stack(fluid, 1000, null));
        MapFluidStore store = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, stock(stack(base, 1)), source, store, FluidOption.FLUID_ONLY);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));

        TestInventory inventory = new TestInventory(3);
        inventory.put(0, stack(base, 1));
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory), store);
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(base, 1), 0L);
        assertCount(after, stack(out, 1), 1L);
        assertEquals(0L, count(after, filled));
        assertEquals(0L, count(after, container.emptyStack()));
        assertEquals(0L, store.getAmount(fluidKey));
    }

    @Test
    void defaultExecutorWithoutFluidsRejectsAFluidPlanAndChangesNothing() {
        Fluid fluid = new Fluid("test_default_store_fluid");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), Ingredient.of(filled)));
        FluidKey fluidKey = FluidKey.of(TestFluids.stack(fluid, 1000, null));
        MapFluidStore store = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertTrue(plan.isPossible());
        TestInventory inventory = new TestInventory(2);
        inventory.put(0, stack(TestItems.item(), 3));
        ItemStack[] before = inventory.snapshot();
        Map<FluidKey, Long> fluidBefore = store.snapshot();
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        assertTrue(
            result.getReason()
                .contains("mB"));
        assertSnapshot(before, inventory);
        assertEquals(fluidBefore, store.snapshot());
    }

    @Test
    void rejectsImpossiblePlanWithoutTouchingAnything() {
        Item item = TestItems.item();
        TestInventory inventory = new TestInventory(1);
        inventory.put(0, stack(item, 1));
        ItemStack[] before = inventory.snapshot();
        CraftPlan plan = CraftPlanner.plan(stack(item, 1), 2L, stock(), new TestRecipeSource());
        assertFalse(plan.isPossible());
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        assertSnapshot(before, inventory);
    }

    private static long count(Map<ItemKey, Long> counts, ItemStack prototype) {
        Long value = counts.get(ItemKey.of(prototype));
        return value == null ? 0L : value.longValue();
    }
}
