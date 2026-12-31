package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CalculatorCodecTest {

    private final CalculatorTestSupport.TestResolver resolver = new CalculatorTestSupport.TestResolver();

    private CalculatorAnswerData sample() {
        Item out = resolver.item();
        Item base = resolver.item();
        Fluid fluid = resolver.newFluid("calc_codec_fluid");
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 2)));
        ItemStack target = stack(out, 1);
        List<CalculatorAnswerData.Entry> baseEntries = new ArrayList<CalculatorAnswerData.Entry>();
        baseEntries.add(new CalculatorAnswerData.Entry(ItemKey.of(stack(base, 1)), 7L));
        List<CalculatorAnswerData.Entry> leftovers = new ArrayList<CalculatorAnswerData.Entry>();
        leftovers.add(new CalculatorAnswerData.Entry(ItemKey.of(stack(out, 1)), 1L));
        List<CalculatorAnswerData.FluidEntry> fluids = new ArrayList<CalculatorAnswerData.FluidEntry>();
        fluids.add(
            new CalculatorAnswerData.FluidEntry(FluidKey.of(CalculatorTestSupport.fluidStack(fluid, 1, null)), 500L));
        List<CalculatorAnswerData.Step> steps = new ArrayList<CalculatorAnswerData.Step>();
        steps.add(
            new CalculatorAnswerData.Step(
                ItemKey.of(target),
                8L,
                7L,
                7L,
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                "gregtech:calc_codec",
                0));
        CalculatorAnswerData planned = CalculatorPlanner.plan(9, target, 7L, source, RecipeChoices.NONE);
        return CalculatorAnswerData
            .result(9, ItemKey.of(target), 7L, baseEntries, fluids, leftovers, steps, planned.getRoot(), false);
    }

    @Test
    void resultRoundTripsEveryFieldAndTree() {
        CalculatorAnswerData data = sample();
        byte[] encoded = CalculatorCodec.encode(data, resolver);
        assertTrue(encoded.length <= CalculatorLimits.MAX_ANSWER_BYTES);
        CalculatorAnswerData decoded = CalculatorCodec.decode(encoded, resolver);
        assertEquals(data.getNonce(), decoded.getNonce());
        assertEquals(data.getTarget(), decoded.getTarget());
        assertEquals(data.getAmount(), decoded.getAmount());
        assertEquals(CalculatorAnswerData.Kind.RESULT, decoded.getKind());
        assertEquals(
            data.getBaseResources()
                .size(),
            decoded.getBaseResources()
                .size());
        assertEquals(
            data.getBaseResources()
                .get(0)
                .getAmount(),
            decoded.getBaseResources()
                .get(0)
                .getAmount());
        assertEquals(
            data.getBaseResources()
                .get(0)
                .getItem(),
            decoded.getBaseResources()
                .get(0)
                .getItem());
        assertEquals(
            500L,
            decoded.getBaseFluids()
                .get(0)
                .getAmount());
        assertEquals(
            data.getBaseFluids()
                .get(0)
                .getFluid(),
            decoded.getBaseFluids()
                .get(0)
                .getFluid());
        assertEquals(
            1,
            decoded.getLeftovers()
                .size());
        assertEquals(
            1,
            decoded.getSteps()
                .size());
        CalculatorAnswerData.Step step = decoded.getSteps()
            .get(0);
        assertEquals(
            data.getSteps()
                .get(0)
                .getItem(),
            step.getItem());
        assertEquals(8L, step.getProduced());
        assertEquals(7L, step.getNeeded());
        assertEquals(7L, step.getCrafts());
        assertEquals(
            data.getSteps()
                .get(0)
                .getRecipeId(),
            step.getRecipeId());
        assertEquals("gregtech:calc_codec", step.getMachineType());
        assertEquals(0, step.getDepth());
        assertNotNull(decoded.getRoot());
        assertEquals(
            data.getRoot()
                .getAmount(),
            decoded.getRoot()
                .getAmount());
        assertEquals(
            data.getRoot()
                .getRecipeId(),
            decoded.getRoot()
                .getRecipeId());
        assertEquals(
            data.getRoot()
                .getChildren()
                .size(),
            decoded.getRoot()
                .getChildren()
                .size());
        assertFalse(decoded.isTruncated());
        assertEquals(0, decoded.getOmittedBase());
        assertEquals(0, decoded.getOmittedSteps());
        assertEquals(0, decoded.getOmittedTree());
    }

    @Test
    void failureAnswersRoundTripWithoutAListOrTree() {
        CalculatorAnswerData notReady = CalculatorAnswerData
            .notReady(3, ItemKey.of(stack(resolver.item(), 1)), 4L, "scc_order.state.preparing");
        CalculatorAnswerData decoded = CalculatorCodec.decode(CalculatorCodec.encode(notReady, resolver), resolver);
        assertEquals(CalculatorAnswerData.Kind.NOT_READY, decoded.getKind());
        assertEquals("scc_order.state.preparing", decoded.getReasonKey());
        assertEquals(4L, decoded.getAmount());
        assertNull(decoded.getRoot());
        assertTrue(
            decoded.getBaseResources()
                .isEmpty());

        CalculatorAnswerData busy = CalculatorAnswerData.busy(4, notReady.getTarget(), 1L);
        assertEquals(
            CalculatorAnswerData.Kind.BUSY,
            CalculatorCodec.decode(CalculatorCodec.encode(busy, resolver), resolver)
                .getKind());
        CalculatorAnswerData failed = CalculatorAnswerData.failed(5, notReady.getTarget(), 1L, "scc.msg.error");
        assertEquals(
            CalculatorAnswerData.Kind.FAILED,
            CalculatorCodec.decode(CalculatorCodec.encode(failed, resolver), resolver)
                .getKind());
    }

    @Test
    void boundedEncodingCutsListsAndTreeAndKeepsTheirOmittedCounts() {
        Item out = resolver.item();
        Item base = resolver.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 23)));
        ItemStack target = stack(out, 1);
        List<CalculatorAnswerData.Entry> baseEntries = new ArrayList<CalculatorAnswerData.Entry>();
        for (int i = 0; i < 400; i++) {
            // Same item key repeated is fine for a size test; the codec still counts every entry.
            baseEntries.add(new CalculatorAnswerData.Entry(ItemKey.of(stack(base, 1)), i + 1L));
        }
        List<CalculatorAnswerData.Step> steps = new ArrayList<CalculatorAnswerData.Step>();
        for (int i = 0; i < 400; i++) {
            steps.add(
                new CalculatorAnswerData.Step(
                    ItemKey.of(target),
                    i + 1L,
                    i + 1L,
                    i + 1L,
                    "step-recipe-id-" + i,
                    "gregtech:calc_codec_machine_" + i,
                    0));
        }
        CalculatorAnswerData planned = CalculatorPlanner.plan(1, target, 5L, source, RecipeChoices.NONE);
        CalculatorAnswerData big = CalculatorAnswerData.result(
            1,
            ItemKey.of(target),
            5L,
            baseEntries,
            new ArrayList<CalculatorAnswerData.FluidEntry>(),
            new ArrayList<CalculatorAnswerData.Entry>(),
            steps,
            planned.getRoot(),
            false);
        int limit = 800;
        byte[] bounded = CalculatorCodec.encodeBounded(big, resolver, limit);
        assertTrue(bounded.length <= limit, bounded.length + " must fit " + limit);
        CalculatorAnswerData decoded = CalculatorCodec.decode(bounded, resolver);
        assertEquals(1, decoded.getNonce());
        assertEquals(ItemKey.of(target), decoded.getTarget());
        assertEquals(5L, decoded.getAmount());
        assertTrue(decoded.isTruncated());
        assertTrue(
            decoded.getOmittedBase() > 0 || decoded.getOmittedSteps() > 0,
            "at least one list must have been cut");
        assertEquals(
            baseEntries.size(),
            decoded.getBaseResources()
                .size() + decoded.getOmittedBase());
        assertEquals(
            steps.size(),
            decoded.getSteps()
                .size() + decoded.getOmittedSteps());
        assertNotNull(decoded.getRoot());
    }

    @Test
    void decodeRejectsBrokenHeadersTrailingBytesAndOutOfRangeFields() {
        CalculatorAnswerData data = sample();
        byte[] encoded = CalculatorCodec.encode(data, resolver);
        assertThrows(IllegalArgumentException.class, () -> CalculatorCodec.decode(null, resolver));
        assertThrows(
            IllegalArgumentException.class,
            () -> CalculatorCodec.decode(new byte[CalculatorLimits.MAX_ANSWER_BYTES + 1], resolver));
        byte[] trailing;
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            out.write(encoded);
            out.write(7);
            trailing = out.toByteArray();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        assertThrows(IllegalArgumentException.class, () -> CalculatorCodec.decode(trailing, resolver));
        byte[] corrupt = encoded.clone();
        corrupt[0] ^= 0x55;
        assertThrows(IllegalArgumentException.class, () -> CalculatorCodec.decode(corrupt, resolver));
        assertThrows(
            IllegalArgumentException.class,
            () -> CalculatorCodec.encode(CalculatorAnswerData.busy(1, null, 1L), resolver));
    }

    @Test
    void boundedEncodingRejectsAnImpossibleLimitInsteadOfReturningNothing() {
        CalculatorAnswerData data = sample();
        assertThrows(IllegalArgumentException.class, () -> CalculatorCodec.encodeBounded(data, resolver, 1));
    }
}
