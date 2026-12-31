/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server setting orbitVisualsEnabled sent to players.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class OrbitConfigMessage implements IMessage {

    private boolean visuals;

    public OrbitConfigMessage() {}

    public OrbitConfigMessage(boolean visuals) {
        this.visuals = visuals;
    }

    public boolean visuals() {
        return visuals;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        visuals = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(visuals);
    }

    public static final class Handler implements IMessageHandler<OrbitConfigMessage, IMessage> {

        @Override
        public IMessage onMessage(OrbitConfigMessage message, MessageContext context) {
            if (OrbitMod.proxy != null) {
                OrbitMod.proxy.handleConfig(message);
            }
            return null;
        }
    }
}
