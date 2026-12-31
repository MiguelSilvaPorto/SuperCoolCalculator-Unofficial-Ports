/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Walking on walls and ceilings, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/GravityBoots.java, gear/GravityFrame.java and client/gear/GravityClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gear.gravity;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** The side that is down for a player, in both directions. */
public final class GravityMessage implements IMessage {

    /** Another player turned. */
    static final int SHOW = 0;
    /** The boots do not hold any longer; the client looks for room and turns back by itself. */
    static final int DROP = 1;
    /** The server moved the player; it stands upright at once. */
    static final int RESET = 2;

    private int entity;
    private int side;
    private boolean worldLook;
    private int kind;
    private double x;
    private double y;
    private double z;

    public GravityMessage() {}

    GravityMessage(int entity, int side, boolean worldLook, int kind, double x, double y, double z) {
        this.entity = entity;
        this.side = side;
        this.worldLook = worldLook;
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public int entity() {
        return entity;
    }

    public int side() {
        return side >= 0 && side < 6 ? side : 0;
    }

    public boolean worldLook() {
        return worldLook;
    }

    public int kind() {
        return kind;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entity = buf.readInt();
        side = buf.readByte();
        worldLook = buf.readBoolean();
        kind = buf.readByte();
        x = buf.readDouble();
        y = buf.readDouble();
        z = buf.readDouble();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entity);
        buf.writeByte(side);
        buf.writeBoolean(worldLook);
        buf.writeByte(kind);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
    }

    /** A player of this server turned; done on the server's own thread. */
    public static final class OnServer implements IMessageHandler<GravityMessage, IMessage> {

        @Override
        public IMessage onMessage(GravityMessage message, MessageContext context) {
            GravityServer.asked(
                context.getServerHandler().playerEntity,
                message.side(),
                message.worldLook,
                message.x,
                message.y,
                message.z);
            return null;
        }
    }

    /** News for the client; done on the client's own thread. */
    public static final class OnClient implements IMessageHandler<GravityMessage, IMessage> {

        @Override
        public IMessage onMessage(GravityMessage message, MessageContext context) {
            if (GravityServer.clientReceiver != null) {
                GravityServer.clientReceiver.received(message);
            }
            return null;
        }
    }

    /** Set by the client. */
    public interface Receiver {

        void received(GravityMessage message);
    }
}
