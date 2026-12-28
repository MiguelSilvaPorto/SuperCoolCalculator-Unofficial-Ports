package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.craft.ToolDetail;
import io.github.miguelsilvaporto.sccport.order.OrderMaxPlanner;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeBuilder;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RealRecipesToolTest {

    @BeforeAll
    static void requireRealRecipes() {
        org.junit.jupiter.api.Assumptions
            .assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        org.junit.jupiter.api.Assumptions
            .assumeTrue(
                !RealRecipes.configuredCompleteFolder(),
                "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    private static final int ELECTRONIC_CIRCUIT = 4466;
    private static final int GLASS_TUBE = 4960;
    private static final int STEEL_INGOT = 1575;

    @Test
    void electronicCircuitToolsReserveOrderSteelUseAlternativesAndCountWornTools() {
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network g1 = real.network("G1");
        ItemKey target = real.key(ELECTRONIC_CIRCUIT);
        assertEquals(
            "Electronic Circuit",
            target.toStack(1)
                .getDisplayName());
        Map<ItemKey, Long> stock = workingStock(real, g1, target, 10);

        CraftPlan baseline = plan(real, g1, target, 10, stock, FluidStore.empty());
        assertTrue(baseline.isPossible(), describe(baseline));
        List<ItemKey> toolKeys = new ArrayList<ItemKey>();
        for (ToolDetail detail : baseline.getToolDetails()) {
            if (detail.getTool() != null) {
                toolKeys.add(detail.getTool());
            }
        }
        assertFalse(toolKeys.isEmpty(), "Electronic Circuit must use tools");

        // With every tool already in stock the plan only takes order material.
        Map<ItemKey, Long> withTools = new LinkedHashMap<ItemKey, Long>(stock);
        for (ItemKey tool : toolKeys) {
            withTools.put(tool, 1L);
        }
        CraftPlan noTools = plan(real, g1, target, 10, withTools, FluidStore.empty());
        assertTrue(noTools.isPossible(), describe(noTools));
        ItemKey steel = null;
        for (ItemKey key : noTools.getItemsTaken()
            .keySet()) {
            if ("Steel Ingot".equals(
                key.toStack(1)
                    .getDisplayName())) {
                steel = key;
                break;
            }
        }
        assertNotNull(steel, "order takes Steel Ingot");
        long orderSteel = noTools.getItemsTaken()
            .get(steel)
            .longValue();
        assertTrue(orderSteel > 0L);

        ToolDetail fileTool = null;
        for (ToolDetail detail : noTools.getToolDetails()) {
            if (detail.getTool() != null && detail.getTool()
                .toStack(1)
                .getDisplayName()
                .toLowerCase(java.util.Locale.ROOT)
                .contains("file")) {
                fileTool = detail;
                break;
            }
        }
        assertNotNull(fileTool, "Electronic Circuit uses a File");

        // (a) Steel enough for the order only; the missing File can be made of other stored metal.
        Map<ItemKey, Long> tight = new LinkedHashMap<ItemKey, Long>(stock);
        tight.put(steel, Long.valueOf(orderSteel));
        for (ItemKey tool : toolKeys) {
            if (!sameTool(tool, fileTool.getTool())) {
                tight.put(tool, 1L);
            }
        }
        CraftPlan savedSteel = plan(real, g1, target, 10, tight, FluidStore.empty());
        assertTrue(savedSteel.isPossible(), describe(savedSteel));
        assertEquals(
            Long.valueOf(orderSteel),
            savedSteel.getItemsTaken()
                .get(steel));
        ToolDetail madeFile = toolDetailByDisplay(savedSteel, "File");
        assertNotNull(madeFile, describe(savedSteel));
        assertTrue(madeFile.getToolsCrafted() > 0L);
        assertEquals(0L, madeFile.getToolsTaken());
        assertNotNull(madeFile.getMaterial());
        assertFalse(
            "Steel".equals(madeFile.getMaterial()),
            "the File must use another stored material, worked=" + madeFile.getMaterial());

        // (b) Only steel as tool material: the missing File counts in missing steel and Max.
        Map<ItemKey, Long> onlySteel = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : noTools.getItemsTaken()
            .entrySet()) {
            if (isAnyTool(entry.getKey(), toolKeys)) {
                continue;
            }
            onlySteel.put(entry.getKey(), entry.getValue());
        }
        onlySteel.put(steel, Long.valueOf(orderSteel));
        ItemKey wood = keyByDisplay(stock, "Oak Wood");
        if (wood != null) {
            onlySteel.put(wood, Long.valueOf(64L));
        }
        for (ItemKey tool : toolKeys) {
            if (!sameTool(tool, fileTool.getTool())) {
                onlySteel.put(tool, 1L);
            }
        }
        CraftPlan missing = plan(real, g1, target, 10, onlySteel, FluidStore.empty());
        assertFalse(missing.isPossible(), "steel for the order is not enough for the File too");
        Long missingSteel = missing.getMissingItems()
            .get(steel);
        assertNotNull(missingSteel, describe(missing));
        assertTrue(missingSteel.longValue() > 0L);
        assertFalse(
            missing.getMissingItems()
                .containsKey(real.key(GLASS_TUBE)));
        OrderMaxPlanner.Result max = OrderMaxPlanner.evaluate(
            target.toStack(1),
            onlySteel,
            real.source(g1),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            new HashSet<String>(g1.machineTypes()),
            RecipeChoices.NONE,
            RealRecipes.environment(g1),
            null);
        assertTrue(max.getMaxAmount() < 10, "Max must not claim 10 with the File steel missing: " + max.getMaxAmount());

        // (c) A worn stock tool is used first; only the missing uses make a new tool.
        ToolDetail chosen = toolWithUses(noTools, toolKeys);
        assertNotNull(chosen, "some tool has uses: " + noTools.getToolDetails());
        long usesNeeded = chosen.getUsesNeeded();
        ItemStack fresh = chosen.getTool()
            .toStack(1);
        long life = toolUses(fresh);
        assertTrue(life > 1L, "real tool has several uses: " + life);
        long remaining = Math.max(1L, usesNeeded - 1L);
        if (remaining >= life) {
            remaining = Math.max(1L, life - 1L);
        }
        ItemStack worn = wornTool(fresh, life - remaining);
        assertNotNull(worn);
        Map<ItemKey, Long> wornStock = new LinkedHashMap<ItemKey, Long>(stock);
        for (ItemKey tool : toolKeys) {
            if (!sameTool(tool, chosen.getTool())) {
                wornStock.put(tool, 1L);
            }
        }
        wornStock.put(ItemKey.of(worn), 1L);
        CraftPlan wornPlan = plan(real, g1, target, 10, wornStock, FluidStore.empty());
        assertTrue(wornPlan.isPossible(), describe(wornPlan));
        long taken = 0L;
        long crafted = 0L;
        for (ToolDetail detail : wornPlan.getToolDetails()) {
            if (detail.getTool() != null && detail.getTool()
                .toStack(1)
                .getDisplayName()
                .equals(fresh.getDisplayName())) {
                taken += detail.getToolsTaken();
                crafted += detail.getToolsCrafted();
            }
        }
        assertTrue(taken >= 1L, "the worn tool is used first");
        long expectedNew = (Math.max(0L, usesNeeded - remaining) + life - 1L) / life;
        assertEquals(expectedNew, crafted, "only as many new tools as the remaining uses need");

        // (d) Preview and tree name the made tool with material and cost; stock tool is used only.
        OrderPlanData data = OrderPlanData.fromPlan(savedSteel, tight, tight, target, 10, 1);
        OrderPlanData.Tool previewFile = null;
        for (OrderPlanData.Tool tool : data.getTools()) {
            if (tool.getTemplate() != null && tool.getTemplate()
                .toStack(1)
                .getDisplayName()
                .toLowerCase(java.util.Locale.ROOT)
                .contains("file")) {
                previewFile = tool;
                break;
            }
        }
        assertNotNull(previewFile);
        assertNotNull(previewFile.getMaterial());
        assertFalse(
            previewFile.getMaterial()
                .isEmpty());
        assertFalse(
            previewFile.getCost()
                .isEmpty(),
            "made tool preview carries its cost");
        assertTrue(previewFile.getToolsCrafted() > 0L);
        OrderTreeData tree = OrderTreeBuilder
            .build(1, target.toStack(1), 10, savedSteel, tight, real.source(g1), RecipeChoices.NONE);
        OrderTreeData.Node madeNode = findToolNode(tree.getRoot(), previewFile.getTemplate());
        assertNotNull(madeNode, "tree has the made File");
        assertTrue(madeNode.isTool());
        assertEquals(OrderTreeData.NodeKind.CRAFT, madeNode.getKind());
        assertNotNull(madeNode.getRecipeId());

        OrderTreeData usedTree = OrderTreeBuilder
            .build(1, target.toStack(1), 10, noTools, withTools, real.source(g1), RecipeChoices.NONE);
        OrderTreeData.Node usedNode = findToolNode(usedTree.getRoot(), fileTool.getTool());
        assertNotNull(usedNode, "tree has the stock File");
        assertTrue(usedNode.isTool());
        assertEquals(OrderTreeData.NodeKind.STORAGE, usedNode.getKind(), "used-only tool is not crafted/consumed");
        assertEquals(null, usedNode.getRecipeId());
    }

    @Test
    void realMachinesBeatHandToolsForPlatesWiresRodsBoltsAndDusts() {
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network g1 = real.network("G1");
        RealRecipes.Network g2 = real.network("G2");
        Map<ItemKey, Long> handStock = new LinkedHashMap<ItemKey, Long>(g1.stock());
        handStock.put(real.key(4619), Long.valueOf(2048L)); // Copper Ingot
        handStock.put(real.key(1575), Long.valueOf(2048L)); // Steel Ingot
        handStock.put(real.key(11308), Long.valueOf(2048L)); // Red Alloy Ingot

        // Copper Wire: wire mill gives 2 per ingot, hand needs a plate and tool.
        ItemKey copperWire = real.key(4777);
        CraftPlan handWire = OrderPlanningPlan.plan(real, g1, copperWire, 8, handStock);
        CraftPlan machineWire = OrderPlanningPlan.plan(real, g2, copperWire, 8, handStock);
        assertTrue(handWire.isPossible(), describe(handWire));
        assertTrue(machineWire.isPossible(), describe(machineWire));
        assertTrue(
            machineMaterial(machineWire, 4619) < machineMaterial(handWire, 4619)
                || machineMaterial(machineWire, 4619) <= machineMaterial(handWire, 4619)
                    && machineWire.getMaterialCost() <= handWire.getMaterialCost());
        assertTrue(
            stepTimesForOutput(machineWire, copperWire) < stepTimesForOutput(handWire, copperWire)
                || recipeOutputCount(machineWire, copperWire) >= 2,
            "machine wire recipe keeps its better yield");

        // Steel Rod: lathe takes one ingot; hand rod needs more material and a tool.
        ItemKey steelRod = real.key(4782);
        CraftPlan handRod = OrderPlanningPlan.plan(real, g1, steelRod, 4, handStock);
        CraftPlan machineRod = OrderPlanningPlan.plan(real, g2, steelRod, 4, handStock);
        assertTrue(handRod.isPossible(), describe(handRod));
        assertTrue(machineRod.isPossible(), describe(machineRod));
        assertTrue(machineMaterial(machineRod, 1575) <= machineMaterial(handRod, 1575));

        // Copper Plate: bender takes one ingot; hand plate takes more material.
        ItemKey copperPlate = real.key(4251);
        CraftPlan handPlate = OrderPlanningPlan.plan(real, g1, copperPlate, 4, handStock);
        CraftPlan machinePlate = OrderPlanningPlan.plan(real, g2, copperPlate, 4, handStock);
        assertTrue(handPlate.isPossible(), describe(handPlate));
        assertTrue(machinePlate.isPossible(), describe(machinePlate));
        assertTrue(machineMaterial(machinePlate, 4619) <= machineMaterial(handPlate, 4619));
        assertTrue(machinePlate.getMaterialCost() <= handPlate.getMaterialCost() + 1.0e-6D);

        // Red Alloy Bolt: extruder gives a batch from one rod compared with hand bolts.
        ItemKey bolt = real.key(4961);
        CraftPlan handBolt = OrderPlanningPlan.plan(real, g1, bolt, 8, handStock);
        CraftPlan machineBolt = OrderPlanningPlan.plan(real, g2, bolt, 8, handStock);
        assertTrue(handBolt.isPossible(), describe(handBolt));
        assertTrue(machineBolt.isPossible(), describe(machineBolt));
        assertTrue(
            machineBolt.getSteps()
                .size()
                <= handBolt.getSteps()
                    .size(),
            "machine bolt plan is not longer");

        // Steel Dust: macerator makes dust from one ingot without a hand tool.
        ItemKey dust = real.key(13831);
        CraftPlan handDust = OrderPlanningPlan.plan(real, g1, dust, 1, handStock);
        CraftPlan machineDust = OrderPlanningPlan.plan(real, g2, dust, 1, handStock);
        assertTrue(machineDust.isPossible(), describe(machineDust));
        if (handDust.isPossible()) {
            assertTrue(machineMaterial(machineDust, 1575) <= machineMaterial(handDust, 1575));
            assertTrue(machineDust.getMaterialCost() <= handDust.getMaterialCost() + 1.0e-6D);
        }
    }

    private static Map<ItemKey, Long> workingStock(RealRecipes real, RealRecipes.Network network, ItemKey target,
        int amount) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(network.stock());
        stock.remove(target);
        for (int round = 0; round < 4; round++) {
            CraftPlan plan = plan(real, network, target, amount, stock, FluidStore.empty());
            if (plan.isPossible()) {
                return stock;
            }
            if (plan.getMissingItems()
                .isEmpty()) {
                throw new AssertionError("cannot make G1 order possible: " + describe(plan));
            }
            for (Map.Entry<ItemKey, Long> missing : plan.getMissingItems()
                .entrySet()) {
                Long current = stock.get(missing.getKey());
                long value = current == null ? 0L : current.longValue();
                stock.put(
                    missing.getKey(),
                    Long.valueOf(
                        value + Math.max(
                            1L,
                            missing.getValue()
                                .longValue())));
            }
        }
        throw new AssertionError("stock still lacks items for G1 order");
    }

    private static CraftPlan plan(RealRecipes real, RealRecipes.Network network, ItemKey target, int amount,
        Map<ItemKey, Long> stock, FluidStore fluids) {
        Map<ItemKey, Long> planning = new LinkedHashMap<ItemKey, Long>(stock);
        planning.remove(target);
        Set<String> free = new HashSet<String>(network.machineTypes());
        PlanEnvironment env = RealRecipes.environment(network);
        RecipeSource source = real.source(network);
        return CraftPlanner.plan(
            target.toStack(1),
            amount,
            planning,
            source,
            fluids,
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            free,
            RecipeChoices.NONE,
            env,
            null);
    }

    private static boolean sameTool(ItemKey first, ItemKey second) {
        return first != null && second != null
            && first.toStack(1)
                .getItem()
                == second.toStack(1)
                    .getItem()
            && first.getDamage() == second.getDamage();
    }

    private static boolean isAnyTool(ItemKey key, List<ItemKey> tools) {
        for (ItemKey tool : tools) {
            if (sameTool(key, tool)) {
                return true;
            }
        }
        return false;
    }

    private static ToolDetail toolDetailByDisplay(CraftPlan plan, String word) {
        for (ToolDetail detail : plan.getToolDetails()) {
            if (detail.getTool() != null && detail.getTool()
                .toStack(1)
                .getDisplayName()
                .toLowerCase(java.util.Locale.ROOT)
                .contains(word.toLowerCase(java.util.Locale.ROOT))) {
                return detail;
            }
        }
        return null;
    }

    private static ToolDetail toolWithUses(CraftPlan plan, List<ItemKey> tools) {
        for (ToolDetail detail : plan.getToolDetails()) {
            if (detail.getTool() != null && detail.getUsesNeeded() > 0L) {
                return detail;
            }
        }
        return null;
    }

    private static long toolUses(ItemStack fresh) {
        ItemStack current = fresh.copy();
        long uses = 0L;
        for (int guard = 0; guard < 100000; guard++) {
            ItemStack next = current.getItem()
                .getContainerItem(current);
            if (next == null || next.getItem() == null) {
                break;
            }
            uses++;
            current = next.copy();
            current.stackSize = 1;
        }
        return uses + 1L;
    }

    private static ItemStack wornTool(ItemStack fresh, long usedUses) {
        ItemStack current = fresh.copy();
        for (long i = 0; i < usedUses; i++) {
            ItemStack next = current.getItem()
                .getContainerItem(current);
            if (next == null || next.getItem() == null) {
                return current;
            }
            current = next.copy();
            current.stackSize = 1;
        }
        return current;
    }

    private static OrderTreeData.Node findToolNode(OrderTreeData.Node node, ItemKey tool) {
        if (node == null) {
            return null;
        }
        if (node.isTool() && node.getItem() != null && sameTool(node.getItem(), tool)) {
            return node;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            OrderTreeData.Node found = findToolNode(child, tool);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static ItemKey keyByDisplay(Map<ItemKey, Long> stock, String name) {
        for (ItemKey key : stock.keySet()) {
            if (name.equals(
                key.toStack(1)
                    .getDisplayName())) {
                return key;
            }
        }
        return null;
    }

    private static long machineMaterial(CraftPlan plan, int number) {
        RealRecipes real = RealRecipes.loadConfigured();
        return itemAmount(plan, real.key(number));
    }

    private static long itemAmount(CraftPlan plan, ItemKey key) {
        Long value = plan.getItemsTaken()
            .get(key);
        return value == null ? 0L : value.longValue();
    }

    private static long stepTimesForOutput(CraftPlan plan, ItemKey key) {
        long total = 0L;
        for (CraftStep step : plan.getSteps()) {
            if (key.equals(
                step.getRecipe()
                    .getOutputKey())) {
                total += step.getTimes();
            }
        }
        return total;
    }

    private static int recipeOutputCount(CraftPlan plan, ItemKey key) {
        int count = 0;
        for (CraftStep step : plan.getSteps()) {
            if (key.equals(
                step.getRecipe()
                    .getOutputKey())) {
                count = Math.max(
                    count,
                    step.getRecipe()
                        .getOutputCount());
            }
        }
        return count;
    }

    private static String describe(CraftPlan plan) {
        return "possible=" + plan.isPossible()
            + " problem="
            + plan.getProblem()
            + " steps="
            + plan.getSteps()
                .size()
            + " missing="
            + display(plan.getMissingItems())
            + " missingFluids="
            + plan.getMissingFluids()
            + " taken="
            + display(plan.getItemsTaken());
    }

    private static Map<String, Long> display(Map<ItemKey, Long> map) {
        Map<String, Long> result = new LinkedHashMap<String, Long>();
        for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
            result.put(
                entry.getKey()
                    .toStack(1)
                    .getDisplayName(),
                entry.getValue());
        }
        return result;
    }

    private static CraftPlan planViaOrder(RealRecipes real, RealRecipes.Network network, ItemKey target, int amount,
        Map<ItemKey, Long> stock) {
        return plan(real, network, target, amount, stock, FluidStore.empty());
    }

    private static final class OrderPlanningPlan {

        static CraftPlan plan(RealRecipes real, RealRecipes.Network network, ItemKey target, int amount,
            Map<ItemKey, Long> stock) {
            return planViaOrder(real, network, target, amount, stock);
        }
    }
}
