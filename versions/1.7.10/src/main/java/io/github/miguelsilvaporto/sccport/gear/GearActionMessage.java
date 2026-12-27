package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client request for one Stellar Gear settings action; the server checks the slot and action again. */
public final class GearActionMessage implements IMessage {

    private int where;
    private int action;

    public GearActionMessage() {}

    public GearActionMessage(int where, int action) {
        this.where = where;
        this.action = action;
    }

    public int where() {
        return where;
    }

    public int action() {
        return action;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        where = buf.readInt();
        action = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(where);
        buf.writeInt(action);
    }

    public static boolean apply(EntityPlayerMP player, int where, int action) {
        if (player == null || !GearScreens.validWhere(where)) {
            return false;
        }
        ItemStack stack = GearScreens.stack(player, where);
        if (stack == null || !StellarGear.isGear(stack)) {
            return false;
        }
        if (!StellarGear.apply(stack, action)) {
            return false;
        }
        if (player.inventoryContainer != null) {
            player.inventoryContainer.detectAndSendChanges();
        }
        return true;
    }

    public static final class Handler implements IMessageHandler<GearActionMessage, IMessage> {

        @Override
        public IMessage onMessage(GearActionMessage message, MessageContext ctx) {
            try {
                if (message == null || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                apply(player, message.where(), message.action());
            } catch (Throwable ignored) {
                // A bad window action must never crash the server.
            }
            return null;
        }
    }
}
