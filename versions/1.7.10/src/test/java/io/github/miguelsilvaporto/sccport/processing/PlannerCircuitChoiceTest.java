package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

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

/** Full Electronic Circuit graph with placeholders, 0/some/all machines and 60,000 recipes. */
class PlannerCircuitChoiceTest {

    private static final long LV = 32L;

    static final String[] ALL_MACHINES = new String[] { "gregtech:bender", "gregtech:wiremill", "gregtech:lathe",
        "gregtech:extruder", "gregtech:cutter", "gregtech:hammer", "gregtech:assembler", "gregtech:alloy_smelter",
        "gregtech:chemical_reactor", "gregtech:fluid_solidifier", "gregtech:extractor", "gregtech:mixer",
        "gregtech:macerator", "gregtech:compressor", "gregtech:circuit_assembler", "gregtech:electric_furnace" };

    static final class Fixture {

        final Item copper = item("circuit_copper");
        final Item tin = item("circuit_tin");
        final Item iron = item("circuit_iron");
        final Item glass = item("circuit_glass");
        final Item redstone = item("circuit_redstone");
        final Item carbon = item("circuit_carbon");
        final Item steel = item("circuit_steel");
        final Item copperWire = item("circuit_copper_wire");
        final Item vacuumTube = item("circuit_vacuum_tube");
        final Item resistor = item("circuit_resistor");
        final Item moldBall = tool("circuit_mold_ball");
        final Item circuit = item("circuit_electronic");
        final Item placeholderLV = item("dreamcraft_CircuitLV");
        final Item placeholderULV = item("dreamcraft_CircuitULV");

        final CraftRecipe wireTable;
        final CraftRecipe wireMill;
        final CraftRecipe tubeTable;
        final CraftRecipe tubeMachine;
        final CraftRecipe resistorTable;
        final CraftRecipe moldRecipe;
        final CraftRecipe circuitTable1;
        final CraftRecipe circuitTable2;
        final List<CraftRecipe> assemblers = new ArrayList<CraftRecipe>();
        final List<CraftRecipe> all = new ArrayList<CraftRecipe>();
        CraftRecipe circuitAssembler;
        CraftRecipe circuitPlaceholderAlternative;
        CraftRecipe pressLV;
        CraftRecipe pressULV;

