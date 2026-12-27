package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class OrderValidationTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    @Test
    void amountIsStrictlyBetweenOneAndOneMillion() {
        assertFalse(OrderValidation.validAmount(0));
        assertFalse(OrderValidation.validAmount(-1));
        assertTrue(OrderValidation.validAmount(1));
        assertTrue(OrderValidation.validAmount(OrderLimits.MAX_AMOUNT));
        assertFalse(OrderValidation.validAmount(OrderLimits.MAX_AMOUNT + 1));
        assertEquals(1000000, OrderLimits.MAX_AMOUNT);
    }

    @Test
    void targetNeedsARealItemAndPositiveSize() {
        Item item = resolver.item();
        assertNull(OrderValidation.validTarget(null));
        assertNull(OrderValidation.validTarget(new ItemStack(item, 0, 0)));
        assertNotNull(OrderValidation.validTarget(new ItemStack(item, 1, 0)));
        assertNotNull(OrderValidation.validTarget(OrderTestSupport.tagged(item, 1, 0, "k", "v")));
    }

    @Test
    void recipePreparationStateMapsToTextKeys() {
        assertEquals(OrderKeys.STATE_NOT_STARTED, OrderKeys.stateKey(null));
        assertEquals(
            OrderKeys.STATE_PREPARING,
            OrderKeys.reasonKey(io.github.miguelsilvaporto.sccport.craft.PlanProblem.RECIPES_NOT_READY));
        assertEquals(
            OrderKeys.REASON_TOO_COMPLEX,
            OrderKeys.reasonKey(io.github.miguelsilvaporto.sccport.craft.PlanProblem.STEP_LIMIT));
        assertEquals(
            OrderKeys.REASON_NO_RECIPE,
            OrderKeys.reasonKey(io.github.miguelsilvaporto.sccport.craft.PlanProblem.RECIPE_LOOP));
        OrderPlanData notReady = OrderPlanData.notReady(3, null, 5, OrderKeys.STATE_PREPARING);
        assertEquals(OrderPlanData.Kind.NOT_READY, notReady.getKind());
        assertFalse(notReady.isPossible());
        assertEquals(OrderKeys.STATE_PREPARING, notReady.getReasonKey());
        assertEquals(3, notReady.getNonce());
        assertEquals(5, notReady.getAmount());
    }

    @Test
    void requestQueueRunsQueuedTasksOnlyOnDrainInOrder() {
        OrderRequestQueue queue = new OrderRequestQueue();
        final StringBuilder order = new StringBuilder();
        queue.add(new Runnable() {

            @Override
            public void run() {
                order.append("a");
            }
        });
        queue.add(new Runnable() {

            @Override
            public void run() {
                order.append("b");
            }
        });
        assertEquals(2, queue.size());
        assertEquals("", order.toString());
        assertEquals(2, queue.drain());
        assertEquals("ab", order.toString());
        assertEquals(0, queue.size());
        assertEquals(0, queue.drain());
        queue.add(new Runnable() {

            @Override
            public void run() {
                order.append("c");
            }
        });
        queue.clear();
        assertEquals(0, queue.drain());
        assertEquals("ab", order.toString());
    }
}
