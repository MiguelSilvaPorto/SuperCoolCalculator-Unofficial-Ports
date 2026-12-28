package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.AvailabilityChecker;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityRecipes;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderMaxPlanner;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Free ghost circuits against the integration planner/availability rules, and real circuits
 * converted from any programmed circuit in storage by GregTech's table recipe.
 */
class CircuitPlannerAvailabilityTest {

    private static final String MACHINE = "gregtech:gt.recipe.extruder";

    private static final class ReusableScrewdriver extends Item {

        ReusableScrewdriver() {
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return stack.copy();
        }
    }

    private static final class ListSource implements RecipeSource {

        private final List<CraftRecipe> recipes;

        ListSource(List<CraftRecipe> recipes) {
            this.recipes = new ArrayList<CraftRecipe>(recipes);
        }

        @Override
        public Set<ItemKey> outputKeys() {
            Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
            for (CraftRecipe recipe : recipes) {
                keys.add(recipe.getOutputKey());
            }
            return keys;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> found = new ArrayList<CraftRecipe>();
            for (CraftRecipe recipe : recipes) {
                if (output != null && output.equals(recipe.getOutputKey())) {
                    found.add(recipe);
                }
            }
            return found;
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> found = new ArrayList<CraftRecipe>();
            for (CraftRecipe recipe : recipes) {
                if (RecipeSource.patternMatches(pattern, recipe.getOutputKey())) {
                    found.add(recipe);
                }
            }
            return found;
        }

        @Override
        public boolean isReady() {
            return true;
        }
    }

    private static TaughtRecipe machineRecipe(Item ingot, Item plate, Item circuit) {
        return new TaughtRecipe(
            "real-circuit-machine",
            MACHINE,
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            false,
            key(circuit, 4),
            null,
            -1,
            -1);
    }

    private static CraftRecipe circuitConversion(Item circuit, Item screwdriver) {
        return CraftRecipe.of(
            stack(circuit, 1, 4),
            Arrays.asList(
                Ingredient.of(stack(circuit, 1, OreDictionary.WILDCARD_VALUE)),
                Ingredient.of(stack(screwdriver, 1))));
    }

