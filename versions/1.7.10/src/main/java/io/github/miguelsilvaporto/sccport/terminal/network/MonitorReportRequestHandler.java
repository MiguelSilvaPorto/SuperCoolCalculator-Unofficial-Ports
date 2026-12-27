/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of the Calculator Monitor "Network report" button.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.MonitorActions;

public final class MonitorReportRequestHandler
    implements IMessageHandler<MonitorReportRequestMessage, IMessage> {

    @Override
    public IMessage onMessage(MonitorReportRequestMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null || player.worldObj.isRemote) {
                return null;
            }
            MonitorActions.reportCalculator(
                player.worldObj,
                player,
                message.getX(),
                message.getY(),
                message.getZ(),
                message.getSide());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid monitor report request", e);
        }
        return null;
    }
}
