package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.order.client.ReservedClient;

/** Keeps the reserved amounts for the tooltips of the open terminal. */
public final class ReservedHandler implements IMessageHandler<ReservedMessage, IMessage> {

    @Override
    public IMessage onMessage(ReservedMessage message, MessageContext ctx) {
        if (message != null && ctx != null && ctx.side == Side.CLIENT) {
            ReservedClient.accept(message.getX(), message.getY(), message.getZ(), message.getAmounts());
        }
        return null;
    }
}
