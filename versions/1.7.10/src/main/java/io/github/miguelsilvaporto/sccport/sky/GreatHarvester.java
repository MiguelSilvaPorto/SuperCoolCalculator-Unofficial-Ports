/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Survey and formation logic adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/GreatHarvester.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.assembly.HarvesterAssembly;

/**
 * Multiblock survey of the Big (3x3) and Huge (5x5) Sky Harvester: one mirror on every deck
 * block around the core, a mast above each of them, and no overlap with another great
 * harvester. Every block query checks {@link World#blockExists} first so no chunk is loaded.
 */
public final class GreatHarvester {

    private GreatHarvester() {}

    public static int sizeOf(Block block) {
        return block instanceof BlockSkyHarvester ? ((BlockSkyHarvester) block).harvesterSize() : 1;
    }

    public static int reach(int size) {
        return HarvesterAssembly.reach(size);
    }

    public static int masts(int size) {
        return HarvesterAssembly.masts(size);
    }

    public static double lensHeight(int size) {
        return HarvesterAssembly.lensHeight(size);
    }

    public static double matterFactor(int size) {
        switch (size) {
            case 3:
                return SkyConfig.bigHarvesterMatter() / 100.0D;
            case 5:
                return SkyConfig.hugeHarvesterMatter() / 100.0D;
            default:
                return 1.0D;
        }
    }

    public static double photonFactor(int size) {
        switch (size) {
            case 3:
                return SkyConfig.bigHarvesterPhotons() / 100.0D;
            case 5:
                return SkyConfig.hugeHarvesterPhotons() / 100.0D;
            default:
                return 1.0D;
        }
    }

    public static double energyFactor(int size) {
        return size <= 1 ? 1.0D : Math.max(1.0D, matterFactor(size) * 0.75D);
    }

