package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.count;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.inventories;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftFluidTest {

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

    private static FluidKey key(Fluid fluid, NBTTagCompound tag, int amount) {
        return FluidKey.of(TestFluids.stack(fluid, amount, tag));
    }

    @Test
    void bucketRecipeWorksWithOnlyFluidInStoreAndReturnsNoBucket() {
        Fluid fluid = new Fluid("test_fluid_bucket_only");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe recipe = recipe(stack(out, 1), filled);
        source.add(recipe);

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore store = new MapFluidStore().set(fluidKey, 1000L);
        for (FluidOption option : new FluidOption[] { FluidOption.AUTO, FluidOption.FLUID_ONLY }) {
            CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, option);
            assertTrue(plan.isPossible(), option + ": " + plan.getProblem());
            assertEquals(
                1,
                plan.getSteps()
                    .size());
            assertTrue(
                plan.getSteps()
                    .get(0)
                    .getItemsUsed()
                    .isEmpty());
            assertEquals(
                Long.valueOf(1000L),
                plan.getSteps()
                    .get(0)
                    .getFluidUsed()
                    .get(fluidKey));
            assertEquals(
                1000L,
                plan.getFluidUsed()
                    .get(fluidKey)
                    .longValue());
            assertTrue(
                plan.getItemsTaken()
                    .isEmpty());
            assertCount(plan.getItemsLeft(), stack(out, 1), 1L);
            assertEquals(0L, count(plan.getItemsLeft(), container.emptyStack()));
            assertTrue(
                plan.getLeftovers()
                    .isEmpty());
        }

        // Consumption must remove the fluid and leave neither filled nor empty containers.
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, FluidOption.AUTO);
        TestInventory inventory = new TestInventory(4);
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory), store);
        assertTrue(result.isSuccess(), result.getReason());
        assertCount(contents(inventory), stack(out, 1), 1L);
        assertEquals(0L, count(contents(inventory), filled));
        assertEquals(0L, count(contents(inventory), container.emptyStack()));
        assertEquals(0L, store.getAmount(fluidKey));
    }

    @Test
    void fluidForThreeOfFiveCraftsPlusRealBuckets() {
        Fluid fluid = new Fluid("test_fluid_mix");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        ItemStack empty = container.emptyStack();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore store = new MapFluidStore().set(fluidKey, 3000L);
        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 5L, stock(filled, empty, filled), source, store, FluidOption.AUTO);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            Long.valueOf(3000L),
            plan.getFluidUsed()
                .get(fluidKey));
        assertEquals(
            Long.valueOf(3000L),
            plan.getSteps()
                .get(0)
                .getFluidUsed()
                .get(fluidKey));
        assertCount(plan.getItemsTaken(), filled, 2L);
        assertEquals(0L, count(plan.getItemsTaken(), empty));
        assertCount(plan.getItemsLeft(), stack(out, 1), 5L);
        assertCount(plan.getItemsLeft(), empty, 2L);
        assertTrue(
            plan.getSteps()
                .get(0)
                .getItemsUsed()
                .containsKey(ItemKey.of(filled)));

        TestInventory inventory = new TestInventory(6);
        inventory.put(0, filled.copy());
        inventory.put(1, filled.copy());
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory), store);
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(out, 1), 5L);
        assertCount(after, empty, 2L);
        assertEquals(0L, count(after, filled));
        assertEquals(0L, store.getAmount(fluidKey));
    }

    @Test
    void notEnoughFluidReportsExactMissingMb() {
        Fluid fluid = new Fluid("test_fluid_short");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore store = new MapFluidStore().set(fluidKey, 2000L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 5L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(3000L),
            plan.getMissingFluids()
                .get(fluidKey));
        assertTrue(
            plan.getMissingItems()
                .isEmpty());
        assertEquals(
            1,
            plan.getSteps()
                .size(),
            "the partial fluid step is kept");
        assertEquals(
            Long.valueOf(2000L),
            plan.getFluidUsed()
                .get(fluidKey),
            "the fluid that could be planned is kept");
        assertEquals(
            Long.valueOf(3000L),
            plan.getMissingFluids()
                .get(fluidKey));
        assertEquals(2000L, store.getAmount(fluidKey));
    }

    @Test
    void notEnoughOfBothKeepsExactMissingFluidAndContainers() {
        Fluid fluid = new Fluid("test_fluid_both_short");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, false);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore store = new MapFluidStore().set(fluidKey, 1000L);
        // Container is consumed by this recipe: fluid alone does not replace it without an empty container.
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 2L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertFalse(plan.isPossible());
        assertCount(plan.getMissingItems(), container.emptyStack(), 2L);
        assertEquals(
            Long.valueOf(1000L),
            plan.getMissingFluids()
                .get(fluidKey));
        assertEquals(
            1,
            plan.getSteps()
                .size(),
            "the partial fluid plan keeps its step");
        assertEquals(
            Long.valueOf(1000L),
            plan.getFluidUsed()
                .get(fluidKey),
            "the fluid that could be planned is kept");
    }

    @Test
    void recipeUsingUpContainerDoesNotAcceptPlainFluidWithoutEmptyContainer() {
        Fluid fluid = new Fluid("test_fluid_consumed");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, false);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore store = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan noEmpty = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertFalse(noEmpty.isPossible());
        assertTrue(
            noEmpty.getMissingFluids()
                .isEmpty());
        assertCount(noEmpty.getMissingItems(), container.emptyStack(), 1L);

        // With an empty container from storage and fluid from the store it works and consumes both.
        CraftPlan withEmpty = CraftPlanner
            .plan(stack(out, 1), 1L, stock(container.emptyStack()), source, store, FluidOption.FLUID_ONLY);
        assertTrue(withEmpty.isPossible(), String.valueOf(withEmpty.getProblem()));
        assertCount(withEmpty.getItemsTaken(), container.emptyStack(), 1L);
        assertEquals(
            Long.valueOf(1000L),
            withEmpty.getFluidUsed()
                .get(fluidKey));
        assertTrue(
            withEmpty.getSteps()
                .get(0)
                .getItemsUsed()
                .containsKey(ItemKey.of(container.emptyStack())));
        assertEquals(
            Long.valueOf(1000L),
            withEmpty.getSteps()
                .get(0)
                .getFluidUsed()
                .get(fluidKey));
        assertCount(withEmpty.getItemsLeft(), stack(out, 1), 1L);
        assertEquals(0L, count(withEmpty.getItemsLeft(), container.emptyStack()));

        TestInventory inventory = new TestInventory(3);
        inventory.put(0, container.emptyStack());
        ExecutionResult result = CraftExecutor.execute(withEmpty, inventories(inventory), store);
        assertTrue(result.isSuccess(), result.getReason());
        assertCount(contents(inventory), stack(out, 1), 1L);
        assertEquals(0L, count(contents(inventory), container.emptyStack()));
        assertEquals(0L, store.getAmount(fluidKey));

        // AUTO falls back to a real filled container when no empty container is available.
        MapFluidStore store2 = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan auto = CraftPlanner.plan(stack(out, 1), 1L, stock(filled), source, store2, FluidOption.AUTO);
        assertTrue(auto.isPossible(), String.valueOf(auto.getProblem()));
        assertCount(auto.getItemsTaken(), filled, 1L);
        assertFalse(
            auto.getFluidUsed()
                .containsKey(fluidKey));
        assertEquals(1000L, store2.getAmount(fluidKey));
    }

    @Test
    void consumptiveContainerAutoMixesFluidWithEmptyContainersAndRealContainers() {
        Fluid fluid = new Fluid("test_fluid_consumptive_mix");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, false);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore store = new MapFluidStore().set(fluidKey, 2000L);
        CraftPlan plan = CraftPlanner.plan(
            stack(out, 1),
            5L,
            stock(container.emptyStack(), filled, filled, filled, filled),
            source,
            store,
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            Long.valueOf(1000L),
            plan.getFluidUsed()
                .get(fluidKey));
        assertCount(plan.getItemsTaken(), container.emptyStack(), 1L);
        assertCount(plan.getItemsTaken(), filled, 4L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 5L);
        assertEquals(0L, count(plan.getItemsLeft(), container.emptyStack()));
        assertEquals(0L, count(plan.getItemsLeft(), filled));
    }

    @Test
    void threeFluidOptionsBehaveAsDocumented() {
        Fluid fluid = new Fluid("test_fluid_options");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        ItemStack empty = container.emptyStack();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));

        FluidKey fluidKey = key(fluid, null, 1000);
        MapFluidStore storeAuto = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan auto = CraftPlanner.plan(stack(out, 1), 1L, stock(filled), source, storeAuto, FluidOption.AUTO);
        assertTrue(auto.isPossible());
        assertEquals(
            1000L,
            auto.getFluidUsed()
                .get(fluidKey)
                .longValue());
        assertTrue(
            auto.getItemsTaken()
                .isEmpty());
        assertCount(auto.getItemsLeft(), stack(out, 1), 1L);
        assertEquals(0L, count(auto.getItemsLeft(), empty));

        MapFluidStore storeFluidOnly = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan fluidOnly = CraftPlanner
            .plan(stack(out, 1), 1L, stock(filled), source, storeFluidOnly, FluidOption.FLUID_ONLY);
        assertTrue(fluidOnly.isPossible());
        assertEquals(
            1000L,
            fluidOnly.getFluidUsed()
                .get(fluidKey)
                .longValue());
        assertTrue(
            fluidOnly.getItemsTaken()
                .isEmpty());

        MapFluidStore storeContainerOnly = new MapFluidStore().set(fluidKey, 1000L);
        CraftPlan containerOnly = CraftPlanner
            .plan(stack(out, 1), 1L, stock(filled), source, storeContainerOnly, FluidOption.CONTAINER_ONLY);
        assertTrue(containerOnly.isPossible());
        assertTrue(
            containerOnly.getFluidUsed()
                .isEmpty());
        assertCount(containerOnly.getItemsTaken(), filled, 1L);
        assertCount(containerOnly.getItemsLeft(), empty, 1L);
        assertEquals(1000L, storeContainerOnly.getAmount(fluidKey));

        CraftPlan fluidOnlyNoStore = CraftPlanner
            .plan(stack(out, 1), 1L, stock(filled), source, new MapFluidStore(), FluidOption.FLUID_ONLY);
        assertFalse(fluidOnlyNoStore.isPossible());
        assertEquals(
            Long.valueOf(1000L),
            fluidOnlyNoStore.getMissingFluids()
                .get(fluidKey));

        CraftPlan containerOnlyNoStock = CraftPlanner.plan(
            stack(out, 1),
            1L,
            stock(),
            source,
            new MapFluidStore().set(fluidKey, 1000L),
            FluidOption.CONTAINER_ONLY);
        assertFalse(containerOnlyNoStock.isPossible());
        assertTrue(
            containerOnlyNoStock.getMissingFluids()
                .isEmpty());
    }

    @Test
    void twoFluidsThatDifferOnlyInNbtAreDistinct() {
        Fluid fluid = new Fluid("test_fluid_nbt");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        NBTTagCompound tagA = new NBTTagCompound();
        tagA.setString("kind", "A");
        NBTTagCompound tagB = new NBTTagCompound();
        tagB.setString("kind", "B");
        FluidKey keyA = key(fluid, tagA, 1000);
        FluidKey keyB = key(fluid, tagB, 1000);
        assertEquals(fluid, keyA.getFluid());
        assertEquals(fluid, keyB.getFluid());
        assertNotEquals(keyA, keyB);
        assertNotEquals(keyA.hashCode(), keyB.hashCode());

        ItemStack filledB = container.filled(1000, tagB);
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filledB));

        MapFluidStore store = new MapFluidStore().set(keyA, 1000L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(1000L),
            plan.getMissingFluids()
                .get(keyB));
        assertFalse(
            plan.getMissingFluids()
                .containsKey(keyA));
        assertEquals(1000L, store.getAmount(keyA));

        MapFluidStore both = new MapFluidStore().set(keyA, 1000L)
            .set(keyB, 1000L);
        CraftPlan ok = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, both, FluidOption.FLUID_ONLY);
        assertTrue(ok.isPossible());
        assertEquals(
            1000L,
            ok.getFluidUsed()
                .get(keyB)
                .longValue());
        assertEquals(
            1,
            ok.getFluidUsed()
                .size());
        TestInventory inventory = new TestInventory(2);
        assertTrue(
            CraftExecutor.execute(ok, inventories(inventory), both)
                .isSuccess());
        assertEquals(1000L, both.getAmount(keyA));
        assertEquals(0L, both.getAmount(keyB));
        assertCount(contents(inventory), stack(out, 1), 1L);
    }
}
