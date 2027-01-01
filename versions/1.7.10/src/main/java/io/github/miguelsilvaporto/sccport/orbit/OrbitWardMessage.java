/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Absorption ward of the Healer and Shield satellites for the owner's HUD.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class OrbitWardMessage implements IMessage {

    private int entityId;
    private float amount;
    private float cap;

    public OrbitWardMessage() {}

    public OrbitWardMessage(int entityId, float amount, float cap) {
        this.entityId = entityId;
        this.amount = amount;
        this.cap = cap;
    }

    public int entityId() {
        return entityId;
    }

    public float amount() {
        return amount;
    }

    public float cap() {
        return cap;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entityId = buf.readInt();
        amount = buf.readFloat();
        cap = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeFloat(amount);
        buf.writeFloat(cap);
    }

    public static final class Handler implements IMessageHandler<OrbitWardMessage, IMessage> {

        @Override
        public IMessage onMessage(OrbitWardMessage message, MessageContext context) {
            if (OrbitMod.proxy != null) {
                OrbitMod.proxy.handleWard(message);
            }
            return null;
        }
    }
}
