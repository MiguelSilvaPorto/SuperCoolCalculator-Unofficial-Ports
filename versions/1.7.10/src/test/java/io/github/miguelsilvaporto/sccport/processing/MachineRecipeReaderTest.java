package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.fluidStack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

/** Reads real GTRecipe objects through the compact model and counts every bucket exactly once. */
class MachineRecipeReaderTest {

    private static final String TYPE = "gregtech:gt.recipe.test";
    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @AfterEach
    void clearCatalogs() {
        MachineRecipeCatalog.clear();
    }

    @Test
    void multiOutputRecipeIsOneModelWithEveryGuaranteedOutputAsItsOwnTarget() throws Exception {
        Item input = item("multi_in");
        Item outA = item("multi_a");
        Item outB = item("multi_b");
        Item outC = item("multi_c");
        Item chanceD = item("multi_d");
        Object recipe = gtRecipe(
            new ItemStack[] { stack(input, 2) },
            new ItemStack[] { stack(outA, 1), stack(outB, 2), stack(outC, 1), stack(chanceD, 1), stack(outA, 1) },
            new int[] { 10000, 10000, 10000, 5000, 5000 },
            null,
            null,
            null);
        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(recipe), TYPE, "test");
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(1L, stats.raw());
        assertEquals(1L, stats.itemRecipes());
        assertEquals(3L, stats.itemTargets());
        assertEquals(1L, stats.multiOutput());
        assertEquals(1L, stats.chanceOutputRecipes());
        assertEquals(0L, stats.refusedTotal());
        assertTrue(stats.balanced(), stats.summary());
        assertEquals(
            1,
            read.models()
                .size());
        MachineRecipe model = read.models()
            .get(0);
        assertEquals(5, model.itemOutputCount());

        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        assertEquals(1, index.modelCount());
        assertEquals(3, index.recipeCount());
        List<CraftRecipe> aRecipes = index.recipesFor(key(outA));
        List<CraftRecipe> bRecipes = index.recipesFor(key(outB));
        List<CraftRecipe> cRecipes = index.recipesFor(key(outC));
        assertEquals(1, aRecipes.size());
        assertEquals(1, bRecipes.size());
        assertEquals(1, cRecipes.size());
        assertEquals(
            2,
            bRecipes.get(0)
                .getOutputCount());
        assertTrue(
            index.recipesFor(key(chanceD))
                .isEmpty(),
            "chance output is not a promised target");
        assertSame(
            model,
            index.models()
                .get(0));

