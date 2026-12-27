package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class OrderMessageTest {

    @Test
    void planRequestRoundTripsFieldsAndRejectsMalformedBuffers() {
        ByteBuf buf = Unpooled.buffer();
        OrderPlanRequestMessage out = new OrderPlanRequestMessage(
            10,
            64,
            -7,
            12345,
            new ItemStack(new Item(), 1, 3),
            99);
        out.toBytes(buf);
        OrderPlanRequestMessage in = new OrderPlanRequestMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(10, in.getX());
        assertEquals(64, in.getY());
        assertEquals(-7, in.getZ());
        assertEquals(12345, in.getNonce());
        assertEquals(99, in.getAmount());
        assertNull(in.getTargetStack(), "unregistered test item cannot be resolved on the server");
        assertFalse(in.isMaxRequest());

        ByteBuf maxBuf = Unpooled.buffer();
        new OrderPlanRequestMessage(1, 2, 3, 4, null, 1, true).toBytes(maxBuf);
        OrderPlanRequestMessage maxIn = new OrderPlanRequestMessage();
        maxIn.fromBytes(maxBuf);
        assertTrue(maxIn.isValid());
        assertTrue(maxIn.isMaxRequest());
        assertEquals(1, maxIn.getAmount());

        OrderPlanRequestMessage empty = new OrderPlanRequestMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new OrderPlanRequestMessage(1, 2, 3, 4, null, 5).toBytes(trailing);
        trailing.writeByte(9);
        OrderPlanRequestMessage badTrailing = new OrderPlanRequestMessage();
        badTrailing.fromBytes(trailing);
        assertFalse(badTrailing.isValid());

        ByteBuf oversized = Unpooled.buffer();
        oversized.writeBytes(new byte[OrderLimits.MAX_REQUEST_BYTES + 1]);
        OrderPlanRequestMessage tooBig = new OrderPlanRequestMessage();
        tooBig.fromBytes(oversized);
        assertFalse(tooBig.isValid());
    }

    @Test
    void orderRequestRoundTripsFieldsAndRejectsMalformedBuffers() {
        ByteBuf buf = Unpooled.buffer();
        OrderRequestMessage out = new OrderRequestMessage(1, 2, 3, null, 500);
        out.toBytes(buf);
        OrderRequestMessage in = new OrderRequestMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(1, in.getX());
        assertEquals(2, in.getY());
        assertEquals(3, in.getZ());
        assertEquals(500, in.getAmount());
        assertNull(in.getTargetStack());

        ByteBuf truncated = Unpooled.buffer();
        new OrderRequestMessage(1, 2, 3, null, 5).toBytes(truncated);
        ByteBuf cut = Unpooled.buffer();
        cut.writeBytes(truncated.copy(), 0, truncated.readableBytes() - 1);
        OrderRequestMessage bad = new OrderRequestMessage();
        bad.fromBytes(cut);
        assertFalse(bad.isValid());
    }

    @Test
    void planMessageRoundTripsAndRejectsOversizedLengthsAndTrailingBytes() {
        byte[] data = new byte[] { 4, 5, 6, 7 };
        ByteBuf buf = Unpooled.buffer();
        OrderPlanMessage out = new OrderPlanMessage(data);
        out.toBytes(buf);
        OrderPlanMessage in = new OrderPlanMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertArrayEquals(data, in.getData());

        assertFalse(new OrderPlanMessage(new byte[OrderLimits.MAX_PLAN_BYTES + 1]).isValid());

        ByteBuf huge = Unpooled.buffer();
        huge.writeInt(OrderLimits.MAX_PLAN_BYTES + 1);
        OrderPlanMessage hugeMessage = new OrderPlanMessage();
        hugeMessage.fromBytes(huge);
        assertFalse(hugeMessage.isValid());

        ByteBuf negative = Unpooled.buffer();
        negative.writeInt(-1);
        OrderPlanMessage negativeMessage = new OrderPlanMessage();
        negativeMessage.fromBytes(negative);
        assertFalse(negativeMessage.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new OrderPlanMessage(data).toBytes(trailing);
        trailing.writeByte(1);
        OrderPlanMessage trailingMessage = new OrderPlanMessage();
        trailingMessage.fromBytes(trailing);
        assertFalse(trailingMessage.isValid());

        ByteBuf mismatched = Unpooled.buffer();
        mismatched.writeInt(5);
        mismatched.writeByte(1);
        OrderPlanMessage mismatchMessage = new OrderPlanMessage();
        mismatchMessage.fromBytes(mismatched);
        assertFalse(mismatchMessage.isValid());
    }

    @Test
    void resultMessageRoundTripsAndRejectsBadLengths() {
        byte[] data = new byte[] { 9, 8, 7 };
        ByteBuf buf = Unpooled.buffer();
        OrderResultMessage out = new OrderResultMessage(data);
        out.toBytes(buf);
        OrderResultMessage in = new OrderResultMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertArrayEquals(data, in.getData());

        assertFalse(new OrderResultMessage(new byte[OrderResultCodec.MAX_BYTES + 1]).isValid());
        OrderResultMessage empty = new OrderResultMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());
    }
}
