package io.github.miguelsilvaporto.sccport.controller;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/** Client to server controller window action: preview/start/stop/cancel. */
public final class ControllerActionMessage implements IMessage {

    public static final int MAX_ACTION_CHARS = 4096;

    private int x;
    private int y;
    private int z;
    private String action = "";
    private boolean valid = true;

    public ControllerActionMessage() {}

    public ControllerActionMessage(int x, int y, int z, String action) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action == null ? "" : action;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 14 || buf.readableBytes() > 12 + 2 + MAX_ACTION_CHARS * 4) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = ByteBufUtils.readUTF8String(buf);
            if (action.length() > MAX_ACTION_CHARS || buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, action == null ? "" : action);
    }

    public static final class Handler implements IMessageHandler<ControllerActionMessage, IMessage> {

        @Override
        public IMessage onMessage(ControllerActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.side != Side.SERVER) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || message.action == null || message.action.length() > MAX_ACTION_CHARS) {
                    return null;
                }
                World world = player.worldObj;
                if (world == null) {
                    return null;
                }
                if (!world.blockExists(message.x, message.y, message.z)
                    || player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (tile instanceof TileEntityCalculatorController) {
                    ((TileEntityCalculatorController) tile).handleAction(player, message.action);
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Controller action failed",
                    ignored);
                // A bad window action must never disconnect or crash the player.
            }
            return null;
        }
    }
}
