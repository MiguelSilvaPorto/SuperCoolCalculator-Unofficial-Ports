/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server Logic Calculator editor request (save, ping, close), chunked and validated.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/LogicEditPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** One client-to-server edit payload chunk. */
public final class LogicEditPayload implements IMessage {

    public static final int SAVE = 0;
    public static final int PING = 1;
    public static final int CLOSE = 2;
    public static final int ROUTE_RECIPES = 3;
    public static final int MAX_CHUNK = LogicPayload.MAX_CHUNK;
    public static final int MAX_PARTS = 64;

    private int x;
    private int y;
    private int z;
    private int mode;
    private int id;
    private int part;
    private int parts;
    private String data = "";
    private boolean valid = true;

    public LogicEditPayload() {}

    private LogicEditPayload(int x, int y, int z, int mode, int id, int part, int parts, String data) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.mode = mode;
        this.id = id;
        this.part = part;
        this.parts = parts;
        this.data = data == null ? "" : data;
    }

    public static List<LogicEditPayload> createChunks(int x, int y, int z, int mode, String text, int id) {
        String safe = text == null ? "" : text;
        if (safe.length() > LogicPlan.MAX_TEXT) {
            safe = safe.substring(0, LogicPlan.MAX_TEXT);
        }
        byte[] body = LogicPayload.serializeBody(safe, "");
        String encoded = Base64.getEncoder()
            .encodeToString(body);
        int parts = Math.max(1, (encoded.length() + MAX_CHUNK - 1) / MAX_CHUNK);
        if (parts > MAX_PARTS) {
            int maxChars = MAX_CHUNK * MAX_PARTS;
            encoded = encoded.substring(0, Math.min(encoded.length(), maxChars));
            parts = Math.max(1, (encoded.length() + MAX_CHUNK - 1) / MAX_CHUNK);
        }
        List<LogicEditPayload> chunks = new ArrayList<LogicEditPayload>(parts);
        for (int i = 0; i < parts; i++) {
            int start = i * MAX_CHUNK;
            int end = Math.min(encoded.length(), start + MAX_CHUNK);
            chunks.add(new LogicEditPayload(x, y, z, mode, id, i, parts, encoded.substring(start, end)));
        }
        return chunks;
    }

    public static byte[] serializeText(String text) {
        return LogicPayload.serializeBody(text == null ? "" : text, "");
    }

    public static String decodeTextOnly(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return null;
        }
        ByteBuf buf = null;
        try {
            byte[] body = Base64.getDecoder()
                .decode(encoded);
            if (body.length > 400000) {
                return null;
            }
            buf = Unpooled.wrappedBuffer(body);
            String text = LogicPayload.readString(buf, 400001);
            if (text == null || text.length() > LogicPlan.MAX_TEXT) {
                return null;
            }
            if (buf.readableBytes() > 0) {
                // serializeText used the two-string body helper with an empty extra field.
                String extra = LogicPayload.readString(buf, 0);
                if (extra == null || !extra.isEmpty()) {
                    return null;
                }
            }
            if (buf.readableBytes() != 0) {
                return null;
            }
            return text;
        } catch (RuntimeException error) {
            return null;
        } finally {
            if (buf != null) {
                buf.release();
            }
        }
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public int mode() {
        return mode;
    }

    public int id() {
        return id;
    }

    public int part() {
        return part;
    }

    public int parts() {
        return parts;
    }

    public String data() {
        return data == null ? "" : data;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        valid = false;
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            mode = buf.readUnsignedByte();
            id = buf.readInt();
            part = buf.readUnsignedByte();
            parts = buf.readUnsignedByte();
            data = LogicPayload.readString(buf, MAX_CHUNK);
            if (buf.readableBytes() != 0) {
                return;
            }
            if (mode < SAVE || mode > ROUTE_RECIPES || parts < 1 || parts > MAX_PARTS || part < 0 || part >= parts) {
                return;
            }
            valid = true;
        } catch (RuntimeException error) {
            valid = false;
            data = "";
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(mode & 0xFF);
        buf.writeInt(id);
        buf.writeByte(part & 0xFF);
        buf.writeByte(parts & 0xFF);
        LogicPayload.writeString(buf, data == null ? "" : data);
    }
}
