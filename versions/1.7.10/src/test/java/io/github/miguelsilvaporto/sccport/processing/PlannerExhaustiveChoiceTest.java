package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.wearTool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
import io.github.miguelsilvaporto.sccport.craft.ToolKind;
import io.github.miguelsilvaporto.sccport.craft.ToolSummary;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Exhaustive search over every recipe combination of the small fixtures, comparing the chosen
 * plan with the reference cost a good player computes by hand.
 */
class PlannerExhaustiveChoiceTest {

    private static final long LV = 32L;

    @Test
    void plateHammerAndBenderEveryCombinationEveryOrder() {
        Item iron = item("ex_plate_iron");
        Item plate = item("ex_plate");
        Item hammer = wearTool("ex_hammer", 100);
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
            null);
        List<CraftRecipe> common = Collections.singletonList(hammerRecipe);
        List<List<CraftRecipe>> groups = Collections.singletonList(Arrays.asList(hammerPlate, benderPlate));
        Map<ItemKey, Long> stock = stockOf(iron, 100L, hammer, 1L);
        PlanEnvironment bender = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, true)
            .build();
        assertBest(target(plate), 8L, stock, null, bender, groups, common);
        // Bender absent or unpowered: hammer is the only possible way.
        assertBest(
            target(plate),
            8L,
            stock,
            null,
            PlanEnvironment.builder()
                .noMachines()
                .build(),
            groups,
            common);
        assertBest(
            target(plate),
            8L,
            stock,
            null,
            PlanEnvironment.builder()
                .machine("gregtech:bender", 1, LV, false)
                .build(),
            groups,
            common);
        // Hammer missing but craftable, bender absent.
        assertBest(
            target(plate),
            8L,
            stockOf(iron, 100L),
            null,
            PlanEnvironment.builder()
                .noMachines()
                .build(),
            groups,
            common);
        // 16 copper plates with bender and missing craftable hammer.
        Item copper = item("ex_copper_plate_ingot");
        Item copperPlate = item("ex_copper_plate");
        ItemStack hammerStack2 = stack(wearTool("ex_hammer2", 100), 1);
        CraftRecipe hammerRecipe2 = table(hammerStack2.copy(), repeat(stack(iron, 1), 6));
        CraftRecipe hammerCopper = tableWithTool(
            stack(copperPlate, 1),
            Arrays.asList(stack(copper, 1), stack(copper, 1)),
            hammerStack2);
        CraftRecipe benderCopper = machine(
            "gregtech:bender",
            100,
            24,
            stack(copperPlate, 1),
            Collections.singletonList(stack(copper, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        assertBest(
            target(copperPlate),
            16L,
            stockOf(copper, 100L, iron, 100L),
            null,
            bender,
            Collections.singletonList(Arrays.asList(hammerCopper, benderCopper)),
            Collections.singletonList(hammerRecipe2));
    }

    @Test
    void rodsFileAndLatheEveryCombinationEveryOrder() {
        Item iron = item("ex_rod_iron");
        Item rod = item("ex_rod");
        Item dust = item("ex_rod_dust");
        Item file = wearTool("ex_file", 100);
        ItemStack fileStack = stack(file, 1);
        CraftRecipe byFile = tableWithTool(stack(rod, 1), Collections.singletonList(stack(iron, 1)), fileStack);
        CraftRecipe byLathe = machine(
            "gregtech:lathe",
            100,
            24,
            stack(rod, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            Collections.singletonList(new CraftRecipe.ItemOutput(key(dust), 1, 10000)),
            null);
        Map<ItemKey, Long> stock = stockOf(iron, 100L, dust, 100L);
        put(stock, fileStack, 1L);
        PlanEnvironment lathe = PlanEnvironment.builder()
            .machine("gregtech:lathe", 1, LV, true)
            .build();
        assertBest(
            target(rod),
            8L,
            stock,
            null,
            lathe,
            Collections.singletonList(Arrays.asList(byFile, byLathe)),
            Collections.<CraftRecipe>emptyList());
        assertBest(
            target(rod),
            8L,
            stock,
            null,
            PlanEnvironment.builder()
                .noMachines()
                .build(),
            Collections.singletonList(Arrays.asList(byFile, byLathe)),
            Collections.<CraftRecipe>emptyList());
    }

    @Test
    void assemblerEqualSavingAndBusyCraftersEveryCombination() {
        Item iron = item("ex_asm_iron");
        Item redstone = item("ex_asm_redstone");
        Item part = item("ex_asm_part");
        Map<ItemKey, Long> stock = stockOf(iron, 100L, redstone, 100L);
        CraftRecipe tableEqual = table(stack(part, 1), stack(iron, 1), stack(redstone, 1));
        CraftRecipe assemblyEqual = machine(
            "gregtech:assembler",
            100,
            24,
            stack(part, 1),
            Arrays.asList(stack(iron, 1), stack(redstone, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        List<List<CraftRecipe>> equal = Collections.singletonList(Arrays.asList(tableEqual, assemblyEqual));
        PlanEnvironment free = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .build();
        assertBest(target(part), 4L, stock, null, free, equal, Collections.<CraftRecipe>emptyList());
        PlanEnvironment busy = PlanEnvironment.builder()
            .machine("gregtech:assembler", 1, LV, true)
            .crafter(40, 1, 1000L)
            .crafter(40, 1, 1000L)
            .crafter(40, 1, 1000L)
            .build();
        assertBest(target(part), 1L, stock, null, busy, equal, Collections.<CraftRecipe>emptyList());
        CraftRecipe tableWaste = table(stack(part, 1), stack(iron, 1), stack(iron, 1), stack(redstone, 1));
        CraftRecipe assemblySaving = machine(
            "gregtech:assembler",
            500,
            24,
            stack(part, 1),
            Arrays.asList(stack(iron, 1), stack(redstone, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        assertBest(
            target(part),
            4L,
            stock,
            null,
            PlanEnvironment.builder()
                .machine("gregtech:assembler", 1, LV, true)
                .build(),
            Collections.singletonList(Arrays.asList(tableWaste, assemblySaving)),
            Collections.<CraftRecipe>emptyList());
    }

    @Test
    void rubberHandExtruderChemicalEveryCombination() {
        Item rawRubber = item("ex_raw_rubber");
        Item sulfur = item("ex_sulfur");
        Item waterCell = item("ex_water_cell");
        Item emptyCell = item("ex_empty_cell");
        Item rubber = item("ex_rubber");
        Item shape = tool("ex_shape");
        Fluid water = new Fluid("ex_planner_water");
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
            null);
        CraftRecipe chemical = machine(
            "gregtech:chemical_reactor",
            120,
            24,
            stack(rubber, 1),
            Arrays.asList(stack(rawRubber, 1), stack(waterCell, 1)),
            Collections.<ItemStack>emptyList(),
            Collections.singletonList(new CraftRecipe.ItemOutput(key(emptyCell), 1, 10000)),
            Collections.singletonMap(waterKey, 1000L));
        Map<ItemKey, Long> stock = stockOf(rawRubber, 100L, sulfur, 100L, waterCell, 100L, emptyCell, 100L, shape, 1L);
        Map<FluidKey, Long> fluidAmounts = new LinkedHashMap<FluidKey, Long>();
        fluidAmounts.put(waterKey, 1000000L);
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:extruder", 1, LV, true)
            .machine("gregtech:chemical_reactor", 1, LV, true)
            .build();
        List<List<CraftRecipe>> groups = Collections.singletonList(Arrays.asList(hand, extruder, chemical));
        assertBest(target(rubber), 1L, stock, fluidAmounts, env, groups, Collections.<CraftRecipe>emptyList());
        assertBest(
            target(rubber),
            1L,
            stock,
            fluidAmounts,
            PlanEnvironment.builder()
                .noMachines()
                .build(),
            groups,
            Collections.<CraftRecipe>emptyList());
    }

    @Test
    void circuitZeroSomeAndAllMachinesEveryCombination() {
        PlannerCircuitChoiceTest.Fixture fixture = new PlannerCircuitChoiceTest.Fixture();
        List<CraftRecipe> common = new ArrayList<CraftRecipe>();
        common.add(fixture.wireTable);
        // wire and tube are grouped; mold and resistor are common single recipes.
        common.add(fixture.resistorTable);
        common.add(fixture.moldRecipe);
        common.add(fixture.pressLV);
        common.add(fixture.pressULV);
        List<List<CraftRecipe>> groups = new ArrayList<List<CraftRecipe>>();
        groups.add(Arrays.asList(fixture.wireTable, fixture.wireMill));
        common.remove(fixture.wireTable);
        groups.add(Arrays.asList(fixture.tubeTable, fixture.tubeMachine));
        List<CraftRecipe> targetRecipes = new ArrayList<CraftRecipe>();
        targetRecipes.add(fixture.circuitTable1);
        targetRecipes.add(fixture.circuitTable2);
        targetRecipes.addAll(fixture.assemblers);
        targetRecipes.add(fixture.circuitAssembler);
        targetRecipes.add(fixture.circuitPlaceholderAlternative);
        groups.add(targetRecipes);
        Map<ItemKey, Long> stock = fixture.stock();
        PlanEnvironment none = PlanEnvironment.builder()
            .noMachines()
            .build();
        assertBest(target(fixture.circuit), 1L, stock, null, none, groups, common);
        PlanEnvironment some = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, LV, true)
            .machine("gregtech:assembler", 1, LV, true)
            .machine("gregtech:alloy_smelter", 1, LV, true)
            .build();
        assertBest(target(fixture.circuit), 1L, stock, null, some, groups, common);
        PlanEnvironment.Builder all = PlanEnvironment.builder();
        for (String machine : PlannerCircuitChoiceTest.ALL_MACHINES) {
            all.machine(machine, 1, LV, true);
        }
        assertBest(target(fixture.circuit), 1L, stock, null, all.build(), groups, common);
    }

    // ------------------------------------------------------------------ exhaustive check

    private static void assertBest(ItemStack target, long amount, Map<ItemKey, Long> stock,
        Map<FluidKey, Long> fluidAmounts, PlanEnvironment env, List<List<CraftRecipe>> groups,
        List<CraftRecipe> common) {
        List<CraftRecipe> allRecipes = new ArrayList<CraftRecipe>(common);
        for (List<CraftRecipe> group : groups) {
            allRecipes.addAll(group);
        }
        TestFluids fluids = new TestFluids();
        if (fluidAmounts != null) {
            for (Map.Entry<FluidKey, Long> entry : fluidAmounts.entrySet()) {
                fluids.set(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        CraftPlan full = plan(target, amount, stock, source(allRecipes), fluids, env);
        assertTrue(full.isPossible(), "full plan missing=" + full.getMissingItems());
        Cost fullCost = costOf(full, stock, fluids, env, allRecipes);
        // Every recipe order gives the same way and the same cost.
        for (List<CraftRecipe> order : permutations(allRecipes)) {
            CraftPlan ordered = plan(target, amount, stock, source(order), fluids, env);
            assertTrue(ordered.isPossible());
            assertEquals(fullCost, costOf(ordered, stock, fluids, env, allRecipes), "recipe order changed cost");
            assertEquals(
                stepFor(full, ItemKey.of(target)).getRecipe(),
                stepFor(ordered, ItemKey.of(target)).getRecipe());
        }
        Holder holder = new Holder();
        enumerateBest(
            target,
            amount,
            groups,
            0,
            new ArrayList<CraftRecipe>(common),
            stock,
            fluids,
            env,
            allRecipes,
            holder);
        assertNotNull(holder.plan, "no single way was possible");
        assertTrue(fullCost.compareTo(holder.cost) <= 0, "chosen cost " + fullCost + " is worse than " + holder.cost);
        assertEquals(holder.cost, fullCost, "chosen cost differs from exhaustive minimum");
        assertEquals(
            stepFor(holder.plan, ItemKey.of(target)).getRecipe(),
            stepFor(full, ItemKey.of(target)).getRecipe());
        assertEquals(holder.plan.getItemsTaken(), full.getItemsTaken());
        assertEquals(holder.plan.getItemsLeft(), full.getItemsLeft());
        assertEquals(holder.plan.getMissingItems(), full.getMissingItems());
    }

    private static final class Holder {

        Cost cost;
        CraftPlan plan;
    }

    private static void enumerateBest(ItemStack target, long amount, List<List<CraftRecipe>> groups, int index,
        List<CraftRecipe> chosen, Map<ItemKey, Long> stock, TestFluids fluids, PlanEnvironment env,
        List<CraftRecipe> allRecipes, Holder holder) {
        if (index == groups.size()) {
            CraftPlan plan = plan(target, amount, stock, source(chosen), fluids, env);
            if (!plan.isPossible()) {
                return;
            }
            Cost cost = costOf(plan, stock, fluids, env, allRecipes);
            if (holder.cost == null || cost.compareTo(holder.cost) < 0) {
                holder.cost = cost;
                holder.plan = plan;
            }
            return;
        }
        for (CraftRecipe recipe : groups.get(index)) {
            chosen.add(recipe);
            enumerateBest(target, amount, groups, index + 1, chosen, stock, fluids, env, allRecipes, holder);
            chosen.remove(chosen.size() - 1);
        }
    }

    // ------------------------------------------------------------------ reference cost

    private static final class Cost implements Comparable<Cost> {

        double material;
        long takenItems;
        double time;
        double energy;
        double toolWear;
        long crafts;
        int steps;

        @Override
        public int compareTo(Cost other) {
            if (!close(material, other.material)) {
                return material < other.material ? -1 : 1;
            }
            if (takenItems != other.takenItems) {
                return takenItems < other.takenItems ? -1 : 1;
            }
            if (!close(time, other.time)) {
                return time < other.time ? -1 : 1;
            }
            if (!close(energy, other.energy)) {
                return energy < other.energy ? -1 : 1;
            }
            if (!close(toolWear, other.toolWear)) {
                return toolWear < other.toolWear ? -1 : 1;
            }
            if (crafts != other.crafts) {
                return crafts < other.crafts ? -1 : 1;
            }
            if (steps != other.steps) {
                return steps < other.steps ? -1 : 1;
            }
            return 0;
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Cost && compareTo((Cost) obj) == 0;
        }

        @Override
        public int hashCode() {
            return 0;
        }

        @Override
        public String toString() {
            return "{material=" + material
                + ", taken="
                + takenItems
                + ", time="
                + time
                + ", energy="
                + energy
                + ", wear="
                + toolWear
                + ", crafts="
                + crafts
                + ", steps="
                + steps
                + "}";
        }
    }

    private static boolean close(double first, double second) {
        if (first == second) {
            return true;
        }
        double scale = Math.max(1.0D, Math.max(Math.abs(first), Math.abs(second)));
        return Math.abs(first - second) <= 1e-12D * scale;
    }

    private static Cost costOf(CraftPlan plan, Map<ItemKey, Long> stock, TestFluids fluids, PlanEnvironment env,
        List<CraftRecipe> allRecipes) {
        Cost cost = new Cost();
        Set<ItemKey> toolKeys = new HashSet<ItemKey>();
        for (CraftStep step : plan.getSteps()) {
            for (Ingredient tool : step.getRecipe()
                .getTools()) {
                for (ItemStack accepted : tool.getAccepted()) {
                    ItemKey key = ItemKey.of(accepted);
                    if (key != null) {
                        toolKeys.add(key);
                    }
                }
            }
        }
        for (ToolSummary summary : plan.getTools()) {
            ItemKey key = ItemKey.of(
                summary.getKind()
                    .getTemplate());
            if (key != null) {
                toolKeys.add(key);
            }
        }
        Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>(plan.getItemsTaken());
        // Tool acquisition steps are charged by wear, not by their whole craft.
        for (CraftStep step : plan.getSteps()) {
            ItemKey out = step.getRecipe()
                .getOutputKey();
            boolean toolCraft = out != null && toolKeys.contains(out);
            if (!toolCraft) {
                ItemStack outStack = step.getRecipe()
                    .getOutput();
                Item outItem = outStack.getItem();
                if (outItem != null && outItem.hasContainerItem(outStack)) {
                    ItemStack result = outItem.getContainerItem(outStack.copy());
                    toolCraft = result == null || result.getItem() == outItem;
                }
            }
            if (toolCraft) {
                for (Map.Entry<ItemKey, Long> used : step.getItemsUsed()
                    .entrySet()) {
                    long left = taken.containsKey(used.getKey()) ? taken.get(used.getKey())
                        .longValue() : 0L;
                    long delta = Math.min(
                        left,
                        used.getValue()
                            .longValue());
                    if (left - delta > 0L) {
                        taken.put(used.getKey(), Long.valueOf(left - delta));
                    } else {
                        taken.remove(used.getKey());
                    }
                }
            }
        }
        double material = 0.0D;
        for (Map.Entry<ItemKey, Long> entry : taken.entrySet()) {
            if (toolKeys.contains(entry.getKey()) || isWearTool(entry.getKey())) {
                continue;
            }
            long have = stock.containsKey(entry.getKey()) ? stock.get(entry.getKey())
                .longValue() : 0L;
            material += (double) entry.getValue()
                .longValue() * (have > 0L ? 1.0D / (double) have : 1.0D);
        }
        double toolWear = 0.0D;
        for (ToolSummary summary : plan.getTools()) {
            if (summary.getUsesNeeded() <= 0L || summary.getKind()
                .getMode() == ToolKind.WearMode.REUSABLE) {
                continue;
            }
            long maxUses = maxUses(summary);
            if (maxUses <= 0L) {
                continue;
            }
            double toolValue = toolValue(
                summary.getKind()
                    .getTemplate(),
                stock,
                allRecipes,
                env,
                fluids);
            double fraction = (double) summary.getUsesNeeded() / (double) maxUses;
            material += fraction * toolValue;
            toolWear += fraction;
        }
        double time = 0.0D;
        double energy = 0.0D;
        long crafts = 0L;
        for (CraftStep step : plan.getSteps()) {
            long times = step.getTimes();
            crafts += times;
            CraftRecipe recipe = step.getRecipe();
            if (recipe.isMachineRecipe()) {
                PlanEnvironment.MachineTiming timing = env
                    .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick());
                assertNotNull(timing, "machine recipe unavailable");
                time += timing.getTicksPerRun() * (double) times;
                energy += timing.getEnergyPerRun() * (double) times;
            } else {
                time += env.tableTicks(times);
            }
            for (CraftRecipe.ItemOutput out : recipe.getChanceOutputs()) {
                double expected = (double) out.getCount() * times * out.getChance() / 10000.0D;
                material -= expected * rawValue(out.getItem(), stock, allRecipes, env, fluids, 0);
            }
            for (CraftRecipe.FluidOutput out : recipe.getChanceFluidOutputs()) {
                double expected = (double) out.getAmount() * times * out.getChance() / 10000.0D;
                long have = fluids.getAmount(out.getFluid());
                material -= expected * (have > 0L ? 1.0D / (double) have : 1.0D);
            }
        }
        cost.material = material;
        cost.time = time;
        cost.energy = energy;
        cost.toolWear = toolWear;
        cost.crafts = crafts;
        cost.steps = plan.getSteps()
            .size();
        long takenItems = 0L;
        for (Long value : plan.getItemsTaken()
            .values()) {
            takenItems += value == null ? 0L : value.longValue();
        }
        cost.takenItems = takenItems;
        return cost;
    }

    private static long maxUses(ToolSummary summary) {
        if (summary.getKind()
            .getItem() instanceof ProcessingTestSupport.WearToolItem) {
            return ((ProcessingTestSupport.WearToolItem) summary.getKind()
                .getItem()).maxUses();
        }
        return 0L;
    }

    private static double toolValue(ItemStack template, Map<ItemKey, Long> stock, List<CraftRecipe> recipes,
        PlanEnvironment env, TestFluids fluids) {
        double best = Double.POSITIVE_INFINITY;
        for (CraftRecipe recipe : recipes) {
            if (recipe.getOutputCount() <= 0 || !RecipeSource.patternMatches(template, recipe.getOutputKey())) {
                continue;
            }
            if (recipe.isMachineRecipe()
                && env.machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick())
                    == null) {
                continue;
            }
            double cost = recipeCost(recipe, stock, recipes, env, fluids, 0);
            if (Double.isFinite(cost)) {
                best = Math.min(best, cost / (double) recipe.getOutputCount());
            }
        }
        return Double.isFinite(best) ? best : rawValue(ItemKey.of(template), stock, recipes, env, fluids, 0);
    }

    private static double recipeCost(CraftRecipe recipe, Map<ItemKey, Long> stock, List<CraftRecipe> recipes,
        PlanEnvironment env, TestFluids fluids, int depth) {
        double cost = 0.0D;
        for (Ingredient ingredient : recipe.getIngredients()) {
            double cheapest = Double.POSITIVE_INFINITY;
            for (ItemStack accepted : ingredient.getAccepted()) {
                ItemStack probe = accepted.copy();
                Item item = probe.getItem();
                if (item != null && item.hasContainerItem(probe)) {
                    ItemStack result = item.getContainerItem(probe.copy());
                    if (result == null || result.getItem() == item) {
                        continue;
                    }
                }
                ItemKey key = ItemKey.of(accepted);
                if (key != null) {
                    cheapest = Math.min(cheapest, rawValue(key, stock, recipes, env, fluids, depth));
                }
            }
            if (Double.isFinite(cheapest)) {
                cost += cheapest;
            }
        }
        for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
            .entrySet()) {
            long have = fluids.getAmount(fluid.getKey());
            cost += fluid.getValue()
                .longValue() * (have > 0L ? 1.0D / (double) have : 1.0D);
        }
        return cost;
    }

    private static double rawValue(ItemKey key, Map<ItemKey, Long> stock, List<CraftRecipe> recipes,
        PlanEnvironment env, TestFluids fluids, int depth) {
        if (key == null) {
            return 0.0D;
        }
        Long have = stock.get(key);
        if (have != null && have.longValue() > 0L) {
            return 1.0D / (double) have.longValue();
        }
        if (depth > 6) {
            return 1.0D;
        }
        double best = Double.POSITIVE_INFINITY;
        for (CraftRecipe recipe : recipes) {
            if (!key.equals(recipe.getOutputKey()) || recipe.getOutputCount() <= 0) {
                continue;
            }
            if (recipe.isMachineRecipe()
                && env.machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick())
                    == null) {
                continue;
            }
            double cost = recipeCost(recipe, stock, recipes, env, fluids, depth + 1);
            if (Double.isFinite(cost)) {
                best = Math.min(best, cost / (double) recipe.getOutputCount());
            }
        }
        return Double.isFinite(best) ? best : 1.0D;
    }

    private static boolean isWearTool(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        ItemStack probe = key.toStack(1);
        Item item = probe.getItem();
        if (!item.hasContainerItem(probe)) {
            return false;
        }
        ItemStack result = item.getContainerItem(probe.copy());
        return result == null || result.getItem() == item;
    }

    // ------------------------------------------------------------------ helpers

    private static ItemStack target(Item item) {
        return stack(item, 1);
    }

    private static Map<ItemKey, Long> stockOf(Object... pairs) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            Object first = pairs[i];
            long amount = ((Number) pairs[i + 1]).longValue();
            ItemKey key = first instanceof ItemStack ? ItemKey.of((ItemStack) first) : key((Item) first);
            if (amount > 0L) {
                stock.put(key, Long.valueOf(amount));
            }
        }
        return stock;
    }

    private static void put(Map<ItemKey, Long> stock, ItemStack stack, long amount) {
        stock.put(ItemKey.of(stack), Long.valueOf(amount));
    }

    private static CraftStep stepFor(CraftPlan plan, ItemKey output) {
        CraftStep found = null;
        for (CraftStep step : plan.getSteps()) {
            if (output.equals(
                step.getRecipe()
                    .getOutputKey())) {
                found = step;
            }
        }
        assertNotNull(found, "no target step in " + plan.getSteps());
        return found;
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        FluidStore fluids, PlanEnvironment env) {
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

    private static CraftRecipe table(ItemStack output, ItemStack... ingredients) {
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        return CraftRecipe.of(output, slots);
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

    private static ItemStack[] repeat(ItemStack stack, int count) {
        ItemStack[] result = new ItemStack[count];
        Arrays.fill(result, stack);
        return result;
    }

    private static List<List<CraftRecipe>> permutations(List<CraftRecipe> recipes) {
        List<List<CraftRecipe>> result = new ArrayList<List<CraftRecipe>>();
        if (recipes.size() > 4) {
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
