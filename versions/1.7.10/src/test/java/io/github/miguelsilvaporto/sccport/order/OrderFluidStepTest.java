package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderFluidStepTest {

    @Test
    void fluidStepAppearsInPlanCodecAndTree() {
        OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();
        Item dust = resolver.item();
        Item product = resolver.item();
        Fluid fluid = resolver.fluid();
        FluidKey fluidKey = FluidKey.of(fluid, null);
        ItemStack dustStack = OrderTestSupport.stack(dust, 1);
        ItemStack productStack = OrderTestSupport.stack(product, 1);
        CraftRecipe fluidRecipe = CraftRecipe.machine(
            null,
            "test:chem",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(dustStack)),
            null,
            Collections.singletonMap(fluidKey, Long.valueOf(144L)),
            20,
            32L,
            null,
            Collections.singletonList(new CraftRecipe.FluidOutput(fluidKey, 144L, 10000)));
        CraftRecipe productRecipe = CraftRecipe.machine(
            productStack,
            "test:solid",
            Collections.<Ingredient>emptyList(),
            Collections.<Ingredient>emptyList(),
            Collections.singletonMap(fluidKey, Long.valueOf(144L)),
            null,
            20,
            32L,
            null,
            null);
        Source source = new Source().add(fluidRecipe).add(productRecipe);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ItemKey.of(dustStack), Long.valueOf(1L));
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("test:chem", 1, 32L, true)
            .machine("test:solid", 1, 32L, true)
            .build();
        CraftPlan plan = CraftPlanner.plan(
            productStack,
            1L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            env,
            null);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " " + plan.getMissingFluids());

        OrderPlanData data = OrderPlanData.fromPlan(
            plan,
            stock,
            stock,
            ItemKey.of(productStack),
            1,
            7);
        OrderPlanData.Step fluidStep = null;
        for (OrderPlanData.Step step : data.getSteps()) {
            if (step.isFluid()) {
                fluidStep = step;
            }
        }
        assertNotNull(fluidStep, "plan window lists the fluid step");
        assertEquals(fluidKey, fluidStep.getOutputFluid());
        assertEquals(144L, fluidStep.getFluidAmount());
        OrderPlanData decoded = OrderPlanCodec.decode(OrderPlanCodec.encode(data, resolver), resolver);
        boolean decodedFluid = false;
        for (OrderPlanData.Step step : decoded.getSteps()) {
            if (step.isFluid() && fluidKey.equals(step.getOutputFluid())) {
                decodedFluid = true;
                assertEquals(144L, step.getFluidAmount());
            }
        }
        assertTrue(decodedFluid, "fluid step survives the plan codec");
        assertFalse(OrderPlanData.fluidName(fluidKey).isEmpty());

        OrderTreeData tree = OrderTreeBuilder.build(
            7,
            productStack,
            1,
            plan,
            stock,
            source,
            RecipeChoices.NONE);
        OrderTreeData.Node fluidNode = findFluid(tree.getRoot(), fluidKey);
        assertNotNull(fluidNode, "recipe tree shows the fluid branch");
        assertEquals(OrderTreeData.NodeKind.CRAFT, fluidNode.getKind());
        assertEquals(144L, fluidNode.getAmount());
        OrderTreeData decodedTree = OrderTreeCodec
            .decode(OrderTreeCodec.encode(tree, resolver), resolver);
        assertNotNull(findFluid(decodedTree.getRoot(), fluidKey), "fluid tree node survives the tree codec");
    }

    private static OrderTreeData.Node findFluid(OrderTreeData.Node node, FluidKey key) {
        if (node == null) {
            return null;
        }
        if (node.isFluid() && key.equals(node.getFluid())) {
            return node;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            OrderTreeData.Node found = findFluid(child, key);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static final class Source implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> items = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final Map<FluidKey, List<CraftRecipe>> fluids = new LinkedHashMap<FluidKey, List<CraftRecipe>>();

        Source add(CraftRecipe recipe) {
            if (recipe.getOutputKey() != null) {
                items.computeIfAbsent(recipe.getOutputKey(), key -> new ArrayList<CraftRecipe>()).add(recipe);
            }
            for (FluidKey fluid : recipe.getFluidOutputs()
                .keySet()) {
                fluids.computeIfAbsent(fluid, key -> new ArrayList<CraftRecipe>()).add(recipe);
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
    }
}
