package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client report of a left click into thin air while holding the blade; the server validates it. */
public final class GearSwingMessage implements IMessage {

    public GearSwingMessage() {}

    @Override
    public void fromBytes(ByteBuf buf) {}

    @Override
    public void toBytes(ByteBuf buf) {}

    public static boolean handle(EntityPlayerMP player) {
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || !(stack.getItem() instanceof StellarBladeItem)) {
            return false;
        }
        return BladeAbilities.sickle(player, stack, null);
    }

    public static final class Handler implements IMessageHandler<GearSwingMessage, IMessage> {

        @Override
        public IMessage onMessage(GearSwingMessage message, MessageContext ctx) {
            try {
                if (ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                handle(ctx.getServerHandler().playerEntity);
            } catch (Throwable ignored) {
                // Never disconnect the player for a swing packet.
            }
            return null;
        }
    }
}
