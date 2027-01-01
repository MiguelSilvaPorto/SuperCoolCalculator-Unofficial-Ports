/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server: one small calculator action (reset fixed choices, recipe analysis control,
 * craftable item set request). Every operation is checked again on the server.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** One byte calculator action. */
public final class CalculatorActionMessage implements IMessage {

    public static final byte OP_RESET_CHOICES = 0;
    public static final byte OP_ANALYSIS_START = 1;
    public static final byte OP_ANALYSIS_CLEAR = 2;
    public static final byte OP_ANALYSIS_CANCEL = 3;
    public static final byte OP_ANALYSIS_REFRESH = 4;
    public static final byte OP_CRAFTABLE = 5;
    public static final byte OP_LAST = OP_CRAFTABLE;

    private byte operation;
    private boolean valid = true;

    public CalculatorActionMessage() {}

    private CalculatorActionMessage(byte operation) {
        this.operation = operation;
        if (operation < OP_RESET_CHOICES || operation > OP_LAST) {
            this.valid = false;
        }
    }

    public static CalculatorActionMessage of(byte operation) {
        return new CalculatorActionMessage(operation);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() != 1) {
                valid = false;
                return;
            }
            operation = buf.readByte();
            if (operation < OP_RESET_CHOICES || operation > OP_LAST) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(operation);
    }

    public boolean isValid() {
        return valid;
    }

    public byte getOperation() {
        return operation;
    }

    public static final class Handler implements IMessageHandler<CalculatorActionMessage, IMessage> {

        @Override
        public IMessage onMessage(final CalculatorActionMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
                return null;
            }
            try {
                final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player != null) {
                    CalculatorServer.enqueueAction(player, message);
                }
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Ignoring invalid calculator action", e);
            }
            return null;
        }
    }
}
