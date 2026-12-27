package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockOre;
import net.minecraft.block.material.Material;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Pure area/vein shape logic and the block rules of the Stellar Drill, adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), GearEvents.java.
 */
public final class GearMining {

    private GearMining() {}

    public static final class Pos {

        public final int x;
        public final int y;
        public final int z;

        public Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Pos)) {
                return false;
            }
            Pos other = (Pos) obj;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }

        @Override
        public String toString() {
            return x + "," + y + "," + z;
        }
    }

    /** Everything the area and vein search may ask of a world; lets tests use a fake. */
    public interface WorldView {

        boolean loaded(int x, int y, int z);

        boolean isAirOrLiquid(int x, int y, int z);

        float hardness(int x, int y, int z);

        boolean hasTileEntity(int x, int y, int z);

        Object blockKey(int x, int y, int z);

        boolean canHarvest(int x, int y, int z);

        boolean isVeinBlock(int x, int y, int z);
    }

    public interface HeldCheck {

        boolean canBreak(int x, int y, int z, int cost);
    }

    public interface BlockBreaker {

        boolean breakAt(int x, int y, int z);
    }

    private static float hardness(float value, boolean plasmaCutter) {
        return plasmaCutter ? Math.min(value, 1.5F) : value;
    }

    /** Original GearEvents.area, in the same order and with the same rules. */
    public static List<Pos> area(WorldView view, Pos origin, ForgeDirection face, int size, boolean deep,
        boolean plasmaCutter) {
        List<Pos> result = new ArrayList<Pos>();
        if (view == null || origin == null || face == null) {
            return result;
        }
        int full = Math.max(1, size);
        int radius = full / 2;
        boolean horizontal = face != ForgeDirection.UP && face != ForgeDirection.DOWN && full > 1;
        int colStart = horizontal ? -1 : -radius;
        int colEnd = horizontal ? full - 2 : radius;
        int depth = deep ? 3 : 1;
        float baseHardness;
        try {
            float raw = view.hardness(origin.x, origin.y, origin.z);
            if (raw < 0.0F) {
                raw = 50.0F;
            }
            baseHardness = hardness(raw, plasmaCutter);
        } catch (Throwable ignored) {
            baseHardness = plasmaCutter ? 1.5F : 50.0F;
        }
        for (int layer = 0; layer < depth; layer++) {
            int cx = origin.x - face.offsetX * layer;
            int cy = origin.y - face.offsetY * layer;
            int cz = origin.z - face.offsetZ * layer;
            for (int i = -radius; i <= radius; i++) {
                for (int j = colStart; j <= colEnd; j++) {
                    int x;
                    int y;
                    int z;
                    if (face == ForgeDirection.UP || face == ForgeDirection.DOWN) {
                        x = cx + i;
                        y = cy;
                        z = cz + j;
                    } else if (face == ForgeDirection.EAST || face == ForgeDirection.WEST) {
                        x = cx;
                        y = cy + j;
                        z = cz + i;
                    } else {
                        x = cx + i;
                        y = cy + j;
                        z = cz;
                    }
                    Pos pos = new Pos(x, y, z);
                    if (pos.equals(origin)) {
                        continue;
                    }
                    try {
                        if (!view.loaded(x, y, z)) {
                            continue;
                        }
                        if (!allowed(view, x, y, z)) {
                            continue;
                        }
                        float raw = view.hardness(x, y, z);
                        if (raw < 0.0F) {
                            continue;
                        }
                        float h = hardness(raw, plasmaCutter);
                        if (h > baseHardness + 1.5F) {
                            continue;
                        }
                        result.add(pos);
                    } catch (Throwable ignored) {
                        // A block of another mod that throws must never take the server down.
                    }
                }
            }
        }
        return result;
    }

    /**
     * Blocks the Hammer mode of the held drill will break at {@code origin} from {@code face}:
     * the same area search as {@link #area}, plus the exact energy limit of the server loop in
     * GearEvents.onBreak (creative, base cost 100 FE, Efficiency cost and Unbreaking discount,
     * free hardness-0 blocks). Returns an empty list for a non-drill, an empty drill, sneaking,
     * an unharvestable or unbreakable origin, an inactive Hammer, or an ore/tree with Black
     * Hole active (which uses vein mode instead). The client preview uses this to outline
     * exactly the blocks that will break.
     */
    public static List<Pos> hammerTargets(WorldView view, Pos origin, ForgeDirection face, ItemStack stack,
        boolean sneaking, boolean creative) {
        List<Pos> result = new ArrayList<Pos>();
        if (view == null || origin == null
            || face == null
            || stack == null
            || !(stack.getItem() instanceof StellarDrillItem)) {
            return result;
        }
        if (StellarGear.energy(stack) <= 0 || sneaking) {
            return result;
        }
        try {
            if (!view.canHarvest(origin.x, origin.y, origin.z) || view.hardness(origin.x, origin.y, origin.z) < 0.0F) {
                return result;
            }
            if (StellarGear.active(stack, GearEffect.BLACK_HOLE) && view.isVeinBlock(origin.x, origin.y, origin.z)) {
                return result;
            }
        } catch (Throwable ignored) {
            return result;
        }
        if (!StellarGear.active(stack, GearEffect.HAMMER)) {
            return result;
        }
        List<Pos> targets = area(
            view,
            origin,
            face,
            StellarGear.areaSize(stack),
            StellarGear.deep(stack),
            StellarGear.active(stack, GearEffect.PLASMA_CUTTER));
        return limitHammerByEnergy(targets, view, stack, creative);
    }

    /**
     * Simulates the server break loop of GearEvents.onBreak without touching the stack:
     * before each block it needs 100 FE unless creative; breaking a block of non-zero hardness
     * pays the base cost plus 10 FE per Efficiency level, discounted by Unbreaking (StellarGear.use).
     * A failed payment empties the item, so the loop stops at the next block.
     */
    public static List<Pos> limitHammerByEnergy(List<Pos> targets, WorldView view, ItemStack stack, boolean creative) {
        List<Pos> result = new ArrayList<Pos>();
        if (targets == null || stack == null) {
            return result;
        }
        int remaining = StellarGear.energy(stack);
        int baseCost = StellarGear.FE_BLOCK;
        int efficiency = GearModules.level(stack, StellarModule.EFFICIENCY);
        for (int i = 0; i < targets.size(); i++) {
            Pos pos = targets.get(i);
            if (pos == null) {
                continue;
            }
            if (!creative && remaining < baseCost) {
                break;
            }
            result.add(pos);
            if (!creative) {
                float hardness = 0.0F;
                try {
                    hardness = view == null ? 0.0F : view.hardness(pos.x, pos.y, pos.z);
                } catch (Throwable ignored) {
                    hardness = 0.0F;
                }
                if (hardness != 0.0F) {
                    int actualCost = baseCost + 10 * efficiency;
                    int effective = StellarGear.feCost(stack, actualCost);
                    if (remaining >= effective) {
                        remaining -= effective;
                    } else {
                        remaining = 0;
                    }
                }
            }
        }
        return result;
    }

    /** Original GearEvents.vein BFS: same block, up to max blocks after the origin, Manhattan <= 24. */
    public static List<Pos> vein(WorldView view, Pos origin, int maxAdditional) {
        List<Pos> result = new ArrayList<Pos>();
        if (view == null || origin == null || maxAdditional <= 0) {
            return result;
        }
        Object key;
        try {
            key = view.blockKey(origin.x, origin.y, origin.z);
        } catch (Throwable ignored) {
            return result;
        }
        if (key == null) {
            return result;
        }
        ArrayDeque<Pos> queue = new ArrayDeque<Pos>();
        Set<Pos> visited = new HashSet<Pos>();
        queue.add(origin);
        visited.add(origin);
        while (!queue.isEmpty() && result.size() < maxAdditional) {
            Pos current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        Pos next = new Pos(current.x + dx, current.y + dy, current.z + dz);
                        if (!visited.add(next)) {
                            continue;
                        }
                        if (Math.abs(next.x - origin.x) + Math.abs(next.y - origin.y) + Math.abs(next.z - origin.z)
                            > 24) {
                            continue;
                        }
                        try {
                            if (!view.loaded(next.x, next.y, next.z)) {
                                continue;
                            }
                            if (!allowed(view, next.x, next.y, next.z)) {
                                continue;
                            }
                            if (!view.isVeinBlock(next.x, next.y, next.z)) {
                                continue;
                            }
                            if (!key.equals(view.blockKey(next.x, next.y, next.z))) {
                                continue;
                            }
                            result.add(next);
                            queue.add(next);
                            if (result.size() >= maxAdditional) {
                                return result;
                            }
                        } catch (Throwable ignored) {
                            // Skip a block whose owner throws.
                        }
                    }
                }
            }
        }
        return result;
    }

    /** Original GearEvents.allowed, with unbreakable blocks (bedrock, barriers) always refused. */
    public static boolean allowed(WorldView view, int x, int y, int z) {
        try {
            if (view.isAirOrLiquid(x, y, z)) {
                return false;
            }
            if (view.hardness(x, y, z) < 0.0F) {
                return false;
            }
            if (view.hasTileEntity(x, y, z)) {
                return false;
            }
            return view.canHarvest(x, y, z);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Breaks the blocks in order. The held item is asked again before every single block;
     * a protected block (breaker false) is skipped and the next one is tried.
     */
    public static int breakInOrder(List<Pos> positions, HeldCheck held, BlockBreaker breaker, int cost) {
        int broken = 0;
        if (positions == null || held == null || breaker == null) {
            return 0;
        }
        for (Pos pos : positions) {
            if (pos == null) {
                continue;
            }
            if (!held.canBreak(pos.x, pos.y, pos.z, cost)) {
                break;
            }
            try {
                if (breaker.breakAt(pos.x, pos.y, pos.z)) {
                    broken++;
                }
            } catch (Throwable ignored) {
                // A foreign block that throws is skipped, the rest of the area continues.
            }
        }
        return broken;
    }

    /** Face of the block under the player's crosshair, or the nearest direction if none. */
    public static ForgeDirection hitFace(double eyeX, double eyeY, double eyeZ, double lookX, double lookY,
        double lookZ, int blockX, int blockY, int blockZ) {
        double length = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ);
        if (length > 1.0E-9D) {
            lookX /= length;
            lookY /= length;
            lookZ /= length;
        } else {
            lookZ = -1.0D;
        }
        double reach = 7.0D;
        double endX = eyeX + lookX * reach;
        double endY = eyeY + lookY * reach;
        double endZ = eyeZ + lookZ * reach;
        double[] inflate = { 0.0D, 0.35D, 0.75D };
        for (double grow : inflate) {
            ForgeDirection hit = rayBoxFace(
                eyeX,
                eyeY,
                eyeZ,
                endX,
                endY,
                endZ,
                blockX - grow,
                blockY - grow,
                blockZ - grow,
                blockX + 1.0D + grow,
                blockY + 1.0D + grow,
                blockZ + 1.0D + grow);
            if (hit != null) {
                return hit;
            }
        }
        double ax = Math.abs(lookX);
        double ay = Math.abs(lookY);
        double az = Math.abs(lookZ);
        if (ay >= ax && ay >= az) {
            return lookY > 0.0D ? ForgeDirection.DOWN : ForgeDirection.UP;
        }
        if (ax >= az) {
            return lookX > 0.0D ? ForgeDirection.WEST : ForgeDirection.EAST;
        }
        return lookZ > 0.0D ? ForgeDirection.NORTH : ForgeDirection.SOUTH;
    }

    private static ForgeDirection rayBoxFace(double ox, double oy, double oz, double ex, double ey, double ez,
        double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double dx = ex - ox;
        double dy = ey - oy;
        double dz = ez - oz;
        double[] tMin = { 0.0D };
        double[] tMax = { 1.0D };
        ForgeDirection[] entry = { null };
        if (!slab(ox, dx, minX, maxX, tMin, tMax, entry, ForgeDirection.WEST, ForgeDirection.EAST)) {
            return null;
        }
        if (!slab(oy, dy, minY, maxY, tMin, tMax, entry, ForgeDirection.DOWN, ForgeDirection.UP)) {
            return null;
        }
        if (!slab(oz, dz, minZ, maxZ, tMin, tMax, entry, ForgeDirection.NORTH, ForgeDirection.SOUTH)) {
            return null;
        }
        if (entry[0] == null || tMax[0] < 0.0D) {
            return null;
        }
        return entry[0];
    }

    private static boolean slab(double origin, double delta, double min, double max, double[] tMin, double[] tMax,
        ForgeDirection[] entry, ForgeDirection lowFace, ForgeDirection highFace) {
        if (Math.abs(delta) < 1.0E-12D) {
            return origin >= min && origin <= max;
        }
        double t1 = (min - origin) / delta;
        double t2 = (max - origin) / delta;
        ForgeDirection face = t1 < t2 ? lowFace : highFace;
        double near = Math.min(t1, t2);
        double far = Math.max(t1, t2);
        if (near > tMin[0]) {
            tMin[0] = near;
            entry[0] = face;
        }
        if (far < tMax[0]) {
            tMax[0] = far;
        }
        return tMax[0] >= Math.max(0.0D, tMin[0]);
    }

    /** Can the drill harvest this block with drops (normal netherite rules, or Omni Mining)? */
    public static boolean canHarvest(World world, int x, int y, int z, ItemStack stack) {
        if (world == null) {
            return false;
        }
        try {
            Block block = world.getBlock(x, y, z);
            if (block == null) {
                return false;
            }
            Material material = block.getMaterial();
            if (material == Material.air || material.isLiquid()) {
                return false;
            }
            if (stack == null || !(stack.getItem() instanceof StellarDrillItem)) {
                return false;
            }
            if (StellarGear.hasOmni(stack)) {
                return true;
            }
            int meta = world.getBlockMetadata(x, y, z);
            String tool = block.getHarvestTool(meta);
            if (tool == null) {
                return true;
            }
            boolean known = "pickaxe".equals(tool) || "axe".equals(tool) || "shovel".equals(tool);
            return known && StellarGear.NETHERITE_HARVEST_LEVEL >= block.getHarvestLevel(meta);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isUnbreakable(World world, int x, int y, int z) {
        try {
            Block block = world.getBlock(x, y, z);
            return block == null || block.getBlockHardness(world, x, y, z) < 0.0F;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean isVeinBlock(World world, int x, int y, int z) {
        try {
            Block block = world.getBlock(x, y, z);
            if (block == null) {
                return false;
            }
            if (block instanceof BlockOre || block instanceof BlockLog) {
                return true;
            }
            String name = block.getUnlocalizedName();
            if (name != null) {
                String lower = name.toLowerCase();
                if (lower.contains("ore") || lower.contains("log")) {
                    return true;
                }
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Runtime WorldView over a real world and the currently checked drill stack. */
    public static WorldView viewOf(final World world, final ItemStack stack) {
        return new WorldView() {

            @Override
            public boolean loaded(int x, int y, int z) {
                return world.blockExists(x, y, z);
            }

            @Override
            public boolean isAirOrLiquid(int x, int y, int z) {
                Block block = world.getBlock(x, y, z);
                if (block == null) {
                    return true;
                }
                Material material = block.getMaterial();
                return material == Material.air || material.isLiquid() || block instanceof BlockLiquid;
            }

            @Override
            public float hardness(int x, int y, int z) {
                Block block = world.getBlock(x, y, z);
                return block == null ? -1.0F : block.getBlockHardness(world, x, y, z);
            }

            @Override
            public boolean hasTileEntity(int x, int y, int z) {
                return world.getTileEntity(x, y, z) != null;
            }

            @Override
            public Object blockKey(int x, int y, int z) {
                return world.getBlock(x, y, z);
            }

            @Override
            public boolean canHarvest(int x, int y, int z) {
                return GearMining.canHarvest(world, x, y, z, stack);
            }

            @Override
            public boolean isVeinBlock(int x, int y, int z) {
                return GearMining.isVeinBlock(world, x, y, z);
            }
        };
    }
}
