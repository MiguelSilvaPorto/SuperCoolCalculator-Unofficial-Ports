package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Client-to-server window action for the Star Anvil and Star Forge. */
public class ForgeActionMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int action;
    private int arg;
    private boolean valid = true;

    public ForgeActionMessage() {}

    public ForgeActionMessage(int x, int y, int z, int action, int arg) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.arg = arg;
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

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() != 20) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readInt();
            arg = buf.readInt();
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(action);
        buf.writeInt(arg);
    }

    public static class Handler implements IMessageHandler<ForgeActionMessage, IMessage> {

        @Override
        public IMessage onMessage(ForgeActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.side != Side.SERVER) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null
                    || !player.worldObj.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                    return null;
                }
                if (!SccSecurity
                    .checkNear(player, player.worldObj, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                if (player.openContainer instanceof ContainerStarAnvil) {
                    ContainerStarAnvil container = (ContainerStarAnvil) player.openContainer;
                    if (container.matches(message.x, message.y, message.z) && container.canInteractWith(player)) {
                        container.handleAction(player, message.action, message.arg);
                    }
                }
            } catch (Throwable ignored) {
                // A bad anvil action must never disconnect or crash the player.
            }
            return null;
        }
    }
}
