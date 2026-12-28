/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of PocketActionMessage.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;

/** Validates and runs pocket actions on the server. */
public final class PocketActionHandler implements IMessageHandler<PocketActionMessage, IMessage> {

    @Override
    public IMessage onMessage(PocketActionMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayer player = ctx.getServerHandler().playerEntity;
            if (player != null) {
                StellarPocket.handle(player, message.action(), message.slot());
            }
        } catch (RuntimeException ignored) {
            // A broken pocket action must never disconnect the player.
        }
        return null;
    }

    /** Testable entry point that does not need a MessageContext. */
    public static boolean handle(EntityPlayer player, int action, int slot) {
        if (!(player instanceof EntityPlayerMP) || !PocketActionMessage.isValidAction(action) || slot < -1) {
            return false;
        }
        StellarPocket.handle(player, action, slot);
        return true;
    }
}
