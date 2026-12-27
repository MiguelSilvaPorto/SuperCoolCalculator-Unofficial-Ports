package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.parts.RequesterOrders;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RequesterPartialOrderTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    @Test
    void requesterOrdersTheMaximumPartialAmountRoundedDownToTheBatch() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        Map<ItemKey, Long> stock = stock(stack(base, 7));

        RequesterOrders.PlannedOrder rounded = RequesterOrders
            .planOrder(stack(target, 1), 100, stock, source, FluidStore.empty(), RecipeChoices.NONE, 4);
        assertTrue(
            rounded.getPlan()
                .isPossible());
        assertEquals(4, rounded.getAmount());
        assertEquals(
            4L,
            rounded.getPlan()
                .getTargetAmount());

        RequesterOrders.PlannedOrder smallerThanBatch = RequesterOrders
            .planOrder(stack(target, 1), 100, stock, source, FluidStore.empty(), RecipeChoices.NONE, 8);
        assertTrue(
            smallerThanBatch.getPlan()
                .isPossible());
        assertEquals(7, smallerThanBatch.getAmount());
        assertEquals(
            7L,
            smallerThanBatch.getPlan()
                .getTargetAmount());

        RequesterOrders.PlannedOrder noBatch = RequesterOrders
            .planOrder(stack(target, 1), 100, stock, source, FluidStore.empty(), RecipeChoices.NONE, 0);
        assertTrue(
            noBatch.getPlan()
                .isPossible());
        assertEquals(7, noBatch.getAmount());

        RequesterOrders.PlannedOrder nothing = RequesterOrders
            .planOrder(stack(target, 1), 100, stock(), source, FluidStore.empty(), RecipeChoices.NONE, 4);
        assertFalse(
            nothing.getPlan()
                .isPossible());
        assertTrue(
            nothing.getPlan()
                .hasMissing());
        assertEquals(100, nothing.getAmount());
        assertEquals(0, RequesterOrders.partialAmount(0, 4));
        assertEquals(RequesterOrders.MAX_ORDER, RequesterOrders.partialAmount(999999, 4));
    }
}
