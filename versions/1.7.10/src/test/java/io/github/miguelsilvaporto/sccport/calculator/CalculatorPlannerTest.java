package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CalculatorPlannerTest {

    private static long amountOf(List<CalculatorAnswerData.Entry> list, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        for (CalculatorAnswerData.Entry entry : list) {
            if (key.equals(entry.getItem())) {
                return entry.getAmount();
            }
        }
        return 0L;
    }

    @Test
    void itemWithoutRecipeIsItsOwnBaseResource() {
        Item item = CalculatorTestSupport.item();
        CalculatorAnswerData data = CalculatorPlanner
            .plan(7, stack(item, 1), 5L, new CalculatorTestSupport.TestRecipeSource(), RecipeChoices.NONE);
        assertEquals(7, data.getNonce());
        assertEquals(CalculatorAnswerData.Kind.RESULT, data.getKind());
        assertEquals(ItemKey.of(stack(item, 1)), data.getTarget());
        assertEquals(5L, data.getAmount());
        assertEquals(
            1,
            data.getBaseResources()
                .size());
        assertEquals(5L, amountOf(data.getBaseResources(), stack(item, 1)));
        assertTrue(
            data.getSteps()
                .isEmpty());
        assertNotNull(data.getRoot());
        assertEquals(
            OrderTreeData.NodeKind.MISSING,
            data.getRoot()
                .getKind());
        assertNull(
            data.getRoot()
                .getRecipeId());
        assertFalse(data.isTruncated());
    }

    @Test
    void chainListsBaseResourcesStepsAndTreeWithCraftCounts() {
        Item out = CalculatorTestSupport.item();
        Item middle = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        CraftRecipe middleRecipe = recipe(stack(middle, 2), stack(base, 3));
        CraftRecipe outRecipe = recipe(stack(out, 1), stack(middle, 1));
        source.add(middleRecipe)
            .add(outRecipe);

        CalculatorAnswerData data = CalculatorPlanner.plan(1, stack(out, 1), 5L, source, RecipeChoices.NONE);

        assertEquals(CalculatorAnswerData.Kind.RESULT, data.getKind());
        assertEquals(
            1,
            data.getBaseResources()
                .size());
        assertEquals(9L, amountOf(data.getBaseResources(), stack(base, 1)), "5 per craft x 3 base / 2 per craft");
        assertEquals(
            2,
            data.getSteps()
                .size());
        CalculatorAnswerData.Step middleStep = data.getSteps()
            .get(0);
        assertEquals(ItemKey.of(stack(middle, 1)), middleStep.getItem());
        assertEquals(3L, middleStep.getCrafts(), "ceil(5 / 2) = 3 runs");
        assertEquals(6L, middleStep.getProduced());
        assertEquals(5L, middleStep.getNeeded());
        assertEquals(middleRecipe.getId(), middleStep.getRecipeId());
        CalculatorAnswerData.Step outStep = data.getSteps()
            .get(1);
        assertEquals(ItemKey.of(stack(out, 1)), outStep.getItem());
        assertEquals(5L, outStep.getCrafts());
        assertEquals(5L, outStep.getProduced());
        assertEquals(5L, outStep.getNeeded());
        assertEquals(outRecipe.getId(), outStep.getRecipeId());
        assertEquals(
            1,
            data.getLeftovers()
                .size(),
            "one extra middle item from the two-per-run recipe");
        assertEquals(1L, amountOf(data.getLeftovers(), stack(middle, 1)));

        OrderTreeData.Node root = data.getRoot();
        assertNotNull(root);
        assertEquals(OrderTreeData.NodeKind.TARGET, root.getKind());
        assertEquals(outRecipe.getId(), root.getRecipeId());
        assertEquals(5L, root.getRuns());
        assertEquals(
            1,
            root.getChildren()
                .size());
        OrderTreeData.Node middleNode = root.getChildren()
            .get(0);
        assertEquals(OrderTreeData.NodeKind.CRAFT, middleNode.getKind());
        assertEquals(5L, middleNode.getAmount());
        assertEquals(3L, middleNode.getRuns());
        assertEquals(
            3,
            middleNode.getChildren()
                .size(),
            "three one-item base slots per run");
        long baseInTree = 0L;
        for (OrderTreeData.Node baseNode : middleNode.getChildren()) {
            assertEquals(OrderTreeData.NodeKind.MISSING, baseNode.getKind());
            assertEquals(3L, baseNode.getAmount());
            assertNull(baseNode.getRecipeId());
            baseInTree += baseNode.getAmount();
        }
        assertEquals(9L, baseInTree);
    }

    @Test
    void amountUpToTheOriginalLimitDoesNotOverflow() {
        Item out = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 2)));
        long amount = CalculatorLimits.MAX_AMOUNT;
        CalculatorAnswerData data = CalculatorPlanner.plan(2, stack(out, 1), amount, source, RecipeChoices.NONE);
        assertEquals(CalculatorAnswerData.Kind.RESULT, data.getKind());
        assertEquals(amount, data.getAmount());
        assertEquals(amount * 2L, amountOf(data.getBaseResources(), stack(base, 1)));
        assertEquals(
            amount,
            data.getSteps()
                .get(0)
                .getCrafts());
        assertEquals(
            amount,
            data.getRoot()
                .getAmount());
    }

    @Test
    void missingFluidIsReportedAsABaseFluid() {
        Item out = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        Fluid fluid = new Fluid("calc_test_fluid");
        FluidKey fluidKey = FluidKey.of(CalculatorTestSupport.fluidStack(fluid, 1000, null));
        Ingredient baseIngredient = Ingredient.of(stack(base, 1));
        Map<FluidKey, Long> fluidInputs = new LinkedHashMap<FluidKey, Long>();
        fluidInputs.put(fluidKey, Long.valueOf(1000L));
        CraftRecipe recipe = CraftRecipe.machine(
            stack(out, 1),
            "gregtech:calc_test",
            java.util.Collections.<Ingredient>emptyList(),
            java.util.Collections.singletonList(baseIngredient),
            fluidInputs);
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe);
        CalculatorAnswerData data = CalculatorPlanner.plan(3, stack(out, 1), 2L, source, RecipeChoices.NONE);
        assertEquals(
            1,
            data.getBaseResources()
                .size());
        assertEquals(2L, amountOf(data.getBaseResources(), stack(base, 1)));
        assertEquals(
            1,
            data.getBaseFluids()
                .size());
        assertEquals(
            fluidKey,
            data.getBaseFluids()
                .get(0)
                .getFluid());
        assertEquals(
            2000L,
            data.getBaseFluids()
                .get(0)
                .getAmount());
        OrderTreeData.Node fluidLeaf = findFluidLeaf(data.getRoot(), fluidKey);
        assertNotNull(fluidLeaf, "the tree must show the missing fluid below the recipe");
        assertEquals(2000L, fluidLeaf.getAmount());
        assertNull(fluidLeaf.getItem());
        assertNotNull(fluidLeaf.getFluid());
    }

    private static OrderTreeData.Node findFluidLeaf(OrderTreeData.Node node, FluidKey fluid) {
        if (node == null) {
            return null;
        }
        if (fluid.equals(node.getFluid()) && node.getChildren()
            .isEmpty()) {
            return node;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            OrderTreeData.Node found = findFluidLeaf(child, fluid);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    void wildcardOreIngredientUsesTheConcretePlanksKeyAndExpandsToWood() {
        Item planks = CalculatorTestSupport.item();
        Item wood = CalculatorTestSupport.item();
        Item out = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(planks, 4), stack(wood, 1)));
        source.add(recipe(stack(out, 1), stack(planks, 3, OreDictionary.WILDCARD_VALUE)));
        CalculatorAnswerData data = CalculatorPlanner.plan(9, stack(out, 1), 64L, source, RecipeChoices.NONE);
        assertEquals(48L, amountOf(data.getBaseResources(), stack(wood, 1)), "64 pistons need 48 wood");
        ItemKey concretePlanks = ItemKey.of(stack(planks, 1));
        OrderTreeData.Node root = data.getRoot();
        assertNotNull(root);
        assertEquals(
            3,
            root.getChildren()
                .size());
        long woodLeaves = 0L;
        StringBuilder trace = new StringBuilder();
        for (CalculatorAnswerData.Step step : data.getSteps()) {
            trace.append(step.getItem())
                .append(" x")
                .append(step.getCrafts())
                .append("; ");
        }
        for (OrderTreeData.Node child : root.getChildren()) {
            assertEquals(concretePlanks, child.getItem(), "the tree must name the concrete oak planks");
            assertFalse(
                child.getChildren()
                    .isEmpty(),
                "oak planks must open down to the wood; steps=" + trace
                    + " kind="
                    + child.getKind()
                    + " recipe="
                    + child.getRecipeId());
            for (OrderTreeData.Node grand : child.getChildren()) {
                assertEquals(ItemKey.of(stack(wood, 1)), grand.getItem());
                woodLeaves += grand.getAmount();
            }
        }
        assertEquals(48L, woodLeaves, "three plank lines must not triple the planks step");
        Map<ItemKey, Long> inventory = new LinkedHashMap<ItemKey, Long>();
        CalculatorInventory.add(inventory, stack(planks, 10));
        assertEquals(10L, CalculatorInventory.amountOf(inventory, concretePlanks));
    }

    @Test
    void machineRecipeKeepsItsMachineTypeOnTheStepAndTree() {
        Item out = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        CraftRecipe machine = CraftRecipe.machine(
            stack(out, 1),
            "gregtech:calc_machine",
            java.util.Collections.<Ingredient>emptyList(),
            java.util.Collections.singletonList(Ingredient.of(stack(base, 1))));
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(machine);
        CalculatorAnswerData data = CalculatorPlanner.plan(4, stack(out, 1), 3L, source, RecipeChoices.NONE);
        assertEquals(
            "gregtech:calc_machine",
            data.getSteps()
                .get(0)
                .getMachineType());
        assertEquals(
            "gregtech:calc_machine",
            data.getRoot()
                .getMachineType());
    }

    @Test
    void baseChoiceStopsCraftingAndLooksLikeTheBaseList() {
        Item out = CalculatorTestSupport.item();
        Item middle = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(middle, 1), stack(base, 1)));
        source.add(recipe(stack(out, 1), stack(middle, 1)));
        RecipeChoices baseChoice = RecipeChoices.NONE.withBase(ItemKey.of(stack(middle, 1)), true);
        CalculatorAnswerData data = CalculatorPlanner.plan(11, stack(out, 1), 5L, source, baseChoice);
        assertEquals(5L, amountOf(data.getBaseResources(), stack(middle, 1)));
        assertEquals(0L, amountOf(data.getBaseResources(), stack(base, 1)));
        OrderTreeData.Node root = data.getRoot();
        assertNotNull(root);
        assertEquals(
            1,
            root.getChildren()
                .size());
        OrderTreeData.Node middleNode = root.getChildren()
            .get(0);
        assertEquals(OrderTreeData.NodeKind.MISSING, middleNode.getKind());
        assertNull(middleNode.getRecipeId());
        assertTrue(
            middleNode.getChildren()
                .isEmpty());
        assertEquals(5L, middleNode.getAmount());
    }

    @Test
    void fixedChoicesAreHonouredByTheCalculatorTree() {
        Item out = CalculatorTestSupport.item();
        Item baseA = CalculatorTestSupport.item();
        Item baseB = CalculatorTestSupport.item();
        ItemStack target = stack(out, 1);
        CraftRecipe fromA = recipe(target, stack(baseA, 1));
        CraftRecipe fromB = recipe(target, stack(baseB, 1));
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(fromA)
            .add(fromB);
        RecipeChoices fixed = RecipeChoices.NONE.withRecipe(ItemKey.of(target), fromB.getId());
        CalculatorAnswerData data = CalculatorPlanner.plan(5, target, 2L, source, fixed);
        assertEquals(
            fromB.getId(),
            data.getSteps()
                .get(0)
                .getRecipeId());
        assertEquals(2L, amountOf(data.getBaseResources(), stack(baseB, 1)));
        assertEquals(0L, amountOf(data.getBaseResources(), stack(baseA, 1)));
        assertEquals(
            fromB.getId(),
            data.getRoot()
                .getRecipeId());
    }
}
