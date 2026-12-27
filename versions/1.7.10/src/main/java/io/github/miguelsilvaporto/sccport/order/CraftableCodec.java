/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Craftable set payload adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/**
 * Encodes the craftable set compactly: sorted {@code (itemId, damage)} pairs as delta varints plus
 * the small list of exact NBT outputs, then GZIP. The CRC32 of the compressed bytes identifies the
 * set as its version.
 */
public final class CraftableCodec {

    private static final int MAGIC = 0x53434342;
    private static final int VERSION = 1;
    private static final int MAX_DECOMPRESSED_BYTES = 8 * 1024 * 1024;
    private static final int MAX_ENTRIES = 1000000;

    private CraftableCodec() {}

    public static byte[] encode(CraftableIndex index, OrderWire.Resolver resolver) {
        if (index == null) {
            return encode(CraftableIndex.empty(), resolver);
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            List<Long> plain = index.getSortedPlain();
            OrderWire.writeVarInt(out, plain.size());
            long previous = 0L;
            for (Long packed : plain) {
                long value = packed.longValue();
                long delta = value - previous;
                if (delta < 0L) {
                    throw new IOException("plain entries are not sorted");
                }
                OrderWire.writeVarLong(out, delta);
                previous = value;
            }
            Set<ItemKey> tagged = index.getTagged();
            OrderWire.writeVarInt(out, tagged.size());
            for (ItemKey key : tagged) {
                OrderWire.writeKey(out, key, resolver);
            }
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode craftable set", e);
        }
    }

    public static CraftableIndex decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || resolver == null) {
            throw new IllegalArgumentException("craftable data or resolver missing");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED_BYTES);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("bad header");
            }
            int plainCount = OrderWire.readVarInt(in);
            if (plainCount < 0 || plainCount > MAX_ENTRIES) {
                throw new IOException("plain count out of range");
            }
            return decodeBody(in, plainCount, resolver);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid craftable set", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid craftable set", e);
        }
    }

    private static CraftableIndex decodeBody(DataInputStream in, int plainCount, OrderWire.Resolver resolver)
        throws IOException {
        Set<Long> plain = new LinkedHashSet<Long>();
        long previous = 0L;
        for (int i = 0; i < plainCount; i++) {
            long delta = OrderWire.readVarLong(in);
            if (delta < 0L) {
                throw new IOException("negative delta");
            }
            long value = previous + delta;
            if (value < previous) {
                throw new IOException("overflow");
            }
            plain.add(Long.valueOf(value));
            previous = value;
        }
        int taggedCount = OrderWire.readVarInt(in);
        if (taggedCount < 0 || taggedCount > MAX_ENTRIES || plainCount + taggedCount > MAX_ENTRIES) {
            throw new IOException("tagged count out of range");
        }
        Set<ItemKey> tagged = new LinkedHashSet<ItemKey>();
        for (int i = 0; i < taggedCount; i++) {
            ItemKey key = OrderWire.readKey(in, resolver);
            if (key == null || key.getTag() == null) {
                throw new IOException("tagged key without NBT");
            }
            tagged.add(key);
        }
        if (in.read() != -1) {
            throw new IOException("trailing bytes");
        }
        return CraftableIndex.fromDecoded(plain, tagged);
    }

    /** Non-zero content version for a compressed craftable payload. */
    public static int versionOf(byte[] compressed) {
        if (compressed == null) {
            return 0;
        }
        CRC32 crc = new CRC32();
        crc.update(compressed, 0, compressed.length);
        int value = (int) crc.getValue();
        return value == 0 ? 1 : value;
    }
}
