/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Compact key set delta payload adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/**
 * Encodes one available-set message: either a full set or only removed and added keys. Plain
 * {@code (itemId, damage)} keys are sorted packed longs written as delta varints; exact NBT keys
 * are written separately with {@link OrderWire}. Everything is GZIP-compressed.
 */
public final class AvailableCodec {

    private static final int MAGIC = 0x53434156;
    private static final int FORMAT = 1;
    private static final int MAX_DECOMPRESSED_BYTES = 8 * 1024 * 1024;
    private static final int MAX_ENTRIES = 1000000;

    private AvailableCodec() {}

    public static final class Payload {

        private final boolean full;
        private final int version;
        private final int baseVersion;
        private final Set<ItemKey> removed;
        private final Set<ItemKey> added;

        public Payload(boolean full, int version, int baseVersion, Set<ItemKey> removed, Set<ItemKey> added) {
            this.full = full;
            this.version = version;
            this.baseVersion = baseVersion;
            this.removed = Collections.unmodifiableSet(
                new LinkedHashSet<ItemKey>(removed == null ? Collections.<ItemKey>emptySet() : removed));
            this.added = Collections
                .unmodifiableSet(new LinkedHashSet<ItemKey>(added == null ? Collections.<ItemKey>emptySet() : added));
        }

        public boolean isFull() {
            return full;
        }

        public int getVersion() {
            return version;
        }

        public int getBaseVersion() {
            return baseVersion;
        }

        public Set<ItemKey> getRemoved() {
            return removed;
        }

        public Set<ItemKey> getAdded() {
            return added;
        }
    }

    public static byte[] encode(Payload payload, OrderWire.Resolver resolver) {
        if (payload == null || resolver == null) {
            throw new IllegalArgumentException("payload or resolver missing");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(FORMAT);
            out.writeByte(payload.isFull() ? 1 : 0);
            out.writeInt(payload.getVersion());
            out.writeInt(payload.getBaseVersion());
            writeKeys(out, payload.getRemoved(), resolver);
            writeKeys(out, payload.getAdded(), resolver);
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode available set", e);
        }
    }

    public static Payload decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || resolver == null) {
            throw new IllegalArgumentException("available data or resolver missing");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED_BYTES);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC || in.readInt() != FORMAT) {
                throw new IOException("bad header");
            }
            int flags = in.readUnsignedByte();
            if ((flags & ~1) != 0) {
                throw new IOException("bad flags");
            }
            boolean full = (flags & 1) != 0;
            int version = in.readInt();
            int baseVersion = in.readInt();
            Set<ItemKey> removed = readKeys(in, resolver);
            Set<ItemKey> added = readKeys(in, resolver);
            if (in.read() != -1) {
                throw new IOException("trailing bytes");
            }
            return new Payload(full, version, baseVersion, removed, added);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid available set", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid available set", e);
        }
    }

    private static void writeKeys(DataOutputStream out, Set<ItemKey> keys, OrderWire.Resolver resolver)
        throws IOException {
        List<Long> plain = new ArrayList<Long>();
        Set<ItemKey> tagged = new LinkedHashSet<ItemKey>();
        for (ItemKey key : keys) {
            if (key == null || key.getItem() == null) {
                continue;
            }
            int id = resolver.itemId(key.getItem());
            if (id < 0) {
                continue;
            }
            if (key.getTag() == null) {
                plain.add(Long.valueOf(OrderWire.packItemDamage(id, key.getDamage())));
            } else {
                tagged.add(key);
            }
        }
        Collections.sort(plain);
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
        OrderWire.writeVarInt(out, tagged.size());
        for (ItemKey key : tagged) {
            OrderWire.writeKey(out, key, resolver);
        }
    }

    private static Set<ItemKey> readKeys(DataInputStream in, OrderWire.Resolver resolver) throws IOException {
        int plainCount = OrderWire.readVarInt(in);
        if (plainCount < 0 || plainCount > MAX_ENTRIES) {
            throw new IOException("plain count out of range");
        }
        Set<ItemKey> result = new LinkedHashSet<ItemKey>();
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
            previous = value;
            int id = OrderWire.packedItemId(value);
            int damage = OrderWire.packedDamage(value);
            Item item = resolver.item(id);
            if (item == null) {
                throw new IOException("unknown item id " + id);
            }
            ItemStack stack = new ItemStack(item, 1, damage);
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                throw new IOException("item key is empty");
            }
            result.add(key);
        }
        int taggedCount = OrderWire.readVarInt(in);
        if (taggedCount < 0 || taggedCount > MAX_ENTRIES || plainCount + taggedCount > MAX_ENTRIES) {
            throw new IOException("tagged count out of range");
        }
        for (int i = 0; i < taggedCount; i++) {
            ItemKey key = OrderWire.readKey(in, resolver);
            if (key == null || key.getTag() == null) {
                throw new IOException("tagged key without NBT");
            }
            result.add(key);
        }
        return result;
    }
}
