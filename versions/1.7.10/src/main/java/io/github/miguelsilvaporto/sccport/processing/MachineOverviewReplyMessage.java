/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server answer with the Processing Calculator machines of one network.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Bounded machine overview list sent from the server to the open overview window. */
public final class MachineOverviewReplyMessage implements IMessage {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_BYTES = 30000;
    private static final int MAX_ENTRIES = 100;

    private int x;
    private int y;
    private int z;
    private boolean online;
    private boolean truncated;
    private List<MachineOverviewClient.Entry> entries = Collections.emptyList();
    private boolean valid = true;

    public MachineOverviewReplyMessage() {}

    public MachineOverviewReplyMessage(int x, int y, int z, boolean online, boolean truncated,
        List<MachineOverviewClient.Entry> entries) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.online = online;
        this.truncated = truncated;
        this.entries = entries == null ? Collections.<MachineOverviewClient.Entry>emptyList()
            : new ArrayList<MachineOverviewClient.Entry>(entries);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            online = buf.readBoolean();
            truncated = buf.readBoolean();
            int count = buf.readUnsignedShort();
            if (count > MAX_ENTRIES) {
                valid = false;
                return;
            }
            List<MachineOverviewClient.Entry> list = new ArrayList<MachineOverviewClient.Entry>();
            for (int i = 0; i < count; i++) {
                int px = buf.readInt();
                int py = buf.readInt();
                int pz = buf.readInt();
                int mx = buf.readInt();
                int my = buf.readInt();
                int mz = buf.readInt();
                int state = buf.readUnsignedByte();
                String type = readText(buf, 96);
                String name = readText(buf, 96);
                String status = readText(buf, 48);
                if (state < 0 || state > 3) {
                    valid = false;
                    return;
                }
                list.add(new MachineOverviewClient.Entry(px, py, pz, mx, my, mz, state, type, name, status));
            }
            if (buf.readableBytes() > 0) {
                buf.skipBytes(buf.readableBytes());
            }
            entries = list;
        } catch (RuntimeException error) {
            valid = false;
            entries = Collections.emptyList();
        }
    }

    private static String readText(ByteBuf buf, int max) {
        int length = buf.readUnsignedShort();
        if (length > max) {
            throw new IllegalArgumentException("text too long");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, UTF8);
    }

    private static void writeText(ByteBuf buf, String text, int max) {
        byte[] bytes = text == null ? new byte[0] : text.getBytes(UTF8);
        int length = Math.min(bytes.length, max);
        buf.writeShort(length);
        buf.writeBytes(bytes, 0, length);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeBoolean(online);
        buf.writeBoolean(truncated);
        List<MachineOverviewClient.Entry> list = entries == null ? Collections.<MachineOverviewClient.Entry>emptyList()
            : entries;
        int count = Math.min(MAX_ENTRIES, list.size());
        buf.writeShort(count);
        for (int i = 0; i < count; i++) {
            MachineOverviewClient.Entry entry = list.get(i);
            buf.writeInt(entry.px);
            buf.writeInt(entry.py);
            buf.writeInt(entry.pz);
            buf.writeInt(entry.mx);
            buf.writeInt(entry.my);
            buf.writeInt(entry.mz);
            buf.writeByte(entry.state);
            writeText(buf, entry.machineType, 96);
            writeText(buf, entry.machineName, 96);
            writeText(buf, entry.statusKey, 48);
        }
    }

    public boolean isValid() {
        return valid;
    }

    public static final class Handler implements IMessageHandler<MachineOverviewReplyMessage, IMessage> {

        @Override
        public IMessage onMessage(MachineOverviewReplyMessage message, MessageContext ctx) {
            if (message == null || !message.valid) {
                return null;
            }
            MachineOverviewClient.receive(
                message.x,
                message.y,
                message.z,
                message.online,
                message.truncated,
                message.entries);
            return null;
        }
    }
}
