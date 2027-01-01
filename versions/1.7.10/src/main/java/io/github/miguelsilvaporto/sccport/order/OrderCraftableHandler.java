package io.github.miguelsilvaporto.sccport.order;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Client side craftable set chunk handoff through the sided proxy. */
public final class OrderCraftableHandler implements IMessageHandler<OrderCraftableMessage, IMessage> {

    @Override
    public IMessage onMessage(OrderCraftableMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        try {
            SccPort.proxy.handleOrderCraftable(message);
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Ignoring craftable set chunk",
                e);
        }
        return null;
    }
}
