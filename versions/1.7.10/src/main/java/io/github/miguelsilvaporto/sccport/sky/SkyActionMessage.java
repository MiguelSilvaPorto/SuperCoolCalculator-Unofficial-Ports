package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Client-to-server action for the Sky Harvester and Star Quarry windows. */
public class SkyActionMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int action;
    private int arg;
    private String text = "";

    public SkyActionMessage() {}

    public SkyActionMessage(int x, int y, int z, int action, int arg, String text) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.arg = arg;
        this.text = text == null ? "" : text;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public int action() {
        return action;
    }

    public int arg() {
        return arg;
    }

    public String text() {
        return text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        action = buf.readInt();
        arg = buf.readInt();
        int length = Math.min(32767, buf.readUnsignedShort());
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append(buf.readChar());
        }
        text = builder.toString();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(action);
        buf.writeInt(arg);
        String value = text == null ? "" : text;
        int length = Math.min(32767, value.length());
        buf.writeShort(length);
        for (int i = 0; i < length; i++) {
            buf.writeChar(value.charAt(i));
        }
    }

    public static class Handler implements IMessageHandler<SkyActionMessage, IMessage> {

        @Override
        public IMessage onMessage(SkyActionMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null
                || !player.worldObj.blockExists(message.x, message.y, message.z)) {
                return null;
            }
            if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                return null;
            }
            if (!SccSecurity.check(player, player.worldObj, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            if (player.openContainer instanceof ContainerSkyHarvester) {
                ContainerSkyHarvester container = (ContainerSkyHarvester) player.openContainer;
                if (container.isFor(message.x, message.y, message.z)) {
                    container.handleAction(player, message.action, message.arg);
                }
            } else if (player.openContainer instanceof ContainerStarQuarry) {
                ContainerStarQuarry container = (ContainerStarQuarry) player.openContainer;
                if (container.isFor(message.x, message.y, message.z)) {
                    container.handleAction(player, message.action, message.arg, message.text());
                }
            }
            return null;
        }
    }
}
