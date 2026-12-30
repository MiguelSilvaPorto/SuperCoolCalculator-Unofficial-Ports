/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client Logic Calculator editor payload (plan, live values, saved result, action bar),
 * chunked and validated so large plans stay below the 1.7.10 custom payload limit. Adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/LogicPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** One server-to-client payload chunk (full message reassembled by the client handler). */
public final class LogicPayload implements IMessage {

    public static final int OPEN = 0;
    public static final int LIVE = 1;
    public static final int SAVED = 2;
    public static final int BAR = 3;
    public static final int ROUTE_RECIPES = 4;
    public static final int MAX_CHUNK = 8000;
    public static final int MAX_PARTS = 128;
    public static final int MAX_TEXT = LogicPlan.MAX_TEXT;
    public static final int MAX_EXTRA = 140000;
    public static final int MAX_BODY = 900000;
    private static final java.util.concurrent.atomic.AtomicInteger NEXT_ID = new java.util.concurrent.atomic.AtomicInteger();

    private int x;
    private int y;
    private int z;
    private int mode;
    private int id;
    private int part;
    private int parts;
    private String data = "";
    private boolean valid = true;

    public LogicPayload() {}

    private LogicPayload(int x, int y, int z, int mode, int id, int part, int parts, String data) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.mode = mode;
        this.id = id;
        this.part = part;
        this.parts = parts;
        this.data = data == null ? "" : data;
    }

    public static int nextId() {
        int id = NEXT_ID.incrementAndGet();
        if (id == 0) {
            id = NEXT_ID.incrementAndGet();
        }
        return id;
    }

    /** Splits a payload into chunks safe for 1.7.10 custom payloads. */
    public static List<LogicPayload> createChunks(int x, int y, int z, int mode, String text, String extra, int id) {
        String safeText = limit(text == null ? "" : text, MAX_TEXT);
        String safeExtra = limit(extra == null ? "" : extra, MAX_EXTRA);
        byte[] body = serializeBody(safeText, safeExtra);
        String encoded = Base64.getEncoder()
            .encodeToString(body);
        int parts = Math.max(1, (encoded.length() + MAX_CHUNK - 1) / MAX_CHUNK);
        if (parts > MAX_PARTS) {
            safeExtra = limit(safeExtra, 20000);
            body = serializeBody(safeText, safeExtra);
            encoded = Base64.getEncoder()
                .encodeToString(body);
            parts = Math.max(1, (encoded.length() + MAX_CHUNK - 1) / MAX_CHUNK);
            if (parts > MAX_PARTS) {
                int maxChars = MAX_CHUNK * MAX_PARTS;
                encoded = encoded.substring(0, Math.min(encoded.length(), maxChars));
                parts = Math.max(1, (encoded.length() + MAX_CHUNK - 1) / MAX_CHUNK);
            }
        }
        List<LogicPayload> chunks = new ArrayList<LogicPayload>(parts);
        for (int i = 0; i < parts; i++) {
            int start = i * MAX_CHUNK;
            int end = Math.min(encoded.length(), start + MAX_CHUNK);
            chunks.add(new LogicPayload(x, y, z, mode, id, i, parts, encoded.substring(start, end)));
        }
        return chunks;
    }

    public static byte[] serializeBody(String text, String extra) {
        ByteBuf buf = Unpooled.buffer();
        try {
            writeString(buf, text == null ? "" : text);
            writeString(buf, extra == null ? "" : extra);
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return bytes;
        } finally {
            buf.release();
        }
    }

    /** Decodes a reassembled base64 body into {text, extra}, or null when malformed. */
    public static String[] decodeBody(String encoded) {
        if (encoded == null || encoded.isEmpty() || encoded.length() > 1200000) {
            return null;
        }
        try {
            byte[] body = Base64.getDecoder()
                .decode(encoded);
            if (body.length > MAX_BODY) {
                return null;
            }
            ByteBuf buf = Unpooled.wrappedBuffer(body);
            try {
                String text = readString(buf, MAX_TEXT + 1);
                String extra = readString(buf, MAX_EXTRA + 1);
                if (text == null || extra == null
                    || text.length() > MAX_TEXT
                    || extra.length() > MAX_EXTRA
                    || buf.readableBytes() != 0) {
                    return null;
                }
                return new String[] { text, extra };
            } finally {
                buf.release();
            }
        } catch (RuntimeException error) {
            return null;
        }
    }

    public static String decodeBodyTextOnly(String encoded) {
        if (encoded == null || encoded.isEmpty() || encoded.length() > 520000) {
            return null;
        }
        try {
            byte[] body = Base64.getDecoder()
                .decode(encoded);
            if (body.length > 400000) {
                return null;
            }
            ByteBuf buf = Unpooled.wrappedBuffer(body);
            try {
                String text = readString(buf, 400001);
                if (text == null || text.length() > MAX_TEXT) {
                    return null;
                }
                if (buf.readableBytes() > 0) {
                    String extra = readString(buf, 0);
                    if (extra == null || !extra.isEmpty()) {
                        return null;
                    }
                }
                if (buf.readableBytes() != 0) {
                    return null;
                }
                return text;
            } finally {
                buf.release();
            }
        } catch (RuntimeException error) {
            return null;
        }
    }

    public static void writeString(ByteBuf buf, String value) {
        byte[] bytes = value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    public static String readString(ByteBuf buf, int maxBytes) {
        if (buf == null || buf.readableBytes() < 4) {
            throw new IllegalArgumentException("short string");
        }
        int length = buf.readInt();
        if (length < 0 || length > maxBytes || buf.readableBytes() < length) {
            throw new IllegalArgumentException("bad string length");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String limit(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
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
            data = readString(buf, MAX_CHUNK);
            if (buf.readableBytes() != 0) {
                return;
            }
            if (mode < OPEN || mode > ROUTE_RECIPES || parts < 1 || parts > MAX_PARTS || part < 0 || part >= parts) {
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
        writeString(buf, data == null ? "" : data);
    }
}
