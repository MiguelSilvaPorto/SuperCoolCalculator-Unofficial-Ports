/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side handler of {@link SccReportMessage}; all client work goes through the sided proxy.
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Handles the report trigger on the client through {@link SccPort#proxy}. */
public final class SccReportHandler implements IMessageHandler<SccReportMessage, IMessage> {

    @Override
    public IMessage onMessage(SccReportMessage message, MessageContext ctx) {
        if (ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleDiagnosticsReport();
        } catch (Throwable ignored) {
            // the client file is a convenience; never break the client
        }
        return null;
    }
}
