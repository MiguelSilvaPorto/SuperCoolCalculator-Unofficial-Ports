package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderCodecTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private OrderPlanData richPlan() {
        Item base = resolver.item();
        Item output = resolver.item();
        Item target = resolver.item();
        Item tool = resolver.item();
        Fluid fluid = resolver.fluid();
        ItemKey baseKey = ItemKey.of(OrderTestSupport.tagged(base, 1, 3, "k", "v"));
        ItemKey outputKey = ItemKey.of(OrderTestSupport.stack(output, 1, 0));
        ItemKey targetKey = ItemKey.of(OrderTestSupport.tagged(target, 1, 2, "name", "ordered"));
        ItemKey toolKey = ItemKey.of(OrderTestSupport.stack(tool, 1, 1));
        FluidKey fluidKey = FluidKey.of(fluid, null);
        NBTTagCompound fluidTag = new NBTTagCompound();
        fluidTag.setString("x", "y");
        FluidKey taggedFluid = FluidKey.of(fluid, fluidTag);
        List<OrderPlanData.Material> materials = Arrays.asList(
            new OrderPlanData.Material(baseKey, 10L, 2L, 1L),
            new OrderPlanData.Material(outputKey, 0L, 4L, 0L));
        List<OrderPlanData.Taken> taken = Arrays.asList(new OrderPlanData.Taken(baseKey, 13L, 20L));
        List<OrderPlanData.ItemAmount> missingItems = Arrays.asList(new OrderPlanData.ItemAmount(baseKey, 1L));
        List<OrderPlanData.FluidAmount> missingFluids = Arrays.asList(new OrderPlanData.FluidAmount(taggedFluid, 500L));
        List<OrderPlanData.Step> steps = Arrays
            .asList(new OrderPlanData.Step(outputKey, 2, 3L), new OrderPlanData.Step(targetKey, 1, 1L));
        List<OrderPlanData.Tool> tools = Arrays.asList(new OrderPlanData.Tool(toolKey, 5L, 1L, 0L, 0L, 1L));
        List<OrderPlanData.FluidAmount> used = Arrays.asList(new OrderPlanData.FluidAmount(fluidKey, 1000L));
        return OrderPlanData.createDecoded(
            77,
            targetKey,
            9,
            OrderPlanData.Kind.PLAN,
            false,
            OrderKeys.REASON_MISSING,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            used,
            new int[OrderPlanData.LIST_COUNT]);
    }

    @Test
    void planAnswerRoundTripsEveryListIncludingNbtAndFluids() {
        OrderPlanData data = richPlan();
        byte[] encoded = OrderPlanCodec.encode(data, resolver);
        assertTrue(encoded.length <= OrderLimits.MAX_PLAN_BYTES);
        OrderPlanData decoded = OrderPlanCodec.decode(encoded, resolver);

        assertEquals(data.getNonce(), decoded.getNonce());
        assertEquals(data.getTarget(), decoded.getTarget());
        assertNotNull(
            decoded.getTarget()
                .getTag());
        assertEquals(
            "ordered",
            decoded.getTarget()
                .getTag()
                .getString("name"));
        assertEquals(data.getAmount(), decoded.getAmount());
        assertEquals(data.getKind(), decoded.getKind());
        assertEquals(data.isPossible(), decoded.isPossible());
        assertEquals(data.getReasonKey(), decoded.getReasonKey());
        assertEquals(
            2,
            decoded.getMaterials()
                .size());
        assertEquals(OrderKeys.REASON_MISSING, decoded.getReasonKey());
        assertEquals(
            10L,
            decoded.getMaterials()
                .get(0)
                .getStored());
        assertEquals(
            2L,
            decoded.getMaterials()
                .get(0)
                .getCrafted());
        assertEquals(
            1L,
            decoded.getMaterials()
                .get(0)
                .getMissing());
        assertEquals(
            3,
            decoded.getMaterials()
                .get(0)
                .getItem()
                .getDamage());
        assertEquals(
            "v",
            decoded.getMaterials()
                .get(0)
                .getItem()
                .getTag()
                .getString("k"));
        assertEquals(
            13L,
            decoded.getTaken()
                .get(0)
                .getAmount());
        assertEquals(
            20L,
            decoded.getTaken()
                .get(0)
                .getInStock());
        assertEquals(
            1L,
            decoded.getMissingItems()
                .get(0)
                .getAmount());
        assertEquals(
            500L,
            decoded.getMissingFluids()
                .get(0)
                .getAmount());
        assertEquals(
            "y",
            decoded.getMissingFluids()
                .get(0)
                .getFluid()
                .getTag()
                .getString("x"));
        assertEquals(
            2,
            decoded.getSteps()
                .get(0)
                .getOutputCount());
        assertEquals(
            3L,
            decoded.getSteps()
                .get(0)
                .getTimes());
        assertEquals(
            2,
            decoded.getSteps()
                .size());
        assertEquals(
            1,
            decoded.getTools()
                .size());
        assertEquals(
            5L,
            decoded.getTools()
                .get(0)
                .getUsesNeeded());
        assertEquals(
            1L,
            decoded.getTools()
                .get(0)
                .getToolsReturned());
        assertEquals(
            1000L,
            decoded.getFluidsUsed()
                .get(0)
                .getAmount());
        for (int i = 0; i < OrderPlanData.LIST_COUNT; i++) {
            assertEquals(0, decoded.getOmitted(i));
        }
    }

    @Test
    void encodeBoundedCutsListsAndKeepsTheOmittedCount() {
        Item item = resolver.item();
        List<OrderPlanData.Step> steps = new ArrayList<OrderPlanData.Step>();
        for (int i = 0; i < 400; i++) {
            steps.add(new OrderPlanData.Step(ItemKey.of(OrderTestSupport.stack(item, 1, i)), 1, i + 1L));
        }
        OrderPlanData big = OrderPlanData.createDecoded(
            5,
            ItemKey.of(OrderTestSupport.stack(item, 1)),
            10,
            OrderPlanData.Kind.PLAN,
            true,
            null,
            Collections.<OrderPlanData.Material>emptyList(),
            Collections.<OrderPlanData.Taken>emptyList(),
            Collections.<OrderPlanData.ItemAmount>emptyList(),
            Collections.<OrderPlanData.FluidAmount>emptyList(),
            steps,
            Collections.<OrderPlanData.Tool>emptyList(),
            Collections.<OrderPlanData.FluidAmount>emptyList(),
            new int[OrderPlanData.LIST_COUNT]);
        OrderPlanCodec.Encoded full = OrderPlanCodec.encodeBounded(big, resolver, OrderLimits.MAX_PLAN_BYTES);
        assertEquals(
            400,
            full.getPlan()
                .getSteps()
                .size());
        assertTrue(full.getData().length <= OrderLimits.MAX_PLAN_BYTES);

        // With a tight cap the step list must be cut and the count kept.
        OrderPlanCodec.Encoded bounded = OrderPlanCodec.encodeBounded(big, resolver, 140);
        assertTrue(bounded.getData().length <= 140, "encoded length " + bounded.getData().length);
        assertTrue(
            bounded.getPlan()
                .getOmitted(OrderPlanData.LIST_STEPS) > 0,
            "steps must be omitted and counted");
        assertTrue(
            bounded.getPlan()
                .getSteps()
                .size()
                + bounded.getPlan()
                    .getOmitted(OrderPlanData.LIST_STEPS)
                == 400);
        OrderPlanData decoded = OrderPlanCodec.decode(bounded.getData(), resolver);
        assertEquals(5, decoded.getNonce());
        assertTrue(decoded.isPossible());
        assertEquals(
            bounded.getPlan()
                .getOmitted(OrderPlanData.LIST_STEPS),
            decoded.getOmitted(OrderPlanData.LIST_STEPS));
        assertEquals(
            bounded.getPlan()
                .getSteps()
                .size(),
            decoded.getSteps()
                .size());
    }

    @Test
    void malformedOrOversizedPlanDataIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> OrderPlanCodec.decode(null, resolver));
        assertThrows(IllegalArgumentException.class, () -> OrderPlanCodec.decode(new byte[0], resolver));
        assertThrows(
            IllegalArgumentException.class,
            () -> OrderPlanCodec.decode(new byte[] { 1, 2, 3, 4, 5 }, resolver));
        byte[] valid = OrderPlanCodec.encode(richPlan(), resolver);
        byte[] truncated = Arrays.copyOf(valid, Math.max(1, valid.length - 1));
        assertThrows(IllegalArgumentException.class, () -> OrderPlanCodec.decode(truncated, resolver));
        byte[] tooLarge = new byte[OrderLimits.MAX_PLAN_BYTES + 1];
        assertThrows(IllegalArgumentException.class, () -> OrderPlanCodec.decode(tooLarge, resolver));
    }

    @Test
    void resultCodecRoundTripsAndRejectsBadData() {
        Item target = resolver.item();
        ItemKey key = ItemKey.of(OrderTestSupport.tagged(target, 1, 4, "a", "b"));
        OrderResultData ordered = OrderResultData.ordered(key, 12, 3, 9L);
        OrderResultData decoded = OrderResultCodec.decode(OrderResultCodec.encode(ordered, resolver), resolver);
        assertEquals(OrderResultData.Kind.ORDERED, decoded.getKind());
        assertEquals(OrderResultData.Sound.ORDER_PLACED, decoded.getSound());
        assertEquals(OrderKeys.MSG_ORDERED, decoded.getTextKey());
        assertEquals(key, decoded.getTarget());
        assertEquals(
            "b",
            decoded.getTarget()
                .getTag()
                .getString("a"));
        assertEquals(12, decoded.getAmount());
        assertEquals(3, decoded.getSteps());
        assertEquals(9L, decoded.getCrafts());

        OrderResultData failed = OrderResultData.planFailed(key, 3, OrderKeys.REASON_MISSING);
        OrderResultData failedDecoded = OrderResultCodec.decode(OrderResultCodec.encode(failed, resolver), resolver);
        assertEquals(OrderResultData.Kind.PLAN_FAILED, failedDecoded.getKind());
        assertEquals(OrderKeys.REASON_MISSING, failedDecoded.getReasonKey());
        assertEquals(OrderResultData.Sound.ORDER_PLACED, failedDecoded.getSound());
        assertNotNull(OrderResultCodec.encode(OrderResultData.notReady(key, 1, OrderKeys.STATE_PREPARING), resolver));

        assertThrows(IllegalArgumentException.class, () -> OrderResultCodec.decode(null, resolver));
        assertThrows(IllegalArgumentException.class, () -> OrderResultCodec.decode(new byte[] { 1 }, resolver));
        assertThrows(IllegalArgumentException.class, () -> OrderResultCodec.decode(new byte[5000], resolver));
    }

    @Test
    void resultCodecKeepsNotReadyStateWithoutSound() {
        Item target = resolver.item();
        ItemKey key = ItemKey.of(OrderTestSupport.stack(target, 1));
        OrderResultData data = OrderResultCodec.decode(
            OrderResultCodec.encode(OrderResultData.notReady(key, 2, OrderKeys.STATE_PREPARING), resolver),
            resolver);
        assertEquals(OrderResultData.Kind.NOT_READY, data.getKind());
        assertEquals(OrderKeys.STATE_PREPARING, data.getReasonKey());
        assertEquals(OrderResultData.Sound.NONE, data.getSound());
    }
}
