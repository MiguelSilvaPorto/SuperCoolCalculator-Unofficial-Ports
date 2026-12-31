package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.wearTool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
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
import io.github.miguelsilvaporto.sccport.order.OrderMaxPlanner;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The planner chooses hand or machine by material, time, energy and tool wear. */
class PlannerChoiceCostTest {

    private static final long LV = 32L;

    @Test
    void ironPlatesChooseBenderOverForgeHammerInBothOrders() {
        Item iron = item("iron_ingot");
        Item plate = item("iron_plate");
        Item hammer = wearTool("hammer_100", 100);
        ItemStack hammerStack = stack(hammer, 1);
        CraftRecipe hammerRecipe = table(stack(hammer, 1), repeat(stack(iron, 1), 6));
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(iron, 1), stack(iron, 1)),
            hammerStack);
        CraftRecipe benderPlate = machine(
            "gregtech:bender",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        List<CraftRecipe> recipes = Arrays.asList(hammerRecipe, hammerPlate, benderPlate);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, hammerStack, 1L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(recipes)) {
            CraftPlan plan = plan(stack(plate, 1), 8L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            CraftStep step = singleTargetStep(plan, key(plate));
            assertEquals(benderPlate, step.getRecipe(), "order=" + order);
            assertEquals(8L, step.getTimes());
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertFalse(
                plan.getItemsTaken()
                    .containsKey(key(hammer)));
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsLeft()
                    .get(key(plate)));
        }
    }

    @Test
    void benderMissingFallsBackToHammerWithItsWear() {
        Item iron = item("iron_ingot");
        Item plate = item("iron_plate");
        Item hammer = wearTool("hammer_missing", 100);
        ItemStack hammerStack = stack(hammer, 1);
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(iron, 1), stack(iron, 1)),
            hammerStack);
        CraftRecipe benderPlate = machine(
            "gregtech:bender",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, hammerStack, 1L);
        PlanEnvironment noMachine = PlanEnvironment.builder()
            .noMachines()
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(hammerPlate, benderPlate))) {
            CraftPlan plan = plan(stack(plate, 1), 8L, stock, source(order), noMachine);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(hammerPlate, singleTargetStep(plan, key(plate)).getRecipe());
            assertEquals(
                Long.valueOf(16L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(hammer)));
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsLeft()
                    .get(key(plate)));
            assertTrue(
                plan.getItemsLeft()
                    .containsKey(ItemKey.of(stack(hammer, 1, 8))));
        }
        // Present but unpowered is not a way that can be done now.
        PlanEnvironment unpowered = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, false)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(benderPlate, hammerPlate))) {
            CraftPlan plan = plan(stack(plate, 1), 8L, stock, source(order), unpowered);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(hammerPlate, singleTargetStep(plan, key(plate)).getRecipe());
            assertEquals(
                Long.valueOf(16L),
                plan.getItemsTaken()
                    .get(key(iron)));
        }
    }

    @Test
    void hammerMissingButMakeableIsCraftedOnceAndReused() {
        Item iron = item("iron_ingot");
        Item plate = item("iron_plate");
        Item hammer = wearTool("hammer_craft", 100);
        ItemStack hammerStack = stack(hammer, 1);
        CraftRecipe hammerRecipe = table(stack(hammer, 1), repeat(stack(iron, 1), 6));
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(iron, 1), stack(iron, 1)),
            hammerStack);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        PlanEnvironment noMachine = PlanEnvironment.builder()
            .noMachines()
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(hammerRecipe, hammerPlate))) {
            CraftPlan plan = plan(stack(plate, 1), 8L, stock, source(order), noMachine);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(
                Long.valueOf(22L),
                plan.getItemsTaken()
                    .get(key(iron)),
                "16 plates + 6 hammer");
            long hammerCrafts = 0L;
            for (CraftStep step : plan.getSteps()) {
                if (step.getRecipe() == hammerRecipe) {
                    hammerCrafts += step.getTimes();
                }
            }
            assertEquals(1L, hammerCrafts, "one hammer, not eight");
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsLeft()
                    .get(key(plate)));
            assertTrue(
                plan.getItemsLeft()
                    .containsKey(ItemKey.of(stack(hammer, 1, 8))));
        }
    }

    @Test
    void toolMaterialAlreadyNeededByTheOrderIsLeftForTheOrder() {
        Item steel = item("reserve_steel");
        Item iron = item("reserve_iron");
        Item part = item("reserve_part");
        Item steelHammer = wearTool("reserve_steel_hammer", 100);
        Item ironHammer = wearTool("reserve_iron_hammer", 10);
        CraftRecipe steelCraft = table(stack(steelHammer, 1), stack(steel, 1));
        CraftRecipe ironCraft = table(stack(ironHammer, 1), stack(iron, 1));
        CraftRecipe partRecipe = CraftRecipe.of(
            stack(part, 1),
            Ingredient.of(stack(steel, 1)),
            Ingredient.of(stack(steelHammer, 1), stack(ironHammer, 1)));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(steel, 1), 10L);
        put(stock, stack(iron, 1), 10L);
        PlanEnvironment env = PlanEnvironment.builder()
            .noMachines()
            .build();
        CraftPlan plan = plan(
            stack(part, 1),
            10L,
            stock,
            source(Arrays.asList(steelCraft, ironCraft, partRecipe)),
            env);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            Long.valueOf(10L),
            plan.getItemsTaken()
                .get(key(steel)));
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(key(iron)));
        long steelToolSteps = 0L;
        long ironToolSteps = 0L;
        for (CraftStep step : plan.getSteps()) {
            if (step.getRecipe() == steelCraft) {
                steelToolSteps += step.getTimes();
            }
            if (step.getRecipe() == ironCraft) {
                ironToolSteps += step.getTimes();
            }
        }
        assertEquals(0L, steelToolSteps, "steel belongs to the order");
        assertEquals(1L, ironToolSteps, "make the tool of the material the order does not need");
        assertEquals(
            Long.valueOf(10L),
            plan.getItemsLeft()
                .get(key(part)));
    }

    @Test
    void onlySteelMissingCountsTheToolAndMaxIncludesIt() {
        Item steel = item("only_steel");
        Item part = item("only_steel_part");
        Item hammer = wearTool("only_steel_hammer", 100);
        CraftRecipe hammerCraft = table(stack(hammer, 1), stack(steel, 1));
        CraftRecipe partRecipe = tableWithTool(
            stack(part, 1),
            Collections.singletonList(stack(steel, 1)),
            stack(hammer, 1));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(steel, 1), 10L);
        PlanEnvironment env = PlanEnvironment.builder()
            .noMachines()
            .build();
        RecipeSource source = source(Arrays.asList(hammerCraft, partRecipe));
        CraftPlan plan = plan(stack(part, 1), 10L, stock, source, env);
        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(1L),
            plan.getMissingItems()
                .get(key(steel)),
            "missing steel includes the hammer: " + plan.getMissingItems());
        assertEquals(
            Long.valueOf(10L),
            plan.getItemsTaken()
                .get(key(steel)));
        OrderMaxPlanner.Result max = OrderMaxPlanner
            .evaluate(stack(part, 1), stock, source, FluidStore.empty(), FluidOption.AUTO, env);
        assertEquals(9, max.getMaxAmount(), "the hammer costs one of the ten steel");
    }

    @Test
    void machineThatNeedsNoToolWinsOverMakingATool() {
        Item steel = item("machine_steel");
        Item iron = item("machine_iron");
        Item part = item("machine_part");
        Item hammer = wearTool("machine_hammer", 100);
        CraftRecipe hammerCraft = table(stack(hammer, 1), repeat(stack(iron, 1), 6));
        CraftRecipe handPart = tableWithTool(
            stack(part, 1),
            Collections.singletonList(stack(steel, 1)),
            stack(hammer, 1));
        CraftRecipe machinePart = machine(
            "gregtech:bender",
            100,
            24,
            stack(part, 1),
            Collections.singletonList(stack(steel, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(steel, 1), 100L);
        put(stock, stack(iron, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, true)
            .build();
        CraftPlan plan = plan(
            stack(part, 1),
            8L,
            stock,
            source(Arrays.asList(hammerCraft, handPart, machinePart)),
            env);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(machinePart, singleTargetStep(plan, key(part)).getRecipe());
        assertFalse(
            plan.getItemsTaken()
                .containsKey(key(iron)));
        assertEquals(
            Long.valueOf(8L),
            plan.getItemsTaken()
                .get(key(steel)));
    }

    @Test
    void wornStockToolIsUsedFirstAndOnlyAsManyNewOnesAreMadeAsNeeded() {
        Item steel = item("worn_steel");
        Item iron = item("worn_iron");
        Item part = item("worn_part");
        Item hammer = wearTool("worn_hammer", 10);
        CraftRecipe hammerCraft = table(stack(hammer, 1), stack(iron, 1));
        CraftRecipe partRecipe = tableWithTool(
            stack(part, 1),
            Collections.singletonList(stack(steel, 1)),
            stack(hammer, 1));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(steel, 1), 10L);
        put(stock, stack(iron, 1), 10L);
        put(stock, stack(hammer, 1, 5), 1L);
        PlanEnvironment env = PlanEnvironment.builder()
            .noMachines()
            .build();
        CraftPlan plan = plan(stack(part, 1), 10L, stock, source(Arrays.asList(hammerCraft, partRecipe)), env);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(key(iron)),
            "one new hammer");
        assertEquals(
            Long.valueOf(10L),
            plan.getItemsLeft()
                .get(key(part)));
        assertNotNull(plan.getTools());
        assertEquals(
            1,
            plan.getTools()
                .size());
        io.github.miguelsilvaporto.sccport.craft.ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(1L, summary.getToolsTaken(), "the worn stock hammer is used first");
        assertEquals(1L, summary.getToolsCrafted(), "only one new hammer for the rest");
        assertEquals(1L, summary.getToolsBroken(), "the worn hammer broke");
        assertEquals(1L, summary.getToolsReturned(), "the new hammer is returned");
    }

    @Test
    void copperPlatesWithBenderNeedNoHammer() {
        Item copper = item("copper_ingot");
        Item plate = item("copper_plate");
        Item hammer = wearTool("copper_hammer", 100);
        ItemStack hammerStack = stack(hammer, 1);
        CraftRecipe hammerRecipe = table(stack(hammer, 1), repeat(stack(ironItem("copper_hammer_iron"), 1), 6));
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(copper, 1), stack(copper, 1)),
            hammerStack);
        CraftRecipe benderPlate = machine(
            "gregtech:bender",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(copper, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(copper, 1), 100L);
        put(stock, stack(ironItem("copper_hammer_iron"), 1), 100L);
        // Hammer is missing but craftable; bender is present.
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(hammerPlate, hammerRecipe, benderPlate))) {
            CraftPlan plan = plan(stack(plate, 1), 16L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(benderPlate, singleTargetStep(plan, key(plate)).getRecipe());
            assertEquals(
                Long.valueOf(16L),
                plan.getItemsTaken()
                    .get(key(copper)));
            assertTrue(
                plan.getMissingItems()
                    .isEmpty());
            assertEquals(
                1,
                plan.getSteps()
                    .size());
        }
    }

    private static Item ironItem(String name) {
        return item(name);
    }

    @Test
    void rodsChooseLatheWithReturnedDustOverFileWear() {
        Item iron = item("iron_ingot");
        Item rod = item("iron_rod");
        Item dust = item("iron_tiny_dust");
        Item file = wearTool("file_100", 100);
        ItemStack fileStack = stack(file, 1);
        CraftRecipe rodByFile = tableWithTool(stack(rod, 1), Collections.singletonList(stack(iron, 1)), fileStack);
        CraftRecipe rodByLathe = machine(
            "gregtech:lathe",
            100,
            24,
            stack(rod, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            Collections.singletonList(new CraftRecipe.ItemOutput(key(dust), 1, 10000)),
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, stack(dust, 1), 100L);
        put(stock, fileStack, 1L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:lathe", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(rodByFile, rodByLathe))) {
            CraftPlan plan = plan(stack(rod, 1), 8L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(rodByLathe, singleTargetStep(plan, key(rod)).getRecipe());
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsLeft()
                    .get(key(rod)));
            assertEquals(
                Long.valueOf(8L),
                plan.getItemsLeft()
                    .get(key(dust)));
        }
        // Without the lathe the file is used and only its wear is spent.
        PlanEnvironment noMachine = PlanEnvironment.builder()
            .noMachines()
            .build();
        CraftPlan plan = plan(stack(rod, 1), 8L, stock, source(Arrays.asList(rodByLathe, rodByFile)), noMachine);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(rodByFile, singleTargetStep(plan, key(rod)).getRecipe());
        assertEquals(
            Long.valueOf(8L),
            plan.getItemsTaken()
                .get(key(iron)));
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(key(file)));
    }

    @Test
    void equalMaterialAssemblerLosesToFasterTable() {
        Item iron = item("iron_ingot");
        Item redstone = item("redstone");
        Item part = item("part");
        CraftRecipe table = table(stack(part, 1), stack(iron, 1), stack(redstone, 1));
        CraftRecipe assembler = machine(
            "gregtech:assembler",
            100,
            24,
            stack(part, 1),
            Arrays.asList(stack(iron, 1), stack(redstone, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, stack(redstone, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(table, assembler))) {
            CraftPlan plan = plan(stack(part, 1), 4L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(table, singleTargetStep(plan, key(part)).getRecipe(), "order=" + order);
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsTaken()
                    .get(key(redstone)));
        }
    }

    @Test
    void busyCraftersLetAFreeAssemblerWin() {
        Item iron = item("iron_ingot");
        Item redstone = item("redstone");
        Item part = item("part");
        CraftRecipe table = table(stack(part, 1), stack(iron, 1), stack(redstone, 1));
        CraftRecipe assembler = machine(
            "gregtech:assembler",
            100,
            24,
            stack(part, 1),
            Arrays.asList(stack(iron, 1), stack(redstone, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, stack(redstone, 1), 100L);
        // Three free Basic crafters: 40/3 ticks for one table craft, still faster than 100.
        PlanEnvironment free = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .crafter(40, 1, 0L)
            .crafter(40, 1, 0L)
            .crafter(40, 1, 0L)
            .build();
        CraftPlan freePlan = plan(stack(part, 1), 1L, stock, source(Arrays.asList(assembler, table)), free);
        assertEquals(table, singleTargetStep(freePlan, key(part)).getRecipe());
        // Three crafters busy for long: table waits behind 3000 crafts, assembler is free.
        PlanEnvironment busy = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .crafter(40, 1, 1000L)
            .crafter(40, 1, 1000L)
            .crafter(40, 1, 1000L)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(table, assembler))) {
            CraftPlan plan = plan(stack(part, 1), 1L, stock, source(order), busy);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(assembler, singleTargetStep(plan, key(part)).getRecipe(), "order=" + order);
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(redstone)));
        }
    }

    @Test
    void assemblerSavingMaterialWinsEvenWhenSlower() {
        Item iron = item("iron_ingot");
        Item redstone = item("redstone");
        Item part = item("part");
        CraftRecipe table = table(stack(part, 1), stack(iron, 1), stack(iron, 1), stack(redstone, 1));
        CraftRecipe assembler = machine(
            "gregtech:assembler",
            500,
            24,
            stack(part, 1),
            Arrays.asList(stack(iron, 1), stack(redstone, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, stack(redstone, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(table, assembler))) {
            CraftPlan plan = plan(stack(part, 1), 4L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(assembler, singleTargetStep(plan, key(part)).getRecipe(), "order=" + order);
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsTaken()
                    .get(key(redstone)));
        }
    }

    @Test
    void rubberChemicalReactorReturnedCellAndFluidLowerCost() {
        Item rawRubber = item("raw_rubber");
        Item sulfur = item("sulfur_dust");
        Item waterCell = item("water_cell");
        Item emptyCell = item("empty_cell");
        Item rubber = item("rubber_sheet");
        Item shape = toolItem("extruder_shape");
        Fluid water = new Fluid("planner_test_water");
        FluidKey waterKey = FluidKey.of(water, null);
        CraftRecipe hand = table(stack(rubber, 1), stack(rawRubber, 1), stack(rawRubber, 1), stack(sulfur, 1));
        CraftRecipe extruder = machine(
            "gregtech:extruder",
            80,
            24,
            stack(rubber, 1),
            Collections.singletonList(stack(rawRubber, 1)),
            Collections.singletonList(stack(shape, 1)),
            null,
            null,
            null);
        CraftRecipe chemical = machine(
            "gregtech:chemical_reactor",
            120,
            24,
            stack(rubber, 1),
            Arrays.asList(stack(rawRubber, 1), stack(waterCell, 1)),
            Collections.<ItemStack>emptyList(),
            Collections.singletonList(new CraftRecipe.ItemOutput(key(emptyCell), 1, 10000)),
            null,
            Collections.singletonMap(waterKey, 1000L));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(rawRubber, 1), 100L);
        put(stock, stack(sulfur, 1), 100L);
        put(stock, stack(waterCell, 1), 100L);
        put(stock, stack(emptyCell, 1), 100L);
        put(stock, stack(shape, 1), 1L);
        TestFluids fluids = new TestFluids().set(waterKey, 1000000L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:extruder", 1, LV, true)
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(hand, extruder, chemical))) {
            CraftPlan plan = plan(stack(rubber, 1), 1L, stock, source(order), env, fluids);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(chemical, singleTargetStep(plan, key(rubber)).getRecipe(), "order=" + order);
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(rawRubber)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(waterCell)));
            assertFalse(
                plan.getItemsTaken()
                    .containsKey(key(shape)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(rubber)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(emptyCell)));
        }
        // Without machines hand crafting still works.
        PlanEnvironment noMachine = PlanEnvironment.builder()
            .noMachines()
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(chemical, extruder, hand))) {
            CraftPlan handPlan = plan(stack(rubber, 1), 1L, stock, source(order), noMachine, fluids);
            assertTrue(handPlan.isPossible(), "missing=" + handPlan.getMissingItems());
            assertEquals(hand, singleTargetStep(handPlan, key(rubber)).getRecipe());
            assertEquals(
                Long.valueOf(2L),
                handPlan.getItemsTaken()
                    .get(key(rawRubber)));
            assertEquals(
                Long.valueOf(1L),
                handPlan.getItemsTaken()
                    .get(key(sulfur)));
        }
    }

    @Test
    void mouldIsCraftedOnceKeptAndReusedFromStorage() {
        Item glass = item("glass");
        Item tin = item("tin_ingot");
        Item steel = item("steel_ingot");
        Item mould = toolItem("mold_ball");
        Item tube = item("vacuum_tube");
        ItemStack mouldStack = stack(mould, 1);
        CraftRecipe mouldRecipe = table(stack(mould, 1), stack(steel, 1), stack(steel, 1));
        CraftRecipe tubeRecipe = machine(
            "gregtech:fluid_solidifier",
            60,
            24,
            stack(tube, 1),
            Arrays.asList(stack(glass, 1), stack(tin, 1)),
            Collections.singletonList(mouldStack),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(glass, 1), 100L);
        put(stock, stack(tin, 1), 100L);
        put(stock, stack(steel, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:fluid_solidifier", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(mouldRecipe, tubeRecipe))) {
            CraftPlan plan = plan(stack(tube, 1), 4L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertTrue(
                plan.getMissingItems()
                    .isEmpty());
            long mouldCrafts = 0L;
            long tubeRuns = 0L;
            for (CraftStep step : plan.getSteps()) {
                if (step.getRecipe() == mouldRecipe) {
                    mouldCrafts += step.getTimes();
                }
                if (step.getRecipe() == tubeRecipe) {
                    tubeRuns += step.getTimes();
                }
            }
            assertEquals(1L, mouldCrafts);
            assertEquals(4L, tubeRuns);
            assertEquals(
                Long.valueOf(2L),
                plan.getItemsTaken()
                    .get(key(steel)));
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsTaken()
                    .get(key(glass)));
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsLeft()
                    .get(key(tube)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(mould)));
        }
        // The kept mould in storage is reused without another craft step.
        Map<ItemKey, Long> withMould = new LinkedHashMap<ItemKey, Long>(stock);
        put(withMould, mouldStack, 1L);
        for (List<CraftRecipe> order : permutations(Arrays.asList(tubeRecipe, mouldRecipe))) {
            CraftPlan reused = plan(stack(tube, 1), 4L, withMould, source(order), env);
            assertTrue(reused.isPossible(), "missing=" + reused.getMissingItems());
            assertEquals(
                1,
                reused.getSteps()
                    .size());
            assertEquals(4L, singleTargetStep(reused, key(tube)).getTimes());
            assertFalse(
                reused.getItemsTaken()
                    .containsKey(key(steel)));
        }
    }

    @Test
    void programmedCircuitIsCraftedOnceOrComesFromTheMachine() {
        Item iron = item("circuit_iron");
        Item redstone = item("circuit_redstone");
        Item circuit = toolItem("programmed_circuit");
        Item part = item("assembled_part");
        ItemStack circuitStack = stack(circuit, 1);
        CraftRecipe circuitRecipe = table(stack(circuit, 1), stack(iron, 1), stack(redstone, 1));
        CraftRecipe partRecipe = machine(
            "gregtech:assembler",
            100,
            24,
            stack(part, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.singletonList(circuitStack),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, stack(redstone, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(partRecipe, circuitRecipe))) {
            CraftPlan plan = plan(stack(part, 1), 3L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            long circuitCrafts = 0L;
            for (CraftStep step : plan.getSteps()) {
                if (step.getRecipe() == circuitRecipe) {
                    circuitCrafts += step.getTimes();
                }
            }
            assertEquals(1L, circuitCrafts);
            assertEquals(
                Long.valueOf(4L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(redstone)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(circuit)));
        }
        // Already held by the machine: no craft and no material for it.
        CraftPlan held = CraftPlanner.plan(
            stack(part, 1),
            3L,
            stock,
            source(Arrays.asList(partRecipe, circuitRecipe)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.singleton(key(circuit)),
            env,
            null);
        assertTrue(held.isPossible(), "missing=" + held.getMissingItems());
        assertEquals(
            1,
            held.getSteps()
                .size());
        assertEquals(
            Long.valueOf(3L),
            held.getItemsTaken()
                .get(key(iron)));
        assertFalse(
            held.getItemsTaken()
                .containsKey(key(redstone)));
    }

    @Test
    void differentRawMaterialsAreComparedByHowMuchOfTheStockIsUsed() {
        Item iron = item("fraction_iron");
        Item copper = item("fraction_copper");
        Item part = item("fraction_part");
        CraftRecipe ironWay = table(stack(part, 1), stack(iron, 1), stack(iron, 1));
        CraftRecipe copperWay = table(stack(part, 1), stack(copper, 1));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 1000L);
        put(stock, stack(copper, 1), 2L);
        // Two iron use 2/1000 of the iron stock; one copper uses 1/2 of the copper stock.
        for (List<CraftRecipe> order : permutations(Arrays.asList(copperWay, ironWay))) {
            CraftPlan plan = plan(
                stack(part, 1),
                1L,
                stock,
                source(order),
                PlanEnvironment.builder()
                    .noMachines()
                    .build());
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(ironWay, singleTargetStep(plan, key(part)).getRecipe());
            assertEquals(
                Long.valueOf(2L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                0L,
                plan.getItemsTaken()
                    .getOrDefault(key(copper), Long.valueOf(0L))
                    .longValue());
        }
    }

    @Test
    void toolMaterialIsCountedDividedByItsUses() {
        Item base = item("tool_base");
        Item out = item("tool_target");
        Item iron = item("tool_iron");
        Item toolLong = wearTool("long_tool", 100);
        Item toolShort = wearTool("short_tool", 10);
        ItemStack longStack = stack(toolLong, 1);
        ItemStack shortStack = stack(toolShort, 1);
        CraftRecipe longCraft = table(stack(toolLong, 1), repeat(stack(iron, 1), 6));
        CraftRecipe shortCraft = table(stack(toolShort, 1), repeat(stack(iron, 1), 6));
        CraftRecipe longWay = tableWithTool(stack(out, 1), Collections.singletonList(stack(base, 1)), longStack);
        CraftRecipe shortWay = tableWithTool(stack(out, 1), Collections.singletonList(stack(base, 1)), shortStack);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 1000L);
        put(stock, stack(base, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .noMachines()
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(longCraft, shortCraft, longWay, shortWay))) {
            CraftPlan plan = plan(stack(out, 1), 5L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(longWay, singleTargetStep(plan, key(out)).getRecipe());
            assertEquals(
                Long.valueOf(6L),
                plan.getItemsTaken()
                    .get(key(iron)),
                "one long tool");
            assertEquals(
                Long.valueOf(5L),
                plan.getItemsTaken()
                    .get(key(base)));
            assertTrue(
                plan.getItemsLeft()
                    .containsKey(ItemKey.of(stack(toolLong, 1, 5))));
        }
    }

    @Test
    void chanceOutputsCountInExpectationButAreNeverPromised() {
        Item ore = item("chance_ore");
        Item dust = item("chance_dust");
        Item gold = item("chance_gold");
        CraftRecipe withByproduct = machine(
            "gregtech:macerator",
            100,
            24,
            stack(dust, 1),
            Collections.singletonList(stack(ore, 1)),
            Collections.<ItemStack>emptyList(),
            Collections.singletonList(new CraftRecipe.ItemOutput(key(gold), 1, 5000)),
            null,
            null);
        CraftRecipe withoutByproduct = machine(
            "gregtech:macerator",
            100,
            24,
            stack(dust, 1),
            Collections.singletonList(stack(ore, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(ore, 1), 100L);
        put(stock, stack(gold, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:macerator", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(withoutByproduct, withByproduct))) {
            CraftPlan byproductPlan = plan(stack(dust, 1), 1L, stock, source(order), env);
            assertTrue(byproductPlan.isPossible(), "missing=" + byproductPlan.getMissingItems());
            assertEquals(withByproduct, singleTargetStep(byproductPlan, key(dust)).getRecipe());
            assertEquals(
                Long.valueOf(1L),
                byproductPlan.getItemsTaken()
                    .get(key(ore)));
            assertEquals(
                Long.valueOf(1L),
                byproductPlan.getItemsLeft()
                    .get(key(dust)));
            assertFalse(
                byproductPlan.getItemsLeft()
                    .containsKey(key(gold)),
                "50% output is not promised");
            assertFalse(
                byproductPlan.getMissingItems()
                    .containsKey(key(gold)));
        }

        // A 50% fluid return is expected credit (500 mB); it lowers the cost against no return.
        Fluid water = new Fluid("chance_water");
        FluidKey waterKey = FluidKey.of(water, null);
        Map<FluidKey, Long> fluidIn = Collections.singletonMap(waterKey, 1000L);
        CraftRecipe noReturn = machine(
            "gregtech:macerator",
            100,
            24,
            stack(dust, 1),
            Collections.singletonList(stack(ore, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            fluidIn,
            null);
        CraftRecipe chanceReturn = CraftRecipe.machine(
            stack(dust, 1),
            "gregtech:macerator",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(stack(ore, 1))),
            fluidIn,
            null,
            100,
            24L,
            null,
            Collections.singletonList(new CraftRecipe.FluidOutput(waterKey, 1000L, 5000)));
        TestFluids fluidStock = new TestFluids().set(waterKey, 50000L);
        for (List<CraftRecipe> order : permutations(Arrays.asList(noReturn, chanceReturn))) {
            CraftPlan withReturnPlan = plan(stack(dust, 1), 1L, stock, source(order), env, fluidStock);
            assertTrue(withReturnPlan.isPossible(), "missing=" + withReturnPlan.getMissingItems());
            assertEquals(chanceReturn, singleTargetStep(withReturnPlan, key(dust)).getRecipe());
            assertEquals(
                Long.valueOf(1000L),
                withReturnPlan.getFluidUsed()
                    .get(waterKey));
        }
    }

    @Test
    void fluidInputsCountInMaterialCost() {
        Item iron = item("fluid_iron");
        Item part = item("fluid_part");
        Fluid water = new Fluid("cost_water");
        FluidKey waterKey = FluidKey.of(water, null);
        CraftRecipe withFluid = machine(
            "gregtech:chemical_reactor",
            100,
            24,
            stack(part, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            Collections.singletonMap(waterKey, 1000L),
            null);
        CraftRecipe withoutFluid = table(stack(part, 1), stack(iron, 1), stack(iron, 1));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        TestFluids fluids = new TestFluids().set(waterKey, 1000000L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(withoutFluid, withFluid))) {
            CraftPlan plan = plan(stack(part, 1), 1L, stock, source(order), env, fluids);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(withFluid, singleTargetStep(plan, key(part)).getRecipe());
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(1000L),
                plan.getFluidUsed()
                    .get(waterKey));
        }
    }

    @Test
    void machineVoltageOverclocksAndMachineCountDividesTime() {
        Item ingot = item("time_ingot");
        Item plate = item("time_plate");
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(ingot, 1), 100L);
        // Same time and energy; two machines halve the time of one.
        CraftRecipe oneMachine = machine(
            "gregtech:slow_one",
            200,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        CraftRecipe twoMachines = machine(
            "gregtech:slow_two",
            200,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        PlanEnvironment two = PlanEnvironment.builder()
            .machine("gregtech:slow_one", 1, LV, true)
            .machine("gregtech:slow_two", 2, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(oneMachine, twoMachines))) {
            CraftPlan countPlan = plan(stack(plate, 1), 10L, stock, source(order), two);
            assertTrue(countPlan.isPossible(), "missing=" + countPlan.getMissingItems());
            assertEquals(twoMachines, singleTargetStep(countPlan, key(plate)).getRecipe());
        }

        // An MV machine overclocks a 24 EU/t recipe: 4x EU/t and half duration, winning on time.
        CraftRecipe lvRecipe = machine(
            "gregtech:lv_recipe",
            200,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        CraftRecipe mvRecipe = machine(
            "gregtech:mv_recipe",
            200,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        PlanEnvironment mixed = PlanEnvironment.builder()
            .machine("gregtech:lv_recipe", 1, LV, true)
            .machine("gregtech:mv_recipe", 1, 128L, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(lvRecipe, mvRecipe))) {
            CraftPlan overclock = plan(stack(plate, 1), 10L, stock, source(order), mixed);
            assertTrue(overclock.isPossible(), "missing=" + overclock.getMissingItems());
            assertEquals(mvRecipe, singleTargetStep(overclock, key(plate)).getRecipe());
        }

        // A recipe above the machine voltage cannot run on it at all.
        CraftRecipe highVoltage = machine(
            "gregtech:lv_recipe",
            100,
            128,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        CraftPlan impossible = plan(
            stack(plate, 1),
            1L,
            stock,
            source(Collections.singletonList(highVoltage)),
            PlanEnvironment.builder()
                .machine("gregtech:lv_recipe", 1, LV, true)
                .build());
        assertFalse(impossible.isPossible());
    }

    @Test
    void missingHammerIsReportedOnceNotOncePerPlate() {
        Item copper = item("missing_hammer_copper");
        Item plate = item("missing_hammer_plate");
        Item hammer = wearTool("missing_hammer_tool", 100);
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(copper, 1), stack(copper, 1)),
            stack(hammer, 1));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(copper, 1), 100L);
        CraftPlan plan = plan(
            stack(plate, 1),
            16L,
            stock,
            source(Collections.singletonList(hammerPlate)),
            PlanEnvironment.builder()
                .noMachines()
                .build());
        assertFalse(plan.isPossible());
        assertEquals(
            Long.valueOf(1L),
            plan.getMissingItems()
                .get(key(hammer)),
            "an order needs one hammer");
    }

    @Test
    void energyBreaksAnEqualTimeChoice() {
        Item ingot = item("energy_ingot");
        Item plate = item("energy_plate");
        CraftRecipe wasteful = machine(
            "gregtech:a_thirsty",
            100,
            31,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        CraftRecipe efficient = machine(
            "gregtech:z_efficient",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(ingot, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(ingot, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:a_thirsty", 1, LV, true)
            .machine("gregtech:z_efficient", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(wasteful, efficient))) {
            CraftPlan plan = plan(stack(plate, 1), 1L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(
                efficient,
                singleTargetStep(plan, key(plate)).getRecipe(),
                "both take 100 t; 2400 EU < 3100 EU");
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsTaken()
                    .get(key(ingot)));
        }
    }

    @Test
    void steelIngotsWithMoldIngotCraftTheMouldOnce() {
        Item iron = item("steel_mold_iron");
        Item steel = item("steel_mold_steel");
        Item steelPlate = item("steel_mold_plate");
        Item mould = toolItem("mold_ingot");
        ItemStack mouldStack = stack(mould, 1);
        CraftRecipe mouldRecipe = table(stack(mould, 1), stack(steelPlate, 1), stack(steelPlate, 1));
        CraftRecipe steelRecipe = machine(
            "gregtech:fluid_solidifier",
            60,
            24,
            stack(steel, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.singletonList(mouldStack),
            null,
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        put(stock, stack(iron, 1), 100L);
        put(stock, stack(steelPlate, 1), 100L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:fluid_solidifier", 1, LV, true)
            .build();
        for (List<CraftRecipe> order : permutations(Arrays.asList(steelRecipe, mouldRecipe))) {
            CraftPlan plan = plan(stack(steel, 1), 3L, stock, source(order), env);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            assertEquals(
                Long.valueOf(2L),
                plan.getItemsTaken()
                    .get(key(steelPlate)),
                "only the mould uses steel plates");
            assertEquals(
                Long.valueOf(3L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertEquals(
                Long.valueOf(3L),
                plan.getItemsLeft()
                    .get(key(steel)));
            assertEquals(
                Long.valueOf(1L),
                plan.getItemsLeft()
                    .get(key(mould)));
            long mouldCrafts = 0L;
            for (CraftStep step : plan.getSteps()) {
                if (step.getRecipe() == mouldRecipe) {
                    mouldCrafts += step.getTimes();
                }
            }
            assertEquals(1L, mouldCrafts);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Item toolItem(String name) {
        return ProcessingTestSupport.tool(name);
    }

    private static void put(Map<ItemKey, Long> map, ItemStack stack, long amount) {
        map.put(ItemKey.of(stack), Long.valueOf(amount));
    }

    private static CraftRecipe table(ItemStack output, ItemStack... ingredients) {
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        return CraftRecipe.of(output, slots);
    }

    private static ItemStack[] repeat(ItemStack stack, int count) {
        ItemStack[] result = new ItemStack[count];
        Arrays.fill(result, stack);
        return result;
    }

    private static List<ItemStack> ingredients(ItemStack... stacks) {
        return Arrays.asList(stacks);
    }

    private static CraftRecipe tableWithTool(ItemStack output, List<ItemStack> plain, ItemStack tool) {
        List<Ingredient> list = new ArrayList<Ingredient>();
        for (ItemStack stack : plain) {
            list.add(Ingredient.of(stack));
        }
        list.add(Ingredient.of(tool));
        return CraftRecipe.of(output, list);
    }

    private static CraftRecipe machine(String type, int duration, long eu, ItemStack output, List<ItemStack> inputs,
        List<ItemStack> tools, List<CraftRecipe.ItemOutput> extra, Map<FluidKey, Long> fluidIn,
        Map<FluidKey, Long> fluidOut) {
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
            fluidIn,
            fluidOut,
            duration,
            eu,
            extra,
            fluidOutList.isEmpty() ? null : fluidOutList);
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        PlanEnvironment env) {
        return CraftPlanner.plan(
            target,
            amount,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            env,
            null);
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

    private static CraftStep singleTargetStep(CraftPlan plan, ItemKey output) {
        CraftStep found = null;
        for (CraftStep step : plan.getSteps()) {
            if (output.equals(
                step.getRecipe()
                    .getOutputKey())) {
                assertTrue(found == null, "more than one step for " + output);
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

    private static List<List<CraftRecipe>> permutations(List<CraftRecipe> recipes) {
        List<List<CraftRecipe>> result = new ArrayList<List<CraftRecipe>>();
        if (recipes.size() > 5) {
            result.add(new ArrayList<CraftRecipe>(recipes));
            return result;
        }
        permute(new ArrayList<CraftRecipe>(recipes), 0, result);
        return result;
    }

    private static void permute(List<CraftRecipe> current, int start, List<List<CraftRecipe>> result) {
        if (start == current.size()) {
            result.add(new ArrayList<CraftRecipe>(current));
            return;
        }
        for (int i = start; i < current.size(); i++) {
            Collections.swap(current, start, i);
            permute(current, start + 1, result);
            Collections.swap(current, start, i);
        }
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

    private static final class TestFluids implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        TestFluids set(FluidKey key, long amount) {
            amounts.put(key, Long.valueOf(amount));
            return this;
        }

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
            Long current = amounts.get(fluid);
            long next = (current == null ? 0L : current.longValue()) + amount;
            if (!simulate) {
                amounts.put(fluid, Long.valueOf(next));
            }
            return amount;
        }
    }
}
