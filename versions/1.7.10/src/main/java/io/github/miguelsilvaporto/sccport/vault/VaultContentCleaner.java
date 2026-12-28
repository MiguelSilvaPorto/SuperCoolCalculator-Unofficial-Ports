package io.github.miguelsilvaporto.sccport.vault;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Puts files of vaults that are gone into {@code scc_vault/old}, one per second after a start. A file goes only when
 * it is at least 30 days old and nothing can refer to it: no vault loaded since the start, not the saved chunk of its
 * place, and no item or carried block that was not placed again at least 30 days ago. Everything that cannot be told
 * for sure stays. Nothing is deleted, and a file in the folder is still found if something asks for it after all.
 */
final class VaultContentCleaner {

    static final long AGE_MILLIS = 30L * 24L * 60L * 60L * 1000L;
    private static final int TICKS_PER_FILE = 20;

    private static File directory;
    private static List<String> left;
    private static int ticks;

    private VaultContentCleaner() {}

    static void start(File folder) {
        directory = folder;
        String[] names = folder == null ? null : folder.list();
        left = names == null ? null : new ArrayList<String>(Arrays.asList(names));
    }

    static void stop() {
        directory = null;
        left = null;
    }

    static void tick() {
        if (left == null || ++ticks % TICKS_PER_FILE != 0) {
            return;
        }
        long now = System.currentTimeMillis();
        while (!left.isEmpty()) {
            String name = left.remove(left.size() - 1);
            if (oldEnough(new File(directory, name), now)) {
                clean(directory, name, now);
                return;
            }
        }
        left = null;
    }

    private static boolean oldEnough(File file, long now) {
        long changed = file.lastModified();
        return changed > 0L && now - changed >= AGE_MILLIS;
    }

    /** Moves one file away when nothing can refer to it; returns whether it went. */
    static boolean clean(File directory, String name, long now) {
        File file = new File(directory, name);
        if (!file.isFile() || !oldEnough(file, now)) {
            return false;
        }
        String[] parts = name.split("\\.");
        if (parts.length == 3) {
            if ("dat".equals(parts[2])) {
                long version = parseVersion(parts[1]);
                return version >= 0L && cleanVersioned(directory, name, file, parts[0], version);
            }
            if ("tmp".equals(parts[2])) {
                if ("dat".equals(parts[1])) {
                    return move(directory, name); // old format temporary file, never read
                }
                long version = parseVersion(parts[1]);
                if (version < 0L || VaultContentWriter.contents(directory, parts[0], version) != null) {
                    return false;
                }
                return move(directory, name);
            }
            if ("bak".equals(parts[2]) && "dat".equals(parts[1])) {
                return cleanOldFormat(directory, name, file, parts[0]);
            }
            return false;
        }
        if (parts.length == 2 && "dat".equals(parts[1])) {
            return cleanOldFormat(directory, name, file, parts[0]);
        }
        return false;
    }

