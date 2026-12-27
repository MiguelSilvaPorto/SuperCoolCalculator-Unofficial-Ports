package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderPlanningTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static long count(Map<ItemKey, Long> map, ItemStack stack) {
        Long value = map.get(ItemKey.of(stack));
        return value == null ? 0L : value.longValue();
    }

    @Test
    void orderMakesNewItemsEvenWhenTheTargetIsAlreadyInStock() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        Map<ItemKey, Long> live = stock(stack(target, 5), stack(base, 10));
        Map<ItemKey, Long> liveBefore = new LinkedHashMap<ItemKey, Long>(live);

        CraftPlan plan = OrderPlanning
            .planCraft(stack(target, 1), 3, live, source, FluidStore.empty(), FluidOption.AUTO);

        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            3L,
            plan.getSteps()
                .get(0)
                .getTimes(),
            "three new items must be crafted");
        assertEquals(3L, count(plan.getItemsTaken(), stack(base, 1)));
        assertEquals(0L, count(plan.getItemsTaken(), stack(target, 1)), "stock target is not consumed");
        assertEquals(3L, count(plan.getItemsLeft(), stack(target, 1)));
        assertEquals(liveBefore, live, "the live stock map must not be changed");
        assertFalse(
            OrderPlanning.planningStock(live, ItemKey.of(stack(target, 1)))
                .containsKey(ItemKey.of(stack(target, 1))));
    }

    @Test
    void planAnswerCarriesTakenStockStepsAndPreviewMaterials() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 2), stack(base, 2)));
        Map<ItemKey, Long> live = stock(stack(target, 4), stack(base, 7));

        OrderPlanData answer = OrderPlanning
            .planAnswer(42, stack(target, 1), 3, live, source, FluidStore.empty(), FluidOption.AUTO);

        assertEquals(42, answer.getNonce());
        assertEquals(OrderPlanData.Kind.PLAN, answer.getKind());
        assertTrue(answer.isPossible());
        assertEquals(null, answer.getReasonKey());
        assertEquals(3, answer.getAmount());
        assertEquals(ItemKey.of(stack(target, 1)), answer.getTarget());
        assertEquals(
            1,
            answer.getTaken()
                .size());
        OrderPlanData.Taken taken = answer.getTaken()
            .get(0);
        assertEquals(ItemKey.of(stack(base, 1)), taken.getItem());
        assertEquals(6L, taken.getAmount());
        assertEquals(7L, taken.getInStock());
        assertEquals(
            1,
            answer.getSteps()
                .size());
        OrderPlanData.Step step = answer.getSteps()
            .get(0);
        assertEquals(ItemKey.of(stack(target, 1)), step.getOutput());
        assertEquals(1, step.getOutputCount());
        assertEquals(3L, step.getTimes());
        assertEquals(
            1,
            answer.getMaterials()
                .size());
        OrderPlanData.Material material = answer.getMaterials()
            .get(0);
        assertEquals(ItemKey.of(stack(base, 1)), material.getItem());
        assertEquals(6L, material.getStored());
        assertEquals(0L, material.getCrafted());
        assertEquals(0L, material.getMissing());
        assertTrue(
            answer.getMissingItems()
                .isEmpty());
    }

    @Test
    void missingBaseMaterialsAreReportedWithReasonAndStockCounts() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 3), stack(base, 3), stack(base, 3)));
        Map<ItemKey, Long> live = stock(stack(base, 1));

        OrderPlanData answer = OrderPlanning
            .planAnswer(1, stack(target, 1), 2, live, source, FluidStore.empty(), FluidOption.AUTO);

        assertFalse(answer.isPossible());
        assertEquals(OrderKeys.REASON_MISSING, answer.getReasonKey());
        assertEquals(
            1,
            answer.getMissingItems()
                .size());
        OrderPlanData.ItemAmount missing = answer.getMissingItems()
            .get(0);
        assertEquals(ItemKey.of(stack(base, 1)), missing.getItem());
        assertEquals(5L, missing.getAmount());
        assertEquals(
            1,
            answer.getMaterials()
                .size());
        assertEquals(
            1L,
            answer.getMaterials()
                .get(0)
                .getStored());
        assertEquals(
            5L,
            answer.getMaterials()
                .get(0)
                .getMissing());
        assertEquals(
            1,
            answer.getSteps()
                .size(),
            "the missing plan keeps the step it planned");
        assertEquals(
            2L,
            answer.getSteps()
                .get(0)
                .getTimes());
    }

    @Test
    void unknownRecipeReportsAReasonInsteadOfHanging() {
        Item target = resolver.item();
        OrderPlanData answer = OrderPlanning.planAnswer(
            2,
            stack(target, 1),
            1,
            stock(),
            new OrderTestSupport.TestRecipeSource(),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertFalse(answer.isPossible());
        assertNotNull(answer.getReasonKey());
    }

    @Test
    void planAnswerCarriesReturnedTools() {
        Item target = resolver.item();
        Item base = resolver.item();
        Item tool = OrderTestSupport.oneUseTool();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1), stack(tool, 1)));
        Map<ItemKey, Long> live = stock(stack(base, 1), stack(tool, 1));

        OrderPlanData answer = OrderPlanning
            .planAnswer(3, stack(target, 1), 1, live, source, FluidStore.empty(), FluidOption.AUTO);

        assertTrue(answer.isPossible(), String.valueOf(answer.getReasonKey()));
        assertEquals(
            1,
            answer.getTools()
                .size());
        OrderPlanData.Tool summary = answer.getTools()
            .get(0);
        assertEquals(ItemKey.of(stack(tool, 1)), summary.getTemplate());
        assertEquals(1L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
    }

    @Test
    void planAnswerCarriesFluidsUsedAndMissingFluids() {
        Fluid fluid = resolver.fluid();
        OrderTestSupport.FluidContainerItem container = new OrderTestSupport.FluidContainerItem(fluid);
        Item target = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), container.filled(1000)));
        FluidKey fluidKey = FluidKey.of(fluid, null);

        OrderTestSupport.TestFluidStore enough = new OrderTestSupport.TestFluidStore().set(fluidKey, 1000L);
        OrderPlanData possible = OrderPlanning
            .planAnswer(4, stack(target, 1), 1, stock(), source, enough, FluidOption.AUTO);
        assertTrue(possible.isPossible(), String.valueOf(possible.getReasonKey()));
        assertEquals(
            1,
            possible.getFluidsUsed()
                .size());
        assertEquals(
            fluidKey,
            possible.getFluidsUsed()
                .get(0)
                .getFluid());
        assertEquals(
            1000L,
            possible.getFluidsUsed()
                .get(0)
                .getAmount());
        assertTrue(
            possible.getMissingFluids()
                .isEmpty());

        OrderPlanData missing = OrderPlanning.planAnswer(
            5,
            stack(target, 1),
            2,
            stock(),
            source,
            new OrderTestSupport.TestFluidStore(),
            FluidOption.FLUID_ONLY);
        assertFalse(missing.isPossible());
        assertEquals(OrderKeys.REASON_MISSING, missing.getReasonKey());
        assertEquals(
            1,
            missing.getMissingFluids()
                .size());
        assertEquals(
            fluidKey,
            missing.getMissingFluids()
                .get(0)
                .getFluid());
        assertEquals(
            2000L,
            missing.getMissingFluids()
                .get(0)
                .getAmount());
    }

    @Test
    void orderPlanStillReportsMissingWhenTargetIsCraftableFromItselfOnly() {
        // The port planner has no seed support: removing the target from stock (as an order must)
        // makes a self-input recipe impossible instead of silently returning old stock.
        Item self = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(self, 1), stack(self, 1), stack(base, 1)));
        CraftPlan withoutRemoval = CraftPlanner.plan(stack(self, 1), 1, stock(stack(self, 1), stack(base, 1)), source);
        assertTrue(withoutRemoval.isPossible());
        assertTrue(
            withoutRemoval.getSteps()
                .isEmpty());
        OrderPlanData answer = OrderPlanning.planAnswer(
            6,
            stack(self, 1),
            1,
            stock(stack(self, 1), stack(base, 1)),
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        assertFalse(answer.isPossible());
        assertTrue(
            answer.getReasonKey()
                .length() > 0);
    }
}
