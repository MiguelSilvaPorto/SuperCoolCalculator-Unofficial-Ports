package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;

/** Client side grid snapshot handler; the client screen is reached through the sided proxy. */
public final class CraftingGridSyncHandler implements IMessageHandler<CraftingGridSyncMessage, IMessage> {

    @Override
    public IMessage onMessage(CraftingGridSyncMessage message, MessageContext ctx) {
        if (message == null || !message.isValid()) {
            return null;
        }
        if (ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            TerminalMod.proxy.handleCraftingGridSync(message);
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL, "Ignoring an invalid crafting grid sync", e);
        }
        return null;
    }
}
