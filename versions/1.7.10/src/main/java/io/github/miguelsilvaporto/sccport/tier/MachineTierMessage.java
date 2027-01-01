package io.github.miguelsilvaporto.sccport.tier;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** What the tier tab of the open window asks for. */
public final class MachineTierMessage implements IMessage {

    /** Only whether the block has tiers. */
    public static final int LOOK = 0;
    /** With the stones in the network. */
    public static final int INFO = 1;
    public static final int RAISE = 2;
    public static final int ORDER = 3;

    private int window;
    private int action;
    private int tier;

    public MachineTierMessage() {}

    public MachineTierMessage(int window, int action, int tier) {
        this.window = window;
        this.action = action;
        this.tier = tier;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        window = buf.readInt();
        action = buf.readByte();
        tier = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(window);
        buf.writeByte(action);
        buf.writeByte(tier);
    }

    public static final class Handler implements IMessageHandler<MachineTierMessage, IMessage> {

        @Override
        public IMessage onMessage(MachineTierMessage message, MessageContext ctx) {
            MachineTiers.handle(ctx.getServerHandler().playerEntity, message.window, message.action, message.tier);
            return null;
        }
    }
}