        List<TaughtRecipe> views = MachineRecipeViews.taughtRecipes(model);
        assertEquals(3, views.size());
        List<ItemKey> targets = new ArrayList<ItemKey>();
        for (TaughtRecipe view : views) {
            targets.add(view.output());
            assertEquals(
                4,
                view.byproducts()
                    .size(),
                "other outputs and chance outputs are shown as byproducts");
            boolean sawChanceD = false;
            boolean sawChanceSameItem = false;
            for (RecipeByproduct byproduct : view.byproducts()) {
                if (byproduct.item()
                    .equals(key(chanceD))) {
                    assertEquals(5000, byproduct.chance());
                    sawChanceD = true;
                } else if (byproduct.item()
                    .equals(key(outA))) {
                        if (byproduct.chance() == 5000) {
                            sawChanceSameItem = true;
                        }
                    } else {
                        assertEquals(10000, byproduct.chance());
                    }
            }
            assertTrue(sawChanceD);
            assertTrue(sawChanceSameItem);
        }
        assertTrue(targets.contains(key(outA)));
        assertTrue(targets.contains(key(outB)));
        assertTrue(targets.contains(key(outC)));

        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(input), 2L);
        CraftPlan plan = CraftPlanner.plan(
            stack(outB, 2),
            2L,
            stock,
            index,
            io.github.miguelsilvaporto.sccport.craft.FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), String.valueOf(plan.getMissingItems()));
        assertEquals(
            1L,
            plan.getSteps()
                .size());
        assertEquals(
            1L,
            plan.getSteps()
                .get(0)
                .getTimes());
    }

    @Test
    void hiddenRealRecipesAreIncludedWhileFakeAndDisabledRecipesAreCounted() throws Exception {
        Item input = item("hidden_in");
        Item hiddenOut = item("hidden_out");
        Item fakeOut = item("fake_out");
        Item disabledOut = item("disabled_out");
        Object hidden = gtRecipe(
            new ItemStack[] { stack(input, 1) },
            new ItemStack[] { stack(hiddenOut, 1) },
            null,
            null,
            null,
            null);
        set(hidden, "mHidden", Boolean.TRUE);
        Object fake = gtRecipe(
            new ItemStack[] { stack(input, 1) },
            new ItemStack[] { stack(fakeOut, 1) },
            null,
            null,
            null,
            null);
        set(fake, "mFakeRecipe", Boolean.TRUE);
        Object disabled = gtRecipe(
            new ItemStack[] { stack(input, 1) },
            new ItemStack[] { stack(disabledOut, 1) },
            null,
            null,
            null,
            null);
        set(disabled, "mEnabled", Boolean.FALSE);

        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Arrays.asList(hidden, fake, disabled), TYPE, "test");
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(3L, stats.raw());
        assertEquals(1L, stats.itemRecipes());
        assertEquals(1L, stats.hidden());
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.FAKE));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.DISABLED));
        assertTrue(stats.balanced(), stats.summary());
        assertEquals(
            1,
            read.models()
                .size());
        assertTrue(
            read.models()
                .get(0)
                .hidden());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        assertEquals(
            1,
            index.recipesFor(key(hiddenOut))
                .size());
        assertTrue(
            index.recipesFor(key(fakeOut))
                .isEmpty());
        assertTrue(
            index.recipesFor(key(disabledOut))
                .isEmpty());
    }

    @Test
    void everyRefusalReasonIsCountedAndNothingIsDroppedSilently() throws Exception {
        Item in = item("refuse_in");
        Item out = item("refuse_out");
        Fluid water = new Fluid("scc_refuse_water");
        FluidNames.nameOf(water);
        FluidStack tooMuch = fluidStack(water, RecipeFluid.MAX_AMOUNT + 1);

        Object fake = gtRecipe(
            new ItemStack[] { stack(in, 1) },
            new ItemStack[] { stack(out, 1) },
            null,
            null,
            null,
            null);
        set(fake, "mFakeRecipe", Boolean.TRUE);
        Object disabled = gtRecipe(
            new ItemStack[] { stack(in, 1) },
            new ItemStack[] { stack(out, 1) },
            null,
            null,
            null,
            null);
        set(disabled, "mEnabled", Boolean.FALSE);
        Object noInput = gtRecipe(null, new ItemStack[] { stack(out, 1) }, null, null, null, null);
        Object noOutput = gtRecipe(new ItemStack[] { stack(in, 1) }, null, null, null, null, null);
        Object inputChance = gtRecipe(
            new ItemStack[] { stack(in, 1) },
            new ItemStack[] { stack(out, 1) },
            null,
            null,
            new int[] { 5000 },
            null);
        Object fluidInputChance = gtRecipe(
            null,
            new ItemStack[] { stack(out, 1) },
            null,
            null,
            null,
            new FluidStack[] { fluidStack(water, 10) });
        set(fluidInputChance, "mFluidInputChances", new int[] { 5000 });
        Object special = gtRecipe(
            new ItemStack[] { stack(in, 1) },
            new ItemStack[] { stack(out, 1) },
            null,
            null,
            null,
            null);
        set(special, "mSpecialValue", Integer.valueOf(-200));
        Object fluidInAmount = gtRecipe(
            null,
            new ItemStack[] { stack(out, 1) },
            null,
            null,
            null,
            new FluidStack[] { tooMuch });
        Object fluidOutAmount = gtRecipe(
            new ItemStack[] { stack(in, 1) },
            null,
            null,
            new FluidStack[] { fluidStack(water, RecipeFluid.MAX_AMOUNT + 1) },
            null,
            null);
        Object alternates = gtRecipeWithAlt(
            new ItemStack[] { stack(in, 1), stack(in, 1) },
            new ItemStack[] { stack(out, 1) });
        ItemStack[] firstAlts = new ItemStack[65];
        ItemStack[] secondAlts = new ItemStack[65];
        for (int i = 0; i < 65; i++) {
            firstAlts[i] = stack(in, 1, i);
            secondAlts[i] = stack(in, 1, i + 1);
        }
        set(alternates, "mOreDictAlt", new ItemStack[][] { firstAlts, secondAlts });
        MalformedRecipe malformed = new MalformedRecipe();

        List<Object> recipes = Arrays.asList(
            fake,
            disabled,
            noInput,
            noOutput,
            inputChance,
            fluidInputChance,
            special,
            fluidInAmount,
            fluidOutAmount,
            alternates,
            malformed);
        MachineRecipeReadResult read = GregTechRecipeReader.readRecipes(recipes, TYPE, "test");
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(recipes.size(), stats.raw());
        assertEquals(0L, stats.itemRecipes());
        assertEquals(0L, stats.fluidOnly());
        assertEquals(0L, stats.chanceOnly());
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.FAKE));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.DISABLED));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.NO_INPUT));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.NO_OUTPUT));
        assertEquals(2L, stats.refused(MachineRecipeStats.Refusal.INPUT_CHANCE));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.SPECIAL_REQUIREMENT));
        assertEquals(2L, stats.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.ALTERNATIVE_LIMIT));
        assertEquals(1L, stats.refused(MachineRecipeStats.Refusal.MALFORMED));
        assertEquals(recipes.size(), stats.refusedTotal());
        assertTrue(stats.balanced(), stats.summary());
        assertTrue(
            read.models()
                .isEmpty());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        assertEquals(0, index.recipeCount());
        assertTrue(
            index.outputKeys()
                .isEmpty());
    }

    @Test
    void alternativeItemAndFluidInputsBecomeConcretePlannableVariants() throws Exception {
        Item inputA = item("alt_in_a");
        Item inputB = item("alt_in_b");
        Item output = item("alt_out");
        Fluid water = new Fluid("scc_alt_water");
        FluidNames.nameOf(water);
        Fluid lava = new Fluid("scc_alt_lava");
        FluidNames.nameOf(lava);
        Object recipe = gtRecipeWithAlt(new ItemStack[] { stack(inputA, 1) }, new ItemStack[] { stack(output, 2) });
        set(recipe, "mOreDictAlt", new ItemStack[][] { { stack(inputA, 1), stack(inputB, 1) } });
        FluidStack waterStack = fluidStack(water, 100);
        FluidStack lavaStack = fluidStack(lava, 250);
        set(recipe, "mFluidInputs", new FluidStack[] { waterStack });
        set(recipe, "mAltFluidInputs", new FluidStack[][] { { waterStack, lavaStack } });

        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(recipe), TYPE, "test");
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(1L, stats.raw());
        assertEquals(1L, stats.itemRecipes());
        assertEquals(1L, stats.alternatives());
        assertTrue(stats.balanced(), stats.summary());
        assertEquals(
            1,
            read.models()
                .size());
        MachineRecipe model = read.models()
            .get(0);
        assertEquals(
            2,
            model.itemInput(0)
                .choiceCount());
        assertEquals(
            2,
            model.fluidInput(0)
                .choiceCount());
        assertEquals(4L, model.variantCount());

        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        List<CraftRecipe> variants = index.recipesFor(key(output));
        assertEquals(4, variants.size());
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey lavaKey = FluidKey.of(lava, null);
        CraftRecipe chosen = null;
        for (CraftRecipe variant : variants) {
            assertEquals(2, variant.getOutputCount());
            boolean hasB = false;
            for (Ingredient ingredient : variant.getIngredients()) {
                if (key(inputB).equals(
                    ItemKey.of(
                        ingredient.getAccepted()
                            .get(0)))) {
                    hasB = true;
                }
            }
            if (hasB && variant.getFluidInputs()
                .containsKey(lavaKey)) {
                chosen = variant;
                assertEquals(
                    250L,
                    variant.getFluidInputs()
                        .get(lavaKey)
                        .longValue());
                assertFalse(
                    variant.getFluidInputs()
                        .containsKey(waterKey));
            }
        }
        assertNotNull(chosen, "the second item and second fluid alternative must be a concrete variant");
        TaughtRecipe rebuilt = MachineRecipes.fromCraftRecipe(chosen);
        assertNotNull(rebuilt);
        assertEquals(
            key(inputB),
            rebuilt.ingredients()
                .get(0)
                .item());
        assertEquals(
            1,
            rebuilt.fluidIngredients()
                .size());
        assertEquals(
            lavaKey,
            rebuilt.fluidIngredients()
                .get(0)
                .fluid());
        assertEquals(
            250,
            rebuilt.fluidIngredients()
                .get(0)
                .amount());

        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(inputB), 1L);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(lavaKey, 250L);
        CraftPlan plan = CraftPlanner.plan(stack(output, 2), 2L, stock, index, fluids, FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing items " + plan.getMissingItems() + " fluids " + plan.getMissingFluids());
        assertEquals(
            250L,
            plan.getFluidUsed()
                .get(lavaKey)
                .longValue());
        assertFalse(
            plan.getFluidUsed()
                .containsKey(waterKey));
        assertEquals(
            1L,
            plan.getItemsTaken()
                .get(key(inputB))
                .longValue());
    }

    /** What the machine step needs must survive the way recipe, plan view, machine step. */
    @Test
    void circuitSpecialItemAndByproductsReachTheMachineStep() throws Exception {
        Item input = item("carry_in");
        Item output = item("carry_out");
        Item dust = item("carry_dust");
        Item mould = item("carry_mould");
        Item circuit = item("programmed_circuit");
        Item lens = item("carry_lens");
        Fluid sure = new Fluid("scc_carry_sure");
        Fluid maybe = new Fluid("scc_carry_maybe");
        FluidNames.nameOf(sure);
        FluidNames.nameOf(maybe);
        Object recipe = gtRecipe(
            new ItemStack[] { stack(input, 1), stack(mould, 0), stack(circuit, 0, 4) },
            new ItemStack[] { stack(output, 1), stack(dust, 2), stack(dust, 1) },
            new int[] { 10000, 10000, 5000 },
            new FluidStack[] { fluidStack(sure, 100), fluidStack(maybe, 50) },
            null,
            null);
        set(recipe, "mFluidOutputChances", new int[] { 10000, 2500 });
        set(recipe, "mSpecialItems", stack(lens, 1));
        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(recipe), TYPE, "carry");
        CraftRecipe view = MachineRecipeIndex.ofModels(read.models())
            .recipesFor(key(output))
            .get(0);
        assertEquals(key(circuit, 4), ItemKey.of(view.getCircuit()));
        assertTrue(view.isCircuitFree(), "a machine with the circuit set on it needs no circuit item");
        assertEquals(key(lens), ItemKey.of(view.getSpecialItem()));
        for (Ingredient tool : view.getTools()) {
            assertFalse(tool.matches(stack(circuit, 1, 4)), "the circuit is not a second time among the tools");
        }

        TaughtRecipe step = MachineRecipes.fromCraftRecipe(view);
        assertEquals(key(circuit, 4), step.circuit());
        assertEquals(key(lens), step.specialItem());
        assertEquals(Collections.singleton(key(mould)), new java.util.HashSet<ItemKey>(step.toolKeys()));
        assertEquals(
            1,
            step.byproducts()
                .size());
        assertEquals(
            key(dust),
            step.byproducts()
                .get(0)
                .item());
        assertEquals(
            3,
            step.byproducts()
                .get(0)
                .count(),
            "sure and chance amounts of the same item are one limit");
        Map<FluidKey, Integer> fluids = new LinkedHashMap<FluidKey, Integer>();
        for (RecipeFluid fluid : step.fluidOutputs()) {
            fluids.put(fluid.fluid(), Integer.valueOf(fluid.amount()));
        }
        assertEquals(Integer.valueOf(100), fluids.get(FluidKey.of(sure, null)));
        assertEquals(Integer.valueOf(50), fluids.get(FluidKey.of(maybe, null)));
        assertFalse(
            view.getFluidOutputs()
                .containsKey(FluidKey.of(maybe, null)),
            "the plan never promises a fluid made by chance");
    }

    @Test
    void fluidOnlyAndChanceOnlyRecipesStayInModelsWithoutItemTargets() throws Exception {
        Item input = item("fluid_in");
        Fluid water = new Fluid("scc_fluid_only_water");
        FluidNames.nameOf(water);
        FluidKey waterKey = FluidKey.of(water, null);
        Item chanceOut = item("only_chance_out");
        Item mixedOut = item("mixed_out");

        Object fluidOnly = gtRecipe(null, null, null, new FluidStack[] { fluidStack(water, 500) }, null, null);
        set(fluidOnly, "mInputs", new ItemStack[] { stack(input, 1) });
        Object chanceOnly = gtRecipe(
            new ItemStack[] { stack(input, 1) },
            new ItemStack[] { stack(chanceOut, 1) },
            new int[] { 5000 },
            null,
            null,
            null);
        Object mixed = gtRecipe(
            new ItemStack[] { stack(input, 1) },
            new ItemStack[] { stack(mixedOut, 1) },
            new int[] { 10000 },
            new FluidStack[] { fluidStack(water, 500) },
            null,
            null);
        set(mixed, "mFluidOutputChances", new int[] { 5000 });

        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Arrays.asList(fluidOnly, chanceOnly, mixed), TYPE, "test");
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(3L, stats.raw());
        assertEquals(1L, stats.itemRecipes());
        assertEquals(1L, stats.fluidOnly());
        assertEquals(1L, stats.chanceOnly());
        assertEquals(1L, stats.fluidOutputRecipes());
        assertEquals(2L, stats.chanceOutputRecipes());
        assertTrue(stats.balanced(), stats.summary());
        assertEquals(
            3,
            read.models()
                .size());

        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        assertEquals(1, index.recipeCount());
        assertEquals(
            1,
            index.recipesFor(key(mixedOut))
                .size());
        assertTrue(
            index.recipesFor(key(chanceOut))
                .isEmpty());
        assertEquals(
            1,
            index.fluidOutputKeys()
                .size());
        assertEquals(
            2,
            index.modelsForFluid(waterKey)
                .size(),
            "fluid-only and mixed recipes are keyed by fluid");
        MachineRecipe fluidModel = null;
        MachineRecipe chanceModel = null;
        MachineRecipe mixedModel = null;
        for (MachineRecipe model : read.models()) {
            if (!model.hasGuaranteedItemOutput() && model.hasAnyFluidOutput()) {
                fluidModel = model;
            } else if (!model.hasGuaranteedItemOutput() && model.hasChanceItemOutput()) {
                chanceModel = model;
            } else if (model.hasGuaranteedItemOutput() && model.hasChanceFluidOutput()) {
                mixedModel = model;
            }
        }
        assertNotNull(fluidModel);
        assertTrue(fluidModel.hasGuaranteedFluidOutput());
        assertEquals(
            500,
            fluidModel.fluidOutput(0)
                .amount());
        assertNotNull(chanceModel);
        assertEquals(
            5000,
            chanceModel.itemOutput(0)
                .chance());
        assertNotNull(mixedModel);
        assertTrue(mixedModel.hasChanceFluidOutput());
        assertTrue(
            MachineRecipeViews.taughtRecipes(chanceModel)
                .isEmpty());
        List<CraftRecipe> mixedViews = index.recipesFor(key(mixedOut));
        assertTrue(
            mixedViews.get(0)
                .getFluidOutputs()
                .isEmpty(),
            "a 50% fluid output is never promised");
    }

    @Test
    void recipeWithOnlyChanceFluidOutputIsStillCountedAsFluidOnly() throws Exception {
        Item input = item("fluid_chance_in");
        Fluid water = new Fluid("scc_fluid_chance_water");
        FluidNames.nameOf(water);
        Object recipe = gtRecipe(null, null, null, new FluidStack[] { fluidStack(water, 100) }, null, null);
        set(recipe, "mInputs", new ItemStack[] { stack(input, 1) });
        set(recipe, "mFluidOutputChances", new int[] { 2500 });
        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(recipe), TYPE, "test");
        assertEquals(
            1L,
            read.stats()
                .fluidOnly());
        assertEquals(
            1L,
            read.stats()
                .fluidChanceOnly());
        assertTrue(
            read.stats()
                .balanced());
        assertEquals(
            2500,
            read.models()
                .get(0)
                .fluidOutput(0)
                .chance());
    }

    private static Object gtRecipe(ItemStack[] inputs, ItemStack[] outputs, int[] outputChances, FluidStack[] fluidOut,
        int[] inputChances, FluidStack[] fluidIn) throws Exception {
        Class<?> recipeClass = Class.forName("gregtech.api.util.GTRecipe");
        Object recipe = UNSAFE.allocateInstance(recipeClass);
        set(recipe, "mInputs", inputs);
        set(recipe, "mOutputs", outputs);
        set(recipe, "mOutputChances", outputChances);
        set(recipe, "mFluidOutputs", fluidOut);
        set(recipe, "mFluidInputs", fluidIn);
        set(recipe, "mInputChances", inputChances);
        set(recipe, "mOutputChances", outputChances);
        set(recipe, "mFluidInputChances", null);
        set(recipe, "mFluidOutputChances", null);
        set(recipe, "mAltFluidInputs", null);
        set(recipe, "mEnabled", Boolean.TRUE);
        set(recipe, "mHidden", Boolean.FALSE);
        set(recipe, "mFakeRecipe", Boolean.FALSE);
        set(recipe, "mSpecialValue", Integer.valueOf(0));
        set(recipe, "mDuration", Integer.valueOf(20));
        set(recipe, "mEUt", Integer.valueOf(30));
        return recipe;
    }

    private static Object gtRecipeWithAlt(ItemStack[] inputs, ItemStack[] outputs) throws Exception {
        Class<?> recipeClass = Class.forName("gregtech.api.util.GTRecipe$GTRecipe_WithAlt");
        Object recipe = UNSAFE.allocateInstance(recipeClass);
        set(recipe, "mInputs", inputs);
        set(recipe, "mOutputs", outputs);
        set(recipe, "mEnabled", Boolean.TRUE);
        set(recipe, "mHidden", Boolean.FALSE);
        set(recipe, "mFakeRecipe", Boolean.FALSE);
        set(recipe, "mSpecialValue", Integer.valueOf(0));
        set(recipe, "mDuration", Integer.valueOf(20));
        set(recipe, "mEUt", Integer.valueOf(30));
        set(recipe, "mOreDictAlt", null);
        set(recipe, "mAltFluidInputs", null);
        return recipe;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static final class MalformedRecipe {

        public Object mInputs = "not an array";
        public boolean mEnabled = true;
    }
}
