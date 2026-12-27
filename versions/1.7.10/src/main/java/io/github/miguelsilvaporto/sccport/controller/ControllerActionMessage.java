package io.github.miguelsilvaporto.sccport.controller;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client to server controller window action: preview/start/stop/cancel. */
public final class ControllerActionMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private String action = "";

    public ControllerActionMessage() {}

    public ControllerActionMessage(int x, int y, int z, String action) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action == null ? "" : action;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        action = ByteBufUtils.readUTF8String(buf);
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
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || message == null) {
                    return null;
                }
                World world = player.worldObj;
                if (world == null) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (tile instanceof TileEntityCalculatorController && message.action.length() <= 512) {
                    ((TileEntityCalculatorController) tile).handleAction(player, message.action);
                }
            } catch (Throwable ignored) {
                // A bad window action must never disconnect or crash the player.
            }
            return null;
        }
    }
}
