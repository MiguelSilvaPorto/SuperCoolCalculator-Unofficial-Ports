/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side handoff of finished-job toasts.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

public final class JobToastHandler implements IMessageHandler<JobToastMessage, IMessage> {

    @Override
    public IMessage onMessage(JobToastMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleJobToast(message);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid job toast", e);
        }
        return null;
    }
}
