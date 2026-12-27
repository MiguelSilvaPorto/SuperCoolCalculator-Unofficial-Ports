package io.github.miguelsilvaporto.sccport.storage;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.world.World;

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
            return cached;
        }
        misses++;
        NetworkView view = NetworkScanner.scan(new WorldStorageWorld(world), x, y, z);
        cache(view, site);
        return view;
    }

    public static NetworkView peek(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        return VIEWS.get(new NetworkView.Site(world, x, y, z));
    }

    public static void invalidate(World world) {
        invalidateKey(world);
    }

    static NetworkView view(StorageWorld world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        NetworkView.Site site = new NetworkView.Site(world.worldKey(), x, y, z);
        NetworkView cached = VIEWS.get(site);
        if (cached != null) {
            hits++;
            return cached;
        }
        misses++;
        NetworkView view = NetworkScanner.scan(world, x, y, z);
        cache(view, site);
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
            invalidateKey(world.worldKey());
        }
    }

    private static void cache(NetworkView view, NetworkView.Site start) {
        for (NetworkView.Site site : view.sites()) {
            VIEWS.put(site, view);
        }
        VIEWS.putIfAbsent(start, view);
    }

    private static void invalidateKey(Object worldKey) {
        if (worldKey == null || VIEWS.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<NetworkView.Site, NetworkView>> iterator = VIEWS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<NetworkView.Site, NetworkView> entry = iterator.next();
            if (worldKey.equals(
                entry.getKey()
                    .worldKey())) {
                iterator.remove();
            }
        }
    }

    public static void clear() {
        VIEWS.clear();
        hits = 0L;
        misses = 0L;
    }

    public static long hits() {
        return hits;
    }

    public static long misses() {
        return misses;
    }
}
