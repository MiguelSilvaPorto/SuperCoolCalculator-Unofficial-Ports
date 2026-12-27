package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Client side handler of the terminal window size sent by the server. */
public final class TerminalLayoutSyncHandler implements IMessageHandler<TerminalLayoutSyncMessage, IMessage> {

    @Override
    public IMessage onMessage(TerminalLayoutSyncMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        if (SccPort.proxy != null) {
            SccPort.proxy.handleTerminalLayout(message);
        }
        return null;
    }
}
