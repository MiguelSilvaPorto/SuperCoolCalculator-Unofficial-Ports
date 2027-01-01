package io.github.miguelsilvaporto.sccport.vault;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/**
 * Files for the contents of large vaults, {@code <world>/scc_vault/<id>.<version>.dat}. A chunk of more than one
 * megabyte is silently not saved by 1.7.10's RegionFile, so a large store cannot live in it.
 *
 * <p>
 * A finished file is never changed again: each save makes a new version with a name of its own, and the chunk or the
 * item names the version it means. So whatever the disk still refers to after a crash is there as it was. Which old
 * versions may go decides {@link VaultContentClaims}. Next to a version that was handed to something else than its
 * chunk (a dropped item, a mod that carries blocks) lies an empty {@code .keep}; such a version always stays.
 */
final class VaultContentFiles {

    static final String DIRECTORY = "scc_vault";
    /** Where the clean-up puts files; they are still found there. */
    static final String OLD = "old";
    static final int MAGIC = 0x53434356;
    static final int FORMAT = 2;
    /** Above this number of kinds a store always goes to its own file. */
    static final int INLINE_TYPE_LIMIT = 512;
    /** Compressed contents up to this size stay in the chunk, as long as the chunk has room for them. */
    static final int INLINE_COMPRESSED_LIMIT = 8 * 1024;
    /** What all vaults of one chunk may hold in it together; the chunk as a whole may not pass 1 MB. */
    static final int CHUNK_LIMIT = 256 * 1024;
    /** When no file can be written the contents go into the chunk after all, up to this size together. */
    static final int CHUNK_EMERGENCY_LIMIT = 640 * 1024;
    /** The largest a chunk may become when it has to carry the contents because no file could be written. */
    static final int CHUNK_FALLBACK_LIMIT = 960 * 1024;
    /** Small vaults compress in well under a millisecond; preparing them ahead only costs threads and files. */
    static final int PREPARE_MIN_KINDS = 64;
    private static final int TRIES = 3;

    private VaultContentFiles() {}

    static final class Loaded {

        final NBTTagCompound store;
        /** Another version than the one asked for, because that one is gone or broken. */
        final boolean recovered;
        /** The file is there but another program holds it: worth asking again. */
        final boolean busy;
        final long version;
        /** Position of the only vault that may add versions under this id; null in files of the first format. */
        final String owner;

        Loaded(NBTTagCompound store, boolean recovered, boolean busy, long version, String owner) {
            this.store = store;
            this.recovered = recovered;
            this.busy = busy;
            this.version = version;
            this.owner = owner;
        }
    }

    /** The uncompressed first lines of a file: enough to know whom it belongs to. */
    static final class Header {

        final String owner;
        final String id;
        final long version;

        Header(String owner, String id, long version) {
            this.owner = owner;
            this.id = id;
            this.version = version;
        }
    }

    /** Large contents have to be written quickly; the files get a little larger for it. */
    private static final class FastGzip extends GZIPOutputStream {

        FastGzip(OutputStream out) throws IOException {
            super(out, 1 << 14);
            def.setLevel(Deflater.BEST_SPEED);
        }
    }

    private static final class BusyException extends IOException {

        private static final long serialVersionUID = 1L;

