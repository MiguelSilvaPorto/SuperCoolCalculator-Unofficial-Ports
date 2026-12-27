package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Binary, GZIP-compressed codec for {@link OrderIngredientData}, bounded to the packet cap. */
public final class OrderIngredientCodec {

    private static final int MAGIC = 0x53434947; // "SCIG"
    private static final int VERSION = 1;
    private static final int MAX_DECOMPRESSED = 1024 * 1024;

    private OrderIngredientCodec() {}

    public static byte[] encode(OrderIngredientData data, OrderWire.Resolver resolver) {
        if (data == null || resolver == null) {
            throw new IllegalArgumentException("ingredient options");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(data.getNonce());
            if (data.getItem() == null) {
                throw new IOException("item is missing");
            }
            OrderWire.writeKey(out, data.getItem(), resolver);
            OrderBinary.writeString(out, data.getIngredientKey(), OrderLimits.MAX_ID_CHARS);
            out.writeByte(
                data.getKind()
                    .ordinal());
            OrderBinary.writeString(out, data.getReasonKey(), 128);
            OrderWire.writeVarInt(out, data.getTotalAccepted());
            OrderWire.writeVarInt(out, data.getOmitted());
            List<OrderIngredientData.Option> options = data.getOptions();
            if (options.size() > OrderLimits.MAX_INGREDIENT_OPTIONS) {
                throw new IOException("too many options");
            }
            OrderWire.writeVarInt(out, options.size());
            for (OrderIngredientData.Option option : options) {
                OrderWire.writeKey(out, option.getItem(), resolver);
                OrderWire.writeVarLong(out, option.getHave());
            }
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode ingredient options", e);
        }
    }

    public static OrderIngredientData decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || data.length > OrderLimits.MAX_INGREDIENT_BYTES || resolver == null) {
            throw new IllegalArgumentException("ingredient options data");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("bad header");
            }
            int nonce = in.readInt();
            ItemKey item = OrderWire.readKey(in, resolver);
            String ingredientKey = OrderBinary.readString(in, OrderLimits.MAX_ID_CHARS);
            if (ingredientKey == null || ingredientKey.isEmpty()) {
                throw new IOException("missing ingredient key");
            }
            int kindOrdinal = in.readUnsignedByte();
            if (kindOrdinal < 0 || kindOrdinal >= OrderIngredientData.Kind.values().length) {
                throw new IOException("bad kind");
            }
            String reason = OrderBinary.readString(in, 128);
            int total = OrderBinary.readCount(in, 0, 1_000_000);
            int omitted = OrderBinary.readCount(in, 0, 1_000_000);
            int count = OrderBinary.readCount(in, 0, OrderLimits.MAX_INGREDIENT_OPTIONS);
            if (count + omitted > total) {
                throw new IOException("option counts out of range");
            }
            List<OrderIngredientData.Option> options = new ArrayList<OrderIngredientData.Option>(count);
            for (int i = 0; i < count; i++) {
                ItemKey key = OrderWire.readKey(in, resolver);
                long have = OrderBinary.readLong(in, 0L, Long.MAX_VALUE);
                options.add(new OrderIngredientData.Option(key, have));
            }
            if (in.available() != 0) {
                throw new IOException("trailing bytes");
            }
            OrderIngredientData.Kind kind = OrderIngredientData.Kind.values()[kindOrdinal];
            if (kind != OrderIngredientData.Kind.OPTIONS) {
                return new OrderIngredientData(nonce, item, ingredientKey, kind, reason, total, null, omitted);
            }
            return new OrderIngredientData(nonce, item, ingredientKey, kind, reason, total, options, omitted);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid ingredient options", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid ingredient options", e);
        }
    }

    public static byte[] encodeBounded(OrderIngredientData data, OrderWire.Resolver resolver, int maxBytes) {
        if (data == null || resolver == null || maxBytes <= 0) {
            throw new IllegalArgumentException("ingredient options");
        }
        OrderIngredientData current = data;
        int limit = Math.min(
            OrderLimits.MAX_INGREDIENT_OPTIONS,
            Math.max(
                1,
                data.getOptions()
                    .size()));
        while (true) {
            byte[] encoded = encode(current, resolver);
            if (encoded.length <= maxBytes) {
                return encoded;
            }
            if (limit <= 1) {
                OrderIngredientData fallback = OrderIngredientData
                    .failed(data.getNonce(), data.getItem(), data.getIngredientKey(), OrderKeys.REASON_FAILED);
                byte[] failed = encode(fallback, resolver);
                if (failed.length <= maxBytes) {
                    return failed;
                }
                throw new IllegalArgumentException("ingredient options do not fit the packet limit");
            }
            limit = Math.max(1, limit / 2);
            current = data.withOptionLimit(limit);
        }
    }
}
