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

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** A missing order keeps its partial plan and carries stored/crafted/missing costs to the client. */
class OrderMissingPlanTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static OrderPlanData.Material material(OrderPlanData data, ItemKey key) {
        for (OrderPlanData.Material material : data.getMaterials()) {
            if (key.equals(material.getItem())) {
                return material;
            }
        }
        return null;
    }

    @Test
    void chestWithWoodOnlyKeepsStepsAndListsStoredCraftedAndMissing() {
        Item logs = resolver.item();
        Item planks = resolver.item();
        Item flint = resolver.item();
        Item gravel = resolver.item();
        Item compressed = resolver.item();
        Item chest = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(planks, 4), stack(logs, 1)));
        source.add(recipe(stack(flint, 1), stack(gravel, 1), stack(gravel, 1), stack(gravel, 1)));
        source.add(
            recipe(
                stack(compressed, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1),
                stack(gravel, 1)));
        source.add(recipe(stack(gravel, 9), stack(compressed, 1)));
        source.add(
            recipe(
                stack(chest, 1),
                stack(logs, 1),
                stack(logs, 1),
                stack(logs, 1),
                stack(logs, 1),
                stack(planks, 1),
                stack(planks, 1),
                stack(planks, 1),
                stack(planks, 1),
                stack(flint, 1)));

        Map<ItemKey, Long> live = stock(stack(logs, 8));
        OrderPlanData answer = OrderPlanning
            .planAnswer(42, stack(chest, 1), 1, live, source, FluidStore.empty(), FluidOption.AUTO);

        assertEquals(OrderPlanData.Kind.PLAN, answer.getKind());
        assertFalse(answer.isPossible());
        assertEquals(OrderKeys.REASON_MISSING, answer.getReasonKey());
        assertEquals(
            1,
            answer.getMissingItems()
                .size());
        assertEquals(
            ItemKey.of(stack(gravel, 1)),
            answer.getMissingItems()
                .get(0)
                .getItem());
        assertEquals(
            3L,
            answer.getMissingItems()
                .get(0)
                .getAmount());
        assertEquals(
            3,
            answer.getSteps()
                .size(),
            "planks, flint and chest steps are kept");
        assertEquals(
            1,
            answer.getTaken()
                .size());
        assertEquals(
            ItemKey.of(stack(logs, 1)),
            answer.getTaken()
                .get(0)
                .getItem());
        assertEquals(
            5L,
            answer.getTaken()
                .get(0)
                .getAmount());
        assertEquals(
            8L,
            answer.getTaken()
                .get(0)
                .getInStock());

        OrderPlanData.Material stored = material(answer, ItemKey.of(stack(logs, 1)));
        assertNotNull(stored);
        assertEquals(5L, stored.getStored());
        assertEquals(0L, stored.getCrafted());
        assertEquals(0L, stored.getMissing());
        OrderPlanData.Material craftedPlanks = material(answer, ItemKey.of(stack(planks, 1)));
        assertNotNull(craftedPlanks);
        assertEquals(0L, craftedPlanks.getStored());
        assertEquals(4L, craftedPlanks.getCrafted());
        assertEquals(0L, craftedPlanks.getMissing());
        OrderPlanData.Material craftedFlint = material(answer, ItemKey.of(stack(flint, 1)));
        assertNotNull(craftedFlint);
        assertEquals(1L, craftedFlint.getCrafted());
        OrderPlanData.Material missingGravel = material(answer, ItemKey.of(stack(gravel, 1)));
        assertNotNull(missingGravel);
        assertEquals(0L, missingGravel.getStored());
        assertEquals(0L, missingGravel.getCrafted());
        assertEquals(3L, missingGravel.getMissing());

        byte[] encoded = OrderPlanCodec.encode(answer, resolver);
        assertTrue(encoded.length <= OrderLimits.MAX_PLAN_BYTES);
        OrderPlanData decoded = OrderPlanCodec.decode(encoded, resolver);
        assertFalse(decoded.isPossible());
        assertEquals(OrderKeys.REASON_MISSING, decoded.getReasonKey());
        assertEquals(
            3,
            decoded.getSteps()
                .size());
        assertEquals(
            1,
            decoded.getTaken()
                .size());
        assertEquals(
            5L,
            decoded.getTaken()
                .get(0)
                .getAmount());
        assertEquals(
            1,
            decoded.getMissingItems()
                .size());
        assertEquals(
            ItemKey.of(stack(gravel, 1)),
            decoded.getMissingItems()
                .get(0)
                .getItem());
        assertEquals(
            3L,
            decoded.getMissingItems()
                .get(0)
                .getAmount());
        OrderPlanData.Material decodedStored = material(decoded, ItemKey.of(stack(logs, 1)));
        assertNotNull(decodedStored);
        assertEquals(5L, decodedStored.getStored());
        OrderPlanData.Material decodedPlanks = material(decoded, ItemKey.of(stack(planks, 1)));
        assertNotNull(decodedPlanks);
        assertEquals(4L, decodedPlanks.getCrafted());
        OrderPlanData.Material decodedGravel = material(decoded, ItemKey.of(stack(gravel, 1)));
        assertNotNull(decodedGravel);
        assertEquals(3L, decodedGravel.getMissing());

        CraftPlan plan = OrderPlanning
            .planCraft(stack(chest, 1), 1, live, source, FluidStore.empty(), FluidOption.AUTO);
        assertFalse(plan.isPossible());
        assertEquals(
            3,
            plan.getSteps()
                .size());
        Map<ItemKey, Long> untouched = new LinkedHashMap<ItemKey, Long>(live);
        assertEquals(untouched, live, "planning never changes the live stock");
    }
}
