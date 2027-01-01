/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/BlockDesigns.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;

/** The design that the Design Brush gave to single blocks; players near them are told. */
public final class BlockDesigns {

    private static final String DATA_NAME = "scc_block_designs";

    /** The design of one place, and the block it was painted on: another block there is not painted. */
    public static final class Mark {

        public final String design;
        /** Empty for marks of older versions. */
        public final String block;

        public Mark(String design, String block) {
            this.design = design;
            this.block = block == null ? "" : block;
        }

        public boolean matches(Block there) {
            return block.isEmpty() ? paintable(there) : block.equals(nameOf(there));
        }
    }

    private BlockDesigns() {}

    private static String nameOf(Block block) {
        Object name = block == null ? null : Block.blockRegistry.getNameForObject(block);
        return name == null ? "" : String.valueOf(name);
    }

    public static boolean paintable(Block block) {
        try {
            String id = nameOf(block);
            int colon = id.indexOf(':');
            String namespace = colon < 0 ? id : id.substring(0, colon);
            return "scc".equals(namespace) || namespace.startsWith("scc_");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String get(World world, int x, int y, int z) {
        Data data = data(world);
        Mark mark = data == null ? null : data.at(x, y, z);
        return mark == null || !mark.matches(world.getBlock(x, y, z)) ? null : mark.design;
    }

    public static void set(World world, int x, int y, int z, String design) {
        Data data = data(world);
        if (data == null) {
            return;
        }
        data.put(
            x,
            y,
            z,
            design == null || design.isEmpty() ? null : new Mark(design, nameOf(world.getBlock(x, y, z))));
        data.markDirty();
        tellWatchers(world, x >> 4, z >> 4, data);
    }

    static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    /** x, z and height inside one chunk. */
    public static int placeKey(int x, int y, int z) {
        return (y & 0xFFFF) << 8 | (z & 15) << 4 | x & 15;
    }

    private static long oldKey(int x, int y, int z) {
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

    private static void tellWatchers(World world, int chunkX, int chunkZ, Data data) {
        if (!(world instanceof WorldServer)) {
            return;
        }
        BlockDesignsMessage message = new BlockDesignsMessage(
            world.provider.dimensionId,
            chunkX,
            chunkZ,
            data.chunk(chunkX, chunkZ));
        for (Object each : world.playerEntities) {
            if (each instanceof EntityPlayerMP && ((WorldServer) world).getPlayerManager()
                .isPlayerWatchingChunk((EntityPlayerMP) each, chunkX, chunkZ)) {
                ToolsNetwork.sendTo(message, (EntityPlayerMP) each);
            }
        }
    }

    public static final class Events {

        @SubscribeEvent
        public void watch(ChunkWatchEvent.Watch event) {
            World world = event.player.worldObj;
            Data data = data(world);
            Map<Integer, Mark> marks = data == null ? null : data.chunk(event.chunk.chunkXPos, event.chunk.chunkZPos);
            if (marks != null && !marks.isEmpty()) {
                ToolsNetwork.sendTo(
                    new BlockDesignsMessage(
                        world.provider.dimensionId,
                        event.chunk.chunkXPos,
                        event.chunk.chunkZPos,
                        marks),
                    event.player);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void broken(BlockEvent.BreakEvent event) {
            forget(event.world, event.x, event.y, event.z);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void placed(BlockEvent.PlaceEvent event) {
            forget(event.world, event.x, event.y, event.z);
        }

        private static void forget(World world, int x, int y, int z) {
            Data data = data(world);
            if (data != null && data.at(x, y, z) != null) {
                set(world, x, y, z, null);
            }
        }
    }

    static boolean validDesign(String design) {
        return design == null || design.isEmpty() || GearDesign.COLORS.containsKey(design);
    }

    public static final class Data extends WorldSavedData {

        private final Map<Long, Map<Integer, Mark>> chunks = new HashMap<Long, Map<Integer, Mark>>();

        public Data(String name) {
            super(name);
        }

        Mark at(int x, int y, int z) {
            return chunk(x >> 4, z >> 4).get(placeKey(x, y, z));
        }

        Map<Integer, Mark> chunk(int chunkX, int chunkZ) {
            Map<Integer, Mark> marks = chunks.get(chunkKey(chunkX, chunkZ));
            return marks == null ? Collections.<Integer, Mark>emptyMap() : marks;
        }

        void put(int x, int y, int z, Mark mark) {
            long key = chunkKey(x >> 4, z >> 4);
            Map<Integer, Mark> marks = chunks.get(key);
            if (mark == null) {
                if (marks != null && marks.remove(placeKey(x, y, z)) != null && marks.isEmpty()) {
                    chunks.remove(key);
                }
                return;
            }
            if (marks == null) {
                marks = new HashMap<Integer, Mark>();
                chunks.put(key, marks);
            }
            marks.put(placeKey(x, y, z), mark);
        }

        int size() {
            int size = 0;
            for (Map<Integer, Mark> marks : chunks.values()) {
                size += marks.size();
            }
            return size;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            chunks.clear();
            if (tag == null) {
                return;
            }
            NBTTagList list = tag.getTagList("entries", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                String design = entry.getString("d");
                if (!entry.hasKey("k") || design.isEmpty() || !validDesign(design)) {
                    continue;
                }
                long key = entry.getLong("k");
                int x = (int) (key >> 38);
                int z = (int) (key << 26 >> 38);
                int y = (int) (key & 0xFFFL);
                put(x, y, z, new Mark(design, entry.getString("b")));
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            if (tag == null) {
                return;
            }
            NBTTagList list = new NBTTagList();
            for (Map.Entry<Long, Map<Integer, Mark>> chunk : chunks.entrySet()) {
                int chunkX = (int) (chunk.getKey() >> 32);
                int chunkZ = (int) (long) chunk.getKey();
                for (Iterator<Map.Entry<Integer, Mark>> each = chunk.getValue()
                    .entrySet()
                    .iterator(); each.hasNext();) {
                    Map.Entry<Integer, Mark> mark = each.next();
                    int place = mark.getKey();
                    NBTTagCompound entry = new NBTTagCompound();
                    entry.setLong(
                        "k",
                        oldKey((chunkX << 4) + (place & 15), place >> 8, (chunkZ << 4) + (place >> 4 & 15)));
                    entry.setString("d", mark.getValue().design);
                    entry.setString("b", mark.getValue().block);
                    list.appendTag(entry);
                }
            }
            tag.setTag("entries", list);
        }
    }
}
