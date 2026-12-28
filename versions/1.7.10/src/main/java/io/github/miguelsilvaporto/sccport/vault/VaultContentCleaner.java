package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
        String[] parts = name.split("\\.");
        if (parts.length != 3 || !file.isFile() || !oldEnough(file, now)) {
            return false;
        }
        String id = parts[0];
        long version;
        try {
            version = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (VaultContentWriter.contents(directory, id, version) != null) {
            return false;
        }
        if ("tmp".equals(parts[2])) {
            return move(directory, name);
        }
        if (!"dat".equals(parts[2]) || VaultContentClaims.known(directory, id)) {
            return false;
        }
        File mark = VaultContentFiles.keepFile(directory, id, version);
        if (mark.exists() && (mark.length() == 0L || !oldEnough(mark, now))) {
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
