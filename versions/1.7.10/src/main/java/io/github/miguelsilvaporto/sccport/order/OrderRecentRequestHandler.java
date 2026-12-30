package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Server handler of recent order requests; validation and storage runs on the server thread. */
public final class OrderRecentRequestHandler implements IMessageHandler<OrderRecentRequestMessage, IMessage> {

    @Override
    public IMessage onMessage(final OrderRecentRequestMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            OrderServer.enqueueRecentRequest(player, message);
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER, "Ignoring invalid recent orders request", e);
        }
        return null;
    }
}
