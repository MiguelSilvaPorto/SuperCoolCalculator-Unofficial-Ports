package io.github.miguelsilvaporto.sccport.vault;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.chunk.storage.RegionFile;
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

    /**
     * Whether any saved chunk, tile entity, entity, player or data file of the world mentions {@code id} as a
     * {@code storeId}. Null when that cannot be known because some file is unreadable. Old-format files have no
     * owner place, so this is the only way to tell whether a saved reference may still name them.
     */
    static Boolean referencedBySavedData(File directory, String id) {
        if (directory == null || id == null || id.isEmpty()) {
            return null;
        }
        File world = directory.getParentFile();
        if (world == null || !world.isDirectory()) {
            return null;
        }
        List<File> regions = new ArrayList<File>();
        File overworld = new File(world, "region");
        if (overworld.isDirectory()) {
            regions.add(overworld);
        }
        File[] children = world.listFiles();
        if (children == null) {
            return null;
        }
        for (File child : children) {
            if (!child.isDirectory() || child.getName()
                .equals(VaultContentFiles.DIRECTORY)) {
                continue;
            }
            File region = new File(child, "region");
            if (region.isDirectory()) {
                regions.add(region);
            }
        }
        for (File regionDirectory : regions) {
            File[] regionFiles = regionDirectory.listFiles();
            if (regionFiles == null) {
                return null;
            }
            for (File regionFile : regionFiles) {
                String name = regionFile.getName();
                if (!name.startsWith("r.") || !name.endsWith(".mca")) {
                    continue;
                }
                Boolean found = scanRegion(regionFile, id);
                if (found == null || found.booleanValue()) {
                    return found;
                }
            }
        }
        return scanDataFiles(world, directory.getAbsoluteFile(), id);
    }

    private static Boolean scanRegion(File file, String id) {
        if (file.length() < 8192L) {
            return null;
        }
        try {
            RegionFile region = new RegionFile(file);
            try {
                for (int chunkX = 0; chunkX < 32; chunkX++) {
                    for (int chunkZ = 0; chunkZ < 32; chunkZ++) {
                        if (!region.chunkExists(chunkX, chunkZ)) {
                            continue;
                        }
                        DataInputStream in = region.getChunkDataInputStream(chunkX, chunkZ);
                        if (in == null) {
                            return null;
                        }
                        NBTTagCompound chunk;
                        try {
                            chunk = CompressedStreamTools.read(in);
                        } finally {
                            in.close();
                        }
                        if (chunk == null) {
                            return null;
                        }
                        if (mentions(chunk, id)) {
                            return Boolean.TRUE;
                        }
                    }
                }
            } finally {
                region.close();
            }
            return Boolean.FALSE;
        } catch (IOException unreadable) {
            return null;
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static Boolean scanDataFiles(File folder, File skip, String id) {
        File[] files = folder.listFiles();
        if (files == null) {
            return null;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                if (file.getAbsoluteFile()
                    .equals(skip)) {
                    continue;
                }
                Boolean found = scanDataFiles(file, skip, id);
                if (found == null || found.booleanValue()) {
                    return found;
                }
            } else if (file.getName()
                .endsWith(".dat")) {
                    try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
                        NBTTagCompound data = CompressedStreamTools.readCompressed(in);
                        if (data == null) {
                            return null;
                        }
                        if (mentions(data, id)) {
                            return Boolean.TRUE;
                        }
                    } catch (IOException unreadable) {
                        return null;
                    } catch (RuntimeException unreadable) {
                        return null;
                    }
                }
        }
        return Boolean.FALSE;
    }

    private static boolean mentions(NBTTagCompound tag, String id) {
        Set<String> keys = tag.func_150296_c();
        for (String key : keys) {
            if ("storeId".equals(key) && id.equals(tag.getString(key))) {
                return true;
            }
            NBTBase value = tag.getTag(key);
            if (value instanceof NBTTagCompound && mentions((NBTTagCompound) value, id)) {
                return true;
            }
            if (value instanceof NBTTagList) {
                NBTTagList list = (NBTTagList) value;
                if ((byte) list.func_150303_d() == 10) {
                    for (int i = 0; i < list.tagCount(); i++) {
                        if (mentions(list.getCompoundTagAt(i), id)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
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
