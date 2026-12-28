package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.World;

/**
 * Who may write under which id, and which old versions may go.
 *
 * <p>
 * An id belongs to one place, a position in a dimension, for ever; the place is written into its files. A vault that
 * finds itself somewhere else with that id (a placed item, a copied or carried block) keeps the contents and takes a
 * new id with its next save. So two vaults never write under one id, loaded at the same time or not, in one dimension
 * or in two. The claims are per folder, since all dimensions of a game share it.
 */
final class VaultContentClaims {

    /** Versions kept behind the one the chunk on the disk refers to, against a broken file or a running backup. */
    private static final int BEHIND = 2;
    /** Only above this many versions the chunk on the disk is asked. */
    private static final int CHECK_ABOVE = 8;

    private static final class Claim {

        final String place;
        /** The loaded vault that goes on under this id. */
        WeakReference<TileEntityVaultStorage> holder;
        long last;
        /** Versions made or loaded since the server started that only the chunk of the vault can refer to. */
        final List<Long> versions = new ArrayList<Long>();

        Claim(String place) {
            this.place = place;
        }
    }

    private static final Map<String, Claim> CLAIMS = new HashMap<String, Claim>();
    private static final Map<World, Map<Long, long[]>> CHUNK_BYTES = new WeakHashMap<World, Map<Long, long[]>>();

    private VaultContentClaims() {}

    private static String name(File directory, String id) {
        return directory.getAbsolutePath() + "|" + id;
    }

    static String place(World world, int x, int y, int z) {
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        String folder = world.provider == null ? null : world.provider.getSaveFolder();
        return dimension + "," + x + "," + y + "," + z + "," + (folder == null ? "" : folder);
    }

    /**
     * True when this vault may go on under this id, whose file names {@code owner}. Not when another loaded one does:
     * a tag copied together with its position makes the copy look as if it stood at the place of the first. To be
     * refused costs only a file more.
     */
    static synchronized boolean claim(File directory, String id, String owner, String place, long version,
        TileEntityVaultStorage vault) {
        if (!place.equals(owner)) {
            return false;
        }
        Claim claim = CLAIMS.get(name(directory, id));
        if (claim == null) {
            claim = new Claim(place);
            CLAIMS.put(name(directory, id), claim);
        }
        TileEntityVaultStorage holder = claim.holder == null ? null : claim.holder.get();
        // One of another world object belongs to a world that was closed: a dimension is loaded only once.
        if (holder != null && holder != vault && !holder.isInvalid() && holder.getWorldObj() == vault.getWorldObj()) {
            return false;
        }
        claim.holder = new WeakReference<TileEntityVaultStorage>(vault);
        if (!claim.versions.contains(version)) {
            claim.versions.add(version);
        }
        claim.last = Math.max(claim.last, version);
        return true;
    }

    /** A number no file of this id has or had. */
    static synchronized long next(File directory, String id, String place, TileEntityVaultStorage vault) {
        Claim claim = CLAIMS.get(name(directory, id));
        if (claim == null) {
            claim = new Claim(place);
            claim.holder = new WeakReference<TileEntityVaultStorage>(vault);
            CLAIMS.put(name(directory, id), claim);
        }
        long version = Math.max(claim.last + 1L, System.currentTimeMillis());
        while (VaultContentFiles.exists(directory, id, version)) {
            version++;
        }
        claim.last = version;
        return version;
    }

    /** The vault left with its chunk; whoever is loaded at its place later goes on. */
    static synchronized void release(File directory, String id, TileEntityVaultStorage vault) {
        Claim claim = CLAIMS.get(name(directory, id));
        if (claim != null && claim.holder != null && claim.holder.get() == vault) {
            claim.holder = null;
        }
    }

    static synchronized boolean known(File directory, String id) {
        return CLAIMS.containsKey(name(directory, id));
    }

    /**
     * After a save: deletes versions that nobody can refer to any more. What the chunk refers to is read from the
     * region file itself, because a queued chunk may still get lost; that version, everything newer and two older
     * ones stay, as does everything ever handed out to something else.
     */
    static synchronized void written(File directory, String id, long version) {
        Claim claim = CLAIMS.get(name(directory, id));
        if (claim == null) {
            return;
        }
        claim.versions.add(version);
        if (claim.versions.size() <= CHECK_ABOVE) {
            return;
        }
        long saved = VaultSavedChunks.savedVersion(directory, claim.place, id);
        if (saved < 0L) {
            return;
        }
        List<Long> older = new ArrayList<Long>();
        for (Long each : claim.versions) {
            if (each < saved && !VaultContentWriter.stuck(directory, id, each)) {
                older.add(each);
            }
        }
        Collections.sort(older);
        for (int i = 0; i < older.size() - BEHIND; i++) {
            long each = older.get(i);
            if (VaultContentFiles.keepFile(directory, id, each)
                .exists()
                || VaultContentFiles.file(directory, id, each)
                    .delete()
                || !VaultContentFiles.exists(directory, id, each)) {
                claim.versions.remove(Long.valueOf(each));
            }
        }
    }

    /** Notes what a vault holds inside its chunk and returns what all of them hold there now. */
    static synchronized long chunkBytes(World world, int chunkX, int chunkZ, long change) {
        if (world == null) {
            return 0L;
        }
        Map<Long, long[]> chunks = CHUNK_BYTES.get(world);
        if (chunks == null) {
            chunks = new HashMap<Long, long[]>();
            CHUNK_BYTES.put(world, chunks);
        }
        Long chunk = Long.valueOf((long) chunkX << 32 ^ chunkZ & 0xffffffffL);
        long[] bytes = chunks.get(chunk);
        if (bytes == null) {
            if (change == 0L) {
                return 0L;
            }
            bytes = new long[1];
            chunks.put(chunk, bytes);
        }
        bytes[0] = Math.max(0L, bytes[0] + change);
        if (bytes[0] == 0L) {
            chunks.remove(chunk);
        }
        return bytes[0];
    }

    static synchronized void clear() {
        CLAIMS.clear();
        CHUNK_BYTES.clear();
    }
}
