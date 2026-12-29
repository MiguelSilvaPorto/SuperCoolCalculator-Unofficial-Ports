/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Loaded cradle registry for gravitational interference, black hole merging and the hook that
 * terminal dumping will use.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.world.World;

/** Loaded server cores, grouped by world. Never loads chunks; entries come from tile lifecycle. */
public final class CradleTracker {

    private static final Map<World, Set<CradleCore>> LOADED = new WeakHashMap<World, Set<CradleCore>>();

    private CradleTracker() {}

    public static void track(World world, CradleCore core) {
        if (world == null || core == null) {
            return;
        }
        synchronized (LOADED) {
            Set<CradleCore> set = LOADED.get(world);
            if (set == null) {
                set = Collections.newSetFromMap(new IdentityHashMap<CradleCore, Boolean>());
                LOADED.put(world, set);
            }
            set.add(core);
        }
    }

    public static void untrack(World world, CradleCore core) {
        if (world == null || core == null) {
            return;
        }
        synchronized (LOADED) {
            Set<CradleCore> set = LOADED.get(world);
            if (set != null) {
                set.remove(core);
                if (set.isEmpty()) {
                    LOADED.remove(world);
                }
            }
        }
    }

    /** Snapshot copy of the loaded cores of one world, safe to iterate while merging. */
    public static List<CradleCore> loaded(World world) {
        if (world == null) {
            return Collections.emptyList();
        }
        synchronized (LOADED) {
            Set<CradleCore> set = LOADED.get(world);
            return set == null || set.isEmpty() ? Collections.<CradleCore>emptyList() : new ArrayList<CradleCore>(set);
        }
    }

    /** First loaded black hole sharing the query network, or null. Used by the terminal dump hook. */
    public static CradleCore holeFor(World world, long networkKey) {
        if (networkKey == 0L) {
            return null;
        }
        for (CradleCore core : loaded(world)) {
            if (core != null && core.stage() == Stage.BLACK_HOLE && core.networkKey() == networkKey) {
                return core;
            }
        }
        return null;
    }

    public static void clear() {
        synchronized (LOADED) {
            LOADED.clear();
        }
    }
}