    @Test
    void freeGhostCircuitIsNeverAnIngredientMissingOrCrafted() {
        Item ingot = item("free_plan_ingot");
        Item plate = item("free_plan_plate");
        Item circuit = item("programmed_circuit");
        Item screwdriver = new ReusableScrewdriver();
        TaughtRecipe taught = machineRecipe(ingot, plate, circuit);
        CraftRecipe conversion = circuitConversion(circuit, screwdriver);
        MachineRecipeSource source = new MachineRecipeSource(
            new ListSource(Collections.singletonList(conversion)),
            Collections.singletonList(taught));

        Map<ItemKey, Long> stockWithAnyCircuit = new LinkedHashMap<ItemKey, Long>();
        stockWithAnyCircuit.put(key(ingot), 1L);
        stockWithAnyCircuit.put(key(circuit, 1), 1L);
        stockWithAnyCircuit.put(ItemKey.of(stack(screwdriver, 1)), 1L);
        Map<ItemKey, Long> stockWithoutCircuit = new LinkedHashMap<ItemKey, Long>();
        stockWithoutCircuit.put(key(ingot), 1L);
        stockWithoutCircuit.put(ItemKey.of(stack(screwdriver, 1)), 1L);
        Set<String> free = Collections.singleton(MACHINE);

        for (Map<ItemKey, Long> stock : Arrays.asList(stockWithAnyCircuit, stockWithoutCircuit)) {
            CraftPlan freePlan = CraftPlanner.plan(
                stack(plate, 1),
                1L,
                stock,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                free);
            assertTrue(freePlan.isPossible(), "missing=" + freePlan.getMissingItems());
            assertEquals(
                1,
                freePlan.getSteps()
                    .size(),
                "no circuit table step");
            assertEquals(
                MACHINE,
                freePlan.getSteps()
                    .get(0)
                    .getRecipe()
                    .getMachineType());
            assertTrue(
                freePlan.getMissingItems()
                    .isEmpty(),
                "no circuit missing: " + freePlan.getMissingItems());
            assertFalse(
                freePlan.getItemsTaken()
                    .containsKey(key(circuit, 1)),
                "any circuit untouched");
            assertFalse(
                freePlan.getItemsTaken()
                    .containsKey(key(circuit, 4)),
                "wanted circuit untouched");
            for (CraftStep step : freePlan.getSteps()) {
                assertFalse(
                    key(circuit, 4).equals(
                        step.getRecipe()
                            .getOutputKey()),
                    "the free circuit is never crafted");
            }
        }

        // Without a selectable slot, any programmed circuit becomes the wanted real one with
        // the GregTech table recipe and the wanted circuit is left for the machine to keep.
        CraftPlan realPlan = CraftPlanner
            .plan(stack(plate, 1), 1L, stockWithAnyCircuit, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(realPlan.isPossible(), "missing=" + realPlan.getMissingItems());
        assertEquals(
            2,
            realPlan.getSteps()
                .size());
        boolean conversionStep = false;
        for (CraftStep step : realPlan.getSteps()) {
            if (conversion.equals(step.getRecipe())) {
                conversionStep = true;
            }
        }
        assertTrue(conversionStep, "the table conversion recipe is planned: " + realPlan.getSteps());
        assertEquals(
            Long.valueOf(1L),
            realPlan.getItemsTaken()
                .get(key(circuit, 1)));
        assertEquals(
            Long.valueOf(1L),
            realPlan.getItemsTaken()
                .get(key(ingot)));
        assertEquals(
            Long.valueOf(1L),
            realPlan.getItemsLeft()
                .get(ItemKey.of(stack(screwdriver, 1))),
            "the kept table tool comes back");
        assertEquals(
            Long.valueOf(1L),
            realPlan.getItemsLeft()
                .get(key(circuit, 4)));
        assertFalse(
            realPlan.getMissingItems()
                .containsKey(key(circuit, 4)),
            "missing=" + realPlan.getMissingItems());

        CraftRecipe circuit4Recipe = MachineRecipes.toCraftRecipe(taught);
        assertNotNull(circuit4Recipe);
        assertNotEquals(
            circuit4Recipe.getId(),
            MachineRecipes
                .toCraftRecipe(
                    new TaughtRecipe(
                        "other-circuit-machine",
                        MACHINE,
                        key(plate),
                        1,
                        Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
                        null,
                        null,
                        null,
                        false,
                        key(circuit, 5),
                        null,
                        -1,
                        -1))
                .getId(),
            "circuits differing only by number need different recipe identities");
        MachineRecipeSource noConversion = new MachineRecipeSource(
            RecipeSource.empty(),
            Collections.singletonList(taught));
        CraftPlan missing = CraftPlanner
            .plan(stack(plate, 1), 1L, stockWithAnyCircuit, noConversion, FluidStore.empty(), FluidOption.AUTO);
        assertFalse(missing.isPossible());
        assertTrue(
            missing.getMissingItems()
                .containsKey(key(circuit, 4)));
        assertFalse(
            missing.getMissingItems()
                .containsKey(key(circuit, 1)));
    }

    @Test
    void exactFallbackMixesAFreeCircuitMachineRecipeWithAPlainRecipe() {
        Item x = item("exact_x");
        Item y = item("exact_y");
        Item middle = item("exact_middle");
        Item circuit = item("programmed_circuit");
        CraftRecipe table = CraftRecipe.of(stack(middle, 1), Ingredient.of(stack(x, 1)));
        TaughtRecipe machine = new TaughtRecipe(
            "exact-middle-machine",
            MACHINE,
            key(middle),
            1,
            Collections.singletonList(new RecipeIngredient(key(y), 1, false)),
            null,
            null,
            null,
            false,
            key(circuit, 4),
            null,
            -1,
            -1);
        MachineRecipeSource source = new MachineRecipeSource(
            new ListSource(Collections.singletonList(table)),
            Collections.singletonList(machine));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(x), 1L);
        stock.put(key(y), 1L);
        CraftPlan plan = CraftPlanner.plan(
            stack(middle, 1),
            2L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.singleton(MACHINE));
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size(),
            "one table and one free-circuit machine step");
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(key(x)));
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(key(y)));
        assertTrue(
            plan.getMissingItems()
                .isEmpty());
        assertFalse(
            plan.getItemsTaken()
                .containsKey(key(circuit, 4)));
        CraftPlan withoutFree = CraftPlanner
            .plan(stack(middle, 1), 2L, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertFalse(withoutFree.isPossible());
        assertFalse(
            withoutFree.getMissingItems()
                .isEmpty());
    }

    @Test
    void availabilityHandlesFreeAndConvertedCircuitsIncludingTheCacheKey() {
        Item ingot = item("avail_plan_ingot");
        Item plate = item("avail_plan_plate");
        Item circuit = item("programmed_circuit");
        Item screwdriver = new ReusableScrewdriver();
        TaughtRecipe taught = machineRecipe(ingot, plate, circuit);
        CraftRecipe conversion = circuitConversion(circuit, screwdriver);
        CraftRecipe heavyTable = CraftRecipe
            .of(stack(plate, 1), Ingredient.of(stack(ingot, 1)), Ingredient.of(stack(ingot, 1)));
        MachineRecipeSource source = new MachineRecipeSource(
            new ListSource(Arrays.asList(conversion, heavyTable)),
            Collections.singletonList(taught));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);

        Map<ItemKey, Long> stockWithoutCircuit = new LinkedHashMap<ItemKey, Long>();
        stockWithoutCircuit.put(key(ingot), 1L);
        stockWithoutCircuit.put(ItemKey.of(stack(screwdriver, 1)), 1L);
        Set<ItemKey> craftable = Collections.singleton(key(plate));
        Set<String> free = Collections.singleton(MACHINE);

        assertEquals(
            AvailabilityChecker.Verdict.NO,
            AvailabilityChecker.canMake(
                graph,
                stack(plate, 1),
                1L,
                stockWithoutCircuit,
                FluidStore.empty(),
                FluidOption.AUTO,
                stockWithoutCircuit,
                Collections.<ItemKey>emptySet()));
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(plate, 1),
                1L,
                stockWithoutCircuit,
                FluidStore.empty(),
                FluidOption.AUTO,
                stockWithoutCircuit,
                Collections.<ItemKey>emptySet(),
                free));

        Map<ItemKey, Long> stockWithAnyCircuit = new LinkedHashMap<ItemKey, Long>(stockWithoutCircuit);
        stockWithAnyCircuit.put(key(circuit, 1), 1L);
        assertEquals(
            AvailabilityChecker.Verdict.YES,
            AvailabilityChecker.canMake(
                graph,
                stack(plate, 1),
                1L,
                stockWithAnyCircuit,
                FluidStore.empty(),
                FluidOption.AUTO,
                stockWithAnyCircuit,
                Collections.<ItemKey>emptySet()));

        AvailabilityChecker.Cache cache = new AvailabilityChecker.Cache();
        AvailabilityChecker.Result freeResult = AvailabilityChecker.compute(
            graph,
            stockWithoutCircuit,
            FluidStore.empty(),
            FluidOption.AUTO,
            stockWithoutCircuit,
            Collections.<ItemKey>emptySet(),
            free,
            craftable,
            Long.MAX_VALUE,
            null,
            cache);
        assertTrue(
            freeResult.getAvailable()
                .contains(key(plate)));
        AvailabilityChecker.Result noFreeResult = AvailabilityChecker.compute(
            graph,
            stockWithoutCircuit,
            FluidStore.empty(),
            FluidOption.AUTO,
            stockWithoutCircuit,
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            craftable,
            Long.MAX_VALUE,
            null,
            cache);
        assertFalse(
            noFreeResult.getAvailable()
                .contains(key(plate)),
            "the cache must not reuse a verdict for another free-circuit set");
    }

    @Test
    void fluidOnlyMachineWithAFreeCircuitFiresTheCheapClosure() {
        Item circuit = item("programmed_circuit");
        Item wire = item("fluid_free_wire");
        String type = "gregtech:gt.recipe.fluid_solidifier";
        Fluid water = new Fluid("scc_circuit_plan_water");
        FluidKey waterKey = FluidKey.of(water, null);
        Map<FluidKey, Long> fluidInputs = new LinkedHashMap<FluidKey, Long>();
        fluidInputs.put(waterKey, 100L);
        CraftRecipe recipe = CraftRecipe.machine(
            stack(wire, 1),
            type,
            Collections.<Ingredient>emptyList(),
            Collections.<Ingredient>emptyList(),
            fluidInputs,
            null,
            stack(circuit, 1, 4),
            null,
            true,
            -1,
            -1);
        ListSource source = new ListSource(Collections.singletonList(recipe));
        AvailabilityRecipes graph = AvailabilityRecipes.of(source);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 100L);
        Map<ItemKey, Long> emptyStock = new LinkedHashMap<ItemKey, Long>();
        Set<ItemKey> craftable = Collections.singleton(key(wire));

        AvailabilityChecker.Result withoutFree = AvailabilityChecker.compute(
            graph,
            emptyStock,
            fluids,
            FluidOption.AUTO,
            emptyStock,
            Collections.<ItemKey>emptySet(),
            craftable,
            Long.MAX_VALUE,
            null);
        assertFalse(
            withoutFree.getAvailable()
                .contains(key(wire)));
        AvailabilityChecker.Result withFree = AvailabilityChecker.compute(
            graph,
            emptyStock,
            fluids,
            FluidOption.AUTO,
            emptyStock,
            Collections.<ItemKey>emptySet(),
            Collections.singleton(type),
            craftable,
            Long.MAX_VALUE,
            null);
        assertTrue(
            withFree.getAvailable()
                .contains(key(wire)));
        CraftPlan plan = CraftPlanner.plan(
            stack(wire, 1),
            1L,
            emptyStock,
            source,
            fluids,
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.singleton(type));
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertTrue(
            plan.getMissingItems()
                .isEmpty());
    }

    @Test
    void orderPlanningAndMaxPlannerPassFreeCircuitsThroughWithChoicesAndCancellation() {
        Item ingot = item("order_plan_ingot");
        Item plate = item("order_plan_plate");
        Item circuit = item("programmed_circuit");
        Item screwdriver = new ReusableScrewdriver();
        TaughtRecipe taught = machineRecipe(ingot, plate, circuit);
        CraftRecipe conversion = circuitConversion(circuit, screwdriver);
        MachineRecipeSource source = new MachineRecipeSource(
            new ListSource(Collections.singletonList(conversion)),
            Collections.singletonList(taught));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        stock.put(ItemKey.of(stack(screwdriver, 1)), 1L);
        Set<String> free = Collections.singleton(MACHINE);

        CraftPlan planned = OrderPlanning.planCraft(
            stack(plate, 1),
            2,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            free,
            RecipeChoices.NONE,
            (java.util.function.BooleanSupplier) null);
        assertTrue(planned.isPossible(), "missing=" + planned.getMissingItems());
        assertTrue(
            planned.getMissingItems()
                .isEmpty());
        assertEquals(
            1,
            planned.getSteps()
                .size());
        assertFalse(
            planned.getItemsTaken()
                .containsKey(key(circuit, 4)));

        OrderMaxPlanner.Result max = OrderMaxPlanner.evaluate(
            stack(plate, 1),
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            stock,
            Collections.<ItemKey>emptySet(),
            free,
            RecipeChoices.NONE,
            (java.util.function.BooleanSupplier) null);
        assertEquals(4, max.getMaxAmount());
    }
}
