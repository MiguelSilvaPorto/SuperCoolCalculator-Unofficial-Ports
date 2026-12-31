/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Temporary target-chunk lease rule (task requirement); no 1.7.3 equivalent (the original always
 * loaded the target chunk through ServerLevel.getChunk and never released it on failure).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;

/**
 * Records whether a target chunk was already loaded before a wormhole checks its landing spot.
 * A chunk loaded only for the check is queued for unload again when the check/travel fails.
 * A successful travel keeps it loaded (the player now stands in it).
 */
public final class WormholeChunkLease {

    private final World world;
    private final int chunkX;
    private final int chunkZ;
    private final boolean wasLoaded;
    private boolean released;

    private WormholeChunkLease(World world, int chunkX, int chunkZ, boolean wasLoaded) {
        this.world = world;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.wasLoaded = wasLoaded;
    }

    /** Loads the target chunk when needed and records whether that was new. */
    public static WormholeChunkLease acquire(World world, int blockX, int blockZ) {
        if (world == null || world.isRemote || world.provider == null) {
            return new WormholeChunkLease(world, blockX >> 4, blockZ >> 4, true);
        }
        int cx = blockX >> 4;
        int cz = blockZ >> 4;
        boolean loaded;
        try {
            loaded = world.blockExists(blockX, 64, blockZ);
        } catch (Throwable ignored) {
            return new WormholeChunkLease(world, cx, cz, true);
        }
        if (!loaded) {
            try {
                world.getChunkFromChunkCoords(cx, cz);
            } catch (Throwable ignored) {
                return new WormholeChunkLease(world, cx, cz, true);
            }
        }
        return new WormholeChunkLease(world, cx, cz, loaded);
    }

    public boolean wasLoaded() {
        return wasLoaded;
    }

    public boolean released() {
        return released;
    }

    public int chunkX() {
        return chunkX;
    }

    public int chunkZ() {
        return chunkZ;
    }

    /** Releases a chunk that this lease loaded; already loaded chunks are never unloaded. */
    public void release() {
        if (released || wasLoaded || world == null || world.isRemote) {
            return;
        }
        released = true;
        try {
            IChunkProvider provider = world.getChunkProvider();
            if (provider instanceof ChunkProviderServer) {
                ChunkProviderServer server = (ChunkProviderServer) provider;
                server.unloadChunksIfNotNearSpawn(chunkX, chunkZ);
                server.unloadQueuedChunks();
            }
        } catch (Throwable ignored) {
            // A test/fake world without a real chunk provider simply has nothing to unload.
        }
    }
}
