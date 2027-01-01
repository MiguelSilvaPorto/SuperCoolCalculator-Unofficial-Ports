package io.github.miguelsilvaporto.sccport.calculator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class CalculatorMessageTest {

    private static CalculatorRequestMessage requestRoundTrip(CalculatorRequestMessage out) {
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        CalculatorRequestMessage in = new CalculatorRequestMessage();
        in.fromBytes(buf);
        return in;
    }

    @Test
    void requestRoundTripsTargetTagAndAmountAndRejectsBadValues() {
        Item item = CalculatorTestSupport.registeredItem();
        ItemStack stack = CalculatorTestSupport.tagged(item, 1, "k", "v");
        CalculatorRequestMessage out = CalculatorRequestMessage.forItem(77, stack, 1234);
        assertTrue(out.isValid());
        CalculatorRequestMessage in = requestRoundTrip(out);
        assertTrue(in.isValid());
        assertEquals(77, in.getNonce());
        assertEquals(1234, in.getAmount());
        ItemStack target = in.getTargetStack();
        assertNotNull(target);
        assertEquals(item, target.getItem());
        assertEquals("v", target.stackTagCompound.getString("k"));

        assertFalse(
            CalculatorRequestMessage.forItem(1, null, 1)
                .isValid());
        assertFalse(
            CalculatorRequestMessage.forItem(1, stack, 0)
                .isValid());
        assertFalse(
            CalculatorRequestMessage.forItem(1, stack, -5)
                .isValid());
        assertFalse(
            CalculatorRequestMessage.forItem(1, stack, CalculatorLimits.MAX_AMOUNT + 1)
                .isValid());
        assertFalse(
            CalculatorRequestMessage.forItem(1, new ItemStack(new Item()), 1)
                .isValid());

        ByteBuf empty = Unpooled.buffer();
        CalculatorRequestMessage emptyIn = new CalculatorRequestMessage();
        emptyIn.fromBytes(empty);
        assertFalse(emptyIn.isValid());

        ByteBuf trailing = Unpooled.buffer();
        out.toBytes(trailing);
        trailing.writeByte(3);
        CalculatorRequestMessage trailingIn = new CalculatorRequestMessage();
        trailingIn.fromBytes(trailing);
        assertFalse(trailingIn.isValid());

        ByteBuf oversized = Unpooled.buffer();
        oversized.writeBytes(new byte[CalculatorLimits.MAX_REQUEST_BYTES + 1]);
        CalculatorRequestMessage tooBig = new CalculatorRequestMessage();
        tooBig.fromBytes(oversized);
        assertFalse(tooBig.isValid());

        ByteBuf truncated = Unpooled.buffer();
        out.toBytes(truncated);
        ByteBuf cut = Unpooled.buffer();
        cut.writeBytes(truncated.copy(), 0, truncated.readableBytes() - 2);
        CalculatorRequestMessage cutIn = new CalculatorRequestMessage();
        cutIn.fromBytes(cut);
        assertFalse(cutIn.isValid());
    }

    @Test
    void actionMessageAllowsOnlyKnownOneByteOperations() {
        for (byte op : new byte[] { CalculatorActionMessage.OP_RESET_CHOICES, CalculatorActionMessage.OP_ANALYSIS_START,
            CalculatorActionMessage.OP_ANALYSIS_CLEAR, CalculatorActionMessage.OP_ANALYSIS_CANCEL,
            CalculatorActionMessage.OP_ANALYSIS_REFRESH }) {
            ByteBuf buf = Unpooled.buffer();
            CalculatorActionMessage out = CalculatorActionMessage.of(op);
            assertTrue(out.isValid());
            out.toBytes(buf);
            CalculatorActionMessage in = new CalculatorActionMessage();
            in.fromBytes(buf);
            assertTrue(in.isValid());
            assertEquals(op, in.getOperation());
        }
        assertFalse(
            CalculatorActionMessage.of((byte) 99)
                .isValid());
        assertFalse(
            CalculatorActionMessage.of((byte) -1)
                .isValid());

        ByteBuf empty = Unpooled.buffer();
        CalculatorActionMessage emptyIn = new CalculatorActionMessage();
        emptyIn.fromBytes(empty);
        assertFalse(emptyIn.isValid());

        ByteBuf two = Unpooled.buffer();
        two.writeByte(CalculatorActionMessage.OP_ANALYSIS_START)
            .writeByte(0);
        CalculatorActionMessage twoIn = new CalculatorActionMessage();
        twoIn.fromBytes(two);
        assertFalse(twoIn.isValid());

        ByteBuf oversized = Unpooled.buffer();
        oversized.writeBytes(new byte[CalculatorLimits.MAX_REQUEST_BYTES + 1]);
        CalculatorActionMessage big = new CalculatorActionMessage();
        big.fromBytes(oversized);
        assertFalse(big.isValid());
    }

    @Test
    void choiceMessageRoundTripsAndRejectsBadValues() {
        Item item = CalculatorTestSupport.registeredItem();
        ItemStack stack = CalculatorTestSupport.tagged(item, 1, "k", "v");
        ByteBuf buf = Unpooled.buffer();
        CalculatorChoiceMessage out = CalculatorChoiceMessage.cycleRecipe(stack);
        assertTrue(out.isValid());
        out.toBytes(buf);
        CalculatorChoiceMessage in = new CalculatorChoiceMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(CalculatorChoiceMessage.OP_CYCLE_RECIPE, in.getOperation());
        ItemStack target = in.getTargetStack();
        assertNotNull(target);
        assertEquals(item, target.getItem());
        assertEquals("v", target.stackTagCompound.getString("k"));
        assertEquals(
            CalculatorChoiceMessage.OP_TOGGLE_BASE,
            CalculatorChoiceMessage.toggleBase(stack)
                .getOperation());
        assertFalse(
            CalculatorChoiceMessage.toggleBase(new ItemStack(new Item()))
                .isValid());
        assertFalse(
            CalculatorChoiceMessage.cycleRecipe(null)
                .isValid());
        ByteBuf badOp = Unpooled.buffer();
        out.toBytes(badOp);
        badOp.setByte(0, 99);
        CalculatorChoiceMessage badOpIn = new CalculatorChoiceMessage();
        badOpIn.fromBytes(badOp);
        assertFalse(badOpIn.isValid());
        ByteBuf trailing = Unpooled.buffer();
        out.toBytes(trailing);
        trailing.writeByte(1);
        CalculatorChoiceMessage trailingIn = new CalculatorChoiceMessage();
        trailingIn.fromBytes(trailing);
        assertFalse(trailingIn.isValid());
        ByteBuf empty = Unpooled.buffer();
        CalculatorChoiceMessage emptyIn = new CalculatorChoiceMessage();
        emptyIn.fromBytes(empty);
        assertFalse(emptyIn.isValid());
    }

    @Test
    void answerMessageRoundTripsAndRejectsBadLengths() {
        byte[] data = new byte[] { 1, 2, 3, 4 };
        ByteBuf buf = Unpooled.buffer();
        new CalculatorAnswerMessage(data).toBytes(buf);
        CalculatorAnswerMessage in = new CalculatorAnswerMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertArrayEquals(data, in.getData());

        assertFalse(new CalculatorAnswerMessage(new byte[CalculatorLimits.MAX_ANSWER_BYTES + 1]).isValid());

        ByteBuf huge = Unpooled.buffer();
        huge.writeInt(CalculatorLimits.MAX_ANSWER_BYTES + 1);
        CalculatorAnswerMessage hugeIn = new CalculatorAnswerMessage();
        hugeIn.fromBytes(huge);
        assertFalse(hugeIn.isValid());

        ByteBuf negative = Unpooled.buffer();
        negative.writeInt(-1);
        CalculatorAnswerMessage negativeIn = new CalculatorAnswerMessage();
        negativeIn.fromBytes(negative);
        assertFalse(negativeIn.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new CalculatorAnswerMessage(data).toBytes(trailing);
        trailing.writeByte(1);
        CalculatorAnswerMessage trailingIn = new CalculatorAnswerMessage();
        trailingIn.fromBytes(trailing);
        assertFalse(trailingIn.isValid());

        ByteBuf mismatch = Unpooled.buffer();
        mismatch.writeInt(5);
        mismatch.writeByte(1);
        CalculatorAnswerMessage mismatchIn = new CalculatorAnswerMessage();
        mismatchIn.fromBytes(mismatch);
        assertFalse(mismatchIn.isValid());
    }

    @Test
    void messageLimitsStayWithinTheForgePayloadCap() {
        assertTrue(CalculatorLimits.MAX_ANSWER_BYTES <= 32765);
        assertTrue(CalculatorLimits.MAX_REQUEST_BYTES <= 32765);
        assertTrue(OrderLimits.MAX_AMOUNT >= 1);
        assertNull(new CalculatorRequestMessage().getTargetStack());
    }
}
