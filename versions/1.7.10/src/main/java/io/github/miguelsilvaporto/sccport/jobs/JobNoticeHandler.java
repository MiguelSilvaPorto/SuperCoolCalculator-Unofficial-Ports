/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side handoff of job chat notices.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

public final class JobNoticeHandler implements IMessageHandler<JobNoticeMessage, IMessage> {

    @Override
    public IMessage onMessage(JobNoticeMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleJobNotice(message);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid job notice", e);
        }
        return null;
    }
}
