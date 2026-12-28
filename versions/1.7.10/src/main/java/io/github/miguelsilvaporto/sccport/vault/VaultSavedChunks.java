package io.github.miguelsilvaporto.sccport.vault;

import java.io.DataInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.chunk.storage.RegionFileCache;

/** What the chunks on the disk, not those in memory, say about the files of vaults. */
final class VaultSavedChunks {

    /** The chunk of a place could not be read, so nothing is known about it. */
    static final long UNKNOWN = -1L;
    /** The chunk is there, and no vault in it refers to the id. */
    static final long NONE = -2L;

    private static final String LOADER = "net.minecraft.world.chunk.storage.AnvilChunkLoader";

    private VaultSavedChunks() {}

    /**
     * True while a chunk is being written. Everybody may call {@code writeToNBT}, and who does it to carry a block
     * or to copy an area refers to that version of the file for as long as he likes. There is no event before the
     * tile entities of a chunk are written, only the caller itself tells the two apart.
     */
    static boolean beingWritten() {
        for (StackTraceElement caller : new Throwable().getStackTrace()) {
            if (LOADER.equals(caller.getClassName())) {
                return true;
            }
        }
        return false;
    }

    /** The version of {@code id} that the saved chunk of a place refers to. */
    static long savedVersion(File directory, String place, String id) {
        List<Long> versions = savedVersions(directory, place, id);
        if (versions == null) {
            return UNKNOWN;
        }
        long lowest = NONE;
        for (Long version : versions) {
            lowest = lowest == NONE ? version : Math.min(lowest, version);
        }
        return lowest;
    }

    /** All versions of {@code id} the saved chunk of a place refers to; null when it cannot be read. */
    static List<Long> savedVersions(File directory, String place, String id) {
        String[] parts = place.split(",", 5);
        if (parts.length != 5) {
            return null;
        }
        try {
            int chunkX = Integer.parseInt(parts[1]) >> 4;
            int chunkZ = Integer.parseInt(parts[3]) >> 4;
            File world = directory.getParentFile();
            File dimension = parts[4].isEmpty() ? world : new File(world, parts[4]);
            File region = new File(dimension, "region/r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca");
            if (!region.isFile()) {
                return null;
            }
            List<Long> found = new ArrayList<Long>();
            DataInputStream in = RegionFileCache.getChunkInputStream(dimension, chunkX, chunkZ);
            if (in == null) {
                return null;
            }
            NBTTagCompound chunk;
            try {
                chunk = CompressedStreamTools.read(in);
            } finally {
                in.close();
            }
            if (!chunk.hasKey("Level", 10)) {
                return null;
            }
            NBTTagList tiles = chunk.getCompoundTag("Level")
                .getTagList("TileEntities", 10);
            for (int i = 0; i < tiles.tagCount(); i++) {
                NBTTagCompound tile = tiles.getCompoundTagAt(i);
                if (id.equals(tile.getString("storeId"))) {
                    found.add(tile.getLong("storeVersion"));
                }
            }
            return found;
        } catch (Exception unreadable) {
            return null;
        }
    }
}
