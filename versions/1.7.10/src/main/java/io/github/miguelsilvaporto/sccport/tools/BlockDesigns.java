/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Block design storage adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/BlockDesigns.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import io.github.miguelsilvaporto.sccport.gear.GearDesign;

/** Per-dimension block design storage for SCC blocks. */
public final class BlockDesigns {

    private static final String DATA_NAME = "scc_block_designs";

    private BlockDesigns() {}

    public static boolean paintable(Block block) {
        if (block == null) {
            return false;
        }
        try {
            Object name = Block.blockRegistry.getNameForObject(block);
            if (name == null) {
                return false;
            }
            String id = String.valueOf(name);
            int colon = id.indexOf(':');
            String namespace = colon < 0 ? id : id.substring(0, colon);
            return "scc".equals(namespace) || namespace.startsWith("scc_");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String get(World world, int x, int y, int z) {
        Data data = data(world);
        if (data == null) {
            return null;
        }
        String value = data.map.get(key(x, y, z));
        return value == null || value.isEmpty() ? null : value;
    }

    public static void set(World world, int x, int y, int z, String design) {
        if (world == null || world.isRemote) {
            return;
        }
        Data data = data(world);
        if (data == null) {
            return;
        }
        long k = key(x, y, z);
        String value = design == null ? "" : design;
        if (value.isEmpty()) {
            data.map.remove(k);
        } else {
            data.map.put(k, value);
        }
        data.markDirty();
    }

    private static long key(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12) | ((long) y & 0xFFFL);
    }

    private static Data data(World world) {
        if (world == null || world.isRemote || world.perWorldStorage == null) {
            return null;
        }
        WorldSavedData existing = world.perWorldStorage.loadData(Data.class, DATA_NAME);
        if (existing instanceof Data) {
            return (Data) existing;
        }
        Data created = new Data(DATA_NAME);
        world.perWorldStorage.setData(DATA_NAME, created);
        return created;
    }

    static boolean validDesign(String design) {
        return design == null || design.isEmpty() || GearDesign.COLORS.containsKey(design);
    }

    public static final class Data extends WorldSavedData {

        final Map<Long, String> map = new HashMap<Long, String>();

        public Data(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            map.clear();
            if (tag == null) {
                return;
            }
            NBTTagList list = tag.getTagList("entries", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                if (entry == null || !entry.hasKey("k") || !entry.hasKey("d", 8)) {
                    continue;
                }
                String design = entry.getString("d");
                if (!validDesign(design) || design == null || design.isEmpty()) {
                    continue;
                }
                map.put(Long.valueOf(entry.getLong("k")), design);
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            if (tag == null) {
                return;
            }
            NBTTagList list = new NBTTagList();
            for (Map.Entry<Long, String> entry : map.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .isEmpty()) {
                    continue;
                }
                NBTTagCompound nbt = new NBTTagCompound();
                nbt.setLong(
                    "k",
                    entry.getKey()
                        .longValue());
                nbt.setString("d", entry.getValue());
                list.appendTag(nbt);
            }
            tag.setTag("entries", list);
        }
    }
}
