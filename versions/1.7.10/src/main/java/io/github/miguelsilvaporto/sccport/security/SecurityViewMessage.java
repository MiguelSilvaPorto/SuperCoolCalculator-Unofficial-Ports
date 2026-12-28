/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-to-client Security Terminal snapshot adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/SecurityViewPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Snapshot of the Security Terminal window (owner, enabled flag and trusted players). */
public final class SecurityViewMessage implements IMessage {

    public static final int MAX_BYTES = 65536;

    private SecurityView view;
    private boolean valid = true;

    public SecurityViewMessage() {}

    public SecurityViewMessage(SecurityView view) {
        this.view = view;
    }

    public SecurityView view() {
        return view;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            int x = buf.readInt();
            int y = buf.readInt();
            int z = buf.readInt();
            int side = buf.readByte();
            boolean enabled = buf.readBoolean();
            String owner = ByteBufUtils.readUTF8String(buf);
            int count = buf.readInt();
            if (owner == null || owner.length() > SecurityView.MAX_NAME
                || count < 0
                || count > SecurityView.MAX_ENTRIES
                || side < -1
                || side > 5) {
                valid = false;
                return;
            }
            List<SccSecurity.Trusted> entries = new ArrayList<SccSecurity.Trusted>(count);
            for (int i = 0; i < count; i++) {
                UUID id = new UUID(buf.readLong(), buf.readLong());
                String name = ByteBufUtils.readUTF8String(buf);
                int bits = buf.readInt() & SccSecurity.Right.ALL;
                if (name == null || name.length() > SecurityView.MAX_NAME) {
                    valid = false;
                    return;
                }
                entries.add(new SccSecurity.Trusted(id, name, bits));
            }
            if (buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            view = new SecurityView(x, y, z, side, enabled, owner, entries);
        } catch (RuntimeException exception) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        SecurityView data = view;
        if (data == null) {
            data = new SecurityView(0, 0, 0, -1, false, "", null);
        }
        buf.writeInt(data.x());
        buf.writeInt(data.y());
        buf.writeInt(data.z());
        buf.writeByte(data.side());
        buf.writeBoolean(data.enabled());
        ByteBufUtils.writeUTF8String(buf, SecurityView.clip(data.owner(), SecurityView.MAX_NAME));
        List<SccSecurity.Trusted> entries = data.entries();
        int count = Math.min(SecurityView.MAX_ENTRIES, entries.size());
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            SccSecurity.Trusted entry = entries.get(i);
            buf.writeLong(
                entry.id()
                    .getMostSignificantBits());
            buf.writeLong(
                entry.id()
                    .getLeastSignificantBits());
            ByteBufUtils.writeUTF8String(buf, SecurityView.clip(entry.name(), SecurityView.MAX_NAME));
            buf.writeInt(entry.bits() & SccSecurity.Right.ALL);
        }
    }

    public static final class Handler implements IMessageHandler<SecurityViewMessage, IMessage> {

        @Override
        public IMessage onMessage(SecurityViewMessage message, MessageContext ctx) {
            if (message == null || !message.valid || message.view == null || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            SccPort.proxy.handleSecurityView(message.view);
            return null;
        }
    }
}
