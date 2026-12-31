/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The server's list of players who hid their orbit animation.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class OrbitHiddenMessage implements IMessage {

    private boolean full;
    private boolean hidden;
    private List<UUID> ids = Collections.emptyList();

    public OrbitHiddenMessage() {}

    public OrbitHiddenMessage(boolean full, boolean hidden, List<UUID> ids) {
        this.full = full;
        this.hidden = hidden;
        this.ids = ids == null ? Collections.<UUID>emptyList() : new ArrayList<UUID>(ids);
    }

    public boolean full() {
        return full;
    }

    public boolean hidden() {
        return hidden;
    }

    public List<UUID> ids() {
        return Collections.unmodifiableList(ids);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        full = buf.readBoolean();
        hidden = buf.readBoolean();
        int count = Math.max(0, Math.min(4096, buf.readInt()));
        List<UUID> read = new ArrayList<UUID>(count);
        for (int i = 0; i < count; i++) {
            read.add(new UUID(buf.readLong(), buf.readLong()));
        }
        ids = read;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(full);
        buf.writeBoolean(hidden);
        int count = Math.min(4096, ids.size());
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            UUID id = ids.get(i);
            buf.writeLong(id.getMostSignificantBits());
            buf.writeLong(id.getLeastSignificantBits());
        }
    }

    public static final class Handler implements IMessageHandler<OrbitHiddenMessage, IMessage> {

        @Override
        public IMessage onMessage(OrbitHiddenMessage message, MessageContext context) {
            if (OrbitMod.proxy != null) {
                OrbitMod.proxy.handleHidden(message);
            }
            return null;
        }
    }
}
