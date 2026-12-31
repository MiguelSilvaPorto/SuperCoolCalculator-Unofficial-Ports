package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderPlanDataDurationTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    @Test
    void estimatedSecondsSumsStepRuns() {
        Item target = resolver.item();
        ItemKey targetKey = ItemKey.of(OrderTestSupport.stack(target, 1, 0));
        OrderPlanData.Step a = new OrderPlanData.Step(targetKey, 2, 3L);
        OrderPlanData.Step b = new OrderPlanData.Step(targetKey, 1, 5L);
        OrderPlanData plan = OrderPlanData.createDecoded(
            1,
            targetKey,
            1,
            OrderPlanData.Kind.PLAN,
            true,
            null,
            Collections.<OrderPlanData.Material>emptyList(),
            Collections.<OrderPlanData.Taken>emptyList(),
            Collections.<OrderPlanData.ItemAmount>emptyList(),
            Collections.<OrderPlanData.FluidAmount>emptyList(),
            Arrays.asList(a, b),
            Collections.<OrderPlanData.Tool>emptyList(),
            Collections.<OrderPlanData.FluidAmount>emptyList(),
            new int[OrderPlanData.LIST_COUNT]);
        assertEquals(8L, plan.estimatedSeconds());
    }

    @Test
    void estimatedSecondsZeroWhenNoSteps() {
        OrderPlanData plan = OrderPlanData.notReady(1, null, 1, "scc.gui.order.preview.wait");
        assertEquals(0L, plan.estimatedSeconds());
    }
}
