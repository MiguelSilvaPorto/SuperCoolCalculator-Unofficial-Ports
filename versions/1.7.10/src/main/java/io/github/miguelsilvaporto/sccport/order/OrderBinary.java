package io.github.miguelsilvaporto.sccport.order;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Compact, validated binary helpers shared by the tree, recipe page and ingredient codecs. */
final class OrderBinary {

    private OrderBinary() {}

    static void writeString(DataOutputStream out, String value, int maxChars) throws IOException {
        if (value == null) {
            out.writeBoolean(false);
            return;
        }
        if (value.length() > maxChars) {
            throw new IOException("string is too long");
        }
        out.writeBoolean(true);
        out.writeUTF(value);
    }

    static String readString(DataInputStream in, int maxChars) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        String value = in.readUTF();
        if (value.length() > maxChars) {
            throw new IOException("string is too long");
        }
        return value;
    }

    /** Writes a hash id as 32 raw bytes when it is 64 hex digits, otherwise as bounded text. */
    static void writeId(DataOutputStream out, String id) throws IOException {
        if (id == null) {
            out.writeByte(0);
            return;
        }
        if (id.length() > OrderLimits.MAX_ID_CHARS) {
            throw new IOException("id is too long");
        }
        if (id.length() == 64) {
            byte[] raw = parseHex64(id);
            if (raw != null) {
                out.writeByte(2);
                out.write(raw);
                return;
            }
        }
        out.writeByte(1);
        out.writeUTF(id);
    }

    static String readId(DataInputStream in) throws IOException {
        int kind = in.readUnsignedByte();
        if (kind == 0) {
            return null;
        }
        if (kind == 2) {
            byte[] raw = new byte[32];
            in.readFully(raw);
            return hex(raw);
        }
        if (kind == 1) {
            String id = in.readUTF();
            if (id.length() > OrderLimits.MAX_ID_CHARS) {
                throw new IOException("id is too long");
            }
            return id;
        }
        throw new IOException("bad id marker");
    }

    private static byte[] parseHex64(String text) {
        byte[] result = new byte[32];
        for (int i = 0; i < 32; i++) {
            int high = Character.digit(text.charAt(i * 2), 16);
            int low = Character.digit(text.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            result[i] = (byte) ((high << 4) | low);
        }
        return result;
    }

    static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16));
            builder.append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString();
    }

    static int readCount(DataInputStream in, int min, int max) throws IOException {
        int value = OrderWire.readVarInt(in);
        if (value < min || value > max) {
            throw new IOException("count out of range: " + value);
        }
        return value;
    }

    static long readLong(DataInputStream in, long min, long max) throws IOException {
        long value = OrderWire.readVarLong(in);
        if (value < min || value > max) {
            throw new IOException("number out of range: " + value);
        }
        return value;
    }
}
