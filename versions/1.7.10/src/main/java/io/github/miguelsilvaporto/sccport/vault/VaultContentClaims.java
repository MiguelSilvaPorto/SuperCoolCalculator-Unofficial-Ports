package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.world.World;

/**
 * One live owner per external vault content id in a world. Creative pick block, world edit or a
 * copied chunk can make a second tile point at the same id while the first is still alive; the
 * second gets a fresh id with its own copy of the file, so two vault blocks never share mutable
 * content and never write over each other.
 */
final class VaultContentClaims {

    private static final Map<World, Map<String, TileEntityVaultStorage>> CLAIMS = new WeakHashMap<World, Map<String, TileEntityVaultStorage>>();

    private VaultContentClaims() {}

    static synchronized String claim(World world, String wanted, TileEntityVaultStorage owner, File directory) {
        String id = wanted == null || wanted.isEmpty() ? UUID.randomUUID()
            .toString() : wanted;
        if (world == null) {
            return id;
        }
        Map<String, TileEntityVaultStorage> claims = CLAIMS.get(world);
        if (claims == null) {
            claims = new HashMap<String, TileEntityVaultStorage>();
            CLAIMS.put(world, claims);
        }
        TileEntityVaultStorage existing = claims.get(id);
        if (existing == null || existing == owner) {
            claims.put(id, owner);
            return id;
        }
        if (existing.isInvalid()) {
            claims.put(id, owner);
            return id;
        }
        String fresh = UUID.randomUUID()
            .toString();
        if (directory != null) {
            VaultContentFiles.copy(directory, id, fresh);
        }
        claims.put(fresh, owner);
        return fresh;
    }

    static synchronized void release(World world, String id, TileEntityVaultStorage owner) {
        if (world == null || id == null) {
            return;
        }
        Map<String, TileEntityVaultStorage> claims = CLAIMS.get(world);
        if (claims == null) {
            return;
        }
        if (claims.get(id) == owner) {
            claims.remove(id);
            if (claims.isEmpty()) {
                CLAIMS.remove(world);
            }
        }
    }

    static synchronized void clear() {
        CLAIMS.clear();
    }
}
