/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client monitor sync handler; the actual client code is reached through the sided proxy.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;

public final class MonitorSyncHandler implements IMessageHandler<MonitorSyncMessage, IMessage> {

    @Override
    public IMessage onMessage(MonitorSyncMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            TerminalMod.proxy.handleMonitorSync(message);
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL, "Ignoring invalid monitor sync", e);
        }
        return null;
    }
}
