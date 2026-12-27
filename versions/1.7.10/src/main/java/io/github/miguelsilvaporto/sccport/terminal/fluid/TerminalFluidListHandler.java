package io.github.miguelsilvaporto.sccport.terminal.fluid;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Client side fluid list handler. All client classes are reached through the sided proxy. */
public final class TerminalFluidListHandler implements IMessageHandler<TerminalFluidListMessage, IMessage> {

    @Override
    public IMessage onMessage(TerminalFluidListMessage message, MessageContext ctx) {
        if (message == null || !message.isValid()) {
            return null;
        }
        if (ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleTerminalFluidList(message);
        } catch (RuntimeException e) {
            SccPort.LOG.error("Failed to handle terminal fluid list message", e);
        }
        return null;
    }
}
