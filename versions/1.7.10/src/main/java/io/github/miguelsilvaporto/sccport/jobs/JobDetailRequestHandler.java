/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet thread handler of job list requests; work runs on the server thread.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.order.OrderServer;

/** Enqueues a validated job request for the server tick. */
public final class JobDetailRequestHandler implements IMessageHandler<JobDetailRequestMessage, IMessage> {

    @Override
    public IMessage onMessage(JobDetailRequestMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null) {
                OrderServer.enqueueJobRequest(player, message);
            }
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid job request", e);
        }
        return null;
    }
}
