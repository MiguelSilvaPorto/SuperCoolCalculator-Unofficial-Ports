package io.github.miguelsilvaporto.sccport.terminal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Encodes, decodes, compresses, splits and joins terminal item lists independently of networking. */
public final class TerminalItemCodec {

    public static final int MAX_CHUNK_BYTES = 28000;
    public static final int MAX_DECOMPRESSED_BYTES = 64 * 1024 * 1024;

    private static final int MAGIC = 0x53435431;
    private static final int MAGIC_DELTA = 0x53434431;
    private static final int MAX_ENTRIES = 1000000;
    /** Far below the 2 MB of a packet in 1.7.10, so that one item always fits. */
    static final int MAX_ENTRY_BYTES = 1000000;

    public interface ItemNameResolver {

        String idOf(Item item);

        Item itemFor(String id);
    }

    public static final ItemNameResolver REGISTRY = new ItemNameResolver() {

        @Override
        public String idOf(Item item) {
            if (item == null) {
                return null;
            }
            String name = Item.itemRegistry.getNameForObject(item);
            if (name != null) {
                return name;
            }
            return "#" + Item.getIdFromItem(item);
        }

        @Override
        public Item itemFor(String id) {
            if (id == null || id.isEmpty()) {
                return null;
            }
            if (id.startsWith("#")) {
                try {
                    return Item.getItemById(Integer.parseInt(id.substring(1)));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            Object object = Item.itemRegistry.getObject(id);
            return object instanceof Item ? (Item) object : null;
        }
    };

    /** One entry that could not be serialized and was left out of the list. */
    public static final class FailedEntry {

        private final ItemKey key;
        private final Exception error;

        private FailedEntry(ItemKey key, Exception error) {
            this.key = key;
            this.error = error;
        }

        public ItemKey getKey() {
            return key;
        }

        public Exception getError() {
            return error;
        }
    }

    /** Result of an encode pass: payload, entries really written and entries that failed. */
    public static final class EncodeResult {

        private final byte[] data;
        private final Map<ItemKey, Long> included;
        private final List<FailedEntry> failures;

        private EncodeResult(byte[] data, Map<ItemKey, Long> included, List<FailedEntry> failures) {
            this.data = data;
            this.included = included;
            this.failures = failures;
        }

        public byte[] getData() {
            return data;
        }

        public Map<ItemKey, Long> getIncluded() {
            return included;
        }

        public List<FailedEntry> getFailures() {
            return failures;
        }
    }

    private TerminalItemCodec() {}

    public static byte[] encode(Map<ItemKey, Long> items) {
        return encode(items, REGISTRY);
    }

    public static byte[] encode(Map<ItemKey, Long> items, ItemNameResolver resolver) {
        return encodeResult(items, resolver, false, new HashSet<ItemKey>()).getData();
    }

    /**
     * Encodes a full list ({@code delta == false}) or changes ({@code delta == true}). Unencodable
     * entries are left out instead of failing the whole list; their keys are added to
     * {@code knownBad} so a later pass does not report them again.
     */
    public static EncodeResult encodeResult(Map<ItemKey, Long> items, ItemNameResolver resolver, boolean delta,
        Set<ItemKey> knownBad) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        Set<ItemKey> bad = knownBad == null ? new HashSet<ItemKey>() : knownBad;
        Writer writer = new Writer(resolver, delta);
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long count = entry.getValue();
            if (key == null || count == null || bad.contains(key)) {
                continue;
            }
            if (delta ? count.longValue() < 0L : count.longValue() <= 0L) {
                continue;
            }
            if (!writer.add(key, count.longValue())) {
                bad.add(key);
            }
        }
        return writer.finish();
    }

    /** Writes a list entry by entry, so that the caller can stop when it is long enough. */
    static final class Writer {

        private final ItemNameResolver resolver;
        private final boolean delta;
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();
        private final Map<ItemKey, Long> included = new LinkedHashMap<ItemKey, Long>();
        private final List<FailedEntry> failures = new ArrayList<FailedEntry>();

        Writer(ItemNameResolver resolver, boolean delta) {
            this.resolver = resolver;
            this.delta = delta;
        }

        /** Bytes written so far. */
        int size() {
            return body.size();
        }

