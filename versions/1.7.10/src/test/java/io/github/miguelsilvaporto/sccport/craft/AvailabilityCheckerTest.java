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

    private static boolean solverSaysAvailable(AvailabilityRecipes graph, ItemStack target, Map<ItemKey, Long> stock,
        FluidStore fluids, FluidOption option, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools) {
        AvailabilityChecker.Verdict verdict = AvailabilityChecker
            .canMake(graph, target, 1L, stock, fluids, option, seedStock, machineTools);
        assertTrue(verdict != AvailabilityChecker.Verdict.LIMIT, "test scenario hit a search limit");
        return verdict == AvailabilityChecker.Verdict.YES;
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
    void randomScenariosAgreeWithPlannerInBothDirections() {
        Random random = new Random(2026122701L);
        int yesCount = 0;
        int noCount = 0;
        int limited = 0;
        for (int scenarioIndex = 0; scenarioIndex < 220; scenarioIndex++) {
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
                        "scenario " + scenarioIndex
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
                    scenario.stock,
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