        BusyException(IOException cause) {
            super(cause);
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
            return root == null ? null : new File(root, DIRECTORY);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.VAULT,
                "Vault file location could not be read",
                ignored);
            return null;
        }
    }

    static File file(File directory, String id, long version) {
        return new File(directory, id + "." + version + ".dat");
    }

    static File keepFile(File directory, String id, long version) {
        return new File(directory, id + "." + version + ".keep");
    }

    /** The version in the name of a file of this id, or -1. */
    static long versionOf(String name, String id) {
        if (!name.startsWith(id + ".") || !name.endsWith(".dat") || name.length() < id.length() + 6) {
            return -1L;
        }
        try {
            return Long.parseLong(name.substring(id.length() + 1, name.length() - 4));
        } catch (NumberFormatException other) {
            return -1L;
        }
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

    static boolean exists(File directory, String id, long version) {
        return file(directory, id, version).exists() || file(new File(directory, OLD), id, version).exists();
    }

    /** Whether a file of this name can be made now: asked before the block of a vault goes. */
    static boolean canWrite(File directory, String id, long version, long estimatedBytes) {
        File temp = temp(directory, id, version);
        for (int attempt = 0; attempt < TRIES; attempt++) {
            if (attempt > 0) {
                pause(attempt);
            }
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
                continue;
            }
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(0);
            } catch (IOException e) {
                continue;
            }
            temp.delete();
            return directory.getUsableSpace() > estimatedBytes;
        }
        return false;
    }

    private static File temp(File directory, String id, long version) {
        return new File(directory, id + "." + version + ".tmp");
    }

    /** Packs the compressed body of a version off the server thread. */
    static byte[] pack(VaultStoreSnapshot contents) {
        try {
            NBTTagCompound root = new NBTTagCompound();
            root.setTag("store", contents.toTag());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            GZIPOutputStream packed = new FastGzip(bytes);
            DataOutputStream body = new DataOutputStream(new BufferedOutputStream(packed, 1 << 16));
            CompressedStreamTools.write(root, body);
            body.flush();
            packed.finish();
            return bytes.toByteArray();
        } catch (IOException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Writes one version, trying a few times: on Windows a virus scanner or a backup may hold the file for a moment.
     */
    static boolean write(File directory, String id, long version, String owner, VaultStoreSnapshot contents) {
        return writeAttempts(directory, id, version, owner, contents, null);
    }

    /** Writes a version whose compressed body was prepared off the server thread. */
    static boolean writePrepared(File directory, String id, long version, String owner, byte[] produced) {
        return writeAttempts(directory, id, version, owner, null, produced);
    }

    private static boolean writeAttempts(File directory, String id, long version, String owner,
        VaultStoreSnapshot contents, byte[] produced) {
        IOException last = null;
        for (int attempt = 0; attempt < TRIES; attempt++) {
            if (attempt > 0) {
                pause(attempt);
            }
            try {
                writeOnce(directory, id, version, owner, contents, produced);
                return true;
            } catch (IOException e) {
                last = e;
            }
        }
        VaultContentWriter.failed(id, last);
        return false;
    }

    private static void pause(int attempt) {
        try {
            Thread.sleep(10L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        }
    }

    private static void writeOnce(File directory, String id, long version, String owner, VaultStoreSnapshot contents,
        byte[] produced) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("no folder " + directory);
        }
        File target = file(directory, id, version);
        if (target.exists()) {
            throw new IOException("exists already: " + target);
        }
        File temp = temp(directory, id, version);
        try (FileOutputStream file = new FileOutputStream(temp)) {
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(file, 1 << 16));
            out.writeInt(MAGIC);
            out.writeInt(FORMAT);
            out.writeUTF(owner);
            out.writeUTF(id);
            out.writeLong(version);
            if (produced != null) {
                out.write(produced);
            } else {
                NBTTagCompound root = new NBTTagCompound();
                root.setTag("store", contents.toTag());
                GZIPOutputStream packed = new FastGzip(out);
                DataOutputStream body = new DataOutputStream(new BufferedOutputStream(packed, 1 << 16));
                CompressedStreamTools.write(root, body);
                body.flush();
                packed.finish();
            }
            out.flush();
            file.getFD()
                .sync();
        }
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temp.toPath(), target.toPath());
        }
    }

    /** Marks a version that somebody else than the chunk of its vault refers to from now on. */
    static void keep(File directory, String id, long version) {
        File mark = keepFile(directory, id, version);
        try {
            if (directory.isDirectory() || directory.mkdirs()) {
                mark.createNewFile();
            }
        } catch (IOException e) {
            VaultContentWriter.failed(id, e);
        }
    }

    /**
     * Reads exactly the version asked for from either format. Only when that file is gone or broken the nearest older
     * one is taken from either format, then the nearest newer one, and {@link Loaded#recovered} says so: this may
     * never happen silently.
     */
    static Loaded load(File directory, String id, long version) {
        if (directory == null || id == null || id.isEmpty()) {
            return new Loaded(null, false, false, -1L, null);
        }
        try {
            if (version >= 0L) {
                Loaded exact = read(find(directory, id, version), version, false);
                if (exact != null) {
                    return exact;
                }
            }
            Map<Long, Loaded> old = oldFormatFiles(directory, id);
            if (version >= 0L) {
                Loaded exactOld = old.get(Long.valueOf(version));
                if (exactOld != null) {
                    return new Loaded(exactOld.store, false, false, exactOld.version, null);
                }
            }
            Set<Long> fresh = new TreeSet<Long>();
            collect(directory, id, fresh);
            collect(new File(directory, OLD), id, fresh);
            TreeSet<Long> all = new TreeSet<Long>(fresh);
            all.addAll(old.keySet());
            for (Long other : all.descendingSet()) {
                if (version < 0L || other.longValue() < version) {
                    Loaded found = readCandidate(directory, id, old, fresh, other.longValue());
                    if (found != null) {
                        return found;
                    }
                }
            }
            for (Long other : all) {
                if (version >= 0L && other.longValue() > version) {
                    Loaded found = readCandidate(directory, id, old, fresh, other.longValue());
                    if (found != null) {
                        return found;
                    }
                }
            }
            return new Loaded(null, false, false, -1L, null);
        } catch (BusyException e) {
            return new Loaded(null, false, true, -1L, null);
        }
    }

    private static Loaded readCandidate(File directory, String id, Map<Long, Loaded> old, Set<Long> fresh, long version)
        throws BusyException {
        Long key = Long.valueOf(version);
        if (fresh.contains(key)) {
            Loaded newer = read(find(directory, id, version), version, true);
            if (newer != null) {
                return newer;
            }
        }
        Loaded older = old.get(key);
        return older == null ? null : new Loaded(older.store, true, false, older.version, null);
    }

    private static void collect(File directory, String id, Set<Long> found) {
        String[] names = directory.list();
        if (names == null) {
            return;
        }
        for (String name : names) {
            long version = versionOf(name, id);
            if (version >= 0L) {
                found.add(Long.valueOf(version));
            }
        }
    }

    /** The file of a version, brought back when the clean-up had moved it away. */
    private static File find(File directory, String id, long version) {
        File file = file(directory, id, version);
        if (!file.exists()) {
            File old = file(new File(directory, OLD), id, version);
            if (old.exists()) {
                try {
                    Files.move(old.toPath(), file.toPath());
                } catch (IOException e) {
                    return old;
                }
            }
        }
        return file;
    }

    private static DataInputStream open(File file) throws BusyException {
        IOException last = null;
        for (int attempt = 0; attempt < TRIES; attempt++) {
            if (attempt > 0) {
                pause(attempt);
            }
            try {
                return new DataInputStream(new BufferedInputStream(new FileInputStream(file), 1 << 16));
            } catch (IOException e) {
                last = e;
            }
        }
        throw new BusyException(last);
    }

    private static Loaded read(File file, long version, boolean recovered) throws BusyException {
        if (!file.isFile()) {
            return null;
        }
        try (DataInputStream in = open(file)) {
            Header header = header(in);
            if (header == null) {
                return null;
            }
            GZIPInputStream packed = new GZIPInputStream(in, 1 << 14);
            DataInputStream body = new DataInputStream(new BufferedInputStream(packed, 1 << 16));
            NBTTagCompound root = CompressedStreamTools.read(body);
            while (body.read() >= 0) {
                // The check sum stands at the very end.
            }
            return root.hasKey("store", 10)
                ? new Loaded(root.getCompoundTag("store"), recovered, false, version, header.owner)
                : null;
        } catch (BusyException e) {
            throw e;
        } catch (IOException broken) {
            return null;
        } catch (RuntimeException broken) {
            return null;
        } catch (LinkageError broken) {
            // The game wraps a broken tag into a crash report, which cannot be made everywhere.
            return null;
        }
    }

    private static Header header(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC || in.readInt() != FORMAT) {
            return null;
        }
        return new Header(in.readUTF(), in.readUTF(), in.readLong());
    }

    /** Whom a file belongs to, without reading its contents; null when that cannot be said. */
    static Header header(File file) {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            return header(in);
        } catch (IOException e) {
            return null;
        }
    }

    /** The file of an old-format name, brought back when the clean-up had moved it away. */
    private static File oldFormatFile(File directory, String id, String ending) {
        File file = new File(directory, id + ending);
        if (file.isFile()) {
            return file;
        }
        File old = new File(new File(directory, OLD), id + ending);
        if (old.isFile()) {
            try {
                Files.move(old.toPath(), file.toPath());
                return file;
            } catch (IOException e) {
                return old;
            }
        }
        return file;
    }

    /** Files of the first format, {@code <id>.dat} with the version before it as {@code .bak}. */
    private static Map<Long, Loaded> oldFormatFiles(File directory, String id) throws BusyException {
        Map<Long, Loaded> found = new TreeMap<Long, Loaded>();
        for (String ending : new String[] { ".dat", ".dat.bak" }) {
            File file = oldFormatFile(directory, id, ending);
            if (!file.isFile()) {
                continue;
            }
            try (DataInputStream in = open(file)) {
                NBTTagCompound root = CompressedStreamTools.readCompressed(in);
                if (root == null || root.getInteger("format") != 1
                    || !root.hasKey("store", 10)
                    || !root.hasKey("version")) {
                    continue;
                }
                long version = root.getLong("version");
                Long key = Long.valueOf(version);
                if (!found.containsKey(key)) {
                    found.put(key, new Loaded(root.getCompoundTag("store"), false, false, version, null));
                }
            } catch (BusyException e) {
                throw e;
            } catch (IOException broken) {
                continue;
            } catch (RuntimeException broken) {
                continue;
            }
        }
        return found;
    }
}