        /** False when this item cannot be written; the list stays as it was. */
        boolean add(ItemKey key, long count) {
            try {
                ByteArrayOutputStream entryBytes = new ByteArrayOutputStream(64);
                DataOutputStream out = new DataOutputStream(entryBytes);
                String name = resolver.idOf(key.getItem());
                if (name == null) {
                    throw new IOException("Unregistered item");
                }
                out.writeUTF(name);
                out.writeInt(key.getDamage());
                out.writeLong(count);
                // A removed kind needs its tag too: it is part of what the kind is.
                NBTTagCompound tag = key.getTag();
                out.writeBoolean(tag != null);
                if (tag != null) {
                    CompressedStreamTools.write(tag, out);
                }
                out.flush();
                if (entryBytes.size() > MAX_ENTRY_BYTES) {
                    throw new IOException("Item data too large: " + entryBytes.size());
                }
                entryBytes.writeTo(body);
                included.put(key, Long.valueOf(count));
                return true;
            } catch (Exception e) {
                failures.add(new FailedEntry(key, e));
                return false;
            }
        }

        EncodeResult finish() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(body.size() + 8);
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeInt(delta ? MAGIC_DELTA : MAGIC);
                out.writeInt(included.size());
                out.flush();
                body.writeTo(bytes);
                return new EncodeResult(bytes.toByteArray(), included, failures);
            } catch (IOException e) {
                throw new IllegalArgumentException("Could not encode terminal list", e);
            }
        }
    }

    /** Packs a part for sending, fast rather than small; short ones stay as they are. */
    public static byte[] pack(byte[] data) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(data.length / 4 + 32);
            GZIPOutputStream out = new GZIPOutputStream(bytes, 4096) {

                {
                    def.setLevel(Deflater.BEST_SPEED);
                }
            };
            out.write(data);
            out.close();
            return bytes.size() < data.length ? bytes.toByteArray() : data;
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not pack terminal list", e);
        }
    }

    /** Undoes {@link #pack}. */
    public static byte[] unpack(byte[] data) {
        boolean packed = data != null && data.length > 2 && data[0] == (byte) 0x1F && data[1] == (byte) 0x8B;
        return packed ? decompress(data) : data;
    }

    public static byte[] encodeDelta(Map<ItemKey, Long> changes) {
        return encodeResult(changes, REGISTRY, true, new HashSet<ItemKey>()).getData();
    }

    public static Map<ItemKey, Long> decode(byte[] data) {
        return decode(data, REGISTRY);
    }

    public static Map<ItemKey, Long> decode(byte[] data, ItemNameResolver resolver) {
        return decodeInternal(data, resolver, false);
    }

    public static Map<ItemKey, Long> decodeDelta(byte[] data) {
        return decode(data, REGISTRY, true);
    }

    public static Map<ItemKey, Long> decode(byte[] data, ItemNameResolver resolver, boolean delta) {
        return decodeInternal(data, resolver, delta);
    }

    private static Map<ItemKey, Long> decodeInternal(byte[] data, ItemNameResolver resolver, boolean delta) {
        if (data == null) {
            throw new IllegalArgumentException("data");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int magic = in.readInt();
            if (magic != (delta ? MAGIC_DELTA : MAGIC)) {
                throw new IllegalArgumentException("Bad terminal list header");
            }
            int count = in.readInt();
            if (count < 0 || count > MAX_ENTRIES) {
                throw new IllegalArgumentException("Bad terminal list size " + count);
            }
            Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
            for (int i = 0; i < count; i++) {
                String name = in.readUTF();
                int damage = in.readInt();
                long stackCount = in.readLong();
                if (delta ? stackCount < 0L : stackCount <= 0L) {
                    throw new IllegalArgumentException("Bad item count " + stackCount);
                }
                boolean hasTag = in.readBoolean();
                NBTTagCompound tag = hasTag ? CompressedStreamTools.read(in) : null;
                Item item = resolver.itemFor(name);
                if (item == null) {
                    continue;
                }
                ItemStack stack = new ItemStack(item, 1, damage);
                if (tag != null) {
                    stack.stackTagCompound = tag;
                }
                ItemKey key = ItemKey.of(stack);
                if (key == null) {
                    continue;
                }
                if (delta) {
                    result.remove(key);
                    result.put(key, Long.valueOf(stackCount));
                } else {
                    Long previous = result.get(key);
                    long total = previous == null ? stackCount : previous.longValue() + stackCount;
                    result.put(key, Long.valueOf(total));
                }
            }
            if (in.read() != -1) {
                throw new IllegalArgumentException("Trailing bytes in terminal list");
            }
            return result;
        } catch (IOException e) {
            throw new IllegalArgumentException("Corrupt terminal list", e);
        } catch (RuntimeException e) {
            if (e instanceof IllegalArgumentException) {
                throw (IllegalArgumentException) e;
            }
            throw new IllegalArgumentException("Corrupt terminal list", e);
        }
    }

    public static byte[] compress(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("data");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            GZIPOutputStream out = new GZIPOutputStream(bytes);
            out.write(data);
            out.close();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not compress terminal list", e);
        }
    }

    public static byte[] decompress(byte[] data) {
        return decompress(data, MAX_DECOMPRESSED_BYTES);
    }

    public static byte[] decompress(byte[] data, int maxBytes) {
        if (data == null) {
            throw new IllegalArgumentException("data");
        }
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("maxBytes");
        }
        try {
            GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IllegalArgumentException("Decompressed terminal list too large");
                }
                out.write(buffer, 0, read);
            }
            in.close();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("Corrupt compressed terminal list", e);
        }
    }

    public static List<byte[]> split(byte[] data, int maxChunkBytes) {
        if (data == null) {
            throw new IllegalArgumentException("data");
        }
        if (maxChunkBytes <= 0) {
            throw new IllegalArgumentException("maxChunkBytes");
        }
        List<byte[]> chunks = new ArrayList<byte[]>();
        if (data.length == 0) {
            chunks.add(new byte[0]);
            return chunks;
        }
        int offset = 0;
        while (offset < data.length) {
            int length = Math.min(maxChunkBytes, data.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(data, offset, chunk, 0, length);
            chunks.add(chunk);
            offset += length;
        }
        return chunks;
    }

    /** Encodes one item identity as URL-safe Base64 text, or null when it cannot be encoded. */
    public static String encodeKey(ItemKey key) {
        return encodeKey(key, REGISTRY);
    }

    public static String encodeKey(ItemKey key, ItemNameResolver resolver) {
        if (key == null || resolver == null) {
            return null;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            String name = resolver.idOf(key.getItem());
            if (name == null) {
                return null;
            }
            out.writeUTF(name);
            out.writeInt(key.getDamage());
            NBTTagCompound tag = key.getTag();
            out.writeBoolean(tag != null);
            if (tag != null) {
                CompressedStreamTools.write(tag, out);
            }
            out.flush();
            return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes.toByteArray());
        } catch (Exception e) {
            return null;
        }
    }

    /** Decodes one item identity written by {@link #encodeKey}; malformed input returns null. */
    public static ItemKey decodeKey(String encoded) {
        return decodeKey(encoded, REGISTRY);
    }

    public static ItemKey decodeKey(String encoded, ItemNameResolver resolver) {
        if (encoded == null || encoded.isEmpty() || resolver == null || encoded.length() > 65536) {
            return null;
        }
        try {
            byte[] data = Base64.getUrlDecoder()
                .decode(encoded);
            if (data.length == 0) {
                return null;
            }
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            String name = in.readUTF();
            Item item = resolver.itemFor(name);
            if (item == null) {
                return null;
            }
            int damage = in.readInt();
            boolean hasTag = in.readBoolean();
            NBTTagCompound tag = hasTag ? CompressedStreamTools.read(in) : null;
            if (in.read() != -1) {
                return null;
            }
            ItemStack stack = new ItemStack(item, 1, damage);
            if (tag != null) {
                stack.stackTagCompound = tag;
            }
            return ItemKey.of(stack);
        } catch (Exception e) {
            return null;
        }
    }

    public static byte[] join(List<byte[]> chunks) {
        if (chunks == null) {
            throw new IllegalArgumentException("chunks");
        }
        if (chunks.isEmpty()) {
            return new byte[0];
        }
        long total = 0L;
        for (byte[] chunk : chunks) {
            if (chunk == null) {
                throw new IllegalArgumentException("chunk");
            }
            total += chunk.length;
            if (total > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Joined data too large");
            }
        }
        byte[] result = new byte[(int) total];
        int offset = 0;
        for (byte[] chunk : chunks) {
            System.arraycopy(chunk, 0, result, offset, chunk.length);
            offset += chunk.length;
        }
        return result;
    }
}
