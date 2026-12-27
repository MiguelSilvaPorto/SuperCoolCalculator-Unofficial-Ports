/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recent orders payload adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files network/RecentOrders.java and client/RecentOrdersClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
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

/** Binary, GZIP-compressed codec for the recent orders list, bounded to the packet limit. */
public final class OrderRecentCodec {

    private static final int VERSION = 1;
    private static final int MAX_DECOMPRESSED_BYTES = 1024 * 1024;

    private OrderRecentCodec() {}

    public static byte[] encode(List<OrderRecentLine> lines, OrderWire.Resolver resolver) {
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        List<OrderRecentLine> usable = new ArrayList<OrderRecentLine>();
        for (OrderRecentLine line : OrderRecentHistory.normalize(lines)) {
            if (resolver.itemId(
                line.getKey()
                    .getItem())
                >= 0) {
                usable.add(line);
            }
        }
        for (int keep = usable.size(); keep >= 0; keep--) {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeByte(VERSION);
                OrderWire.writeVarInt(out, keep);
                for (int i = 0; i < keep; i++) {
                    OrderRecentLine line = usable.get(i);
                    OrderWire.writeVarInt(out, (int) line.getAmount());
                    OrderWire.writeKey(out, line.getKey(), resolver);
                }
                out.flush();
                byte[] compressed = TerminalItemCodec.compress(bytes.toByteArray());
                if (compressed.length <= OrderLimits.MAX_RECENT_BYTES) {
                    return compressed;
                }
            } catch (IOException e) {
                throw new IllegalStateException("could not encode recent orders", e);
            }
        }
        return TerminalItemCodec.compress(new byte[] { VERSION, 0 });
    }

    public static List<OrderRecentLine> decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || resolver == null || data.length == 0 || data.length > OrderLimits.MAX_RECENT_BYTES) {
            throw new IllegalArgumentException("recent orders");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED_BYTES);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            int version = in.readUnsignedByte();
            if (version != VERSION) {
                throw new IllegalArgumentException("recent orders version");
            }
            int count = OrderWire.readVarInt(in);
            if (count < 0 || count > OrderRecentHistory.MAX) {
                throw new IllegalArgumentException("recent orders count");
            }
            List<OrderRecentLine> lines = new ArrayList<OrderRecentLine>(count);
            for (int i = 0; i < count; i++) {
                int amount = OrderWire.readVarInt(in);
                if (amount < 1 || amount > OrderLimits.MAX_AMOUNT) {
                    throw new IllegalArgumentException("recent orders amount");
                }
                ItemKey key = OrderWire.readKey(in, resolver);
                lines.add(new OrderRecentLine(key, amount));
            }
            if (in.available() != 0) {
                throw new IllegalArgumentException("recent orders trailing bytes");
            }
            return OrderRecentHistory.normalize(lines);
        } catch (IOException e) {
            throw new IllegalArgumentException("invalid recent orders", e);
        }
    }
}
