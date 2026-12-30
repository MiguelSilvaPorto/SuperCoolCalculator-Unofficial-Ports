/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gate registry rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeGates.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Pure registry of gates stored in the overworld saved data (unit-testable without a server). */
public final class WormholeGateStore {

    public static final int MAX_GATES = 16384;
    public static final int MAX_NETWORK_KEY = 256;

    /** One persisted gate: dimension, coordinates, label and network key. */
    public static final class Entry {

        private final int dimension;
        private final int x;
        private final int y;
        private final int z;
        private final String label;
        private final String network;

        public Entry(int dimension, int x, int y, int z, String label, String network) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.label = WormholeText.sanitizeLabel(label);
            this.network = network == null ? ""
                : (network.length() > MAX_NETWORK_KEY ? network.substring(0, MAX_NETWORK_KEY) : network);
        }

        public int dimension() {
            return dimension;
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

        public String label() {
            return label;
        }

        public String network() {
            return network;
        }

        public boolean isAt(int dim, int px, int py, int pz) {
            return dimension == dim && x == px && y == py && z == pz;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Entry)) {
                return false;
            }
            Entry entry = (Entry) other;
            return isAt(entry.dimension, entry.x, entry.y, entry.z) && label.equals(entry.label)
                && network.equals(entry.network);
        }

        @Override
        public int hashCode() {
            int result = dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            result = 31 * result + label.hashCode();
            result = 31 * result + network.hashCode();
            return result;
        }
    }

    private final Map<String, Entry> gates = new LinkedHashMap<String, Entry>();

    private static String key(int dimension, int x, int y, int z) {
        return dimension + ":" + x + ":" + y + ":" + z;
    }

    public Entry entry(int dimension, int x, int y, int z) {
        return gates.get(key(dimension, x, y, z));
    }

    public int size() {
        return gates.size();
    }

    public List<Entry> all() {
        return Collections.unmodifiableList(new ArrayList<Entry>(gates.values()));
    }

    /** Adds or replaces a gate; returns true when the entry changed. */
    public boolean put(int dimension, int x, int y, int z, String label, String network) {
        Entry next = new Entry(dimension, x, y, z, label, network);
        String mapKey = key(dimension, x, y, z);
        Entry old = gates.get(mapKey);
        if (next.equals(old)) {
            return false;
        }
        if (old == null && gates.size() >= MAX_GATES) {
            return false;
        }
        gates.put(mapKey, next);
        return true;
    }

    public boolean remove(int dimension, int x, int y, int z) {
        return gates.remove(key(dimension, x, y, z)) != null;
    }

    public void clear() {
        gates.clear();
    }

    public List<Entry> ofNetwork(String network) {
        List<Entry> found = new ArrayList<Entry>();
        if (network == null || network.isEmpty()) {
            return found;
        }
        for (Entry entry : gates.values()) {
            if (network.equals(entry.network)) {
                found.add(entry);
            }
        }
        Collections.sort(found, new Comparator<Entry>() {

            @Override
            public int compare(Entry first, Entry second) {
                int byDimension = Integer.compare(first.dimension, second.dimension);
                if (byDimension != 0) {
                    return byDimension;
                }
                int byX = Integer.compare(first.x, second.x);
                if (byX != 0) {
                    return byX;
                }
                int byY = Integer.compare(first.y, second.y);
                if (byY != 0) {
                    return byY;
                }
                return Integer.compare(first.z, second.z);
            }
        });
        return found;
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (Entry entry : gates.values()) {
            NBTTagCompound item = new NBTTagCompound();
            item.setInteger("dim", entry.dimension);
            item.setLong("pos", entryPosition(entry));
            if (!entry.label.isEmpty()) {
                item.setString("label", entry.label);
            }
            if (!entry.network.isEmpty()) {
                item.setString("net", entry.network);
            }
            list.appendTag(item);
        }
        tag.setTag("gates", list);
    }

    public void readFromNBT(NBTTagCompound tag) {
        gates.clear();
        if (tag == null || !tag.hasKey("gates", 9)) {
            return;
        }
        NBTTagList list = tag.getTagList("gates", 10);
        for (int i = 0; i < list.tagCount() && gates.size() < MAX_GATES; i++) {
            NBTTagCompound item = list.getCompoundTagAt(i);
            if (item == null) {
                continue;
            }
            int dimension = item.getInteger("dim");
            long pos = item.getLong("pos");
            int x = unpackX(pos);
            int y = unpackY(pos);
            int z = unpackZ(pos);
            String label = item.getString("label");
            String network = item.getString("net");
            Entry entry = new Entry(dimension, x, y, z, label, network);
            gates.put(key(dimension, x, y, z), entry);
        }
    }

    public static NBTTagCompound toNBT(WormholeGateStore store) {
        NBTTagCompound tag = new NBTTagCompound();
        if (store != null) {
            store.writeToNBT(tag);
        }
        return tag;
    }

    public static WormholeGateStore fromNBT(NBTTagCompound tag) {
        WormholeGateStore store = new WormholeGateStore();
        store.readFromNBT(tag);
        return store;
    }

    private static long entryPosition(Entry entry) {
        return ((long) entry.x & 0x3FFFFFFL) << 38 | ((long) entry.y & 0xFFFL) << 26 | ((long) entry.z & 0x3FFFFFFL);
    }

    /** Unpacks a signed 26-bit coordinate. */
    public static int unpackX(long packed) {
        int value = (int) ((packed >>> 38) & 0x3FFFFFFL);
        return value >= 0x2000000 ? value - 0x4000000 : value;
    }

    public static int unpackY(long packed) {
        return (int) ((packed >>> 26) & 0xFFFL);
    }

    public static int unpackZ(long packed) {
        int value = (int) (packed & 0x3FFFFFFL);
        return value >= 0x2000000 ? value - 0x4000000 : value;
    }
}
