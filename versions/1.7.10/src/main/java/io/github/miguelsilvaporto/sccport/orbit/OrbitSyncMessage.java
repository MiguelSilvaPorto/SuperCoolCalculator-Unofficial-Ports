/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet of a player's packed orbit ring,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitSyncPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class OrbitSyncMessage implements IMessage {

    private int entityId;
    private int packed;

    public OrbitSyncMessage() {}

    public OrbitSyncMessage(int entityId, int packed) {
        this.entityId = entityId;
        this.packed = packed;
    }

    public int entityId() {
        return entityId;
    }

    public int packed() {
        return packed;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entityId = buf.readInt();
        packed = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeInt(packed);
    }

    public static final class Handler implements IMessageHandler<OrbitSyncMessage, IMessage> {

        @Override
        public IMessage onMessage(OrbitSyncMessage message, MessageContext context) {
            if (OrbitMod.proxy != null) {
                OrbitMod.proxy.handleSync(message);
            }
            return null;
        }
    }
}
