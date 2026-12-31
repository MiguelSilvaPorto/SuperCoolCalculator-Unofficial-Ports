/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client: one encoded calculator answer, never larger than CalculatorLimits.MAX_ANSWER_BYTES.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Bounded binary answer blob of the cost calculator. */
public final class CalculatorAnswerMessage implements IMessage {

    private byte[] data = new byte[0];
    private boolean valid = true;

    public CalculatorAnswerMessage() {}

    public CalculatorAnswerMessage(byte[] data) {
        if (data == null || data.length > CalculatorLimits.MAX_ANSWER_BYTES) {
            valid = false;
            this.data = new byte[0];
        } else {
            this.data = data;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 4) {
                valid = false;
                return;
            }
            int length = buf.readInt();
            if (length < 0 || length > CalculatorLimits.MAX_ANSWER_BYTES || buf.readableBytes() != length) {
                valid = false;
                return;
            }
            data = new byte[length];
            buf.readBytes(data);
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(data.length);
        buf.writeBytes(data);
    }

    public boolean isValid() {
        return valid;
    }

    public byte[] getData() {
        return data;
    }

    public static final class Handler implements IMessageHandler<CalculatorAnswerMessage, IMessage> {

        @Override
        public IMessage onMessage(CalculatorAnswerMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            try {
                SccPort.proxy.handleCalculatorAnswer(message);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Ignoring calculator answer", e);
            }
            return null;
        }
    }
}
