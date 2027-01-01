package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.processing.RecipeIngredient;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class AvailabilityCheckerTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static Ingredient slot(ItemStack... accepted) {
        return Ingredient.of(accepted);
    }

    private static CraftRecipe recipe(ItemStack output, Ingredient... ingredients) {
        return CraftRecipe.of(output, ingredients);
    }

    private static boolean plannerSaysAvailable(ItemStack target, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
        CraftPlan plan = CraftPlanner
            .plan(target, 1L, stock, source, fluids, option, Collections.<ItemKey>emptyList(), seedStock, machineTools);
        return plan.isPossible() && !plan.hasMissing();
    }

    private static Map<ItemKey, Long> without(Map<ItemKey, Long> stock, ItemKey key) {
        Map<ItemKey, Long> rest = new java.util.LinkedHashMap<ItemKey, Long>(stock);
        rest.remove(key);
        return rest;
    }

    private static boolean solverSaysAvailable(AvailabilityRecipes graph, ItemStack target, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
        AvailabilityChecker.Verdict verdict = AvailabilityChecker
            .canMake(graph, target, 1L, stock, fluids, option, seedStock, machineTools);
        assertTrue(verdict != AvailabilityChecker.Verdict.LIMIT, "test scenario hit a search limit");
        return verdict == AvailabilityChecker.Verdict.YES;
    }

    private static void assertAgreesWithPlanner(TestRecipeSource source, Map<ItemKey, Long> stock, FluidStore fluids,
        FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        Set<ItemKey> expected = new LinkedHashSet<ItemKey>();
        for (ItemKey key : source.outputKeys()) {
            ItemStack target = key.toStack(1);
            boolean planner = plannerSaysAvailable(target, stock, source, fluids, option, seedStock, machineTools);
            boolean solver = solverSaysAvailable(graph, target, stock, fluids, option, seedStock, machineTools);
            assertEquals(planner, solver, "canMake disagrees for " + key);
            // The list asks for one more of an item, as an order does: what is there already is no answer.
            if (plannerSaysAvailable(target, without(stock, key), source, fluids, option, seedStock, machineTools)) {
                expected.add(key);
            }
        }
        AvailabilityChecker.Result result = AvailabilityChecker
            .compute(graph, stock, fluids, option, seedStock, machineTools, source.outputKeys(), Long.MAX_VALUE, null);
        assertEquals(expected, result.getAvailable(), "compute set disagrees with the planner");
    }

    @Test
    void amountsAreEnforcedAgainstStock() {
        Item ingot = TestItems.item();
        Item block = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(block, 1), slot(stack(ingot, 1)), slot(stack(ingot, 1)), slot(stack(ingot, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(block, 1),
                1L,
                CraftTestUtil.stock(stack(ingot, 2)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(block, 1),
                1L,
                CraftTestUtil.stock(stack(ingot, 3)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
    }

    @Test
    void oreAlternativesAndDamageNbtFollowTheIngredientMatcher() {
        Item oreA = TestItems.item();
        Item oreB = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), slot(stack(oreA, 1, 0), stack(oreB, 1, 2))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(out, 1),
                1L,
                CraftTestUtil.stock(stack(oreB, 1, 2)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(out, 1),
                1L,
                CraftTestUtil.stock(stack(oreB, 1, 0)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        // A template without NBT matches any NBT on the same item and damage, as the planner does.
        ItemStack taggedOre = stack(oreA, 1, 0);
        taggedOre.stackTagCompound = new NBTTagCompound();
        taggedOre.stackTagCompound.setString("k", "v");
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(out, 1),
                1L,
                CraftTestUtil.stock(taggedOre),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));

        Item taggedIn = TestItems.item();
        ItemStack needSpecific = stack(taggedIn, 1, 0);
        needSpecific.stackTagCompound = new NBTTagCompound();
        needSpecific.stackTagCompound.setString("kind", "special");
        ItemStack wrongTag = stack(taggedIn, 1, 0);
        wrongTag.stackTagCompound = new NBTTagCompound();
        wrongTag.stackTagCompound.setString("kind", "other");
        TestRecipeSource taggedSource = new TestRecipeSource();
        taggedSource.add(recipe(stack(out, 1), slot(needSpecific)));
        AvailabilityRecipes taggedGraph = AvailabilityRecipes.of(taggedSource);
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                taggedGraph,
                stack(out, 1),
                1L,
                CraftTestUtil.stock(needSpecific),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                taggedGraph,
                stack(out, 1),
                1L,
                CraftTestUtil.stock(wrongTag),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
    }

    @Test
    void cyclesEndAndDoNotCreateItemsFromNothing() {
        Item ingot = TestItems.item();
        Item block = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source
            .add(
                recipe(
                    stack(block, 1),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1)),
                    slot(stack(ingot, 1))))
            .add(recipe(stack(ingot, 9), slot(stack(block, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(block, 1),
                1L,
                CraftTestUtil.stock(),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(ingot, 1),
                1L,
                CraftTestUtil.stock(),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(block, 1),
                1L,
                CraftTestUtil.stock(stack(ingot, 9)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(ingot, 1),
                1L,
                CraftTestUtil.stock(stack(block, 1)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));

        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            graph,
            CraftTestUtil.stock(),
            FluidStore.empty(),
            FluidOption.AUTO,
            CraftTestUtil.stock(),
            Collections.<ItemKey>emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertTrue(
            result.getAvailable()
                .isEmpty());
    }

    @Test
    void containerReturnedByOneStepPaysTheNextStep() {
        Item filled = TestItems.item();
        Item empty = TestItems.item();
        filled.setContainerItem(empty);
        Item first = TestItems.item();
        Item second = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(first, 1), slot(stack(filled, 1))))
            .add(recipe(stack(second, 1), slot(stack(first, 1)), slot(stack(empty, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(second, 1),
                1L,
                CraftTestUtil.stock(),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(second, 1),
                1L,
                CraftTestUtil.stock(stack(filled, 1)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
    }

    @Test
    void reusableToolWearAndMachineToolsFollowThePlanner() {
        TestItems.DamageToolItem tool = new TestItems.DamageToolItem(2);
        Item material = TestItems.item();
        Item partA = TestItems.item();
        Item partB = TestItems.item();
        Item output = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(partA, 1), slot(stack(tool, 1))))
            .add(recipe(stack(partB, 1), slot(stack(tool, 1))))
            .add(recipe(stack(output, 1), slot(stack(partA, 1)), slot(stack(partB, 1))))
            .add(CraftRecipe.of(stack(tool, 1), slot(stack(material, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        Map<ItemKey, Long> oneTool = CraftTestUtil.stock(stack(tool, 1));
        Map<ItemKey, Long> wornTool = CraftTestUtil.stock(new ItemStack(tool, 1, 1));
        Map<ItemKey, Long> materialOnly = CraftTestUtil.stock(stack(material, 1));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(output, 1),
                1L,
                oneTool,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(output, 1),
                1L,
                materialOnly,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(output, 1),
                1L,
                Collections.<ItemKey, Long>emptyMap(),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        // A worn tool with one use left cannot cover two uses and has no craftable replacement in stock.
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(output, 1),
                1L,
                wornTool,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            plannerSaysAvailable(
                stack(output, 1),
                oneTool,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()),
            solverSaysAvailable(
                graph,
                stack(output, 1),
                oneTool,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));

        Item machineOut = TestItems.item();
        TestRecipeSource machineSource = new TestRecipeSource();
        machineSource.add(
            CraftRecipe.machine(
                stack(machineOut, 1),
                "furnace",
                Arrays.asList(slot(stack(tool, 1))),
                Arrays.asList(slot(stack(material, 1)))));
        AvailabilityRecipes machineGraph = AvailabilityRecipes.of(machineSource);
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                machineGraph,
                stack(machineOut, 1),
                1L,
                CraftTestUtil.stock(stack(material, 1)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                machineGraph,
                stack(machineOut, 1),
                1L,
                CraftTestUtil.stock(stack(material, 1)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.singleton(ItemKey.of(stack(tool, 1)))));
    }

    @Test
    void machineSelfConsumptionNeedsASeedAndPositiveNetGain() {
        Item product = TestItems.item();
        Item base = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        // 2 products from 1 seed product + 1 base: net gain 1, requires a seed.
        CraftRecipe gain = CraftRecipe.machine(
            stack(product, 2),
            "furnace",
            Collections.<Ingredient>emptyList(),
            Arrays.asList(slot(stack(product, 1)), slot(stack(base, 1))));
        source.add(gain);
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        Map<ItemKey, Long> baseOnly = CraftTestUtil.stock(stack(base, 1));
        Map<ItemKey, Long> baseWithSeed = CraftTestUtil.stock(stack(product, 1), stack(base, 1));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(product, 1),
                1L,
                baseOnly,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(product, 1),
                1L,
                baseWithSeed,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet()));
        // Separate seed stock is honoured by both the closure and the exact check.
        Map<ItemKey, Long> seedOnly = new LinkedHashMap<ItemKey, Long>();
        seedOnly.put(ItemKey.of(stack(product, 1)), Long.valueOf(1L));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(product, 1),
                1L,
                baseOnly,
                FluidStore.empty(),
                FluidOption.AUTO,
                seedOnly,
                Collections.<ItemKey>emptySet()));
        AvailabilityChecker.Result computed = AvailabilityChecker.compute(
            graph,
            baseOnly,
            FluidStore.empty(),
            FluidOption.AUTO,
            seedOnly,
            Collections.<ItemKey>emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertTrue(
            computed.getAvailable()
                .contains(ItemKey.of(stack(product, 1))));

        Item noGainProduct = TestItems.item();
        TestRecipeSource noGainSource = new TestRecipeSource();
        noGainSource.add(
            CraftRecipe.machine(
                stack(noGainProduct, 1),
                "furnace",
                Collections.<Ingredient>emptyList(),
                Arrays.asList(slot(stack(noGainProduct, 1)), slot(stack(base, 1)))));
        AvailabilityRecipes noGainGraph = AvailabilityRecipes.of(noGainSource);
        Map<ItemKey, Long> noGainSeed = new LinkedHashMap<ItemKey, Long>();
        noGainSeed.put(ItemKey.of(stack(noGainProduct, 1)), Long.valueOf(1L));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                noGainGraph,
                stack(noGainProduct, 1),
                1L,
                baseOnly,
                FluidStore.empty(),
                FluidOption.AUTO,
                noGainSeed,
                Collections.<ItemKey>emptySet()));
    }

    @Test
    void searchLimitIsReportedSeparatelyFromNo() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), slot(stack(base, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        assertEquals(
            AvailabilityChecker.Verdict.LIMIT,
            AvailabilityChecker.canMake(
                graph,
                stack(out, 1),
                1L,
                CraftTestUtil.stock(stack(base, 1)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                1L,
                0L,
                null));
    }

    @Test
    void machineRecipeSourceExtraRecipesMatchThePlannerSource() {
        Item plate = TestItems.item();
        Item ingot = TestItems.item();
        Item block = TestItems.item();
        TestRecipeSource base = new TestRecipeSource();
        base.add(recipe(stack(block, 1), slot(stack(plate, 1))));
        TaughtRecipe taught = new TaughtRecipe(
            "test:furnace_plate",
            "furnace",
            ItemKey.of(stack(plate, 1)),
            1,
            Arrays.asList(RecipeIngredient.of(ItemKey.of(stack(ingot, 1)), 1)));
        MachineRecipeSource source = new MachineRecipeSource(base, Arrays.asList(taught));
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(ingot, 1));
        CraftPlan plan = CraftPlanner.plan(
            stack(block, 1),
            1L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            stock,
            Collections.<ItemKey>emptySet());
        assertTrue(plan.isPossible());
        AvailabilityRecipes graph = AvailabilityRecipes
            .of(AvailabilityIndex.of(base), AvailabilityIndex.ofRecipes(source.extraRecipes()));
        assertTrue(
            AvailabilityChecker.canMake(
                graph,
                stack(plate, 1),
                1L,
                stock,
                FluidStore.empty(),
                FluidOption.AUTO,
                stock,
                Collections.<ItemKey>emptySet()) == AvailabilityChecker.Verdict.YES);
        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            graph,
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            base.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertTrue(
            result.getAvailable()
                .contains(ItemKey.of(stack(block, 1))));
        assertFalse(
            result.getAvailable()
                .contains(ItemKey.of(stack(plate, 1))));
    }

    @Test
    void computeDoesNotChangeStockOrFluids() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), slot(stack(base, 1))));
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(base, 1));
        Map<ItemKey, Long> beforeStock = new LinkedHashMap<ItemKey, Long>(stock);
        MapFluidStore fluids = new MapFluidStore();
        Map<FluidKey, Long> beforeFluids = fluids.snapshot();
        AvailabilityChecker.compute(
            AvailabilityRecipes.of(source),
            stock,
            fluids,
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertEquals(beforeStock, stock);
        assertEquals(beforeFluids, fluids.snapshot());
    }

    @Test
    void processingRecipeCountsWhenItsOutputIsInTheExistingCraftableSet() {
        Item plate = TestItems.item();
        Item ingot = TestItems.item();
        Item block = TestItems.item();
        Item machineOnly = TestItems.item();
        TestRecipeSource baseSource = new TestRecipeSource();
        baseSource.add(recipe(stack(block, 1), slot(stack(plate, 1))));
        TestRecipeSource extraSource = new TestRecipeSource();
        extraSource
            .add(
                CraftRecipe.machine(
                    stack(plate, 1),
                    "furnace",
                    Collections.<Ingredient>emptyList(),
                    Arrays.asList(slot(stack(ingot, 1)))))
            .add(
                CraftRecipe.machine(
                    stack(machineOnly, 1),
                    "furnace",
                    Collections.<Ingredient>emptyList(),
                    Arrays.asList(slot(stack(ingot, 1)))));
        AvailabilityRecipes graph = AvailabilityRecipes
            .of(AvailabilityIndex.of(baseSource), AvailabilityIndex.of(extraSource));
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(ingot, 1));
        Map<ItemKey, Long> seed = CraftTestUtil.stock(stack(ingot, 1));
        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            graph,
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            seed,
            Collections.<ItemKey>emptySet(),
            baseSource.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertTrue(
            result.getAvailable()
                .contains(ItemKey.of(stack(block, 1))));
        assertFalse(
            result.getAvailable()
                .contains(ItemKey.of(stack(plate, 1))),
            "machine-only output is not in the existing craftable set");
        assertFalse(
            result.getAvailable()
                .contains(ItemKey.of(stack(machineOnly, 1))));
    }

    @Test
    void cancelAndTinyBudgetStopWithoutFalsePositives() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), slot(stack(base, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(base, 1));
        AvailabilityChecker.Result cancelled = AvailabilityChecker.compute(
            graph,
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            new AvailabilityChecker.CancelCheck() {

                @Override
                public boolean isCancelled() {
                    return true;
                }
            });
        assertTrue(cancelled.isCancelled());
        assertTrue(
            cancelled.getAvailable()
                .isEmpty());

        AvailabilityChecker.Result tiny = AvailabilityChecker.compute(
            graph,
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            source.outputKeys(),
            0L,
            null);
        assertTrue(tiny.isBudgetExceeded());
        assertFalse(
            tiny.getAvailable()
                .contains(ItemKey.of(stack(out, 1))));
        assertTrue(
            tiny.getAvailable()
                .isEmpty());
    }

    @Test
    void toolsWithoutNbtAndMachineToolSlotsAgreeWithPlanner() {
        TestItems.MaterialToolItem saw = new TestItems.MaterialToolItem(1, 10);
        ItemStack placeholder = new ItemStack(saw, 1, 1);
        ItemStack craftable = TestItems.materialTool(saw, 7, 0);
        ItemStack stocked = TestItems.materialTool(saw, 9, 0);
        Item material = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        Item machineOut = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), slot(stack(base, 1)), slot(placeholder)))
            .add(recipe(craftable, slot(stack(material, 1))))
            .add(
                CraftRecipe.machine(
                    stack(machineOut, 1),
                    "furnace",
                    Collections.singletonList(slot(placeholder)),
                    Collections.singletonList(slot(stack(base, 1)))));
        Set<ItemKey> noTools = Collections.emptySet();
        Map<ItemKey, Long> craftFromMaterial = CraftTestUtil.stock(stack(base, 1), stack(material, 1));
        assertTrue(
            plannerSaysAvailable(
                stack(out, 1),
                craftFromMaterial,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                noTools),
            "planner discovers the NBT variant crafted from a no-NBT placeholder");
        assertTrue(
            plannerSaysAvailable(
                stack(machineOut, 1),
                craftFromMaterial,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                noTools),
            "planner discovers the machine tool variant from the placeholder");
        assertAgreesWithPlanner(
            source,
            craftFromMaterial,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            noTools);
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(stack(base, 1), stocked),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            noTools);
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(stack(base, 1)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            noTools);
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(stack(base, 1)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.singleton(ItemKey.of(stocked)));
    }

    @Test
    void reusableAndWildcardToolsAgreeWithPlanner() {
        TestItems.ReusableToolItem electric = new TestItems.ReusableToolItem();
        ItemStack fresh = new ItemStack(electric, 1, 0);
        Item material = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource reusable = new TestRecipeSource();
        reusable.add(recipe(fresh.copy(), slot(stack(material, 1))))
            .add(recipe(stack(out, 1), slot(stack(base, 1)), slot(fresh)));
        assertTrue(
            plannerSaysAvailable(
                stack(out, 1),
                CraftTestUtil.stock(stack(base, 1), stack(material, 1)),
                reusable,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "a reusable tool crafted from stock works without wear");
        assertTrue(
            plannerSaysAvailable(
                stack(out, 1),
                CraftTestUtil.stock(stack(base, 1), fresh),
                reusable,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "a stocked reusable tool works without wear");
        AvailabilityRecipes reusableGraph = AvailabilityRecipes.of(reusable);
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                reusableGraph,
                stack(out, 1),
                25L,
                CraftTestUtil.stock(stack(base, 25), stack(material, 1)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "one reusable tool must cover 25 uses");
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                reusableGraph,
                stack(out, 1),
                25L,
                CraftTestUtil.stock(stack(base, 25), fresh),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "one stocked reusable tool must cover 25 uses");
        assertAgreesWithPlanner(
            reusable,
            CraftTestUtil.stock(stack(base, 1), stack(material, 1)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            reusable,
            CraftTestUtil.stock(stack(base, 1), fresh),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            reusable,
            CraftTestUtil.stock(stack(base, 1)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());

        TestItems.DamageToolItem damageTool = new TestItems.DamageToolItem(5);
        ItemStack wildcard = new ItemStack(damageTool, 1, OreDictionary.WILDCARD_VALUE);
        ItemStack craftableVariant = new ItemStack(damageTool, 1, 3);
        Item wildcardMaterial = TestItems.item();
        Item wildcardBase = TestItems.item();
        Item wildcardOut = TestItems.item();
        TestRecipeSource wildcardSource = new TestRecipeSource();
        wildcardSource.add(recipe(craftableVariant, slot(stack(wildcardMaterial, 1))))
            .add(recipe(stack(wildcardOut, 1), slot(stack(wildcardBase, 1)), slot(wildcard)));
        assertTrue(
            plannerSaysAvailable(
                stack(wildcardOut, 1),
                CraftTestUtil.stock(stack(wildcardBase, 1), stack(wildcardMaterial, 1)),
                wildcardSource,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "wildcard damage matches the craftable variant damage 3");
        assertTrue(
            plannerSaysAvailable(
                stack(wildcardOut, 1),
                CraftTestUtil.stock(stack(wildcardBase, 1), new ItemStack(damageTool, 1, 2)),
                wildcardSource,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "wildcard damage matches the stocked variant damage 2");
        assertAgreesWithPlanner(
            wildcardSource,
            CraftTestUtil.stock(stack(wildcardBase, 1), stack(wildcardMaterial, 1)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            wildcardSource,
            CraftTestUtil.stock(stack(wildcardBase, 1), new ItemStack(damageTool, 1, 2)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());

    }

    @Test
    void batchToolCraftingAgreesWithPlanner() {
        TestItems.MaterialToolItem saw = new TestItems.MaterialToolItem(1, 10);
        ItemStack realSaw = TestItems.materialTool(saw, 7, 0);
        Item sawMaterial = TestItems.item();
        Item batchBase = TestItems.item();
        Item batchOut = TestItems.item();
        TestRecipeSource batchSource = new TestRecipeSource();
        batchSource.add(recipe(realSaw.copy(), slot(stack(sawMaterial, 1))))
            .add(recipe(stack(batchOut, 1), slot(stack(batchBase, 1)), slot(realSaw.copy())));
        AvailabilityRecipes batchGraph = AvailabilityRecipes.of(batchSource);
        Map<ItemKey, Long> enough = CraftTestUtil.stock(stack(batchBase, 25), stack(sawMaterial, 3));
        CraftPlan plan = CraftPlanner.plan(
            stack(batchOut, 1),
            25L,
            enough,
            batchSource,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            enough,
            Collections.emptySet());
        assertTrue(plan.isPossible(), "25 uses need three crafted tools: " + plan.getMissingItems());
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                batchGraph,
                stack(batchOut, 1),
                25L,
                enough,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                batchGraph,
                stack(batchOut, 1),
                40L,
                CraftTestUtil.stock(stack(batchBase, 40), stack(sawMaterial, 3)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()));
    }

    @Test
    void fluidContainersInTheCheapClosureAgreeWithPlanner() {
        Fluid directFluid = new Fluid("avail_closure_direct");
        Fluid consumingFluid = new Fluid("avail_closure_consuming");
        TestItems.FluidTestItem direct = new TestItems.FluidTestItem(directFluid, 1000, true);
        TestItems.FluidTestItem consuming = new TestItems.FluidTestItem(consumingFluid, 1000, false);
        ItemStack directFilled = direct.filled(1000, null);
        ItemStack consumingFilled = consuming.filled(1000, null);
        Item directOut = TestItems.item();
        Item consumingOut = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(directOut, 1), slot(directFilled)))
            .add(recipe(stack(consumingOut, 1), slot(consumingFilled)));
        MapFluidStore fluids = new MapFluidStore();
        fluids.set(FluidKey.of(TestFluids.stack(directFluid, 1000, null)), 1000L)
            .set(FluidKey.of(TestFluids.stack(consumingFluid, 1000, null)), 1000L);
        assertTrue(
            plannerSaysAvailable(
                stack(directOut, 1),
                CraftTestUtil.stock(),
                source,
                fluids,
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "a filled container that returns its empty container uses the fluid directly");
        assertTrue(
            plannerSaysAvailable(
                stack(consumingOut, 1),
                CraftTestUtil.stock(consuming.emptyStack()),
                source,
                fluids,
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "a consuming container is filled from an empty container plus fluid");
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(consuming.emptyStack()),
            fluids,
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.CONTAINER_ONLY,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(directFilled),
            fluids,
            FluidOption.CONTAINER_ONLY,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.FLUID_ONLY,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
    }

    /** Coal out of a coal block out of the same coal is no way to get more coal, also with a full chest of it. */
    @Test
    void aStockedItemIsNotMadeOutOfItself() {
        Item coal = TestItems.item();
        Item block = TestItems.item();
        Ingredient[] nine = new Ingredient[9];
        java.util.Arrays.fill(nine, slot(stack(coal, 1)));
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(block, 1), nine))
            .add(recipe(stack(coal, 9), slot(stack(block, 1))));
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(coal, 64));
        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            AvailabilityRecipes.of(source),
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertTrue(
            result.getAvailable()
                .contains(ItemKey.of(stack(block, 1))));
        assertFalse(
            result.getAvailable()
                .contains(ItemKey.of(stack(coal, 1))),
            "coal only from its own block");
    }

    @Test
    void packedUnpackedLoopsAgreeWithPlanner() {
        Item base = TestItems.item();
        Item packed = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        Ingredient[] nineBase = new Ingredient[9];
        for (int i = 0; i < nineBase.length; i++) {
            nineBase[i] = slot(stack(base, 1));
        }
        source.add(recipe(stack(packed, 1), nineBase))
            .add(recipe(stack(base, 9), slot(stack(packed, 1))))
            .add(recipe(stack(out, 1), slot(stack(base, 1)), slot(stack(base, 1)), slot(stack(base, 1))));
        assertTrue(
            plannerSaysAvailable(
                stack(out, 1),
                CraftTestUtil.stock(stack(packed, 1)),
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "the unpack recipe makes base items from a stocked packed item");
        assertTrue(
            plannerSaysAvailable(
                stack(out, 1),
                CraftTestUtil.stock(stack(base, 4)),
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "base stock makes the output without the packed loop");
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(stack(packed, 1)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(stack(base, 4)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
        assertAgreesWithPlanner(
            source,
            CraftTestUtil.stock(stack(base, 2)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
    }

    @Test
    void mixedRecipesAndScarceSharedStockAgreeWithPlanner() {
        Item x = TestItems.item();
        Item y = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource shared = new TestRecipeSource();
        shared.add(recipe(stack(a, 1), slot(stack(x, 1))))
            .add(recipe(stack(a, 1), slot(stack(y, 1))))
            .add(recipe(stack(b, 1), slot(stack(x, 1))))
            .add(recipe(stack(out, 1), slot(stack(a, 1)), slot(stack(b, 1))));
        Map<ItemKey, Long> scarce = CraftTestUtil.stock(stack(x, 1), stack(y, 1));
        assertTrue(
            plannerSaysAvailable(
                stack(out, 1),
                scarce,
                shared,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "mixA must take Y to leave X for mixB");
        assertAgreesWithPlanner(
            shared,
            scarce,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());

        Item mixX = TestItems.item();
        Item mixY = TestItems.item();
        Item middle = TestItems.item();
        Item doubleOut = TestItems.item();
        TestRecipeSource exact = new TestRecipeSource();
        exact.add(recipe(stack(middle, 1), slot(stack(mixX, 1))))
            .add(recipe(stack(middle, 1), slot(stack(mixY, 1))))
            .add(recipe(stack(doubleOut, 1), slot(stack(middle, 1)), slot(stack(middle, 1))));
        Map<ItemKey, Long> exactScarce = CraftTestUtil.stock(stack(mixX, 1), stack(mixY, 1));
        assertTrue(
            plannerSaysAvailable(
                stack(doubleOut, 1),
                exactScarce,
                exact,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()),
            "two recipes for middle must be mixed by the exact fallback");
        assertAgreesWithPlanner(
            exact,
            exactScarce,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.emptySet());
    }

    @Test
    void whatCannotBeWorkedOutIsNotOffered() {
        Item base = TestItems.item();
        Item blocked = TestItems.item();
        Item simple = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        Ingredient ingredient = slot(stack(base, 1));
        Ingredient[] slots = new Ingredient[100001];
        Arrays.fill(slots, ingredient);
        source.add(recipe(stack(blocked, 1), slots))
            .add(recipe(stack(simple, 1), slot(stack(base, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(base, 100001));
        assertEquals(
            AvailabilityChecker.Verdict.LIMIT,
            AvailabilityChecker.canMake(
                graph,
                stack(blocked, 1),
                1L,
                stock,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.emptySet()));
        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            graph,
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null);
        assertEquals(1, result.getSearchLimitedCount());
        assertFalse(
            result.getAvailable()
                .contains(ItemKey.of(stack(blocked, 1))),
            "a search limit must not promise anything");
        assertTrue(
            result.getAvailable()
                .contains(ItemKey.of(stack(simple, 1))));
    }

    /** As in the original: a changed stock only reopens the answers it can have changed. */
    @Test
    void aChangedStockKeepsTheAnswersItCannotHaveChanged() {
        Item log = TestItems.item();
        Item planks = TestItems.item();
        Item stone = TestItems.item();
        Item wall = TestItems.item();
        Item gem = TestItems.item();
        Item crown = TestItems.item();
        List<CraftRecipe> recipes = Arrays.asList(
            recipe(stack(planks, 2), slot(stack(log, 1))),
            recipe(stack(wall, 1), slot(stack(stone, 1)), slot(stack(stone, 1))),
            recipe(stack(crown, 1), slot(stack(gem, 1)), slot(stack(gem, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes
            .of(AvailabilityIndex.ofRecipes(recipes), null, RecipeGraph.of(recipes));
        Set<ItemKey> wanted = new LinkedHashSet<ItemKey>(
            Arrays.asList(ItemKey.of(stack(planks, 1)), ItemKey.of(stack(wall, 1)), ItemKey.of(stack(crown, 1))));
        AvailabilityChecker.Cache cache = new AvailabilityChecker.Cache();
        AvailabilityChecker.Result result = pass(graph, wanted, cache, stack(log, 9), stack(stone, 9), stack(gem, 1));
        assertEquals(3, result.getCheckedCount());
        assertEquals(
            2,
            result.getAvailable()
                .size());

        result = pass(graph, wanted, cache, stack(log, 5), stack(stone, 7), stack(gem, 1));
        assertEquals(0, result.getCheckedCount(), "enough is left for both");
        assertEquals(
            2,
            result.getAvailable()
                .size());

        result = pass(graph, wanted, cache, stack(log, 5), stack(stone, 1), stack(gem, 1));
        assertEquals(1, result.getCheckedCount(), "only the wall lost something");
        assertEquals(Collections.singleton(ItemKey.of(stack(planks, 1))), result.getAvailable());

        result = pass(graph, wanted, cache, stack(log, 64), stack(stone, 1), stack(gem, 1));
        assertEquals(0, result.getCheckedCount(), "more logs help no refused one");
        assertTrue(result.isAnswersOwed(), "but they are asked again later");

        result = pass(graph, wanted, cache, stack(log, 64), stack(stone, 1), stack(gem, 2));
        assertTrue(
            result.getAvailable()
                .contains(ItemKey.of(stack(crown, 1))),
            "just what was short has come");
    }

    private static AvailabilityChecker.Result pass(AvailabilityRecipes graph, Set<ItemKey> wanted,
        AvailabilityChecker.Cache cache, ItemStack... stored) {
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stored);
        return AvailabilityChecker.compute(
            graph,
            stock,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            wanted,
            Long.MAX_VALUE,
            null,
            cache);
    }

    @Test
    void passCacheReusesOnlyMatchingSnapshot() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        // Two base items are needed, so with one base the candidate survives the cheap closure
        // but is a cached NO; adding the second base must invalidate that verdict.
        source.add(recipe(stack(out, 1), slot(stack(base, 1)), slot(stack(base, 1))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        AvailabilityChecker.Cache cache = new AvailabilityChecker.Cache();
        Map<ItemKey, Long> one = CraftTestUtil.stock(stack(base, 1));
        AvailabilityChecker.Result first = AvailabilityChecker.compute(
            graph,
            one,
            FluidStore.empty(),
            FluidOption.AUTO,
            one,
            Collections.emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null,
            cache);
        assertFalse(
            first.getAvailable()
                .contains(ItemKey.of(stack(out, 1))));
        assertEquals(0, first.getCacheHitCount());
        AvailabilityChecker.Result second = AvailabilityChecker.compute(
            graph,
            one,
            FluidStore.empty(),
            FluidOption.AUTO,
            one,
            Collections.emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null,
            cache);
        assertFalse(
            second.getAvailable()
                .contains(ItemKey.of(stack(out, 1))));
        assertEquals(1, second.getCacheHitCount());
        assertEquals(0, second.getCheckedCount());
        Map<ItemKey, Long> two = CraftTestUtil.stock(stack(base, 2));
        AvailabilityChecker.Result changed = AvailabilityChecker.compute(
            graph,
            two,
            FluidStore.empty(),
            FluidOption.AUTO,
            two,
            Collections.emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null,
            cache);
        assertTrue(
            changed.getAvailable()
                .contains(ItemKey.of(stack(out, 1))));
        assertEquals(0, changed.getCacheHitCount());
        assertEquals(1, changed.getCheckedCount());
        AvailabilityChecker.Result restored = AvailabilityChecker.compute(
            graph,
            one,
            FluidStore.empty(),
            FluidOption.AUTO,
            one,
            Collections.emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            null,
            cache);
        assertFalse(
            restored.getAvailable()
                .contains(ItemKey.of(stack(out, 1))));
        assertEquals(0, restored.getCacheHitCount());

        Fluid fluid = new Fluid("avail_cache_fluid");
        TestItems.FluidTestItem container = new TestItems.FluidTestItem(fluid, 1000, true);
        Item fluidOut = TestItems.item();
        TestRecipeSource fluidSource = new TestRecipeSource();
        FluidKey fluidKey = FluidKey.of(TestFluids.stack(fluid, 1000, null));
        fluidSource.add(recipe(stack(fluidOut, 1), slot(container.filled(1000, null))));
        AvailabilityRecipes fluidGraph = AvailabilityRecipes.of(fluidSource);
        AvailabilityChecker.Cache fluidCache = new AvailabilityChecker.Cache();
        MapFluidStore fluids = new MapFluidStore();
        fluids.set(fluidKey, 1000L);
        AvailabilityChecker.Result withFluid = AvailabilityChecker.compute(
            fluidGraph,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.AUTO,
            CraftTestUtil.stock(),
            Collections.emptySet(),
            fluidSource.outputKeys(),
            Long.MAX_VALUE,
            null,
            fluidCache);
        assertTrue(
            withFluid.getAvailable()
                .contains(ItemKey.of(stack(fluidOut, 1))));
        AvailabilityChecker.Result warmFluid = AvailabilityChecker.compute(
            fluidGraph,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.AUTO,
            CraftTestUtil.stock(),
            Collections.emptySet(),
            fluidSource.outputKeys(),
            Long.MAX_VALUE,
            null,
            fluidCache);
        assertEquals(1, warmFluid.getCacheHitCount());
        fluids.set(fluidKey, 2000L);
        AvailabilityChecker.Result moreFluid = AvailabilityChecker.compute(
            fluidGraph,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.AUTO,
            CraftTestUtil.stock(),
            Collections.emptySet(),
            fluidSource.outputKeys(),
            Long.MAX_VALUE,
            null,
            fluidCache);
        assertTrue(
            moreFluid.getAvailable()
                .contains(ItemKey.of(stack(fluidOut, 1))));
        assertEquals(1, moreFluid.getCacheHitCount(), "more fluid cannot make it impossible");
        fluids.set(fluidKey, 0L);
        AvailabilityChecker.Result noFluid = AvailabilityChecker.compute(
            fluidGraph,
            CraftTestUtil.stock(),
            fluids,
            FluidOption.AUTO,
            CraftTestUtil.stock(),
            Collections.emptySet(),
            fluidSource.outputKeys(),
            Long.MAX_VALUE,
            null,
            fluidCache);
        assertFalse(
            noFluid.getAvailable()
                .contains(ItemKey.of(stack(fluidOut, 1))));
        assertEquals(0, noFluid.getCacheHitCount());
    }

    /** Without the finished graph every item read all recipes around it again: seconds each in a large pack. */
    @Test
    void theFinishedGraphIsHandedToThePlannerAndGivesTheSameAnswers() {
        Item log = TestItems.item();
        Item planks = TestItems.item();
        Item stick = TestItems.item();
        Item tool = TestItems.item();
        Item far = TestItems.item();
        List<CraftRecipe> recipes = Arrays.asList(
            recipe(stack(planks, 2), slot(stack(log, 1))),
            recipe(stack(stick, 2), slot(stack(planks, 1)), slot(stack(planks, 1))),
            recipe(stack(tool, 1), slot(stack(planks, 1)), slot(stack(stick, 1))),
            recipe(stack(far, 1), slot(stack(tool, 1)), slot(stack(tool, 1))));
        AvailabilityIndex index = AvailabilityIndex.ofRecipes(recipes);
        RecipeGraph graph = RecipeGraph.of(recipes);
        AvailabilityRecipes with = AvailabilityRecipes.of(index, null, graph);
        AvailabilityRecipes without = AvailabilityRecipes.of(index, null);
        assertTrue(with.recipeSource() instanceof ReachabilitySource);
        assertTrue(((ReachabilitySource) with.recipeSource()).recipeGraph() == graph);
        for (Item item : new Item[] { planks, stick, tool, far }) {
            for (int logs = 1; logs < 6; logs++) {
                Map<ItemKey, Long> stock = Collections.singletonMap(ItemKey.of(stack(log, 1)), Long.valueOf(logs));
                assertEquals(
                    AvailabilityChecker.canMake(
                        without,
                        stack(item, 1),
                        1L,
                        stock,
                        FluidStore.empty(),
                        FluidOption.AUTO,
                        stock,
                        Collections.<ItemKey>emptySet()),
                    AvailabilityChecker.canMake(
                        with,
                        stack(item, 1),
                        1L,
                        stock,
                        FluidStore.empty(),
                        FluidOption.AUTO,
                        stock,
                        Collections.<ItemKey>emptySet()));
            }
        }
    }

    @Test
    void budgetExpiryOffersNothingThatIsNotProved() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        Fluid fluid = new Fluid("avail_slow_fluid");
        final FluidKey fluidKey = FluidKey.of(TestFluids.stack(fluid, 1000, null));
        TestRecipeSource source = new TestRecipeSource();
        source.add(
            CraftRecipe.machine(
                stack(out, 1),
                "furnace",
                Collections.<Ingredient>emptyList(),
                Collections.singletonList(slot(stack(base, 1))),
                Collections.singletonMap(fluidKey, Long.valueOf(1000L))));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        FluidStore slow = new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                try {
                    Thread.sleep(25L);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                }
                return fluidKey.equals(fluid) ? 1000L : 0L;
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }
        };
        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(base, 1));
        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            graph,
            stock,
            slow,
            FluidOption.AUTO,
            stock,
            Collections.emptySet(),
            source.outputKeys(),
            5_000_000L,
            null);
        assertTrue(result.isBudgetExceeded());
        assertFalse(result.isCancelled());
        assertFalse(
            result.getAvailable()
                .contains(ItemKey.of(stack(out, 1))));
    }

    @Test
    void cancellationStopsTheCheapClosureInsideHugeSlots() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        Ingredient ingredient = slot(stack(base, 1));
        Ingredient[] slots = new Ingredient[50000];
        Arrays.fill(slots, ingredient);
        source.add(recipe(stack(out, 1), slots));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        final int[] checks = new int[1];
        AvailabilityChecker.Result result = AvailabilityChecker.compute(
            graph,
            CraftTestUtil.stock(stack(base, 50000)),
            FluidStore.empty(),
            FluidOption.AUTO,
            CraftTestUtil.stock(stack(base, 50000)),
            Collections.emptySet(),
            source.outputKeys(),
            Long.MAX_VALUE,
            new AvailabilityChecker.CancelCheck() {

                @Override
                public boolean isCancelled() {
                    checks[0]++;
                    return checks[0] > 20;
                }
            });
        assertTrue(result.isCancelled());
        assertTrue(checks[0] > 20);
        assertEquals(0, result.getCheckedCount(), "the cheap closure must stop before exact checks");
        assertTrue(
            result.getAvailable()
                .isEmpty());
    }

    @Test
    void randomScenariosAgreeWithPlannerInBothDirections() {
        assertRandomScenariosAgree(2026122701L, 220);
    }

    @Test
    void randomScenariosAgreeWithPlannerForFiveOtherSeeds() {
        long[] seeds = { 2026122702L, 2026122703L, 2026122704L, 2026122705L, 2026122706L };
        for (long seed : seeds) {
            assertRandomScenariosAgree(seed, 220);
        }
    }

    private static void assertRandomScenariosAgree(long seed, int scenarioCount) {
        Random random = new Random(seed);
        int yesCount = 0;
        int noCount = 0;
        int limited = 0;
        for (int scenarioIndex = 0; scenarioIndex < scenarioCount; scenarioIndex++) {
            Scenario scenario = Scenario.generate(random, scenarioIndex);
            AvailabilityRecipes graph = AvailabilityRecipes.of(scenario.source);
            for (ItemKey targetKey : new ArrayList<ItemKey>(scenario.source.outputKeys())) {
                ItemStack target = targetKey.toStack(1);
                boolean planned = plannerSaysAvailable(
                    target,
                    scenario.stock,
                    scenario.source,
                    scenario.fluidStore,
                    scenario.option,
                    scenario.stock,
                    scenario.machineTools);
                AvailabilityChecker.Verdict verdict = AvailabilityChecker.canMake(
                    graph,
                    target,
                    1L,
                    scenario.stock,
                    scenario.fluidStore,
                    scenario.option,
                    scenario.stock,
                    scenario.machineTools);
                if (verdict == AvailabilityChecker.Verdict.LIMIT) {
                    limited++;
                    continue;
                }
                boolean solver = verdict == AvailabilityChecker.Verdict.YES;
                if (planned != solver) {
                    CraftPlan plan = CraftPlanner.plan(
                        target,
                        1L,
                        scenario.stock,
                        scenario.source,
                        scenario.fluidStore,
                        scenario.option,
                        Collections.<ItemKey>emptyList(),
                        scenario.stock,
                        scenario.machineTools);
                    throw new AssertionError(
                        "seed " + seed
                            + " scenario "
                            + scenarioIndex
                            + " target "
                            + targetKey
                            + ": solver="
                            + solver
                            + " planner="
                            + planned
                            + " plan="
                            + plan.getProblem()
                            + " missingItems="
                            + plan.getMissingItems()
                            + " missingFluids="
                            + plan.getMissingFluids());
                }
                if (solver) {
                    yesCount++;
                } else {
                    noCount++;
                }
            }
            AvailabilityChecker.Result computed = AvailabilityChecker.compute(
                graph,
                scenario.stock,
                scenario.fluidStore,
                scenario.option,
                scenario.stock,
                scenario.machineTools,
                scenario.source.outputKeys(),
                Long.MAX_VALUE,
                null);
            Set<ItemKey> expected = new LinkedHashSet<ItemKey>();
            for (ItemKey key : scenario.source.outputKeys()) {
                if (plannerSaysAvailable(
                    key.toStack(1),
                    without(scenario.stock, key),
                    scenario.source,
                    scenario.fluidStore,
                    scenario.option,
                    scenario.stock,
                    scenario.machineTools)) {
                    expected.add(key);
                }
            }
            if (!expected.equals(computed.getAvailable())) {
                Set<ItemKey> missing = new LinkedHashSet<ItemKey>(expected);
                missing.removeAll(computed.getAvailable());
                Set<ItemKey> extra = new LinkedHashSet<ItemKey>(computed.getAvailable());
                extra.removeAll(expected);
                throw new AssertionError(
                    "computed set differs at scenario " + scenarioIndex
                        + " missing="
                        + missing.size()
                        + " extra="
                        + extra.size()
                        + " option="
                        + scenario.option);
            }
            assertTrue(
                computed.getCandidateCount() <= scenario.source.outputKeys()
                    .size(),
                "cheap pass cannot invent outputs");
        }
        assertEquals(0, limited, "random scenarios must stay clear of planner search limits");
        assertTrue(yesCount > 100, "too few available cases: " + yesCount);
        assertTrue(noCount > 100, "too few unavailable cases: " + noCount);
    }

    @Test
    void recipeCacheBuildsItsAvailabilityIndexOnce() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:avail_base");
        Item out = names.item("test:avail_out");
        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        List<net.minecraft.item.crafting.IRecipe> recipes = Arrays.<net.minecraft.item.crafting.IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { RecipeCacheTestSupport.stack(base, 1) },
                RecipeCacheTestSupport.stack(out, 1)));
        RecipeCache cache = RecipeCache
            .prepare(RecipeSnapshot.read(recipes, names, OreEntries.none()), null, names, null);
        AvailabilityIndex first = cache.getAvailabilityIndex();
        AvailabilityIndex second = cache.getAvailabilityIndex();
        assertNotNull(first);
        assertEquals(first, second, "index is reused for the same recipe cache");
        assertEquals(1, first.recipeCount());
        assertEquals(
            1,
            first.recipesFor(ItemKey.of(RecipeCacheTestSupport.stack(out, 1)))
                .size());
    }

    private static final class Scenario {

        final TestRecipeSource source = new TestRecipeSource();
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        final MapFluidStore fluidStore = new MapFluidStore();
        final Set<ItemKey> machineTools = new LinkedHashSet<ItemKey>();
        final FluidOption option;

        private Scenario(FluidOption option) {
            this.option = option;
        }

        static Scenario generate(Random random, int index) {
            Scenario scenario = new Scenario(FluidOption.values()[random.nextInt(FluidOption.values().length)]);
            List<ItemStack> raw = new ArrayList<ItemStack>();
            for (int i = 0; i < 4; i++) {
                raw.add(new ItemStack(TestItems.item(), 1, 0));
            }
            Item variant = TestItems.item();
            raw.add(new ItemStack(variant, 1, 0));
            raw.add(new ItemStack(variant, 1, 2));
            ItemStack tagged = new ItemStack(TestItems.item(), 1, 0);
            tagged.stackTagCompound = new NBTTagCompound();
            tagged.stackTagCompound.setInteger("tier", 1);
            raw.add(tagged);
            Item catalyst = TestItems.item();
            Item emptyCatalyst = TestItems.item();
            catalyst.setContainerItem(emptyCatalyst);
            raw.add(new ItemStack(catalyst, 1, 0));
            raw.add(new ItemStack(emptyCatalyst, 1, 0));
            TestItems.DamageToolItem damageTool = new TestItems.DamageToolItem(3);
            raw.add(new ItemStack(damageTool, 1, 0));
            raw.add(new ItemStack(damageTool, 1, 1));
            TestItems.NbtToolItem nbtTool = new TestItems.NbtToolItem(3);
            raw.add(TestItems.wornNbtTool(nbtTool, 0, 1));
            Item oneUse = new Item() {

                {
                    setMaxStackSize(1);
                }

                @Override
                public boolean hasContainerItem(ItemStack stack) {
                    return true;
                }

                @Override
                public ItemStack getContainerItem(ItemStack stack) {
                    return null;
                }
            };
            raw.add(new ItemStack(oneUse, 1, 0));
            TestItems.MaterialToolItem materialSaw = new TestItems.MaterialToolItem(1, 6);
            ItemStack noNbtSaw = new ItemStack(materialSaw, 1, 1);
            ItemStack craftedSaw = TestItems.materialTool(materialSaw, 11, 0);
            ItemStack stockedSaw = TestItems.materialTool(materialSaw, 13, 0);
            Item sawMaterial = TestItems.item();
            raw.add(new ItemStack(sawMaterial, 1, 0));
            raw.add(stockedSaw.copy());
            TestItems.ReusableToolItem reusableTool = new TestItems.ReusableToolItem();
            ItemStack reusableFresh = new ItemStack(reusableTool, 1, 0);
            Item reusableMaterial = TestItems.item();
            raw.add(new ItemStack(reusableMaterial, 1, 0));
            raw.add(reusableFresh.copy());
            ItemStack wildcardDamage = new ItemStack(damageTool, 1, OreDictionary.WILDCARD_VALUE);
            Item wildcardMaterial = TestItems.item();
            raw.add(new ItemStack(wildcardMaterial, 1, 0));
            raw.add(new ItemStack(damageTool, 1, 2));
            Item sharedX = TestItems.item();
            Item sharedY = TestItems.item();
            Item splitX = TestItems.item();
            Item splitY = TestItems.item();

            Fluid directFluid = new Fluid("avail_direct_" + index);
            Fluid consumingFluid = new Fluid("avail_consuming_" + index);
            TestItems.FluidTestItem directContainer = new TestItems.FluidTestItem(directFluid, 1000, true);
            TestItems.FluidTestItem consumingContainer = new TestItems.FluidTestItem(consumingFluid, 1000, false);
            NBTTagCompound specialTag = new NBTTagCompound();
            specialTag.setString("kind", "special_" + index);
            ItemStack directPlain = directContainer.filled(1000, null);
            ItemStack directTagged = directContainer.filled(1000, specialTag);
            ItemStack consumingFilled = consumingContainer.filled(1000, null);
            List<ItemStack> fluidInputs = Arrays.asList(directPlain, directTagged, consumingFilled);
            raw.add(directContainer.emptyStack());
            raw.add(consumingContainer.emptyStack());

            List<ItemStack> pool = new ArrayList<ItemStack>(raw);
            pool.addAll(fluidInputs);
            pool.add(noNbtSaw.copy());
            pool.add(reusableFresh.copy());
            pool.add(wildcardDamage.copy());
            List<ItemStack> intermediates = new ArrayList<ItemStack>();
            List<CraftRecipe> generated = new ArrayList<CraftRecipe>();
            for (int i = 0; i < 8; i++) {
                Item item = TestItems.item();
                ItemStack template = new ItemStack(item, 1, 0);
                if (i % 3 == 1) {
                    template.setItemDamage(2);
                }
                if (i % 4 == 2) {
                    template.stackTagCompound = new NBTTagCompound();
                    template.stackTagCompound.setInteger("v", i);
                }
                intermediates.add(template);
                int recipeCount = random.nextInt(4) == 0 ? 2 : 1;
                for (int r = 0; r < recipeCount; r++) {
                    int slots = 1 + random.nextInt(3);
                    List<Ingredient> ingredients = new ArrayList<Ingredient>();
                    for (int slot = 0; slot < slots; slot++) {
                        int pick = random.nextInt(10);
                        if (pick == 0 && !fluidInputs.isEmpty()) {
                            ingredients.add(slot(fluidInputs.get(random.nextInt(fluidInputs.size()))));
                        } else if (pick == 1 && !pool.isEmpty()) {
                            ItemStack first = pool.get(random.nextInt(pool.size()));
                            ItemStack second = pool.get(random.nextInt(pool.size()));
                            if (ItemKey.of(first)
                                .equals(ItemKey.of(second))) {
                                ingredients.add(slot(first));
                            } else {
                                ingredients.add(slot(first, second));
                            }
                        } else if (pick == 2 && !pool.isEmpty()) {
                            // Three identical stacks: amounts must be counted.
                            ItemStack same = pool.get(random.nextInt(pool.size()));
                            ingredients.add(slot(same));
                            ingredients.add(slot(same));
                            ingredients.add(slot(same));
                        } else {
                            ingredients.add(slot(pool.get(random.nextInt(pool.size()))));
                        }
                    }
                    ItemStack output = template.copy();
                    output.stackSize = 1 + random.nextInt(3);
                    CraftRecipe recipe;
                    if (i % 4 == 3 && r == 0) {
                        List<Ingredient> tools = Collections.singletonList(slot(pool.get(random.nextInt(pool.size()))));
                        recipe = CraftRecipe.machine(output, "furnace", tools, ingredients);
                    } else {
                        recipe = CraftRecipe.of(output, ingredients);
                    }
                    generated.add(recipe);
                }
                pool.add(template);
            }
            // Add one self-consuming machine recipe with a positive net gain.
            ItemStack selfOutput = new ItemStack(TestItems.item(), 2, 0);
            ItemStack seed = new ItemStack(selfOutput.getItem(), 1, 0);
            // Make the catalyst ingredient a stocked base item so the recipe has a chance to fire.
            ItemStack selfBase = new ItemStack(TestItems.item(), 1, 0);
            CraftRecipe selfRecipe2 = CraftRecipe.machine(
                new ItemStack(selfOutput.getItem(), 2, 0),
                "furnace",
                Collections.<Ingredient>emptyList(),
                Arrays.asList(slot(seed), slot(selfBase)));
            raw.add(selfBase);
            pool.add(selfBase);
            generated.add(selfRecipe2);
            intermediates.add(selfOutput);
            pool.add(selfOutput);
            Item sawOut = TestItems.item();
            Item sawMachineOut = TestItems.item();
            Item wildcardOut = TestItems.item();
            Item reusableOut = TestItems.item();
            generated.add(recipe(craftedSaw.copy(), slot(stack(sawMaterial, 1))));
            generated.add(recipe(stack(sawOut, 1), slot(noNbtSaw.copy())));
            generated.add(
                CraftRecipe.machine(
                    stack(sawMachineOut, 1),
                    "furnace",
                    Collections.singletonList(slot(noNbtSaw.copy())),
                    Collections.singletonList(
                        slot(
                            raw.get(0)
                                .copy()))));
            generated.add(recipe(new ItemStack(damageTool, 1, 2), slot(stack(wildcardMaterial, 1))));
            generated.add(
                recipe(
                    stack(wildcardOut, 1),
                    slot(
                        stack(
                            raw.get(0)
                                .getItem(),
                            1)),
                    slot(wildcardDamage.copy())));
            generated.add(recipe(reusableFresh.copy(), slot(stack(reusableMaterial, 1))));
            generated.add(
                recipe(
                    stack(reusableOut, 1),
                    slot(
                        stack(
                            raw.get(0)
                                .getItem(),
                            1)),
                    slot(reusableFresh.copy())));
            // Mixed recipes sharing scarce stock: mixA can use X or Y, mixB needs X, so mixA must
            // take Y to leave X for mixB.
            Item mixA = TestItems.item();
            Item mixB = TestItems.item();
            Item mixedOut = TestItems.item();
            generated.add(recipe(stack(mixA, 1), slot(stack(sharedX, 1))));
            generated.add(recipe(stack(mixA, 1), slot(stack(sharedY, 1))));
            generated.add(recipe(stack(mixB, 1), slot(stack(sharedX, 1))));
            generated.add(recipe(stack(mixedOut, 1), slot(stack(mixA, 1)), slot(stack(mixB, 1))));
            Item splitMiddle = TestItems.item();
            Item splitOut = TestItems.item();
            generated.add(recipe(stack(splitMiddle, 1), slot(stack(splitX, 1))));
            generated.add(recipe(stack(splitMiddle, 1), slot(stack(splitY, 1))));
            generated.add(recipe(stack(splitOut, 1), slot(stack(splitMiddle, 1)), slot(stack(splitMiddle, 1))));
            // Add a small cycle between two extra intermediates in some scenarios.
            if (index % 3 == 0) {
                Item cycleItem = TestItems.item();
                ItemStack cycleStack = new ItemStack(cycleItem, 1, 0);
                Item otherItem = TestItems.item();
                ItemStack otherStack = new ItemStack(otherItem, 1, 0);
                generated.add(recipe(cycleStack, slot(otherStack), slot(raw.get(0))));
                generated.add(recipe(otherStack, slot(cycleStack)));
                intermediates.add(cycleStack);
                intermediates.add(otherStack);
                pool.add(cycleStack);
                pool.add(otherStack);
            }
            for (CraftRecipe recipe : generated) {
                scenario.source.add(recipe);
            }
            for (ItemStack rawStack : raw) {
                int count = random.nextInt(4) == 0 ? 0 : 1 + random.nextInt(12);
                if (count > 0 && ItemKey.of(rawStack) != null) {
                    addStock(scenario.stock, rawStack, count);
                }
            }
            addStock(scenario.stock, stack(sharedX, 1), 1);
            addStock(scenario.stock, stack(sharedY, 1), 1);
            addStock(scenario.stock, stack(splitX, 1), 1);
            addStock(scenario.stock, stack(splitY, 1), 1);
            for (ItemStack fluidInput : fluidInputs) {
                int count = random.nextInt(3) == 0 ? 1 + random.nextInt(2) : 0;
                if (count > 0) {
                    addStock(scenario.stock, fluidInput, count);
                }
            }
            int selfCount = random.nextInt(3) == 0 ? 2 + random.nextInt(3) : 0;
            if (selfCount > 0) {
                addStock(scenario.stock, seed, selfCount);
            }
            scenario.fluidStore.set(FluidKey.of(TestFluids.stack(directFluid, 1000, null)), random.nextInt(5) * 1000L)
                .set(FluidKey.of(TestFluids.stack(directFluid, 1000, specialTag)), random.nextInt(3) == 0 ? 1000L : 0L)
                .set(FluidKey.of(TestFluids.stack(consumingFluid, 1000, null)), random.nextInt(4) * 1000L);
            if (random.nextInt(3) == 0) {
                scenario.machineTools.add(ItemKey.of(raw.get(random.nextInt(raw.size()))));
            }
            return scenario;
        }

        private static void addStock(Map<ItemKey, Long> stock, ItemStack prototype, long amount) {
            ItemKey key = ItemKey.of(prototype);
            Long current = stock.get(key);
            stock.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }
    }
}
