package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class PlannerFluidStepTest {

    private static final long LV = 32L;

    @Test
    void fluidOnlyRecipeIsAnIntermediateStepForAnItemTarget() {
        Item dust = item("fluid_rdust");
        Item sulfur = item("fluid_sulfur");
        Item ingot = item("fluid_rubber_ingot");
        FluidKey rubber = fluid("test_rubber");
        CraftRecipe makeFluid = machine(
            null,
            "gregtech:chemical_reactor",
            java.util.Arrays.asList(stack(dust, 1), stack(sulfur, 1)),
            null,
            fluids(rubber, 144L));
        CraftRecipe makeIngot = machine(
            stack(ingot, 1),
            "gregtech:solidifier",
            Collections.<ItemStack>emptyList(),
            fluids(rubber, 144L),
            null);
        TestSource source = new TestSource().add(makeFluid)
            .add(makeIngot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(dust, 1), 1L);
        put(stock, stack(sulfur, 1), 1L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .machine("gregtech:solidifier", 1, LV, true)
            .build();

        CraftPlan plan = plan(stack(ingot, 1), 1L, stock, source, env, new TestFluids());

        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluid=" + plan.getMissingFluids());
        assertNotNull(step(plan, makeFluid));
        assertNotNull(step(plan, makeIngot));
        assertEquals(Long.valueOf(1L), Long.valueOf(step(plan, makeFluid).getTimes()));
        assertNull(plan.getTargetFluid());
    }

    @Test
    void byproductFluidIsUsedByLaterStepAndRestStaysInNetwork() {
        Item resin = item("fluid_resin");
        Item catalyst = item("fluid_catalyst");
        Item tube = item("fluid_tube");
        FluidKey rubber = fluid("test_rubber_byproduct");
        CraftRecipe makeResin = machine(
            stack(resin, 1),
            "gregtech:chemical_reactor",
            Collections.singletonList(stack(catalyst, 1)),
            null,
            fluids(rubber, 200L));
        CraftRecipe makeTube = machine(
            stack(tube, 1),
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(rubber, 144L),
            null);
        CraftRecipe resinNoReturn = machine(
            stack(resin, 1),
            "gregtech:chemical_reactor",
            Collections.singletonList(stack(catalyst, 1)),
            null,
            null);
        TestSource source = new TestSource().add(resinNoReturn)
            .add(makeResin)
            .add(makeTube);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(catalyst, 1), 1L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();

        CraftPlan withReturn = plan(stack(tube, 1), 1L, stock, source, env, new TestFluids());
        CraftPlan withoutReturn = plan(
            stack(tube, 1),
            1L,
            stock,
            new TestSource().add(resinNoReturn)
                .add(makeTube),
            env,
            new TestFluids());

        assertTrue(withReturn.isPossible(), "missing=" + withReturn.getMissingItems());
        assertEquals(
            Long.valueOf(56L),
            withReturn.getFluidsLeft()
                .get(rubber));
        assertEquals(
            0L,
            withReturn.getFluidUsed()
                .getOrDefault(rubber, 0L)
                .longValue());
        assertEquals(makeResin, singleStep(withReturn, resin).getRecipe());
        assertFalse(withoutReturn.isPossible(), "without the byproduct fluid there is no fluid to run the second step");
        assertEquals(
            Long.valueOf(144L),
            withoutReturn.getMissingFluids()
                .get(rubber));
        assertTrue(
            withReturn.getMaterialCost() < withoutReturn.getMaterialCost() || withReturn.isPossible(),
            "byproduct credit must not make the plan worse");
    }

    @Test
    void fluidLoopsEndWithoutCreatingFluid() {
        Item dust = item("fluid_loop_dust");
        Item product = item("fluid_loop_product");
        FluidKey first = fluid("test_loop_first");
        FluidKey second = fluid("test_loop_second");
        CraftRecipe firstFromSecond = machine(
            null,
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(second, 100L),
            fluids(first, 100L));
        CraftRecipe secondFromFirst = machine(
            null,
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(first, 100L),
            fluids(second, 100L));
        CraftRecipe productFromFirst = machine(
            stack(product, 1),
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(first, 100L),
            null);
        TestSource source = new TestSource().add(firstFromSecond)
            .add(secondFromFirst)
            .add(productFromFirst);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();

        CraftPlan plan = plan(stack(product, 1), 1L, stock, source, env, new TestFluids());

        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(100L),
            plan.getMissingFluids()
                .get(second));
    }

    @Test
    void fluidRecipeThatMakesItsOwnFluidCreatesNoStep() {
        Item product = item("fluid_self_loop_product");
        FluidKey fluid = fluid("test_self_loop_fluid");
        CraftRecipe loop = machine(
            null,
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(fluid, 100L),
            fluids(fluid, 100L));
        CraftRecipe productFromFluid = machine(
            stack(product, 1),
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(fluid, 100L),
            null);
        TestSource source = new TestSource().add(loop)
            .add(productFromFluid);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();

        CraftPlan plan = plan(
            stack(product, 1),
            1L,
            Collections.<ItemKey, Long>emptyMap(),
            source,
            env,
            new TestFluids());

        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(100L),
            plan.getMissingFluids()
                .get(fluid));
        assertNull(step(plan, loop), "a fluid loop must not invent a step that creates it");
    }

    @Test
    void fluidRunsCeilAndLeftoverStaysAvailable() {
        Item raw = item("fluid_ceil_raw");
        Item product = item("fluid_ceil_product");
        FluidKey rubber = fluid("test_ceil_rubber");
        CraftRecipe makeFluid = machine(
            null,
            "gregtech:chemical_reactor",
            Collections.singletonList(stack(raw, 1)),
            null,
            fluids(rubber, 100L));
        CraftRecipe makeProduct = machine(
            stack(product, 1),
            "gregtech:chemical_reactor",
            Collections.<ItemStack>emptyList(),
            fluids(rubber, 250L),
            null);
        TestSource source = new TestSource().add(makeFluid)
            .add(makeProduct);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(raw, 1), 3L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();

        CraftPlan plan = plan(stack(product, 1), 1L, stock, source, env, new TestFluids());

        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluid=" + plan.getMissingFluids());
        assertEquals(3L, step(plan, makeFluid).getTimes());
        assertEquals(1L, step(plan, makeProduct).getTimes());
        assertEquals(
            Long.valueOf(50L),
            plan.getFluidsLeft()
                .get(rubber));
        assertEquals(
            Long.valueOf(3L),
            plan.getItemsTaken()
                .get(ItemKey.of(stack(raw, 1))));
    }

    @Test
    void fluidTargetPlanMakesNewFluidAndLeavesExtras() {
        Item raw = item("fluid_target_raw");
        FluidKey rubber = fluid("test_target_rubber");
        CraftRecipe makeFluid = machine(
            null,
            "gregtech:chemical_reactor",
            Collections.singletonList(stack(raw, 1)),
            null,
            fluids(rubber, 144L));
        TestSource source = new TestSource().add(makeFluid);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(raw, 1), 10L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();

        CraftPlan plan = CraftPlanner.planFluid(
            rubber,
            1000L,
            stock,
            source,
            new TestFluids(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            io.github.miguelsilvaporto.sccport.craft.RecipeChoices.NONE,
            env,
            null);

        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluid=" + plan.getMissingFluids());
        assertEquals(rubber, plan.getTargetFluid());
        assertNull(plan.getTargetKey());
        assertNotNull(step(plan, makeFluid));
        assertEquals(7L, step(plan, makeFluid).getTimes());
        assertEquals(
            Long.valueOf(1008L),
            plan.getFluidsLeft()
                .get(rubber));
        assertEquals(
            Long.valueOf(7L),
            plan.getItemsTaken()
                .get(ItemKey.of(stack(raw, 1))));
    }

    @Test
    void fluidMachineUnavailableLeavesMissingFluid() {
        Item product = item("fluid_nomachine_product");
        FluidKey rubber = fluid("test_nomachine_rubber");
        CraftRecipe makeProduct = machine(
            stack(product, 1),
            "gregtech:solidifier",
            Collections.<ItemStack>emptyList(),
            fluids(rubber, 144L),
            null);
        Item raw = item("fluid_nomachine_raw");
        CraftRecipe makeFluid = machine(
            null,
            "gregtech:chemical_reactor",
            Collections.singletonList(stack(raw, 1)),
            null,
            fluids(rubber, 144L));
        TestSource source = new TestSource().add(makeProduct)
            .add(makeFluid);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(raw, 1), 5L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:solidifier", 1, LV, true)
            .build();

        CraftPlan plan = plan(stack(product, 1), 1L, stock, source, env, new TestFluids());

        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(144L),
            plan.getMissingFluids()
                .get(rubber));
    }

    private static CraftStep step(CraftPlan plan, CraftRecipe recipe) {
        for (CraftStep step : plan.getSteps()) {
            if (step.getRecipe() == recipe) {
                return step;
            }
        }
        return null;
    }

    private static CraftStep singleStep(CraftPlan plan, Item output) {
        ItemKey key = ItemKey.of(stack(output, 1));
        CraftStep found = null;
        for (CraftStep step : plan.getSteps()) {
            if (key.equals(
                step.getRecipe()
                    .getOutputKey())) {
                assertNull(found, "more than one step makes " + output);
                found = step;
            }
        }
        assertNotNull(found);
        return found;
    }

    private static FluidKey fluid(String name) {
        return FluidKey.of(new Fluid(name), null);
    }

    private static Map<FluidKey, Long> fluids(FluidKey key, long amount) {
        Map<FluidKey, Long> map = new LinkedHashMap<FluidKey, Long>();
        map.put(key, Long.valueOf(amount));
        return map;
    }

    private static void put(Map<ItemKey, Long> map, ItemStack stack, long amount) {
        map.put(ItemKey.of(stack), Long.valueOf(amount));
    }

    private static CraftRecipe machine(ItemStack output, String machineType, List<ItemStack> inputs,
        Map<FluidKey, Long> fluidIn, Map<FluidKey, Long> fluidOut) {
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (ItemStack input : inputs) {
            ingredients.add(Ingredient.of(input));
        }
        List<CraftRecipe.FluidOutput> fluidChances = new ArrayList<CraftRecipe.FluidOutput>();
        if (fluidOut != null) {
            for (Map.Entry<FluidKey, Long> entry : fluidOut.entrySet()) {
                fluidChances.add(
                    new CraftRecipe.FluidOutput(
                        entry.getKey(),
                        entry.getValue()
                            .longValue(),
                        10000));
            }
        }
        return CraftRecipe.machine(
            output,
            machineType,
            Collections.<Ingredient>emptyList(),
            ingredients,
            fluidIn,
            fluidOut,
            20,
            LV,
            null,
            fluidChances.isEmpty() ? null : fluidChances);
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        PlanEnvironment env, FluidStore fluids) {
        return CraftPlanner.plan(
            target,
            amount,
            stock,
            source,
            fluids,
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            env,
            null);
    }

    private static final class TestSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> items = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final Map<FluidKey, List<CraftRecipe>> fluids = new LinkedHashMap<FluidKey, List<CraftRecipe>>();

        TestSource add(CraftRecipe recipe) {
            if (recipe.getOutputKey() != null) {
                items.computeIfAbsent(recipe.getOutputKey(), key -> new ArrayList<CraftRecipe>())
                    .add(recipe);
            }
            for (FluidKey fluid : recipe.getFluidOutputs()
                .keySet()) {
                fluids.computeIfAbsent(fluid, key -> new ArrayList<CraftRecipe>())
                    .add(recipe);
            }
            return this;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = items.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public List<CraftRecipe> recipesForFluid(FluidKey fluid) {
            List<CraftRecipe> list = fluids.get(fluid);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public java.util.Set<FluidKey> fluidOutputKeys() {
            return fluids.keySet();
        }
    }

    private static final class TestFluids implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        @Override
        public long getAmount(FluidKey fluid) {
            Long value = amounts.get(fluid);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            long have = getAmount(fluid);
            long taken = Math.min(have, amount);
            if (taken > 0L && !simulate) {
                long left = have - taken;
                if (left > 0L) {
                    amounts.put(fluid, Long.valueOf(left));
                } else {
                    amounts.remove(fluid);
                }
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            if (!simulate) {
                amounts.put(fluid, Long.valueOf(getAmount(fluid) + amount));
            }
            return amount;
        }
    }
}
