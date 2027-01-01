/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Refresh / make default / relink all actions of the Wireless Transmitter window.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.wireless.TransmitterPanel;
import io.github.miguelsilvaporto.sccport.wireless.WirelessReceivers;
import io.netty.buffer.ByteBuf;

/** Client-to-server action of the Wireless Transmitter window. */
public final class TransmitterActionMessage implements IMessage {

    public static final int REFRESH = 0;
    public static final int TOGGLE_DEFAULT = 1;
    public static final int RELINK_ALL = 2;
    public static final int MAX_COORD = 30000000;

    private int x;
    private int y;
    private int z;
    private int action;
    private boolean valid;

    public TransmitterActionMessage() {}

    public TransmitterActionMessage(int x, int y, int z, int action) {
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
        return action >= REFRESH && action <= RELINK_ALL
            && Math.abs(x) <= MAX_COORD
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

    public static final class Handler implements IMessageHandler<TransmitterActionMessage, IMessage> {

        @Override
        public IMessage onMessage(TransmitterActionMessage message, MessageContext ctx) {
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
            if (player.getDistanceSq(message.x() + 0.5D, message.y() + 0.5D, message.z() + 0.5D) > 144.0D) {
                return null;
            }
            TileEntity tile = player.worldObj.getTileEntity(message.x(), message.y(), message.z());
            if (!(tile instanceof TileEntityWirelessTransmitter)) {
                return null;
            }
            TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
            if (!SccSecurity
                .check(player, player.worldObj, message.x(), message.y(), message.z(), SccSecurity.Right.BUILD)) {
                return null;
            }
            TransmitterPanel.Result result = null;
            if (message.action() == TOGGLE_DEFAULT) {
                WirelessReceivers.toggle(player, transmitter);
            } else if (message.action() == RELINK_ALL) {
                result = TransmitterPanel.relinkAll(player, transmitter);
            }
            TransmitterPanel.send(player, transmitter, result);
            return null;
        }
    }
}
