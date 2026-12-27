package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/**
 * Per-world files for the contents of large vaults. Chunk NBT over about one megabyte compressed
 * is silently dropped by 1.7.10's RegionFile, so a large store lives in
 * {@code <world>/scc_vault/<id>.dat} with a temporary file written first, the previous good file
 * kept as {@code .dat.bak}, and the new file moved into place last. A damaged file is never
 * deleted or overwritten by a damaged vault; it is reported and the vault refuses work.
 */
final class VaultContentFiles {

    static final String DIRECTORY = "scc_vault";
    static final int FORMAT = 1;
    /** Above this number of kinds a store always goes to its own file. */
    static final int INLINE_TYPE_LIMIT = 512;
    /** Compressed NBT at or below this size stays safely inside the chunk. */
    static final int INLINE_COMPRESSED_LIMIT = 60 * 1024;

    private VaultContentFiles() {}

    static final class Loaded {

        final NBTTagCompound store;
        final boolean recovered;
        final boolean damaged;
        final long version;

        Loaded(NBTTagCompound store, boolean recovered, boolean damaged, long version) {
            this.store = store;
            this.recovered = recovered;
            this.damaged = damaged;
            this.version = version;
        }
    }

    static File directory(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        try {
            if (world.getSaveHandler() == null) {
                return null;
            }
            File root = world.getSaveHandler()
                .getWorldDirectory();
            if (root == null) {
                return null;
            }
            return new File(root, DIRECTORY);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static File mainFile(File directory, String id) {
        return new File(directory, id + ".dat");
    }

    static File backupFile(File directory, String id) {
        return new File(directory, id + ".dat.bak");
    }

    static int compressedSize(NBTTagCompound store) {
        if (store == null) {
            return 0;
        }
        NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag("BlockEntityTag", store);
        try {
            return CompressedStreamTools.compress(wrapper).length;
        } catch (IOException e) {
            return Integer.MAX_VALUE;
        } catch (RuntimeException e) {
            return Integer.MAX_VALUE;
        }
    }

    static boolean shouldExternalize(VaultItemStore store, NBTTagCompound storeTag) {
        if (store == null) {
            return false;
        }
        if (store.types() > INLINE_TYPE_LIMIT) {
            return true;
        }
        return compressedSize(storeTag) > INLINE_COMPRESSED_LIMIT;
    }

    /**
     * Safe write: complete temporary file first, keep the previous main as the backup, then move
     * the temporary file into place. A crash before the last move leaves either the old main or
     * the backup readable; the temporary file is only an incomplete new copy.
     */
    static boolean write(File directory, String id, NBTTagCompound store, long version) {
        if (directory == null || id == null || id.isEmpty() || store == null) {
            return false;
        }
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            return false;
        }
        File main = mainFile(directory, id);
        File backup = backupFile(directory, id);
        File temp = new File(directory, id + ".dat.tmp");
        try {
            NBTTagCompound root = new NBTTagCompound();
            root.setInteger("format", FORMAT);
            root.setString("id", id);
            root.setLong("version", version);
            root.setTag("store", store);
            byte[] bytes = CompressedStreamTools.compress(root);
            if (bytes == null || bytes.length == 0) {
                return false;
            }
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(bytes);
                out.flush();
                try {
                    out.getFD()
                        .sync();
                } catch (IOException ignored) {
                    // Best effort on file systems that do not expose fsync.
                }
            } finally {
                out.close();
            }
            if (main.exists() && main.length() > 0L) {
                Files.move(main.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(
                    temp.toPath(),
                    main.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp.toPath(), main.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static Loaded load(File directory, String id) {
        return load(directory, id, -1L);
    }

    /**
     * Loads the newest valid copy. If the chunk being loaded carries a version (the last save
     * that committed its chunk tag) and the main file is newer than that version, the matching
     * backup is used instead: this is the crash window between replacing the file and committing
     * the chunk, where the chunk on disk still describes the previous state. A valid newer main
     * is left untouched in that case.
     */
    static Loaded load(File directory, String id, long expectedVersion) {
        if (directory == null || id == null || id.isEmpty()) {
            return new Loaded(null, false, true, -1L);
        }
        File main = mainFile(directory, id);
        File backup = backupFile(directory, id);
        Valid mainValid = readValid(main);
        Valid backupValid = readValid(backup);
        if (mainValid != null) {
            if (expectedVersion < 0L || mainValid.version <= expectedVersion) {
                return new Loaded(mainValid.store, false, false, mainValid.version);
            }
            if (backupValid != null && backupValid.version <= expectedVersion) {
                repairMain(backup, main);
                return new Loaded(backupValid.store, true, false, backupValid.version);
            }
            return new Loaded(mainValid.store, false, false, mainValid.version);
        }
        if (backupValid != null) {
            repairMain(backup, main);
            return new Loaded(backupValid.store, true, false, backupValid.version);
        }
        return new Loaded(null, false, true, -1L);
    }

    private static final class Valid {

        final NBTTagCompound store;
        final long version;

        Valid(NBTTagCompound store, long version) {
            this.store = store;
            this.version = version;
        }
    }

    private static Valid readValid(File file) {
        if (file == null || !file.isFile() || file.length() <= 0L) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            NBTTagCompound root = CompressedStreamTools.readCompressed(in);
            if (root == null || !root.hasKey("format", 3) || root.getInteger("format") != FORMAT) {
                return null;
            }
            if (!root.hasKey("store", 10)) {
                return null;
            }
            NBTTagCompound store = root.getCompoundTag("store");
            if (store == null || !store.hasKey("entries", 9) && !store.hasKey("items", 9)) {
                return null;
            }
            long version = root.hasKey("version", 4) ? root.getLong("version") : 0L;
            return new Valid(store, version);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void repairMain(File backup, File main) {
        try {
            Files.copy(backup.toPath(), main.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {
            // The backup itself remains the last good copy.
        }
    }

    /** Copies a valid store file to a new id; used when two vaults would otherwise share one file. */
    static boolean copy(File directory, String fromId, String toId) {
        if (directory == null || fromId == null || toId == null || fromId.equals(toId)) {
            return false;
        }
        Loaded loaded = load(directory, fromId);
        if (loaded.store == null) {
            return false;
        }
        return write(directory, toId, loaded.store, loaded.version);
    }
}
