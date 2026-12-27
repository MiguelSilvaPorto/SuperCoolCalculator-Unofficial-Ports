package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderMaxPlannerTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    @Test
    void maxIgnoresTargetStockAndReportsMissingWhenNoSingleItemIsPossible() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        Map<ItemKey, Long> live = stock(stack(target, 100), stack(base, 10));

        OrderMaxPlanner.Result result = OrderMaxPlanner
            .evaluate(stack(target, 1), live, source, FluidStore.empty(), FluidOption.AUTO);
        assertEquals(10, result.getMaxAmount(), "target stock is not part of what an order makes");
        assertEquals(null, result.getReasonKey());

        OrderMaxPlanner.Result missing = OrderMaxPlanner
            .evaluate(stack(target, 1), stock(stack(target, 100)), source, FluidStore.empty(), FluidOption.AUTO);
        assertEquals(0, missing.getMaxAmount());
        assertEquals(OrderKeys.REASON_MISSING, missing.getReasonKey());
    }

    @Test
    void maxRespectsRecipeOutputCount() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 4), stack(base, 1)));
        OrderMaxPlanner.Result result = OrderMaxPlanner
            .evaluate(stack(target, 1), stock(stack(base, 3)), source, FluidStore.empty(), FluidOption.AUTO);
        assertEquals(12, result.getMaxAmount(), "three crafts give 12 items; a fourth would need 4 base");
    }

    @Test
    void maxIsCappedAtTheOrderLimit() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        OrderMaxPlanner.Result result = OrderMaxPlanner
            .evaluate(stack(target, 1), stock(stack(base, 2000000)), source, FluidStore.empty(), FluidOption.AUTO);
        assertEquals(OrderLimits.MAX_AMOUNT, result.getMaxAmount());
    }

    @Test
    void maxSearchChecksTheCancellationTokenBetweenProbes() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        final AtomicInteger checks = new AtomicInteger();
        BooleanSupplier cancelled = new BooleanSupplier() {

            @Override
            public boolean getAsBoolean() {
                return checks.incrementAndGet() > 2;
            }
        };
        org.junit.jupiter.api.Assertions.assertThrows(
            CancellationException.class,
            () -> OrderMaxPlanner.evaluate(
                stack(target, 1),
                stock(stack(base, 100)),
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                cancelled));
        org.junit.jupiter.api.Assertions.assertTrue(checks.get() >= 3);
    }

    @Test
    void maxAnswerKindRoundTripsThroughPlanCodec() {
        Item target = resolver.item();
        ItemKey key = ItemKey.of(stack(target, 1));
        OrderPlanData yes = OrderPlanData.maxAnswer(9, key, 42, null);
        assertEquals(OrderPlanData.Kind.MAX_ANSWER, yes.getKind());
        assertTrue(yes.isPossible());
        assertEquals(42, yes.getMaxAmount());
        OrderPlanData decoded = OrderPlanCodec.decode(OrderPlanCodec.encode(yes, resolver), resolver);
        assertEquals(OrderPlanData.Kind.MAX_ANSWER, decoded.getKind());
        assertEquals(42, decoded.getMaxAmount());
        assertEquals(9, decoded.getNonce());
        assertEquals(key, decoded.getTarget());

        OrderPlanData no = OrderPlanData.maxAnswer(10, key, 0, OrderKeys.REASON_MISSING);
        assertFalse(no.isPossible());
        assertEquals(0, no.getMaxAmount());
        assertEquals(OrderKeys.REASON_MISSING, no.getReasonKey());
        OrderPlanData noDecoded = OrderPlanCodec.decode(OrderPlanCodec.encode(no, resolver), resolver);
        assertFalse(noDecoded.isPossible());
        assertEquals(0, noDecoded.getMaxAmount());
        assertEquals(OrderKeys.REASON_MISSING, noDecoded.getReasonKey());
    }
}
