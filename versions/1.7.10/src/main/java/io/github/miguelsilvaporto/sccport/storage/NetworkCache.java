package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;

/**
 * Caches the topology of a network (nodes and connectors), never the contents of containers.
 * Dropped whenever a block or neighbour of the network changes, a chunk loads or unloads, or a
 * connector setting that affects order/filtering changes. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), {@code de/scc/calculator/network/NetworkCache.java}.
 */
public final class NetworkCache {

    private static final Map<NetworkView.Site, NetworkView> VIEWS = new HashMap<NetworkView.Site, NetworkView>();
    private static long hits;
    private static long misses;

    private NetworkCache() {}

    public static NetworkView view(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        NetworkView.Site site = new NetworkView.Site(world, x, y, z);
        NetworkView cached = VIEWS.get(site);
        if (cached != null) {
            hits++;
            cached.focus(x, y, z);
            return cached;
        }
        misses++;
        NetworkView view = NetworkScanner.scan(new WorldStorageWorld(world), x, y, z);
        view.focus(x, y, z);
        cache(view, site);
        SccStory.record(
            view,
            SccStory.Kind.NETWORK_BUILT,
            view.nodeCount(),
            view.storages()
                .size());
        return view;
    }

    public static NetworkView peek(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        return VIEWS.get(new NetworkView.Site(world, x, y, z));
    }

    public static void invalidate(World world) {
        invalidateKey(world, world == null ? 0 : dimensionOf(world));
    }

    /**
     * Drops only the cached networks that contain a node in the given chunk or have an asleep
     * link into it. Other networks of the same world stay cached.
     */
    public static void invalidateChunk(World world, int chunkX, int chunkZ) {
        if (world != null) {
            invalidateChunkKey(world, dimensionOf(world), chunkX, chunkZ);
        }
    }

    static NetworkView view(StorageWorld world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        NetworkView.Site site = new NetworkView.Site(world.worldKey(), x, y, z);
        NetworkView cached = VIEWS.get(site);
        if (cached != null) {
            hits++;
            cached.focus(x, y, z);
            return cached;
        }
        misses++;
        NetworkView view = NetworkScanner.scan(world, x, y, z);
        view.focus(x, y, z);
        cache(view, site);
        SccStory.record(
            view,
            SccStory.Kind.NETWORK_BUILT,
            view.nodeCount(),
            view.storages()
                .size());
        return view;
    }

    static NetworkView peek(StorageWorld world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        return VIEWS.get(new NetworkView.Site(world.worldKey(), x, y, z));
    }

    static void invalidate(StorageWorld world) {
        if (world != null) {
            invalidateKey(world.worldKey(), world.dimension());
        }
    }

    static void invalidateChunk(StorageWorld world, int chunkX, int chunkZ) {
        if (world != null) {
            invalidateChunkKey(world.worldKey(), world.dimension(), chunkX, chunkZ);
        }
    }

    private static void cache(NetworkView view, NetworkView.Site start) {
        for (NetworkView.Site site : view.sites()) {
            VIEWS.put(site, view);
        }
        VIEWS.putIfAbsent(start, view);
    }

    private static int dimensionOf(World world) {
        return world.provider == null ? 0 : world.provider.dimensionId;
    }

    /** Networks of other dimensions that a wireless link joins to this world have to be read again too. */
    private static void dropJoined(Object worldKey, int dimension, boolean anyChunk, int chunkX, int chunkZ) {
        Iterator<Map.Entry<NetworkView.Site, NetworkView>> iterator = VIEWS.entrySet()
            .iterator();
        NetworkView last = null;
        boolean drop = false;
        while (iterator.hasNext()) {
            Map.Entry<NetworkView.Site, NetworkView> entry = iterator.next();
            if (worldKey.equals(
                entry.getKey()
                    .worldKey())) {
                continue;
            }
            if (entry.getValue() != last) {
                last = entry.getValue();
                drop = last.reachesInto(worldKey, dimension, anyChunk, chunkX, chunkZ);
            }
            if (drop) {
                iterator.remove();
            }
        }
    }