    /** Returns null when any required block lies in an unloaded chunk. */
    public static Survey survey(World world, int x, int y, int z, int size) {
        if (world == null || size <= 1) {
            return null;
        }
        int reach = reach(size);
        int missingMirrors = 0;
        int missingMasts = 0;
        boolean hasFirst = false;
        int firstX = 0;
        int firstY = 0;
        int firstZ = 0;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int mx = x + dx;
                int mz = z + dz;
                if (!world.blockExists(mx, y, mz)) {
                    return null;
                }
                if (!(world.getBlock(mx, y, mz) instanceof BlockHarvesterMirror)) {
                    missingMirrors++;
                    if (!hasFirst) {
                        hasFirst = true;
                        firstX = mx;
                        firstY = y;
                        firstZ = mz;
                    }
                }
            }
        }
        int masts = masts(size);
        for (int i = 1; i <= masts; i++) {
            int my = y + i;
            if (!world.blockExists(x, my, z)) {
                return null;
            }
            if (!(world.getBlock(x, my, z) instanceof BlockHarvesterMast)) {
                missingMasts++;
                if (!hasFirst) {
                    hasFirst = true;
                    firstX = x;
                    firstY = my;
                    firstZ = z;
                }
            }
        }
        boolean blocked = false;
        int scan = reach + 2;
        for (int dx = -scan; dx <= scan && !blocked; dx++) {
            for (int dz = -scan; dz <= scan; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int ox = x + dx;
                int oz = z + dz;
                if (!world.blockExists(ox, y, oz)) {
                    continue;
                }
                Block block = world.getBlock(ox, y, oz);
                if (block instanceof BlockSkyHarvester && ((BlockSkyHarvester) block).harvesterSize() > 1) {
                    int limit = reach + reach(((BlockSkyHarvester) block).harvesterSize());
                    if (Math.abs(dx) <= limit && Math.abs(dz) <= limit) {
                        blocked = true;
                        break;
                    }
                }
            }
        }
        return new Survey(missingMirrors, missingMasts, hasFirst, firstX, firstY, firstZ, blocked);
    }

    public static void applyFormed(World world, int x, int y, int z, int size, boolean formed) {
        if (world == null || size <= 1) {
            return;
        }
        int reach = reach(size);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int mx = x + dx;
                int mz = z + dz;
                if (world.blockExists(mx, y, mz) && world.getBlock(mx, y, mz) instanceof BlockHarvesterMirror) {
                    BlockHarvesterMirror.setFormed(world, mx, y, mz, formed);
                }
            }
        }
        int masts = masts(size);
        for (int i = 1; i <= masts; i++) {
            int my = y + i;
            if (world.blockExists(x, my, z) && world.getBlock(x, my, z) instanceof BlockHarvesterMast) {
                BlockHarvesterMast.setFormed(world, x, my, z, formed);
                if (!formed) {
                    BlockHarvesterMast.setLit(world, x, my, z, false);
                }
            }
        }
        BlockSkyHarvester.setFormed(world, x, y, z, formed);
    }

    public static void unform(World world, int x, int y, int z, int size) {
        if (world == null || size <= 1) {
            return;
        }
        int reach = reach(size);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int mx = x + dx;
                int mz = z + dz;
                if (world.blockExists(mx, y, mz) && world.getBlock(mx, y, mz) instanceof BlockHarvesterMirror) {
                    BlockHarvesterMirror.setFormed(world, mx, y, mz, false);
                }
            }
        }
        int masts = masts(size);
        for (int i = 1; i <= masts; i++) {
            int my = y + i;
            if (world.blockExists(x, my, z)) {
                BlockHarvesterMast.setFormed(world, x, my, z, false);
                BlockHarvesterMast.setLit(world, x, my, z, false);
            }
        }
    }

    /** Core looked up when a formed deck mirror is clicked. */
    public static int[] coreFor(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        Block mirror = world.getBlock(x, y, z);
        if (!(mirror instanceof BlockHarvesterMirror)
            || !BlockHarvesterMirror.isFormed(world.getBlockMetadata(x, y, z))) {
            return null;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int cx = x + dx;
                int cz = z + dz;
                if (!world.blockExists(cx, y, cz)) {
                    continue;
                }
                Block core = world.getBlock(cx, y, cz);
                if (core instanceof BlockSkyHarvester && ((BlockSkyHarvester) core).harvesterSize() > 1) {
                    int reach = reach(((BlockSkyHarvester) core).harvesterSize());
                    if (Math.abs(dx) <= reach && Math.abs(dz) <= reach) {
                        return new int[] { cx, y, cz };
                    }
                }
            }
        }
        return null;
    }

    /** Core looked up from any mast of a single, big or huge harvester. */
    public static int[] coreBelowMast(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        for (int drop = 1; drop <= 5; drop++) {
            int cy = y - drop;
            if (!world.blockExists(x, cy, z)) {
                return null;
            }
            Block block = world.getBlock(x, cy, z);
            if (block instanceof BlockSkyHarvester) {
                int size = ((BlockSkyHarvester) block).harvesterSize();
                return drop <= masts(size) ? new int[] { x, cy, z } : null;
            }
            if (!(block instanceof BlockHarvesterMast)) {
                return null;
            }
        }
        return null;
    }

    public static final class Survey {

        private final int mirrors;
        private final int masts;
        private final boolean hasFirst;
        private final int firstX;
        private final int firstY;
        private final int firstZ;
        private final boolean blocked;

        Survey(int mirrors, int masts, boolean hasFirst, int firstX, int firstY, int firstZ, boolean blocked) {
            this.mirrors = mirrors;
            this.masts = masts;
            this.hasFirst = hasFirst;
            this.firstX = firstX;
            this.firstY = firstY;
            this.firstZ = firstZ;
            this.blocked = blocked;
        }

        public int mirrors() {
            return mirrors;
        }

        public int masts() {
            return masts;
        }

        public boolean hasFirst() {
            return hasFirst;
        }

        public int firstX() {
            return firstX;
        }

        public int firstY() {
            return firstY;
        }

        public int firstZ() {
            return firstZ;
        }

        public boolean blocked() {
            return blocked;
        }

        public boolean complete() {
            return mirrors == 0 && masts == 0 && !blocked;
        }
    }
}
