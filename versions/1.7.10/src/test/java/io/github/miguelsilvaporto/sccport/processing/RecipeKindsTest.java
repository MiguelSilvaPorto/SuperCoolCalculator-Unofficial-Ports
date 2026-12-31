package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.fluidStack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

/**
 * The recipe shapes the old recording could not carry: fluid-only inputs and outputs, cleanroom
 * and coil-heat special values, ore-dictionary and fluid alternatives, and recipes with more
 * inputs than a crafting table.
 */
class RecipeKindsTest {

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

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static int[] chanceAll(int length) {
        int[] values = new int[Math.max(0, length)];
        Arrays.fill(values, 10000);
        return values;
    }

    private static Object recipe(ItemStack[] inputs, ItemStack[] outputs, FluidStack[] fluidIn, FluidStack[] fluidOut,
        int special) {
        return recipe(inputs, outputs, fluidIn, fluidOut, special, "gregtech.api.util.GTRecipe");
    }

    private static Object recipeWithAlt(ItemStack[] inputs, ItemStack[] outputs, FluidStack[] fluidIn,
        FluidStack[] fluidOut) {
        return recipe(inputs, outputs, fluidIn, fluidOut, 0, "gregtech.api.util.GTRecipe$GTRecipe_WithAlt");
    }

    private static Object recipe(ItemStack[] inputs, ItemStack[] outputs, FluidStack[] fluidIn, FluidStack[] fluidOut,
        int special, String className) {
        try {
            Class<?> recipeClass = Class.forName(className);
            Object recipe = UNSAFE.allocateInstance(recipeClass);
            set(recipe, "mInputs", inputs);
            set(recipe, "mOutputs", outputs);
            set(recipe, "mOutputChances", outputs == null ? null : chanceAll(outputs.length));
            set(recipe, "mInputChances", inputs == null ? null : chanceAll(inputs.length));
            set(recipe, "mFluidInputs", fluidIn);
            set(recipe, "mFluidInputChances", fluidIn == null ? null : chanceAll(fluidIn.length));
            set(recipe, "mFluidOutputs", fluidOut);
            set(recipe, "mFluidOutputChances", fluidOut == null ? null : chanceAll(fluidOut.length));
            set(recipe, "mAltFluidInputs", null);
            set(recipe, "mSpecialItems", null);
            set(recipe, "mSpecialValue", Integer.valueOf(special));
            set(recipe, "mEnabled", Boolean.TRUE);
            set(recipe, "mHidden", Boolean.FALSE);
            set(recipe, "mFakeRecipe", Boolean.FALSE);
            set(recipe, "mDuration", Integer.valueOf(100));
            set(recipe, "mEUt", Integer.valueOf(30));
            if (className.endsWith("WithAlt")) {
                set(recipe, "mOreDictAlt", null);
            }
            return recipe;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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

    private static void setField(Object target, String name, Object value) {
        try {
            set(target, name, value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class FakeMap {

        public final String unlocalizedName = "gt.recipe.test";
        final Object recipe;

        FakeMap(Object recipe) {
            this.recipe = recipe;
        }

        public FakeQuery findRecipeQuery() {
            return new FakeQuery(recipe);
        }
    }

    private static final class FakeQuery {

        private final Object recipe;

        FakeQuery(Object recipe) {
            this.recipe = recipe;
        }

        public FakeQuery items(ItemStack... ignored) {
            return this;
        }

        public FakeQuery fluids(FluidStack... ignored) {
            return this;
        }

        public FakeQuery specialSlot(ItemStack ignored) {
            return this;
        }

        public FakeQuery voltage(long ignored) {
            return this;
        }

        public FakeQuery cachedRecipe(Object ignored) {
            return this;
        }

        public Object find() {
            return recipe;
        }
    }

    private static String validate(Object recipe, TaughtRecipe expected) {
        return GregTechValidation.validate(new FakeMap(recipe), expected, 128L, 128L, false, false);
    }

    private static MachineRecipe single(Object recipe, MachineRecipeReadResult read, String label) {
        assertEquals(
            1L,
            read.stats()
                .raw(),
            label + " "
                + read.stats()
                    .summary());
        assertEquals(
            1,
            read.models()
                .size(),
            label + " "
                + read.stats()
                    .summary());
        return read.models()
            .get(0);
    }

    @Test
    void fluidInputOnlyRecipeIsReadPlannedAndValidated() {
        Item out = item("fluid_in_only_out");
        Fluid water = newFluid("scc_kinds_fluid_in_water");
        Object raw = recipe(
            null,
            new ItemStack[] { stack(out, 1) },
            new FluidStack[] { fluidStack(water, 1000) },
            null,
            0);
        MachineRecipeReadResult read = GregTechRecipeReader.readRecipes(Collections.singletonList(raw), TYPE, "test");
        assertEquals(
            1L,
            read.stats()
                .itemRecipes(),
            read.stats()
                .summary());
        MachineRecipe model = single(raw, read, "fluid input only");
        assertEquals(0, model.itemInputCount());
        assertEquals(1, model.fluidInputCount());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        CraftRecipe view = index.recipesFor(key(out))
            .get(0);
        TaughtRecipe expected = MachineRecipes.fromCraftRecipe(view);
        assertNotNull(expected);
        assertTrue(
            expected.consumedPerRun()
                .isEmpty());
        assertNull(validate(raw, expected));

        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(FluidKey.of(water, null), 1000L);
        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, Collections.<ItemKey, Long>emptyMap(), index, fluids, FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            1000L,
            plan.getFluidUsed()
                .get(FluidKey.of(water, null))
                .longValue());
    }

    @Test
    void fluidOutputOnlyRecipeIsReadIndexedPlannedAndValidated() {
        Item raw = item("fluid_out_only_in");
        Item out = item("fluid_out_only_out");
        Fluid water = newFluid("scc_kinds_fluid_out_water");
        Object produce = recipe(
            new ItemStack[] { stack(raw, 1) },
            null,
            null,
            new FluidStack[] { fluidStack(water, 500) },
            0);
        Object consume = recipe(
            null,
            new ItemStack[] { stack(out, 1) },
            new FluidStack[] { fluidStack(water, 500) },
            null,
            0);
        MachineRecipeReadResult read = GregTechRecipeReader.readRecipes(Arrays.asList(produce, consume), TYPE, "test");
        assertEquals(
            1L,
            read.stats()
                .fluidOnly(),
            read.stats()
                .summary());
        assertEquals(
            1L,
            read.stats()
                .itemRecipes(),
            read.stats()
                .summary());
        assertEquals(
            2,
            read.models()
                .size(),
            read.stats()
                .summary());
        MachineRecipe producer = read.models()
            .get(0);
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        FluidKey waterKey = FluidKey.of(water, null);
        assertTrue(
            index.fluidOutputKeys()
                .contains(waterKey));
        List<CraftRecipe> fluidViews = MachineRecipeViews.craftFluidRecipes(producer, waterKey);
        assertEquals(1, fluidViews.size());
        TaughtRecipe expected = MachineRecipes.fromCraftRecipe(fluidViews.get(0));
        assertNotNull(expected);
        assertTrue(expected.fluidOnly());
        assertEquals(500L, expected.mainFluidAmount());
        assertNull(validate(produce, expected), "a fluid-only GT recipe must validate");

        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(raw), 1L);
        CraftPlan plan = CraftPlanner.plan(
            stack(out, 1),
            1L,
            stock,
            index,
            io.github.miguelsilvaporto.sccport.craft.FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        boolean fluidStep = false;
        for (CraftStep step : plan.getSteps()) {
            fluidStep |= step.getRecipe()
                .getOutputKey() == null && waterKey.equals(
                    step.getRecipe()
                        .getFluidOutputKey());
        }
        assertTrue(fluidStep, "the fluid-only recipe must be used as a step");
    }

    @Test
    void specialValuesCleanroomLowGravityAndCoilHeatAreRead() {
        Item raw = item("special_in");
        Item out = item("special_out");
        for (int special : new int[] { -100, -200, -300, 1800 }) {
            Object rawRecipe = recipe(
                new ItemStack[] { stack(raw, 1) },
                new ItemStack[] { stack(out, 1) },
                null,
                null,
                special);
            MachineRecipeReadResult read = GregTechRecipeReader
                .readRecipes(Collections.singletonList(rawRecipe), TYPE, "test");
            assertEquals(
                0L,
                read.stats()
                    .refusedTotal(),
                "special " + special
                    + ": "
                    + read.stats()
                        .summary());
            MachineRecipe model = single(rawRecipe, read, "special " + special);
            assertEquals(special, model.specialValue());
            MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
            CraftRecipe view = index.recipesFor(key(out))
                .get(0);
            TaughtRecipe expected = MachineRecipes.fromCraftRecipe(view);
            assertNotNull(expected);
            assertNull(validate(rawRecipe, expected), "special " + special + " must validate");
        }
    }

    @Test
    void oreDictionaryAlternativeIsReadAndTheChosenItemValidates() {
        Item inputA = item("ore_alt_a");
        Item inputB = item("ore_alt_b");
        Item output = item("ore_alt_out");
        Object gtRecipe = recipeWithAlt(
            new ItemStack[] { stack(inputA, 1) },
            new ItemStack[] { stack(output, 1) },
            null,
            null);
        setField(gtRecipe, "mOreDictAlt", new ItemStack[][] { { stack(inputA, 1), stack(inputB, 1) } });
        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(gtRecipe), TYPE, "test");
        MachineRecipe model = single(gtRecipe, read, "ore alternative");
        assertEquals(
            2,
            model.itemInput(0)
                .choiceCount());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        List<CraftRecipe> variants = index.recipesFor(key(output));
        assertEquals(2, variants.size());
        CraftRecipe chosen = null;
        for (CraftRecipe variant : variants) {
            if (key(inputB).equals(
                ItemKey.of(
                    variant.getIngredients()
                        .get(0)
                        .getAccepted()
                        .get(0)))) {
                chosen = variant;
            }
        }
        assertNotNull(chosen, "the ore-dictionary alternative must be a concrete variant");
        TaughtRecipe expected = MachineRecipes.fromCraftRecipe(chosen);
        assertNotNull(expected);
        assertNull(validate(gtRecipe, expected), "the chosen ore-dictionary variant must validate");
    }

    @Test
    void fluidAlternativeIsReadAndTheChosenFluidValidates() {
        Item input = item("fluid_alt_in");
        Item output = item("fluid_alt_out");
        Fluid water = newFluid("scc_kinds_alt_water");
        Fluid lava = newFluid("scc_kinds_alt_lava");
        FluidStack waterStack = fluidStack(water, 100);
        FluidStack lavaStack = fluidStack(lava, 250);
        Object gtRecipe = recipeWithAlt(
            new ItemStack[] { stack(input, 1) },
            new ItemStack[] { stack(output, 1) },
            new FluidStack[] { waterStack },
            null);
        setField(gtRecipe, "mAltFluidInputs", new FluidStack[][] { { waterStack, lavaStack } });
        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(gtRecipe), TYPE, "test");
        MachineRecipe model = single(gtRecipe, read, "fluid alternative");
        assertEquals(
            2,
            model.fluidInput(0)
                .choiceCount());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        List<CraftRecipe> variants = index.recipesFor(key(output));
        assertEquals(2, variants.size());
        FluidKey lavaKey = FluidKey.of(lava, null);
        CraftRecipe chosen = null;
        for (CraftRecipe variant : variants) {
            if (variant.getFluidInputs()
                .containsKey(lavaKey)) {
                chosen = variant;
            }
        }
        assertNotNull(chosen, "the second fluid alternative must be a concrete variant");
        TaughtRecipe expected = MachineRecipes.fromCraftRecipe(chosen);
        assertNotNull(expected);
        assertNull(validate(gtRecipe, expected), "the chosen fluid alternative must validate");
    }

    @Test
    void lateMapsAndLateRecipesAreSeenAfterTheCatalogWasBuilt() throws Exception {
        MachineRecipeCatalog.clear();
        Class<?> recipeMapClass = Class.forName("gregtech.api.recipe.RecipeMap");
        @SuppressWarnings("unchecked")
        Map<String, Object> all = (Map<String, Object>) recipeMapClass.getField("ALL_RECIPE_MAPS")
            .get(null);
        Item out1 = item("late_map_out_1");
        Item out2 = item("late_map_out_2");
        Item out3 = item("late_map_out_3");
        Object recipe1 = recipe(
            new ItemStack[] { stack(item("late_in_1"), 1) },
            new ItemStack[] { stack(out1, 1) },
            null,
            null,
            0);
        Object recipe2 = recipe(
            new ItemStack[] { stack(item("late_in_2"), 1) },
            new ItemStack[] { stack(out2, 1) },
            null,
            null,
            0);
        Object recipe3 = recipe(
            new ItemStack[] { stack(item("late_in_3"), 1) },
            new ItemStack[] { stack(out3, 1) },
            null,
            null,
            0);
        FakeRecipeMap lateOne = new FakeRecipeMap("late.map.one");
        lateOne.recipes.add(recipe1);
        FakeRecipeMap lateTwo = new FakeRecipeMap("late.map.two");
        lateTwo.recipes.add(recipe3);
        all.put("late.map.one", lateOne);
        try {
            MachineRecipeIndex first = MachineRecipeCatalog.indexFor("gregtech:late.map.one");
            assertEquals(
                1,
                first.recipesFor(key(out1))
                    .size());
            lateOne.recipes.add(recipe2);
            MachineRecipeIndex second = MachineRecipeCatalog.indexFor("gregtech:late.map.one");
            assertEquals(
                1,
                second.recipesFor(key(out2))
                    .size(),
                "recipe added after the index was built");
            all.put("late.map.two", lateTwo);
            MachineRecipeIndex third = MachineRecipeCatalog.indexFor("gregtech:late.map.two");
            assertEquals(
                1,
                third.recipesFor(key(out3))
                    .size(),
                "recipe map registered after the catalog");
        } finally {
            all.remove("late.map.one");
            all.remove("late.map.two");
            MachineRecipeCatalog.clear();
        }
    }

    private static final class FakeRecipeMap {

        public final String unlocalizedName;
        final List<Object> recipes = new java.util.ArrayList<Object>();

        FakeRecipeMap(String unlocalizedName) {
            this.unlocalizedName = unlocalizedName;
        }

        public List<Object> getAllRecipes() {
            return recipes;
        }
    }

    @Test
    void recipeWithMoreInputsThanACraftingTableIsReadPlannedAndValidated() {
        ItemStack[] itemInputs = new ItemStack[12];
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 12; i++) {
            Item input = item("many_in_" + i);
            itemInputs[i] = stack(input, i % 3 + 1);
            stock.put(key(input), Long.valueOf(i % 3 + 1));
        }
        Fluid water = newFluid("scc_kinds_many_water");
        Fluid lava = newFluid("scc_kinds_many_lava");
        Item output = item("many_out");
        Object gtRecipe = recipe(
            itemInputs,
            new ItemStack[] { stack(output, 1) },
            new FluidStack[] { fluidStack(water, 100), fluidStack(lava, 50) },
            null,
            0);
        MachineRecipeReadResult read = GregTechRecipeReader
            .readRecipes(Collections.singletonList(gtRecipe), TYPE, "test");
        MachineRecipe model = single(gtRecipe, read, "many inputs");
        assertEquals(12, model.itemInputCount());
        assertEquals(2, model.fluidInputCount());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        CraftRecipe view = index.recipesFor(key(output))
            .get(0);
        TaughtRecipe expected = MachineRecipes.fromCraftRecipe(view);
        assertNotNull(expected);
        assertNull(validate(gtRecipe, expected));

        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(FluidKey.of(water, null), 100L);
        fluids.put(FluidKey.of(lava, null), 50L);
        CraftPlan plan = CraftPlanner.plan(stack(output, 1), 1L, stock, index, fluids, FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids());
        assertEquals(
            1,
            plan.getSteps()
                .size());
    }
}
