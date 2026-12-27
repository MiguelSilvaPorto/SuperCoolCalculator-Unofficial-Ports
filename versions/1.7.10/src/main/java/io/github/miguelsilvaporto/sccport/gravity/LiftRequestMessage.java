/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client request to ride a Gravity Lift,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLift.java (Request).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** The server checks everything again; the message only says which lift and which way. */
public final class LiftRequestMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private boolean up;

    public LiftRequestMessage() {}

    public LiftRequestMessage(int x, int y, int z, boolean up) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.up = up;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        up = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeBoolean(up);
    }

    public static final class Handler implements IMessageHandler<LiftRequestMessage, IMessage> {

        @Override
        public IMessage onMessage(LiftRequestMessage message, MessageContext context) {
            GravityLift.request(context.getServerHandler().playerEntity, message.x, message.y, message.z, message.up);
            return null;
        }
    }
}
