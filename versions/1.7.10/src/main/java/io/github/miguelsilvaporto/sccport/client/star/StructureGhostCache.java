/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-world ghost survey cache; keeps the preview and the crosshair hint at most two
 * structure scans per second. Rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import java.util.WeakHashMap;

import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructureScanCache;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;
import io.github.miguelsilvaporto.sccport.structure.StructureWorld;

/** Client-side per-world cache of the shared structure surveys. */
@SideOnly(Side.CLIENT)
public final class StructureGhostCache {

    private static final WeakHashMap<World, StructureScanCache> CACHES = new WeakHashMap<World, StructureScanCache>();

    private StructureGhostCache() {}

    public static StructureSurvey get(World world, int x, int y, int z, StructureKind kind, int size) {
        if (world == null || kind == null) {
            return null;
        }
        StructureScanCache cache = CACHES.get(world);
        if (cache == null) {
            cache = new StructureScanCache();
            CACHES.put(world, cache);
        }
        return cache.survey(StructureWorld.of(world), world.getTotalWorldTime(), x, y, z, kind, size);
    }

    public static void clear() {
        CACHES.clear();
    }
}
