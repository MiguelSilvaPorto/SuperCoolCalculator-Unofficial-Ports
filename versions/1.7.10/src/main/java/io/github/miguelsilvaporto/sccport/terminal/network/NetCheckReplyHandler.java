package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Client side network check answer handoff through the sided proxy. */
public final class NetCheckReplyHandler implements IMessageHandler<NetCheckReplyMessage, IMessage> {

    @Override
    public IMessage onMessage(NetCheckReplyMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleNetCheck(message);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid network check answer", e);
        }
        return null;
    }
}
