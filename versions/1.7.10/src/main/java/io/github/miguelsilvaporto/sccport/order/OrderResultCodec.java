/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order result payload adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/OrderClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Compact codec for {@link OrderResultData}; small enough to ride in a single packet. */
public final class OrderResultCodec {

    private static final int MAGIC = 0x53435352;
    private static final int VERSION = 1;
    public static final int MAX_BYTES = 4096;
    private static final int MAX_TEXT_CHARS = 256;

    private OrderResultCodec() {}

    public static byte[] encode(OrderResultData data, OrderWire.Resolver resolver) {
        if (data == null) {
            throw new IllegalArgumentException("result");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeByte(
                data.getKind()
                    .ordinal());
            out.writeByte(
                data.getSound()
                    .ordinal());
            writeText(out, data.getTextKey());
            writeText(out, data.getReasonKey());
            out.writeBoolean(data.getTarget() != null);
            if (data.getTarget() != null) {
                OrderWire.writeKey(out, data.getTarget(), resolver);
            }
            out.writeInt(data.getAmount());
            OrderWire.writeVarInt(out, data.getSteps());
            OrderWire.writeVarLong(out, data.getCrafts());
            out.flush();
            byte[] result = bytes.toByteArray();
            if (result.length > MAX_BYTES) {
                throw new IllegalArgumentException("order result is too large");
            }
            return result;
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode order result", e);
        }
    }

    public static OrderResultData decode(byte[] encoded, OrderWire.Resolver resolver) {
        if (encoded == null || encoded.length > MAX_BYTES) {
            throw new IllegalArgumentException("result data is missing or too large");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(encoded));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("bad header");
            }
            int kindOrdinal = in.readUnsignedByte();
            int soundOrdinal = in.readUnsignedByte();
            if (kindOrdinal >= OrderResultData.Kind.values().length
                || soundOrdinal >= OrderResultData.Sound.values().length) {
                throw new IOException("bad enum");
            }
            String textKey = readText(in);
            String reasonKey = readText(in);
            ItemKey target = in.readBoolean() ? OrderWire.readKey(in, resolver) : null;
            int amount = in.readInt();
            int steps = OrderWire.readVarInt(in);
            long crafts = OrderWire.readVarLong(in);
            if (in.read() != -1) {
                throw new IOException("trailing bytes");
            }
            if (amount < 0 || amount > OrderLimits.MAX_AMOUNT || steps < 0 || crafts < 0L) {
                throw new IOException("numbers out of range");
            }
            return new OrderResultData(
                OrderResultData.Kind.values()[kindOrdinal],
                textKey,
                reasonKey,
                target,
                amount,
                steps,
                crafts,
                OrderResultData.Sound.values()[soundOrdinal]);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid order result", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid order result", e);
        }
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        if (text == null) {
            out.writeBoolean(false);
            return;
        }
        if (text.length() > MAX_TEXT_CHARS) {
            throw new IOException("text is too long");
        }
        out.writeBoolean(true);
        out.writeUTF(text);
    }

    private static String readText(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        String text = in.readUTF();
        if (text.length() > MAX_TEXT_CHARS) {
            throw new IOException("text is too long");
        }
        return text;
    }
}
