/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side handoff of job list answers through the sided proxy.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

public final class JobDetailResponseHandler implements IMessageHandler<JobDetailResponseMessage, IMessage> {

    @Override
    public IMessage onMessage(JobDetailResponseMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleJobDetail(message);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid job list answer", e);
        }
        return null;
    }
}
