package io.github.miguelsilvaporto.sccport.tag;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Cuts a long tag message into parts and puts it together again. The game closes the connection of a player who sends
 * more than 32 KB in one packet.
 */
public final class TagParts {

    public static final int PART_BYTES = 24000;
    public static final int MAX_PARTS = 48;
    public static final int MAX_BYTES = PART_BYTES * MAX_PARTS;

    /** A piece of a message; the two directions need a class each. */
    public abstract static class Part implements IMessage {

        private int index;
        private int count;
        private byte[] data = new byte[0];

        @Override
        public final void toBytes(ByteBuf buf) {
            buf.writeByte(index);
            buf.writeByte(count);
            buf.writeBytes(data);
        }

        @Override
        public final void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 2 || buf.readableBytes() > PART_BYTES + 2) {
                buf.skipBytes(buf.readableBytes());
                return;
            }
            index = buf.readUnsignedByte();
            count = buf.readUnsignedByte();
            data = new byte[buf.readableBytes()];
            buf.readBytes(data);
        }
    }

    public static final class ToServer extends Part {
    }

    public static final class ToClient extends Part {
    }

    private byte[][] parts;
    private int next;

    /** The whole message in parts, or an empty list when it is too long. */
    public static List<Part> cut(IMessage message, boolean toServer) {
        ByteBuf whole = Unpooled.buffer();
        message.toBytes(whole);
        List<Part> out = new ArrayList<Part>();
        int count = (whole.readableBytes() + PART_BYTES - 1) / PART_BYTES;
        if (count > MAX_PARTS) {
            return out;
        }
        for (int i = 0; i < count; i++) {
            Part part = toServer ? new ToServer() : new ToClient();
            part.index = i;
            part.count = count;
            part.data = new byte[Math.min(PART_BYTES, whole.readableBytes())];
            whole.readBytes(part.data);
            out.add(part);
        }
        return out;
    }

    /** Takes the next part; gives the whole message with the last one, else null. Anything out of order is dropped. */
    public ByteBuf take(Part part) {
        if (part.index == 0 && part.count > 0 && part.count <= MAX_PARTS) {
            parts = new byte[part.count][];
            next = 0;
        }
        if (parts == null || part.index != next || part.count != parts.length) {
            parts = null;
            return null;
        }
        parts[next++] = part.data;
        if (next < parts.length) {
            return null;
        }
        ByteBuf whole = Unpooled.wrappedBuffer(parts);
        parts = null;
        return whole;
    }
}
