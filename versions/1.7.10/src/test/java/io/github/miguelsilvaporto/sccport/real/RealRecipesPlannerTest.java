package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.ToolSummary;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Real-pack regressions loaded from {@code scc.real.recipes}; skipped when it is not given. */
class RealRecipesPlannerTest {

    @BeforeAll
    static void requireRealRecipes() {
        assumeTrue(
            RealRecipes.configuredFolder() != null,
            "scc.real.recipes not set; pass -Pscc.real.recipes=<folder> or set SCC_REAL_RECIPES to run real recipe tests");
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    @Test
    void cupronickelIngotInC3IsOneAlloySmelterStep() {
        RealRecipes real = RealRecipes.loadConfigured();
        CraftPlan plan = plan(real, "C3", 15941, 4);
        assertTrue(plan.isPossible(), describe(real, plan));
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertFalse(plan.isLimitReached());
        assertEquals(
            1,
            plan.getSteps()
                .size(),
            describe(real, plan));
        CraftStep step = plan.getSteps()
            .get(0);
        assertEquals(
            "gregtech:gt.recipe.alloysmelter",
            step.getRecipe()
                .getMachineType());
        assertEquals(2L, step.getTimes());
        assertCount(plan.getItemsTaken(), real.key(4619), 2L);
        assertCount(plan.getItemsTaken(), real.key(12958), 2L);
        assertCount(plan.getItemsLeft(), real.key(15941), 4L);
        assertFalse(plan.hasMissing(), describe(real, plan));
    }

    @Test
    void ironPlateInC2IsPossibleWithoutMissingExtruderShape() {
        RealRecipes real = RealRecipes.loadConfigured();
        CraftPlan plan = plan(real, "C2", 4041, 8);
        assertTrue(plan.isPossible(), describe(real, plan));
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertFalse(plan.isLimitReached());
        assertEquals(
            1,
            plan.getSteps()
                .size(),
            describe(real, plan));
        assertEquals(
            "gregtech:gt.recipe.metalbender",
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getMachineType());
        assertEquals(
            8L,
            plan.getSteps()
                .get(0)
                .getTimes());
        assertCount(plan.getItemsTaken(), real.key(452), 8L);
        assertCount(plan.getItemsLeft(), real.key(4041), 8L);
        assertFalse(plan.hasMissing(), describe(real, plan));
        for (ItemKey missing : plan.getMissingItems()
            .keySet()) {
            assertFalse(
                displayName(missing).toLowerCase(Locale.ROOT)
                    .contains("extruder shape"));
        }
    }

    @Test
    void copperPlateInC5UsesNoCircuitOrScrewdriver() {
        RealRecipes real = RealRecipes.loadConfigured();
        CraftPlan plan = plan(real, "C5", 4251, 16);
        assertTrue(plan.isPossible(), describe(real, plan));
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertFalse(plan.isLimitReached());
        assertEquals(
            1,
            plan.getSteps()
                .size(),
            describe(real, plan));
        CraftStep step = plan.getSteps()
            .get(0);
        assertEquals(
            "gregtech:gt.recipe.metalbender",
            step.getRecipe()
                .getMachineType());
        assertEquals(16L, step.getTimes());
        assertCount(plan.getItemsTaken(), real.key(4619), 16L);
        assertCount(plan.getItemsLeft(), real.key(4251), 16L);
        assertFalse(plan.hasMissing(), describe(real, plan));
        assertNoCircuitOrScrewdriver(plan, describe(real, plan));
    }

    @Test
    void copperWireInC2UsesNoCircuitOrScrewdriver() {
        RealRecipes real = RealRecipes.loadConfigured();
        CraftPlan plan = plan(real, "C2", 4777, 8);
        assertTrue(plan.isPossible(), describe(real, plan));
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertFalse(plan.isLimitReached());
        assertEquals(
            1,
            plan.getSteps()
                .size(),
            describe(real, plan));
        CraftStep step = plan.getSteps()
            .get(0);
        assertEquals(
            "gregtech:gt.recipe.wiremill",
            step.getRecipe()
                .getMachineType());
        assertEquals(4L, step.getTimes());
        assertCount(plan.getItemsTaken(), real.key(4619), 4L);
        assertCount(plan.getItemsLeft(), real.key(4777), 8L);
        assertFalse(plan.hasMissing(), describe(real, plan));
        assertNoCircuitOrScrewdriver(plan, describe(real, plan));
    }

    @Test
    void vacuumTubeInG1BuildsItsToolsFromStock() {
        RealRecipes real = RealRecipes.loadConfigured();
        CraftPlan plan = plan(real, "G1", 4479, 1);
        assertFalse(plan.isPossible(), describe(real, plan));
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertFalse(plan.isLimitReached(), describe(real, plan));
        assertFalse(
            plan.getSteps()
                .isEmpty(),
            describe(real, plan));
        for (CraftStep step : plan.getSteps()) {
            assertFalse(
                step.getRecipe()
                    .isMachineRecipe(),
                "G1 has no machines: " + step);
        }
        assertEquals(
            1,
            plan.getMissingItems()
                .size(),
            describe(real, plan));
        Map.Entry<ItemKey, Long> missing = plan.getMissingItems()
            .entrySet()
            .iterator()
            .next();
        assertEquals(
            "Glass Tube",
            missing.getKey()
                .toStack(1)
                .getDisplayName());
        assertEquals(Long.valueOf(1L), missing.getValue());
        assertTrue(
            plan.getMissingFluids()
                .isEmpty(),
            describe(real, plan));
        assertNoPlaceholderMissing(plan);
        assertTrue(
            plan.getTools()
                .size() > 0,
            "G1 Vacuum Tube needs tools: " + describe(real, plan));
        for (ToolSummary tool : plan.getTools()) {
            assertEquals(0L, tool.getToolsTaken(), "G1 has no stock tools: " + tool);
            assertTrue(tool.getToolsCrafted() > 0L, "tool must be made from stock material: " + tool);
        }
        // The Garage 1 stock pays every tool and raw material for one Vacuum Tube.
        assertCount(plan.getItemsTaken(), real.key(536), 6L);
        assertCount(plan.getItemsTaken(), real.key(1575), 21L);
        assertCount(plan.getItemsTaken(), real.key(4619), 8L);
        assertCount(plan.getItemsTaken(), real.key(527), 2L);
        assertCount(plan.getItemsTaken(), real.key(36838), 1L);
    }

    @Test
    void electronicCircuitInG1ReportsTheNormalRecipeAndRawMissing() {
        RealRecipes real = RealRecipes.loadConfigured();
        CraftPlan plan = plan(real, "G1", 4466, 1);
        assertFalse(plan.isPossible(), describe(real, plan));
        assertEquals(PlanProblem.NONE, plan.getProblem());
        assertFalse(plan.isLimitReached(), describe(real, plan));
        assertEquals(
            27,
            plan.getSteps()
                .size(),
            describe(real, plan));
        Map<String, Long> missing = new LinkedHashMap<String, Long>();
        for (Map.Entry<ItemKey, Long> entry : plan.getMissingItems()
            .entrySet()) {
            missing.put(displayName(entry.getKey()), entry.getValue());
        }
        assertEquals(Long.valueOf(2L), missing.get("Glass Tube"), describe(real, plan));
        assertEquals(Long.valueOf(1L), missing.get("Wood Plank"), describe(real, plan));
        assertEquals(Long.valueOf(3L), missing.get("Rubber Sheet"), describe(real, plan));
        assertEquals(
            3,
            plan.getMissingItems()
                .size(),
            describe(real, plan));
        assertTrue(
            plan.getMissingFluids()
                .isEmpty(),
            describe(real, plan));
        assertNoPlaceholderMissing(plan);
        assertFalse(missing.containsKey("Integrated Logic Circuit"), "the exotic circuit shortcut must not be chosen");
        assertFalse(
            missing.containsKey("Counter Sensor Location Card"),
            "the exotic sensor card shortcut must not be chosen");
        assertTrue(
            plan.getTools()
                .size() > 0,
            describe(real, plan));
        for (ToolSummary tool : plan.getTools()) {
            assertEquals(0L, tool.getToolsTaken(), describe(real, plan));
            assertTrue(tool.getToolsCrafted() > 0L, describe(real, plan));
        }
        boolean vacuumTube = false;
        boolean resistor = false;
        boolean circuitBoard = false;
        for (CraftStep step : plan.getSteps()) {
            String output = displayName(
                step.getRecipe()
                    .getOutputKey());
            vacuumTube |= "Vacuum Tube".equals(output);
            resistor |= "Resistor".equals(output);
            circuitBoard |= "Circuit Board".equals(output);
        }
        assertTrue(vacuumTube, "normal way needs vacuum tubes: " + describe(real, plan));
        assertTrue(resistor, "normal way needs resistors: " + describe(real, plan));
        assertTrue(circuitBoard, "normal way needs a circuit board: " + describe(real, plan));
    }

    @Test
    void vacuumTubeInG2ToG4HasCompleteMissingPlanWithoutVisitedLimit() {
        RealRecipes real = RealRecipes.loadConfigured();
        for (String net : new String[] { "G2", "G3", "G4" }) {
            CraftPlan plan = plan(real, net, 4479, 1);
            assertFalse(plan.isPossible(), net + " " + describe(real, plan));
            assertEquals(PlanProblem.NONE, plan.getProblem(), net + " " + describe(real, plan));
            assertFalse(plan.isLimitReached(), net + " " + describe(real, plan));
            assertFalse(
                plan.getSteps()
                    .isEmpty(),
                net + " " + describe(real, plan));
            assertNoPlaceholderMissing(plan);
            if ("G3".equals(net)) {
                assertEquals(
                    1,
                    plan.getMissingItems()
                        .size(),
                    describe(real, plan));
                Map.Entry<ItemKey, Long> missing = plan.getMissingItems()
                    .entrySet()
                    .iterator()
                    .next();
                assertEquals(
                    "Mold (Ball)",
                    missing.getKey()
                        .toStack(1)
                        .getDisplayName());
                assertTrue(
                    plan.getMissingFluids()
                        .isEmpty(),
                    describe(real, plan));
                assertToolsCraftedFromWorkshop(plan, "G3");
            } else {
                assertTrue(
                    plan.getMissingItems()
                        .isEmpty(),
                    describe(real, plan));
                assertCountFluid(plan, "molten.brass", 144L);
                assertCountFluid(plan, "molten.steel", 576L);
                assertEquals(
                    2,
                    plan.getMissingFluids()
                        .size(),
                    describe(real, plan));
                assertToolsCraftedFromWorkshop(plan, net);
            }
        }
    }

    @Test
    void electronicCircuitInG2ToG4HasCompleteMissingPlanWithoutVisitedLimit() {
        RealRecipes real = RealRecipes.loadConfigured();
        for (String net : new String[] { "G2", "G3", "G4" }) {
            CraftPlan plan = plan(real, net, 4466, 1);
            assertFalse(plan.isPossible(), net + " " + describe(real, plan));
            assertEquals(PlanProblem.NONE, plan.getProblem(), net + " " + describe(real, plan));
            assertFalse(plan.isLimitReached(), net + " " + describe(real, plan));
            boolean g3 = "G3".equals(net);
            assertEquals(
                g3 ? 30 : "G2".equals(net) ? 26 : 20,
                plan.getSteps()
                    .size(),
                net + " " + describe(real, plan));
            assertTrue(
                displayName(
                    plan.getSteps()
                        .get(
                            plan.getSteps()
                                .size() - 1)
                        .getRecipe()
                        .getOutputKey()).equals("Electronic Circuit"),
                net + " " + describe(real, plan));
            for (CraftStep step : plan.getSteps()) {
                assertFalse(
                    step.getRecipe()
                        .isMachineRecipe()
                        && "gregtech:gt.recipe.assembler".equals(
                            step.getRecipe()
                                .getMachineType())
                        && displayName(
                            step.getRecipe()
                                .getOutputKey()).equals("Electronic Circuit"),
                    net + " must use the normal table recipe, not the card shortcut: " + describe(real, plan));
            }
            assertNoPlaceholderMissing(plan);
            if (g3) {
                assertEquals(
                    1,
                    plan.getMissingItems()
                        .size(),
                    net + " " + describe(real, plan));
                Map.Entry<ItemKey, Long> missing = plan.getMissingItems()
                    .entrySet()
                    .iterator()
                    .next();
                assertEquals(
                    "Mold (Ball)",
                    missing.getKey()
                        .toStack(1)
                        .getDisplayName());
                assertEquals(Long.valueOf(1L), missing.getValue());
                assertEquals(
                    1,
                    plan.getMissingFluids()
                        .size(),
                    net + " " + describe(real, plan));
                assertEquals(
                    Long.valueOf(18L),
                    plan.getMissingFluids()
                        .values()
                        .iterator()
                        .next());
            } else {
                assertTrue(
                    plan.getMissingItems()
                        .isEmpty(),
                    net + " " + describe(real, plan));
                assertCountFluid(plan, "molten.brass", 144L);
                assertCountFluid(plan, "molten.steel", 576L);
                assertEquals(
                    2,
                    plan.getMissingFluids()
                        .size(),
                    net + " " + describe(real, plan));
            }
            assertTrue(
                plan.getTools()
                    .size() > 0,
                net + " uses tools: " + describe(real, plan));
            for (ToolSummary tool : plan.getTools()) {
                if ("G4".equals(net)) {
                    assertTrue(tool.getToolsTaken() > 0L, "G4 uses its stock tools: " + tool);
                    assertEquals(0L, tool.getToolsCrafted(), "G4 does not craft tools: " + tool);
                } else {
                    assertEquals(0L, tool.getToolsTaken(), net + " has no stock tools: " + tool);
                    assertTrue(tool.getToolsCrafted() > 0L, net + " must craft tools: " + tool);
                }
            }
        }
    }

    private static CraftPlan plan(RealRecipes real, String networkName, int targetNumber, int amount) {
        CraftPlan plan = real.plan(networkName, real.key(targetNumber), amount, FluidStore.empty());
        RealRecipes.Network network = real.network(networkName);
        if (plan.isPossible()) {
            assertNull(
                PlanChecker.check(plan, amount, network.stock(), FluidStore.empty(), RealRecipes.environment(network)),
                describe(real, plan));
        }
        return plan;
    }

    private static void assertToolsCraftedFromWorkshop(CraftPlan plan, String net) {
        if ("G4".equals(net)) {
            assertFalse(
                plan.getTools()
                    .isEmpty(),
                "G4 uses its stock tools");
            for (ToolSummary tool : plan.getTools()) {
                assertTrue(tool.getToolsTaken() > 0L, "G4 should take its stock tools: " + tool);
                assertEquals(0L, tool.getToolsCrafted(), "G4 does not craft tools: " + tool);
            }
        } else {
            assertFalse(
                plan.getTools()
                    .isEmpty(),
                net + " needs crafted tools");
            for (ToolSummary tool : plan.getTools()) {
                assertEquals(0L, tool.getToolsTaken(), net + " has no stock tools: " + tool);
                assertTrue(tool.getToolsCrafted() > 0L, net + " must craft tools: " + tool);
            }
        }
    }

    private static void assertNoCircuitOrScrewdriver(CraftPlan plan, String context) {
        for (CraftStep step : plan.getSteps()) {
            String output = displayName(
                step.getRecipe()
                    .getOutputKey()).toLowerCase(Locale.ROOT);
            assertFalse(output.contains("programmed circuit"), context + " step " + output);
            assertFalse(output.contains("screwdriver"), context + " step " + output);
            for (ItemKey used : step.getItemsUsed()
                .keySet()) {
                String name = displayName(used).toLowerCase(Locale.ROOT);
                assertFalse(name.contains("programmed circuit"), context + " used " + name);
                assertFalse(name.contains("screwdriver"), context + " used " + name);
            }
        }
        for (ItemKey taken : plan.getItemsTaken()
            .keySet()) {
            String name = displayName(taken).toLowerCase(Locale.ROOT);
            assertFalse(name.contains("programmed circuit"), context + " taken " + name);
            assertFalse(name.contains("screwdriver"), context + " taken " + name);
        }
        for (ItemKey missing : plan.getMissingItems()
            .keySet()) {
            String name = displayName(missing).toLowerCase(Locale.ROOT);
            assertFalse(name.contains("programmed circuit"), context + " missing " + name);
            assertFalse(name.contains("screwdriver"), context + " missing " + name);
        }
    }

    private static void assertNoPlaceholderMissing(CraftPlan plan) {
        for (ItemKey key : plan.getMissingItems()
            .keySet()) {
            String registry = "";
            try {
                registry = String.valueOf(Item.itemRegistry.getNameForObject(key.getItem()));
            } catch (RuntimeException ignored) {
                // keep empty
            }
            String text = (registry + " " + displayName(key)).toLowerCase(Locale.ROOT);
            assertFalse(text.contains("dreamcraft:circuit"), text);
            assertFalse(text.contains("any ulv circuit"), text);
            assertFalse(text.contains("any lv circuit"), text);
            assertFalse(text.contains("placeholder"), text);
        }
    }

    private static void assertCount(Map<ItemKey, Long> map, ItemKey key, long expected) {
        assertNotNull(key);
        assertEquals(Long.valueOf(expected), map.get(key));
    }

    private static void assertCountFluid(CraftPlan plan, String fluidName, long expected) {
        for (Map.Entry<FluidKey, Long> entry : plan.getMissingFluids()
            .entrySet()) {
            if (fluidName.equals(
                entry.getKey()
                    .getName())) {
                assertEquals(Long.valueOf(expected), entry.getValue());
                return;
            }
        }
        throw new AssertionError("missing fluid " + fluidName + " in " + plan.getMissingFluids());
    }

    private static String displayName(ItemKey key) {
        if (key == null) {
            return "null";
        }
        return key.toStack(1)
            .getDisplayName();
    }

    private static String describe(RealRecipes real, CraftPlan plan) {
        StringBuilder builder = new StringBuilder();
        builder.append("possible=")
            .append(plan.isPossible())
            .append(" problem=")
            .append(plan.getProblem())
            .append(" steps=")
            .append(
                plan.getSteps()
                    .size())
            .append(" taken=")
            .append(plan.getItemsTaken())
            .append(" missing=")
            .append(plan.getMissingItems())
            .append(" missingFluids=")
            .append(plan.getMissingFluids())
            .append(" tools=")
            .append(plan.getTools());
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            builder.append("\n  ")
                .append(step.getTimes())
                .append("x ")
                .append(
                    recipe.getOutputKey()
                        .toStack(1)
                        .getDisplayName())
                .append(" [")
                .append(recipe.isMachineRecipe() ? recipe.getMachineType() : "mesa")
                .append("] items=")
                .append(step.getItemsUsed())
                .append(" tools=")
                .append(step.getToolUses());
        }
        return builder.toString();
    }
}
