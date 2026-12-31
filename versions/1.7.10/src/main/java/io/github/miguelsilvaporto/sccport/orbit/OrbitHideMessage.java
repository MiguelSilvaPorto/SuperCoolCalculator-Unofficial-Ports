/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client request to hide or show the own orbit animation for other players.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class OrbitHideMessage implements IMessage {

    private boolean hide;

    public OrbitHideMessage() {}

    public OrbitHideMessage(boolean hide) {
        this.hide = hide;
    }

    public boolean hide() {
        return hide;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        hide = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(hide);
    }

    public static final class Handler implements IMessageHandler<OrbitHideMessage, IMessage> {

        @Override
        public IMessage onMessage(OrbitHideMessage message, MessageContext context) {
            try {
                if (context != null && context.getServerHandler() != null) {
                    EntityPlayerMP player = context.getServerHandler().playerEntity;
                    if (player != null) {
                        OrbitHide.set(player.getUniqueID(), message.hide());
                    }
                }
            } catch (Throwable ignored) {
                // A bad client packet must never crash the server.
            }
            return null;
        }
    }
}
