package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Client side reading-progress handler. */
public final class TerminalReadingHandler implements IMessageHandler<TerminalReadingMessage, IMessage> {

    @Override
    public IMessage onMessage(TerminalReadingMessage message, MessageContext ctx) {
        if (message == null || !message.isValid()) {
            return null;
        }
        if (ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleTerminalReading(message);
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.fault(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                "Failed to handle terminal reading message",
                e);
        }
        return null;
    }
}
