package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.inventories;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Regression coverage for bug reports about the original mod's crafting engine. */
class CraftReportRegressionTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack tagged(ItemStack stack, String key, String value) {
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setString(key, value);
        return stack;
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredientStacks) {
        Ingredient[] ingredients = new Ingredient[ingredientStacks.length];
        for (int i = 0; i < ingredientStacks.length; i++) {
            ingredients[i] = Ingredient.of(ingredientStacks[i]);
        }
        return CraftRecipe.of(output, ingredients);
    }

    private static final class CountingStock extends LinkedHashMap<ItemKey, Long> {

        int entrySetCalls;

        @Override
        public java.util.Set<Map.Entry<ItemKey, Long>> entrySet() {
            entrySetCalls++;
            return super.entrySet();
        }
    }

    /** Tool whose container call mutates the stack it receives, like the AllTheOres hammers in #343. */
    private static final class MutatingToolItem extends Item {

        private final int maxUses;

        MutatingToolItem(int maxUses) {
            this.maxUses = maxUses;
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            stack.setItemDamage(stack.getItemDamage() + 1);
            if (stack.getItemDamage() >= maxUses) {
                return null;
            }
            return stack.copy();
        }
    }

    @Test
    void keptToolIsNotMutatedByRecipeBuildingPlanningOrSourceIndexing() {
        MutatingToolItem tool = new MutatingToolItem(10);
        Item base = TestItems.item();
        Item out = TestItems.item();
        ItemStack template = new ItemStack(tool, 1, 0);

        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), Ingredient.of(template), Ingredient.of(stack(base, 1)));
        assertEquals(0, template.getItemDamage(), "building the recipe must not mutate the template");
        assertEquals(
            0,
            recipe.getIngredients()
                .get(0)
                .getAccepted()
                .get(0)
                .getItemDamage());
        assertTrue(
            recipe.getLeftovers()
                .isEmpty(),
            "a kept tool is not a leftover item");

        // Indexing a vanilla recipe must not mutate the recipe's own ingredient stack either.
        ItemStack sourceTemplate = new ItemStack(tool, 1, 0);
        IRecipe sourceRecipe = new ShapedRecipes(1, 1, new ItemStack[] { sourceTemplate }, stack(out, 1));
        CraftingRecipeSource sourceWithTool = new CraftingRecipeSource(Collections.singletonList(sourceRecipe));
        assertEquals(
            1,
            sourceWithTool.recipesFor(ItemKey.of(stack(out, 1)))
                .size());
        assertEquals(0, sourceTemplate.getItemDamage(), "indexing must not mutate the recipe input stack");

        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 3L, stock(template, stack(base, 3)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(0, template.getItemDamage(), "planning must not mutate the tool template");
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            3L,
            plan.getSteps()
                .get(0)
                .getTimes());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(3L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        assertFalse(
            plan.getSteps()
                .get(0)
                .getItemsUsed()
                .containsKey(ItemKey.of(template)),
            "the tool is kept, not consumed as material");
        assertCount(
            plan.getSteps()
                .get(0)
                .getItemsUsed(),
            stack(base, 1),
            3L);
        ItemStack worn = new ItemStack(tool, 1, 3);
        assertCount(plan.getItemsTaken(), template, 1L);
        assertCount(plan.getItemsLeft(), worn, 1L);

        TestInventory inventory = new TestInventory(4);
        inventory.put(0, template.copy());
        inventory.put(1, stack(base, 3));
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(out, 1), 3L);
        assertCount(after, worn, 1L);
        assertEquals(0L, CraftTestUtil.count(after, template));
        assertEquals(0, template.getItemDamage(), "execution must not mutate the tool template");
    }

    @Test
    void unrelatedStockDoesNotBlowUpLargePlan() {
        Item log = TestItems.item();
        Item planks = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(planks, 4), stack(log, 1)));

        CountingStock bigStock = new CountingStock();
        for (int i = 0; i < 20000; i++) {
            bigStock.put(ItemKey.of(stack(TestItems.item(), 1)), 1L);
        }
        bigStock.put(ItemKey.of(stack(log, 1)), 12500L);

        CraftPlan plan = assertTimeoutPreemptively(
            Duration.ofSeconds(5),
            () -> CraftPlanner.plan(stack(planks, 1), 50000L, bigStock, source));
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(1, bigStock.entrySetCalls, "the planner must read the stock snapshot once, not rescan it");
        assertEquals(
            1,
            plan.getItemsTaken()
                .size(),
            "the plan must contain only what changes, not the stock snapshot");
        assertEquals(
            1,
            plan.getItemsLeft()
                .size());
        assertCount(plan.getItemsTaken(), stack(log, 1), 12500L);
        assertCount(plan.getItemsLeft(), stack(planks, 1), 50000L);

        TestInventory inventory = new TestInventory(1000);
        int slot = 0;
        int remaining = 12500;
        while (remaining > 0) {
            int chunk = Math.min(remaining, 64);
            inventory.put(slot++, stack(log, chunk));
            remaining -= chunk;
        }
        ExecutionResult result = assertTimeoutPreemptively(
            Duration.ofSeconds(5),
            () -> CraftExecutor.execute(plan, inventories(inventory)));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(planks, 1), 50000L);
        assertCount(after, stack(log, 1), 0L);
    }

    @Test
    void executingTheSamePlanTwiceNeverDuplicatesOutput() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 2L, stock(stack(base, 2)), source);
        assertTrue(plan.isPossible());
        TestInventory inventory = new TestInventory(4);
        inventory.put(0, stack(base, 2));

        ExecutionResult first = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(first.isSuccess(), first.getReason());
        Map<ItemKey, Long> afterFirst = contents(inventory);
        assertCount(afterFirst, stack(out, 1), 2L);
        assertCount(afterFirst, stack(base, 1), 0L);

        ExecutionResult second = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(second.isSuccess(), "a finished job must not run a second time");
        assertNotNull(second.getReason());
        assertEquals(afterFirst, contents(inventory), "the second run must not add any item");
    }

    @Test
    void nbtTaggedItemsKeepTheirExactIdentityThroughPlanAndExecution() {
        Item raw = TestItems.item();
        Item part = TestItems.item();
        Item finalItem = TestItems.item();
        ItemStack rawTagged = tagged(stack(raw, 1), "kind", "magnet");
        ItemStack rawOther = tagged(stack(raw, 1), "kind", "other");
        ItemStack rawPlain = stack(raw, 1);
        ItemStack partTagged = tagged(stack(part, 1), "kind", "magnet");
        ItemStack finalTagged = tagged(stack(finalItem, 1), "kind", "magnet");

        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(partTagged, rawTagged))
            .add(recipe(finalTagged, partTagged));

        CraftPlan wrongTag = CraftPlanner.plan(finalTagged, 1L, stock(rawOther, rawPlain), source);
        assertFalse(wrongTag.isPossible());
        assertCount(wrongTag.getMissingItems(), rawTagged, 1L);
        assertEquals(0L, CraftTestUtil.count(wrongTag.getMissingItems(), rawOther));
        assertEquals(0L, CraftTestUtil.count(wrongTag.getMissingItems(), rawPlain));

        CraftPlan plan = CraftPlanner.plan(finalTagged, 1L, stock(rawTagged, rawOther, rawPlain), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertCount(plan.getItemsTaken(), rawTagged, 1L);
        assertEquals(0L, CraftTestUtil.count(plan.getItemsTaken(), rawOther));
        assertEquals(0L, CraftTestUtil.count(plan.getItemsTaken(), rawPlain));
        assertCount(plan.getItemsLeft(), finalTagged, 1L);

        TestInventory inventory = new TestInventory(5);
        inventory.put(0, rawTagged.copy());
        inventory.put(1, rawOther.copy());
        inventory.put(2, rawPlain.copy());
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, finalTagged, 1L);
        assertCount(after, rawOther, 1L);
        assertCount(after, rawPlain, 1L);
        assertCount(after, rawTagged, 0L);
    }

    @Test
    void equivalentMaterialInStockReplacesAMissingRequiredMaterial() {
        Item glass = TestItems.item();
        Item panel = TestItems.item();
        Item frame = TestItems.item();
        Item out = TestItems.item();
        Ingredient glassOrPanel = Ingredient.of(stack(glass, 1), stack(panel, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), glassOrPanel));
        // Neither glass nor panel has a recipe; only the equivalent panel is in stock.
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(panel, 1)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertCount(
            plan.getSteps()
                .get(0)
                .getItemsUsed(),
            stack(panel, 1),
            1L);
        assertCount(plan.getItemsTaken(), stack(panel, 1), 1L);
        assertEquals(0L, CraftTestUtil.count(plan.getItemsTaken(), stack(glass, 1)));
        assertEquals(0L, CraftTestUtil.count(plan.getItemsLeft(), stack(frame, 1)));

        CraftPlan missing = CraftPlanner.plan(stack(out, 1), 1L, stock(), source);
        assertFalse(missing.isPossible());
        assertEquals(
            1,
            missing.getMissingItems()
                .size());
        assertCount(missing.getMissingItems(), stack(glass, 1), 1L);
    }

    @Test
    void equivalentMaterialWhoseRecipeIsPossibleIsChosenOverAMissingOne() {
        Item oreA = TestItems.item();
        Item oreB = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        Ingredient anyOre = Ingredient.of(stack(oreA, 1), stack(oreB, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), anyOre))
            .add(recipe(stack(oreB, 1), stack(base, 1)));

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, 1)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertCount(plan.getItemsTaken(), stack(base, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 1L);
    }

    @Test
    void sharedIntermediateIsCraftedOnceInsteadOfTwice() {
        Item log = TestItems.item();
        Item c = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item t = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe cRecipe = recipe(stack(c, 1), stack(log, 1));
        CraftRecipe aRecipe = recipe(stack(a, 1), stack(c, 1));
        CraftRecipe bRecipe = recipe(stack(b, 1), stack(c, 1));
        CraftRecipe tRecipe = recipe(stack(t, 1), stack(a, 1), stack(b, 1));
        source.add(cRecipe)
            .add(aRecipe)
            .add(bRecipe)
            .add(tRecipe);

        CraftPlan plan = CraftPlanner.plan(stack(t, 1), 1L, stock(stack(log, 2)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        int cSteps = 0;
        long cTimes = 0L;
        for (CraftStep step : plan.getSteps()) {
            if (step.getRecipe() == cRecipe) {
                cSteps++;
                cTimes += step.getTimes();
            }
        }
        assertEquals(1, cSteps, "the shared recipe must be one combined step");
        assertEquals(2L, cTimes);
        assertEquals(
            4,
            plan.getSteps()
                .size());
        assertEquals(
            cRecipe,
            plan.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(
            tRecipe,
            plan.getSteps()
                .get(
                    plan.getSteps()
                        .size() - 1)
                .getRecipe());
        assertCount(plan.getItemsTaken(), stack(log, 1), 2L);
        assertCount(plan.getItemsLeft(), stack(t, 1), 1L);

        TestInventory inventory = new TestInventory(4);
        inventory.put(0, stack(log, 2));
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, stack(t, 1), 1L);
        assertCount(after, stack(log, 1), 0L);
    }

    @Test
    void fluidConsumingRecipeReportsTheMissingEmptyContainerWhenFluidIsAvailable() {
        net.minecraftforge.fluids.Fluid fluid = new net.minecraftforge.fluids.Fluid("test_report_304");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, false);
        Item out = TestItems.item();
        ItemStack filled = container.filled(1000, null);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), filled));
        FluidKey fluidKey = FluidKey.of(TestFluids.stack(fluid, 1000, null));
        MapFluidStore store = new MapFluidStore().set(fluidKey, 1000L);

        CraftPlan missing = CraftPlanner.plan(stack(out, 1), 1L, stock(), source, store, FluidOption.FLUID_ONLY);
        assertFalse(missing.isPossible());
        assertCount(missing.getMissingItems(), container.emptyStack(), 1L);
        assertTrue(
            missing.getMissingFluids()
                .isEmpty(),
            "the fluid is present; what is missing is the empty container");
    }

    @Test
    void preferredMaterialsAreUsedWhenSeveralAlternativesAreAvailable() {
        Item altA = TestItems.item();
        Item altB = TestItems.item();
        Item out = TestItems.item();
        Ingredient alternatives = Ingredient.of(stack(altA, 1), stack(altB, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), alternatives));

        CraftPlan plain = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(altA, 1), stack(altB, 1)), source);
        assertTrue(plain.isPossible());
        assertCount(plain.getItemsTaken(), stack(altA, 1), 1L);

        List<ItemKey> preferred = Arrays.asList(ItemKey.of(stack(altB, 1)));
        CraftPlan chosen = CraftPlanner.plan(
            stack(out, 1),
            1L,
            stock(stack(altA, 1), stack(altB, 1)),
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            preferred);
        assertTrue(chosen.isPossible(), String.valueOf(chosen.getProblem()));
        assertCount(chosen.getItemsTaken(), stack(altB, 1), 1L);
        assertEquals(0L, CraftTestUtil.count(chosen.getItemsTaken(), stack(altA, 1)));
        assertCount(chosen.getItemsLeft(), stack(out, 1), 1L);
    }

    @Test
    void preferredMaterialStillFallsBackWhenItIsNotAvailable() {
        Item altA = TestItems.item();
        Item altB = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        Ingredient alternatives = Ingredient.of(stack(altA, 1), stack(altB, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(stack(out, 1), alternatives))
            .add(recipe(stack(altA, 1), stack(base, 1)));

        List<ItemKey> preferred = Arrays.asList(ItemKey.of(stack(altB, 1)));
        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, stock(stack(base, 1)), source, FluidStore.empty(), FluidOption.AUTO, preferred);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertCount(plan.getItemsTaken(), stack(base, 1), 1L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 1L);
    }
}
