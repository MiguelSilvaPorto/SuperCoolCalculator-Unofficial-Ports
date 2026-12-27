package io.github.miguelsilvaporto.sccport.terminal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Encodes, decodes, splits and joins terminal item lists independently of networking. */
public final class TerminalItemCodec {

    public static final int MAX_CHUNK_BYTES = 28000;

    private static final int MAGIC = 0x53435431;
    private static final int MAX_ENTRIES = 1000000;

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

    private TerminalItemCodec() {}

    public static byte[] encode(Map<ItemKey, Long> items) {
        return encode(items, REGISTRY);
    }

    public static byte[] encode(Map<ItemKey, Long> items, ItemNameResolver resolver) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        List<String> names = new ArrayList<String>();
        List<ItemKey> keys = new ArrayList<ItemKey>();
        List<Long> counts = new ArrayList<Long>();
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long count = entry.getValue();
            if (key == null || count == null || count.longValue() <= 0L) {
                continue;
            }
            String name = resolver.idOf(key.getItem());
            if (name == null) {
                continue;
            }
            names.add(name);
            keys.add(key);
            counts.add(count);
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(keys.size());
            for (int i = 0; i < keys.size(); i++) {
                ItemKey key = keys.get(i);
                out.writeUTF(names.get(i));
                out.writeInt(key.getDamage());
                out.writeLong(
                    counts.get(i)
                        .longValue());
                NBTTagCompound tag = key.getTag();
                out.writeBoolean(tag != null);
                if (tag != null) {
                    CompressedStreamTools.write(tag, out);
                }
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode terminal list", e);
        }
    }

    public static Map<ItemKey, Long> decode(byte[] data) {
        return decode(data, REGISTRY);
    }

    public static Map<ItemKey, Long> decode(byte[] data, ItemNameResolver resolver) {
        if (data == null) {
            throw new IllegalArgumentException("data");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int magic = in.readInt();
            if (magic != MAGIC) {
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
                if (stackCount <= 0L) {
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
                Long previous = result.get(key);
                long total = previous == null ? stackCount : previous.longValue() + stackCount;
                result.put(key, Long.valueOf(total));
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
