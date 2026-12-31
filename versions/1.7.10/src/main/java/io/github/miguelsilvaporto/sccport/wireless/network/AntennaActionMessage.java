/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Link or unlink the item in the Network Antenna window's slot.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.terminal.ContainerNetworkAntenna;
import io.netty.buffer.ByteBuf;

/** Client-to-server Link / Unlink button of the Network Antenna window. */
public final class AntennaActionMessage implements IMessage {

    public static final int LINK = 0;
    public static final int UNLINK = 1;
    public static final int MAX_COORD = 30000000;

    private int x;
    private int y;
    private int z;
    private int action;
    private boolean valid;

    public AntennaActionMessage() {}

    public AntennaActionMessage(int x, int y, int z, int action) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.valid = valid();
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

    private boolean valid() {
        return (action == LINK || action == UNLINK) && Math.abs(x) <= MAX_COORD
            && Math.abs(z) <= MAX_COORD
            && y >= 0
            && y <= 512;
    }

    public boolean isValid() {
        return valid && valid();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        valid = false;
        if (buf == null || buf.readableBytes() != 16) {
            return;
        }
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        action = buf.readInt();
        valid = valid();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(action);
    }

    public static final class Handler implements IMessageHandler<AntennaActionMessage, IMessage> {

        @Override
        public IMessage onMessage(AntennaActionMessage message, MessageContext ctx) {
            if (message == null || !message.isValid()
                || ctx == null
                || ctx.side != Side.SERVER
                || ctx.getServerHandler() == null) {
                return null;
            }
            EntityPlayer generic = ctx.getServerHandler().playerEntity;
            if (!(generic instanceof EntityPlayerMP)) {
                return null;
            }
            EntityPlayerMP player = (EntityPlayerMP) generic;
            if (player.worldObj == null || player.worldObj.isRemote
                || !player.worldObj.blockExists(message.x(), message.y(), message.z())) {
                return null;
            }
            if (player.getDistanceSq(message.x() + 0.5D, message.y() + 0.5D, message.z() + 0.5D) > 64.0D) {
                return null;
            }
            if (!(player.openContainer instanceof ContainerNetworkAntenna)) {
                return null;
            }
            ContainerNetworkAntenna container = (ContainerNetworkAntenna) player.openContainer;
            if (!container.isFor(message.x(), message.y(), message.z())) {
                return null;
            }
            container.handleAction(player, message.action());
            return null;
        }
    }
}
