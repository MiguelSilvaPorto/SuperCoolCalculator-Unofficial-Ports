/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tells whether a remembered tile entity is still the one the world uses. After a chunk was
 * unloaded and loaded again the world holds NEW tile entity objects: putting items into an old
 * object loses them, taking items out of it doubles them.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Identity checks of remembered tile entities against the loaded world. Never loads a chunk. */
final class LiveTiles {

    /** One tick's answer of tile.getMetaTileEntity(), keyed weakly by the tile. */
    private static final class MetaProbe {

        final long time;
        final WeakReference<Object> meta;

        MetaProbe(long time, Object meta) {
            this.time = time;
            this.meta = new WeakReference<Object>(meta);
        }
    }

    private static final Map<Object, MetaProbe> META_PROBES = Collections
        .synchronizedMap(new WeakHashMap<Object, MetaProbe>());

    /** One tick's answer of current(), keyed weakly by the tile. */
    private static final class CurrentProbe {

        final long time;
        final boolean current;

        CurrentProbe(long time, boolean current) {
            this.time = time;
            this.current = current;
        }
    }

    private static final Map<Object, CurrentProbe> CURRENT_PROBES = Collections
        .synchronizedMap(new WeakHashMap<Object, CurrentProbe>());

    /** One tick's answer of chunkLoaded(), keyed weakly by the tile. */
    private static final class LoadProbe {

        final long time;
        final boolean loaded;

        LoadProbe(long time, boolean loaded) {
            this.time = time;
            this.loaded = loaded;
        }
    }

    private static final Map<Object, LoadProbe> LOAD_PROBES = Collections
        .synchronizedMap(new WeakHashMap<Object, LoadProbe>());

    private LiveTiles() {}

    /**
     * The meta tile of a tile entity, probed at most once per world tick. A world without a
     * ticking time (fakes) is probed directly. The meta is held weakly so the cache cannot keep
     * a tile alive through its meta.
     */
    static Object metaOf(Object tile) {
        if (tile == null) {
            return null;
        }
        World world = worldOf(tile);
        if (world == null) {
            return GregTechRecipes.invoke(tile, "getMetaTileEntity");
        }
        long time = world.getTotalWorldTime();
        MetaProbe cached = META_PROBES.get(tile);
        if (cached != null && cached.time == time) {
            Object meta = cached.meta.get();
            if (meta != null) {
                return meta;
            }
        }
        Object meta = GregTechRecipes.invoke(tile, "getMetaTileEntity");
        META_PROBES.put(tile, new MetaProbe(time, meta));
        return meta;
    }

    /** Drops the per-tick meta probes; tests call it with the structure cache. */
    static void clearMetaCache() {
        META_PROBES.clear();
        CURRENT_PROBES.clear();
        LOAD_PROBES.clear();
    }

    static World worldOf(Object tile) {
        return tile instanceof TileEntity ? ((TileEntity) tile).getWorldObj() : null;
    }

    /** False only when the tile knows its world and its chunk is not loaded there. */
    static boolean chunkLoaded(Object tile) {
        World world = worldOf(tile);
        if (world == null) {
            return true;
        }
        TileEntity entity = (TileEntity) tile;
        long time = world.getTotalWorldTime();
        LoadProbe cached = LOAD_PROBES.get(entity);
        if (cached != null && cached.time == time) {
            return cached.loaded;
        }
        boolean value = world.blockExists(entity.xCoord, entity.yCoord, entity.zCoord);
        LOAD_PROBES.put(entity, new LoadProbe(time, value));
        return value;
    }

    /** The tile entity the loaded world holds at the place of this one; null without a world. */
    static TileEntity inWorld(Object tile) {
        World world = worldOf(tile);
        if (world == null || !chunkLoaded(tile)) {
            return null;
        }
        TileEntity entity = (TileEntity) tile;
        return world.getTileEntity(entity.xCoord, entity.yCoord, entity.zCoord);
    }

    /** True when this very object is in use: loaded, not removed and not replaced by a reload. */
    static boolean current(Object tile) {
        if (!(tile instanceof TileEntity)) {
            return true;
        }
        TileEntity entity = (TileEntity) tile;
        if (entity.isInvalid()) {
            return false;
        }
        World world = worldOf(entity);
        if (world == null) {
            return true;
        }
        long time = world.getTotalWorldTime();
        CurrentProbe cached = CURRENT_PROBES.get(entity);
        if (cached != null && cached.time == time) {
            return cached.current;
        }
        boolean value;
        if (!world.blockExists(entity.xCoord, entity.yCoord, entity.zCoord)) {
            value = false;
        } else {
            value = world.getTileEntity(entity.xCoord, entity.yCoord, entity.zCoord) == entity;
        }
        CURRENT_PROBES.put(entity, new CurrentProbe(time, value));
        return value;
    }
}