    private static long parseVersion(String text) {
        try {
            long version = Long.parseLong(text);
            return version < 0L ? -1L : version;
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static boolean cleanVersioned(File directory, String name, File file, String id, long version) {
        if (VaultContentWriter.contents(directory, id, version) != null) {
            return false;
        }
        if (VaultContentClaims.known(directory, id)) {
            return false;
        }
        File mark = VaultContentFiles.keepFile(directory, id, version);
        if (mark.exists()) {
            return false;
        }
        VaultContentFiles.Header header = VaultContentFiles.header(file);
        List<Long> saved = header == null ? null : VaultSavedChunks.savedVersions(directory, header.owner, id);
        if (saved == null || saved.contains(version)) {
            return false;
        }
        for (Long used : saved) {
            if (used > version && !anyBetween(directory, id, version, used)) {
                return false; // the last good one before the one in use
            }
        }
        if (mark.exists()) {
            move(directory, mark.getName());
        }
        return move(directory, name);
    }

    /**
     * The first format had no owner place; its version is inside the file. It goes only when no loaded vault, no
     * item mark, and no saved chunk or file of the world can name its id; when any of that cannot be read it stays.
     */
    private static boolean cleanOldFormat(File directory, String name, File file, String id) {
        if (VaultContentClaims.known(directory, id)) {
            return false;
        }
        long version = oldVersion(file);
        if (version < 0L) {
            return false;
        }
        for (String sibling : new String[] { ".dat", ".dat.bak" }) {
            File other = new File(directory, id + sibling);
            if (other.isFile() && !other.equals(file) && oldVersion(other) < 0L) {
                return false;
            }
        }
        if (VaultContentWriter.contents(directory, id, version) != null) {
            return false;
        }
        File mark = VaultContentFiles.keepFile(directory, id, version);
        if (mark.exists()) {
            return false;
        }
        Boolean referenced = VaultSavedChunks.referencedBySavedData(directory, id);
        if (referenced == null || referenced.booleanValue()) {
            return false;
        }
        if (mark.exists()) {
            move(directory, mark.getName());
        }
        return move(directory, name);
    }

    private static long oldVersion(File file) {
        if (!file.isFile() || file.length() <= 0L) {
            return -1L;
        }
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            NBTTagCompound root = CompressedStreamTools.readCompressed(in);
            if (root == null || root.getInteger("format") != 1
                || !root.hasKey("store", 10)
                || !root.hasKey("version")) {
                return -1L;
            }
            return root.getLong("version");
        } catch (IOException unreadable) {
            return -1L;
        } catch (RuntimeException unreadable) {
            return -1L;
        }
    }

    private static boolean anyBetween(File directory, String id, long low, long high) {
        String[] names = directory.list();
        if (names != null) {
            for (String name : names) {
                long version = VaultContentFiles.versionOf(name, id);
                if (version > low && version < high) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean move(File directory, String name) {
        File old = new File(directory, VaultContentFiles.OLD);
        try {
            if (!old.isDirectory() && !old.mkdirs()) {
                return false;
            }
            Files.move(
                new File(directory, name).toPath(),
                new File(old, name).toPath(),
                StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            SccPort.LOG.warn("Could not move the unused vault file {}: {}", name, e.toString());
            return false;
        }
    }

    /** A vault file that was ever named by a dropped or copied item; the clean-up never moves it. */
    static final class Kept {

        final String name;
        final long ageDays;
        final long sizeKb;

        Kept(String name, long ageDays, long sizeKb) {
            this.name = name;
            this.ageDays = ageDays;
            this.sizeKb = sizeKb;
        }
    }

    /** Files that stay because a dropped or copied item may still name them, in name order. */
    static List<Kept> kept(File directory) {
        List<Kept> result = new ArrayList<Kept>();
        if (directory == null) {
            return result;
        }
        String[] names = directory.list();
        if (names == null) {
            return result;
        }
        long now = System.currentTimeMillis();
        for (String name : names) {
            if (!name.endsWith(".keep")) {
                continue;
            }
            String core = name.substring(0, name.length() - 5);
            int dot = core.lastIndexOf('.');
            if (dot <= 0) {
                continue;
            }
            long version = parseVersion(core.substring(dot + 1));
            if (version < 0L) {
                continue;
            }
            String id = core.substring(0, dot);
            File file = VaultContentFiles.file(directory, id, version);
            if (!file.isFile()) {
                file = oldFormatFile(directory, id, version);
            }
            if (file == null || !file.isFile()) {
                continue;
            }
            long changed = file.lastModified();
            long ageDays = changed > 0L ? Math.max(0L, now - changed) / (24L * 3600L * 1000L) : 0L;
            long sizeKb = (file.length() + 1023L) / 1024L;
            result.add(new Kept(file.getName(), ageDays, sizeKb));
        }
        result.sort((first, second) -> first.name.compareTo(second.name));
        return result;
    }

    private static File oldFormatFile(File directory, String id, long version) {
        for (String ending : new String[] { ".dat", ".dat.bak" }) {
            File file = new File(directory, id + ending);
            if (file.isFile() && oldVersion(file) == version) {
                return file;
            }
        }
        return null;
    }

    /** Files in use, their size in KB, files put away and their size in KB. */
    static long[] count(File directory) {
        long[] result = new long[4];
        if (directory != null) {
            count(directory, result, 0);
            count(new File(directory, VaultContentFiles.OLD), result, 2);
        }
        return result;
    }

    private static void count(File folder, long[] result, int at) {
        File[] files = folder.listFiles();
        if (files == null) {
            return;
        }
        long bytes = 0L;
        for (File file : files) {
            if (file.getName()
                .endsWith(".dat")) {
                result[at]++;
                bytes += file.length();
            }
        }
        result[at + 1] = (bytes + 1023L) / 1024L;
    }
}
