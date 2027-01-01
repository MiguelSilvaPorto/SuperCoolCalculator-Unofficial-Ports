/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Active Mini Sun light sources per world, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), gear/GadgetLights.java (SUNS and FLASHES registries) and MiniSunBlockEntity.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.world.World;

/** Tracks lit Mini Suns so orbit lights and the spawn guard do not scan the world. */
public final class SunLights {

    private static final Map<World, Set<Long>> SUNS = new WeakHashMap<World, Set<Long>>();
    public static final double SPAWN_RADIUS = 16.0D;
    public static final double LIGHT_REACH = 9.0D;

    private SunLights() {}

    public static synchronized void sun(World world, int x, int y, int z, boolean lit) {
        if (world == null || world.isRemote) {
            return;
        }
        Set<Long> set = SUNS.get(world);
        if (lit) {
            if (set == null) {
                set = Collections.newSetFromMap(new java.util.HashMap<Long, Boolean>());
                SUNS.put(world, set);
            }
            set.add(Long.valueOf(pack(x, y, z)));
        } else if (set != null) {
            set.remove(Long.valueOf(pack(x, y, z)));
            if (set.isEmpty()) {
                SUNS.remove(world);
            }
        }
    }

    public static synchronized boolean sunNear(World world, double x, double y, double z, double radius) {
        if (world == null) {
            return false;
        }
        Set<Long> set = SUNS.get(world);
        if (set == null || set.isEmpty()) {
            return false;
        }
        double limit = radius * radius;
        for (Long packed : set) {
            long value = packed.longValue();
            int sx = unpackX(value);
            int sy = unpackY(value);
            int sz = unpackZ(value);
            double dx = sx + 0.5D - x;
            double dy = sy + 0.5D - y;
            double dz = sz + 0.5D - z;
            if (dx * dx + dy * dy + dz * dz <= limit) {
                return true;
            }
        }
        return false;
    }

    public static boolean lightsHere(World world, int x, int y, int z) {
        return sunNear(world, x + 0.5D, y + 0.5D, z + 0.5D, LIGHT_REACH);
    }

    public static synchronized boolean spawnBlocked(World world, int x, int y, int z) {
        return sunNear(world, x + 0.5D, y + 0.5D, z + 0.5D, SPAWN_RADIUS);
    }

    public static synchronized int count(World world) {
        Set<Long> set = world == null ? null : SUNS.get(world);
        return set == null ? 0 : set.size();
    }

    public static synchronized void clear() {
        SUNS.clear();
    }

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    private static int unpackX(long value) {
        return (int) (value >> 38);
    }

    private static int unpackY(long value) {
        return (int) (value & 0xFFFL);
    }

    private static int unpackZ(long value) {
        return (int) (value << 26 >> 38);
    }
}
