/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client key request to switch the carried Orbit Formation on or off,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitTogglePayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class OrbitToggleMessage implements IMessage {

    public OrbitToggleMessage() {}

    @Override
    public void fromBytes(ByteBuf buf) {}

    @Override
    public void toBytes(ByteBuf buf) {}

    public static final class Handler implements IMessageHandler<OrbitToggleMessage, IMessage> {

        @Override
        public IMessage onMessage(OrbitToggleMessage message, MessageContext context) {
            try {
                if (context != null && context.getServerHandler() != null) {
                    EntityPlayerMP player = context.getServerHandler().playerEntity;
                    if (player != null) {
                        OrbitTicker.toggleCarried(player);
                    }
                }
            } catch (Throwable ignored) {
                // A key press must never crash the server.
            }
            return null;
        }
    }
}