        Fixture() {
            wireTable = table(stack(copperWire, 1), stack(copper, 1));
            wireMill = machine(
                "gregtech:wiremill",
                100,
                24,
                stack(copperWire, 2),
                Collections.singletonList(stack(copper, 1)),
                Collections.<ItemStack>emptyList(),
                null,
                null);
            tubeTable = table(stack(vacuumTube, 1), stack(glass, 1), stack(copperWire, 1));
            tubeMachine = machine(
                "gregtech:fluid_solidifier",
                60,
                24,
                stack(vacuumTube, 1),
                Collections.singletonList(stack(glass, 1)),
                Collections.singletonList(stack(moldBall, 1)),
                null,
                null);
            resistorTable = table(stack(resistor, 1), stack(copperWire, 1), stack(carbon, 1));
            moldRecipe = table(stack(moldBall, 1), stack(steel, 1), stack(steel, 1));
            circuitTable1 = table(
                stack(circuit, 1),
                stack(copperWire, 1),
                stack(copperWire, 1),
                stack(copperWire, 1),
                stack(redstone, 1));
            circuitTable2 = table(
                stack(circuit, 1),
                stack(vacuumTube, 1),
                stack(vacuumTube, 1),
                stack(resistor, 1),
                stack(copperWire, 1));
            circuitAssembler = machine(
                "gregtech:circuit_assembler",
                20,
                24,
                stack(circuit, 1),
                Collections.singletonList(stack(vacuumTube, 1)),
                Collections.<ItemStack>emptyList(),
                null,
                null);
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    100,
                    24,
                    stack(circuit, 1),
                    Collections.singletonList(stack(vacuumTube, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    120,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(vacuumTube, 1), stack(resistor, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    140,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(vacuumTube, 1), stack(vacuumTube, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    160,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(resistor, 1), stack(copperWire, 1), stack(copperWire, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    180,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(resistor, 1), stack(resistor, 1), stack(vacuumTube, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    200,
                    24,
                    stack(circuit, 1),
                    Arrays
                        .asList(stack(copperWire, 1), stack(copperWire, 1), stack(copperWire, 1), stack(vacuumTube, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    220,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(vacuumTube, 1), stack(vacuumTube, 1), stack(resistor, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    240,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(vacuumTube, 1), stack(vacuumTube, 1), stack(vacuumTube, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    260,
                    24,
                    stack(circuit, 1),
                    Arrays
                        .asList(stack(vacuumTube, 1), stack(copperWire, 1), stack(copperWire, 1), stack(copperWire, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    280,
                    24,
                    stack(circuit, 1),
                    Arrays.asList(stack(resistor, 1), stack(resistor, 1), stack(copperWire, 1), stack(copperWire, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            assemblers.add(
                machine(
                    "gregtech:assembler",
                    300,
                    24,
                    stack(circuit, 1),
                    Arrays
                        .asList(stack(copperWire, 1), stack(copperWire, 1), stack(copperWire, 1), stack(copperWire, 1)),
                    Collections.<ItemStack>emptyList(),
                    null,
                    null));
            // Recipe whose circuit slot accepts a placeholder symbol or the real vacuum tube.
            Ingredient anyCircuit = Ingredient
                .of(stack(placeholderULV, 1), stack(placeholderLV, 1), stack(vacuumTube, 1));
            circuitPlaceholderAlternative = CraftRecipe.machine(
                stack(circuit, 1),
                "gregtech:assembler",
                Collections.<Ingredient>emptyList(),
                Arrays.asList(anyCircuit, Ingredient.of(stack(copperWire, 1))),
                null,
                null,
                110,
                24L,
                null,
                null);
            // Placeholder items have one recipe in the press; press is never on the 16-machine network.
            pressLV = machine(
                "gregtech:press",
                100,
                24,
                stack(placeholderLV, 1),
                Collections.singletonList(stack(placeholderULV, 1)),
                Collections.<ItemStack>emptyList(),
                null,
                null);
            pressULV = machine(
                "gregtech:press",
                100,
                24,
                stack(placeholderULV, 1),
                Collections.singletonList(stack(placeholderLV, 1)),
                Collections.<ItemStack>emptyList(),
                null,
                null);
            all.add(wireTable);
            all.add(wireMill);
            all.add(tubeTable);
            all.add(tubeMachine);
            all.add(resistorTable);
            all.add(moldRecipe);
            all.add(circuitTable1);
            all.add(circuitTable2);
            all.addAll(assemblers);
            all.add(circuitAssembler);
            all.add(circuitPlaceholderAlternative);
            all.add(pressLV);
            all.add(pressULV);
        }

        Map<ItemKey, Long> stock() {
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            for (Item raw : new Item[] { copper, tin, iron, glass, redstone, carbon, steel }) {
                stock.put(key(raw), Long.valueOf(1000L));
            }
            return stock;
        }

        CraftPlan plan(Item target, long amount, Map<ItemKey, Long> stock, List<CraftRecipe> order,
            PlanEnvironment env) {
            return CraftPlanner.plan(
                stack(target, 1),
                amount,
                stock,
                source(order),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                env,
                null);
        }
    }

    private static PlanEnvironment noMachines() {
        return PlanEnvironment.builder()
            .noMachines()
            .build();
    }

    private static PlanEnvironment someMachines() {
        return PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, true)
            .machine("gregtech:assembler", 1, LV, true)
            .machine("gregtech:alloy_smelter", 1, LV, true)
            .build();
    }

    private static PlanEnvironment allMachines() {
        PlanEnvironment.Builder builder = PlanEnvironment.builder();
        for (String machine : ALL_MACHINES) {
            builder.machine(machine, 1, LV, true);
        }
        return builder.build();
    }

    private static List<List<CraftRecipe>> orders(Fixture fixture) {
        List<List<CraftRecipe>> orders = new ArrayList<List<CraftRecipe>>();
        orders.add(new ArrayList<CraftRecipe>(fixture.all));
        List<CraftRecipe> reversed = new ArrayList<CraftRecipe>(fixture.all);
        Collections.reverse(reversed);
        orders.add(reversed);
        // Placeholders and the differing recipes first.
        List<CraftRecipe> placeholderFirst = new ArrayList<CraftRecipe>();
        placeholderFirst.add(fixture.pressLV);
        placeholderFirst.add(fixture.pressULV);
        placeholderFirst.add(fixture.circuitPlaceholderAlternative);
        placeholderFirst.addAll(fixture.all);
        orders.add(placeholderFirst);
        // Table first and assembler first.
        List<CraftRecipe> tableFirst = new ArrayList<CraftRecipe>(fixture.all);
        tableFirst.remove(fixture.circuitTable1);
        tableFirst.add(0, fixture.circuitTable1);
        tableFirst.remove(fixture.circuitTable2);
        tableFirst.add(0, fixture.circuitTable2);
        orders.add(tableFirst);
        List<CraftRecipe> assemblerFirst = new ArrayList<CraftRecipe>(fixture.all);
        for (int i = 0; i < 5; i++) {
            CraftRecipe recipe = fixture.assemblers.get(i);
            assemblerFirst.remove(recipe);
            assemblerFirst.add(0, recipe);
        }
        orders.add(assemblerFirst);
        Random random = new Random(42L);
        for (int i = 0; i < 6; i++) {
            List<CraftRecipe> shuffled = new ArrayList<CraftRecipe>(fixture.all);
            Collections.shuffle(shuffled, random);
            orders.add(shuffled);
        }
        return orders;
    }

    @Test
    void circuitWithZeroMachinesUsesTheBetterTableRecipeInEveryOrder() {
        Fixture fixture = new Fixture();
        for (List<CraftRecipe> order : orders(fixture)) {
            CraftPlan plan = fixture.plan(fixture.circuit, 1L, fixture.stock(), order, noMachines());
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            CraftStep target = stepFor(plan, key(fixture.circuit));
            assertEquals(fixture.circuitTable1, target.getRecipe());
            assertEquals(
                Long.valueOf(3L),
                plan.getItemsTaken()
                    .get(key(fixture.copper)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(fixture.redstone)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(fixture.circuit)));
        }
    }

    @Test
    void circuitWithSomeMachinesUsesTheMaterialSavingAssemblerEveryOrder() {
        Fixture fixture = new Fixture();
        for (List<CraftRecipe> order : orders(fixture)) {
            CraftPlan plan = fixture.plan(fixture.circuit, 1L, fixture.stock(), order, someMachines());
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            CraftStep target = stepFor(plan, key(fixture.circuit));
            assertEquals(fixture.assemblers.get(0), target.getRecipe());
            assertEquals(
                "gregtech:assembler",
                target.getRecipe()
                    .getMachineType());
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(fixture.copper)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(fixture.glass)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(fixture.circuit)));
        }
    }

    @Test
    void circuitWithAllMachinesUsesOversavingCheapestWayEveryOrder() {
        Fixture fixture = new Fixture();
        for (List<CraftRecipe> order : orders(fixture)) {
            CraftPlan plan = fixture.plan(fixture.circuit, 1L, fixture.stock(), order, allMachines());
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            CraftStep target = stepFor(plan, key(fixture.circuit));
            assertEquals(fixture.circuitAssembler, target.getRecipe());
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(fixture.glass)));
            // A made mould costs its full 2 steel, so the glass+wire table tube is cheaper
            // for one circuit; with a mould already in storage the machine wins again.
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(fixture.copper)));
            assertFalse(
                plan.getItemsTaken()
                    .containsKey(key(fixture.steel)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(fixture.circuit)));
            assertEquals(
                0L,
                plan.getSteps()
                    .stream()
                    .filter(step -> step.getRecipe() == fixture.moldRecipe)
                    .count());
        }
        // With the mould already in storage, nothing steel is spent and the mould is reused.
        Fixture fixture2 = new Fixture();
        Map<ItemKey, Long> stock = fixture2.stock();
        stock.put(key(fixture2.moldBall), 1L);
        CraftPlan reused = fixture2.plan(fixture2.circuit, 1L, stock, fixture2.all, allMachines());
        assertTrue(reused.isPossible(), "missing=" + reused.getMissingItems());
        assertFalse(
            reused.getItemsTaken()
                .containsKey(key(fixture2.steel)));
        assertEquals(
            fixture2.tubeMachine,
            stepFor(reused, key(fixture2.vacuumTube)).getRecipe(),
            "with the mould in storage the tube machine needs only glass");
    }

    @Test
    void placeholderSymbolLosesEvenWhenItLacksFewerPieces() {
        Item raw = item("placeholder_raw");
        Item placeLV = item("dreamcraft_CircuitLV");
        Item placeULV = item("dreamcraft_CircuitULV");
        Item target = item("placeholder_target");
        CraftRecipe badRecipe = table(stack(target, 1), stack(placeLV, 1));
        CraftRecipe press = machine(
            "gregtech:press",
            100,
            24,
            stack(placeLV, 1),
            Collections.singletonList(stack(placeULV, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        CraftRecipe press2 = machine(
            "gregtech:press",
            100,
            24,
            stack(placeULV, 1),
            Collections.singletonList(stack(placeLV, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        CraftRecipe realRecipe = table(stack(target, 1), stack(raw, 1), stack(raw, 1));
        TestSource source = new TestSource();
        for (CraftRecipe recipe : Arrays.asList(badRecipe, realRecipe, press, press2)) {
            source.add(recipe);
        }
        // The placeholder route lacks one item, the real route lacks two raw items: real must win.
        CraftPlan plan = CraftPlanner.plan(
            stack(target, 1),
            1L,
            new LinkedHashMap<ItemKey, Long>(),
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            allMachines(),
            null);
        assertFalse(plan.isPossible());
        assertFalse(
            plan.getMissingItems()
                .containsKey(key(placeLV)));
        assertFalse(
            plan.getMissingItems()
                .containsKey(key(placeULV)));
        assertTrue(
            plan.getMissingItems()
                .containsKey(key(raw)));
        assertEquals(
            Long.valueOf(2L),
            plan.getMissingItems()
                .get(key(raw)));
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            realRecipe,
            plan.getSteps()
                .get(0)
                .getRecipe());
    }

    @Test
    void circuitWithEmptyStockNeverReportsAPlaceholderAsMissing() {
        Fixture fixture = new Fixture();
        for (PlanEnvironment env : new PlanEnvironment[] { noMachines(), someMachines(), allMachines() }) {
            Map<ItemKey, Long> empty = new LinkedHashMap<ItemKey, Long>();
            CraftPlan plan = fixture.plan(fixture.circuit, 1L, empty, fixture.all, env);
            assertFalse(plan.isPossible());
            assertFalse(
                plan.getMissingItems()
                    .containsKey(key(fixture.placeholderLV)));
            assertFalse(
                plan.getMissingItems()
                    .containsKey(key(fixture.placeholderULV)));
            assertTrue(
                plan.getMissingItems()
                    .containsKey(key(fixture.copper))
                    || plan.getMissingItems()
                        .containsKey(key(fixture.glass))
                    || plan.getMissingItems()
                        .containsKey(key(fixture.steel)));
        }
    }

    @Test
    void circuitPlanWithSixteenMachinesAndSixtyThousandRecipesStaysUnderHalfSecond() {
        Fixture fixture = new Fixture();
        TestSource base = new TestSource();
        List<TaughtRecipe> machineRecipes = new ArrayList<TaughtRecipe>();
        int recipeCount = 0;
        for (CraftRecipe recipe : fixture.all) {
            if (recipe.isMachineRecipe()) {
                TaughtRecipe taught = MachineRecipes.fromCraftRecipe(recipe);
                assertNotNull(taught);
                machineRecipes.add(taught);
            } else {
                base.add(recipe);
            }
            recipeCount++;
        }
        Item fillerIn = item("filler_input");
        Item[] fillerOut = new Item[60];
        for (int i = 0; i < fillerOut.length; i++) {
            fillerOut[i] = item("filler_output_" + i);
        }
        int fillerIndex = 0;
        while (recipeCount < 60000) {
            Item out = fillerOut[fillerIndex % fillerOut.length];
            machineRecipes.add(
                new TaughtRecipe(
                    "filler_" + fillerIndex,
                    "gregtech:compressor",
                    key(out),
                    1,
                    Collections.singletonList(RecipeIngredient.of(key(fillerIn), 1))));
            fillerIndex++;
            recipeCount++;
        }
        assertEquals(60000, recipeCount);
        RecipeSource source = new MachineRecipeSource(base, machineRecipes);
        PlanEnvironment env = allMachines();
        for (int warmup = 0; warmup < 3; warmup++) {
            CraftPlan warm = CraftPlanner.plan(
                stack(fixture.circuit, 1),
                1L,
                fixture.stock(),
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                env,
                null);
            assertTrue(warm.isPossible(), "missing=" + warm.getMissingItems());
        }
        long shortest = Long.MAX_VALUE;
        CraftPlan plan = null;
        for (int run = 0; run < 3; run++) {
            long started = System.nanoTime();
            plan = CraftPlanner.plan(
                stack(fixture.circuit, 1),
                1L,
                fixture.stock(),
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                env,
                null);
            long elapsed = System.nanoTime() - started;
            shortest = Math.min(shortest, elapsed);
        }
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        CraftStep target = stepFor(plan, key(fixture.circuit));
        assertEquals(
            "gregtech:circuit_assembler",
            target.getRecipe()
                .getMachineType());
        assertEquals(1L, target.getTimes());
        System.out.println(
            String.format(Locale.ROOT, "[planner-circuit] recipes=60000 machines=16 ms=%.3f", shortest / 1000000.0D));
        assertTrue(shortest < 500000000L, "circuit plan took " + (shortest / 1000000.0D) + " ms");
    }

    // ------------------------------------------------------------------ helpers

    private static CraftRecipe table(ItemStack output, ItemStack... ingredients) {
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        return CraftRecipe.of(output, slots);
    }

    private static CraftRecipe machine(String type, int duration, long eu, ItemStack output, List<ItemStack> inputs,
        List<ItemStack> tools, List<CraftRecipe.ItemOutput> extra, Map<FluidKey, Long> fluidOut) {
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (ItemStack stack : inputs) {
            ingredients.add(Ingredient.of(stack));
        }
        List<Ingredient> toolList = new ArrayList<Ingredient>();
        for (ItemStack stack : tools) {
            toolList.add(Ingredient.of(stack));
        }
        List<CraftRecipe.FluidOutput> fluidOutList = new ArrayList<CraftRecipe.FluidOutput>();
        if (fluidOut != null) {
            for (Map.Entry<FluidKey, Long> entry : fluidOut.entrySet()) {
                fluidOutList.add(
                    new CraftRecipe.FluidOutput(
                        entry.getKey(),
                        entry.getValue()
                            .longValue(),
                        10000));
            }
        }
        return CraftRecipe.machine(
            output,
            type,
            toolList,
            ingredients,
            null,
            fluidOut,
            duration,
            eu,
            extra,
            fluidOutList.isEmpty() ? null : fluidOutList);
    }

    private static CraftStep stepFor(CraftPlan plan, ItemKey output) {
        CraftStep found = null;
        for (CraftStep step : plan.getSteps()) {
            if (output.equals(
                step.getRecipe()
                    .getOutputKey())) {
                assertNotNull(step);
                found = step;
            }
        }
        assertNotNull(found, "no step for " + output + " in " + plan.getSteps());
        return found;
    }

    private static TestSource source(List<CraftRecipe> recipes) {
        TestSource source = new TestSource();
        for (CraftRecipe recipe : recipes) {
            source.add(recipe);
        }
        return source;
    }

    private static final class TestSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();

        TestSource add(CraftRecipe recipe) {
            ItemKey key = recipe.getOutputKey();
            List<CraftRecipe> list = recipes.get(key);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                recipes.put(key, list);
            }
            list.add(recipe);
            return this;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = recipes.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (pattern == null) {
                return result;
            }
            for (Map.Entry<ItemKey, List<CraftRecipe>> entry : recipes.entrySet()) {
                if (RecipeSource.patternMatches(pattern, entry.getKey())) {
                    result.addAll(entry.getValue());
                }
            }
            return result;
        }
    }
}
