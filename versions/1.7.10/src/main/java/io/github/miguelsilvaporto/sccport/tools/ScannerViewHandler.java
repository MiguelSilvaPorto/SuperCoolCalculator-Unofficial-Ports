/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client handler of ScannerViewMessage; opens/updates the scanner through the client proxy.
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;

/** Client side scanner snapshot handler. */
public final class ScannerViewHandler implements IMessageHandler<ScannerViewMessage, IMessage> {

    @Override
    public IMessage onMessage(ScannerViewMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            if (ToolsMod.proxy != null) {
                ToolsMod.proxy.handleScannerView(message);
            }
        } catch (RuntimeException ignored) {
            // A stale snapshot must not close the client.
        }
        return null;
    }
}
