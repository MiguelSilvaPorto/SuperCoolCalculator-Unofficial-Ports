/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of ScannerRefreshMessage.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;

/** Re-scans a block for an open scanner window. */
public final class ScannerRefreshHandler implements IMessageHandler<ScannerRefreshMessage, IMessage> {

    @Override
    public IMessage onMessage(ScannerRefreshMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayer player = ctx.getServerHandler().playerEntity;
            if (player instanceof EntityPlayerMP) {
                ScannerServer.refresh(
                    (EntityPlayerMP) player,
                    message.x(),
                    message.y(),
                    message.z(),
                    message.side(),
                    message.face());
            }
        } catch (RuntimeException ignored) {
            // A bad scanner request never disconnects the player.
        }
        return null;
    }

    public static boolean handle(EntityPlayerMP player, int x, int y, int z, int side, int face) {
        if (player == null || !ScannerRefreshMessage.validSide(side) || !ScannerRefreshMessage.validSide(face)) {
            return false;
        }
        return ScannerServer.refresh(player, x, y, z, side, face);
    }
}