    private static void invalidateKey(Object worldKey, int dimension) {
        if (worldKey == null || VIEWS.isEmpty()) {
            return;
        }
        dropJoined(worldKey, dimension, true, 0, 0);
        Iterator<Map.Entry<NetworkView.Site, NetworkView>> iterator = VIEWS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<NetworkView.Site, NetworkView> entry = iterator.next();
            if (worldKey.equals(
                entry.getKey()
                    .worldKey())) {
                SccStory.record(entry.getValue(), SccStory.Kind.NETWORK_CHANGED);
                iterator.remove();
            }
        }
    }

    private static void invalidateChunkKey(Object worldKey, int dimension, int chunkX, int chunkZ) {
        if (worldKey == null || VIEWS.isEmpty()) {
            return;
        }
        dropJoined(worldKey, dimension, false, chunkX, chunkZ);
        Set<NetworkView> dropped = Collections.newSetFromMap(new IdentityHashMap<NetworkView, Boolean>());
        Set<NetworkView> touched = Collections.newSetFromMap(new IdentityHashMap<NetworkView, Boolean>());
        for (Map.Entry<NetworkView.Site, NetworkView> entry : VIEWS.entrySet()) {
            NetworkView.Site site = entry.getKey();
            if (!worldKey.equals(site.worldKey())) {
                continue;
            }
            NetworkView view = entry.getValue();
            if (dropped.contains(view)) {
                continue;
            }
            if ((site.x() >> 4) == chunkX && (site.z() >> 4) == chunkZ) {
                dropped.add(view);
                continue;
            }
            if (touched.add(view) && touchesChunk(view, chunkX, chunkZ)) {
                dropped.add(view);
            }
        }
        if (dropped.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<NetworkView.Site, NetworkView>> iterator = VIEWS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<NetworkView.Site, NetworkView> entry = iterator.next();
            if (worldKey.equals(
                entry.getKey()
                    .worldKey())
                && dropped.contains(entry.getValue())) {
                iterator.remove();
            }
        }
        for (NetworkView view : dropped) {
            SccStory.record(view, SccStory.Kind.CHUNK_UNLOADED, chunkX, chunkZ);
        }
    }

    private static boolean touchesChunk(NetworkView view, int chunkX, int chunkZ) {
        return view.touchesChunk(chunkX, chunkZ);
    }

    /** A tile that has just saved changes tells the connector beside it; nothing is read here. */
    public static void noticeChanged(World world, int x, int y, int z, int tileX, int tileY, int tileZ) {
        if (world == null || world.isRemote) {
            return;
        }
        NetworkView view = VIEWS.get(new NetworkView.Site(world, x, y, z));
        if (view != null) {
            view.noticeAt(tileX, tileY, tileZ);
        }
    }

    /** One shared turn for every cached network in a server tick. */
    public static void tickServer() {
        if (VIEWS.isEmpty()) {
            return;
        }
        Set<NetworkView> views = Collections.newSetFromMap(new IdentityHashMap<NetworkView, Boolean>());
        for (NetworkView view : VIEWS.values()) {
            if (view != null) {
                views.add(view);
            }
        }
        for (NetworkView view : views) {
            view.tickServer();
        }
    }

    /**
     * Reacts to a neighbour change of a network block. A redstone pulse beside a cable changes no
     * network node and no storage, so the cached view is kept and no machine has to scan again.
     */
    public static void neighborChanged(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world == null || world.isRemote) {
            return;
        }
        if (neighbour != null && (NetworkBlocks.isNetworkBlock(neighbour) || neighbour.hasTileEntity())) {
            invalidate(world);
            return;
        }
        NetworkView view = VIEWS.get(new NetworkView.Site(world, x, y, z));
        if (view == null) {
            return;
        }
        Object worldKey = world;
        for (net.minecraftforge.common.util.ForgeDirection direction : net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
            int nx = x + direction.offsetX;
            int ny = y + direction.offsetY;
            int nz = z + direction.offsetZ;
            boolean wasSite = view.hasSite(worldKey, nx, ny, nz);
            boolean isSite = false;
            try {
                if (world.blockExists(nx, ny, nz)) {
                    isSite = NetworkBlocks.isNode(world.getBlock(nx, ny, nz), world.getBlockMetadata(nx, ny, nz));
                }
            } catch (RuntimeException ignored) {
                isSite = wasSite;
            }
            if (wasSite != isSite) {
                if (wasSite) {
                    SccStory.record(view, SccStory.Kind.NETWORK_SPLIT, x, y, z);
                } else {
                    SccStory.record(view, SccStory.Kind.NETWORK_CHANGED, x, y, z);
                }
                invalidate(world);
                return;
            }
        }
    }

    public static void clear() {
        VIEWS.clear();
        hits = 0L;
        misses = 0L;
    }

    /** Copies of the networks that are cached right now, one per distinct view. */
    public static List<NetworkView> snapshot() {
        Set<NetworkView> unique = Collections.newSetFromMap(new IdentityHashMap<NetworkView, Boolean>());
        for (NetworkView view : VIEWS.values()) {
            if (view != null) {
                unique.add(view);
            }
        }
        return new ArrayList<NetworkView>(unique);
    }

    public static long hits() {
        return hits;
    }

    public static long misses() {
        return misses;
    }
}
