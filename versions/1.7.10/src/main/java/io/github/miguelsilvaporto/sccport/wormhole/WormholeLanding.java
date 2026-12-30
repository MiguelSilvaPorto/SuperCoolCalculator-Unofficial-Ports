/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Safe landing and pocket-rift placement rules adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WormholeTravel.java (safeSpot/fits) and WormholeRemote.java
 * (portalSpot/ground/room).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFire;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** Finds a safe arrival spot and checks where a pocket rift may open. */
public final class WormholeLanding {

    static final double[] PORTAL_DISTANCES = { 2.5D, 2.0D, 3.0D, 1.6D };
    private static final double PLAYER_WIDTH = 0.6D;
    private static final double PLAYER_HEIGHT = 1.8D;

    private WormholeLanding() {}

    /** Original safeSpot: no liquid first, then water allowed (lava/fire still refused). */
    public static Vec3 safeSpot(World world, int gateX, int gateY, int gateZ, Entity entity) {
        return safeSpot(world, gateX, gateY, gateZ, entity, null);
    }

    public static Vec3 safeSpot(World world, int gateX, int gateY, int gateZ, Entity entity,
        List<AxisAlignedBB> reserved) {
        if (world == null || world.isRemote) {
            return null;
        }
        Vec3 spot = searchSpot(world, gateX, gateY, gateZ, entity, reserved, false);
        return spot != null ? spot : searchSpot(world, gateX, gateY, gateZ, entity, reserved, true);
    }

    private static Vec3 searchSpot(World world, int gateX, int gateY, int gateZ, Entity entity,
        List<AxisAlignedBB> reserved, boolean allowWater) {
        int[] offsets = { 1, 2, 0 };
        for (int radius = 0; radius <= 2; radius++) {
            for (int offset : offsets) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                            continue;
                        }
                        int x = gateX + dx;
                        int y = gateY + offset;
                        int z = gateZ + dz;
                        if (fits(world, x, y, z, entity, allowWater, reserved)) {
                            return Vec3.createVectorHelper(x + 0.5D, y, z + 0.5D);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** True when an entity of this size can stand at x/y/z without suffocating or touching liquid. */
    public static boolean fits(World world, int x, int y, int z, Entity entity, boolean allowWater,
        List<AxisAlignedBB> reserved) {
        if (world == null || y <= 0 || y + 2 > 256) {
            return false;
        }
        if (!world.blockExists(x, y, z) || !world.blockExists(x, y - 1, z)) {
            return false;
        }
        Block floor = world.getBlock(x, y - 1, z);
        if (floor == null || !floor.isSideSolid(world, x, y - 1, z, ForgeDirection.UP)) {
            return false;
        }
        for (int dy = -1; dy <= 1; dy++) {
            if (!world.blockExists(x, y + dy, z)) {
                return false;
            }
            Block block = world.getBlock(x, y + dy, z);
            if (block == null || isHazard(block)) {
                return false;
            }
        }
        double width = entity == null ? PLAYER_WIDTH : Math.max(0.25F, entity.width);
        double height = entity == null ? PLAYER_HEIGHT : Math.max(0.5F, entity.height);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            x + 0.5D - width / 2.0D,
            y,
            z + 0.5D - width / 2.0D,
            x + 0.5D + width / 2.0D,
            y + height,
            z + 0.5D + width / 2.0D);
        int minX = MathHelper.floor_double(box.minX + 0.001D);
        int maxX = MathHelper.floor_double(box.maxX - 0.001D);
        int minY = MathHelper.floor_double(box.minY + 0.001D);
        int maxY = MathHelper.floor_double(box.maxY - 0.001D);
        int minZ = MathHelper.floor_double(box.minZ + 0.001D);
        int maxZ = MathHelper.floor_double(box.maxZ - 0.001D);
        for (int bx = minX; bx <= maxX; bx++) {
            for (int by = minY; by <= maxY; by++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    if (!world.blockExists(bx, by, bz)) {
                        return false;
                    }
                    Block block = world.getBlock(bx, by, bz);
                    if (block == null) {
                        return false;
                    }
                    Material material = block.getMaterial();
                    if (material == Material.lava || isHazard(block)) {
                        return false;
                    }
                    if (material != null && material.isLiquid()) {
                        if (!allowWater || material != Material.water) {
                            return false;
                        }
                    }
                    AxisAlignedBB collision = block.getCollisionBoundingBoxFromPool(world, bx, by, bz);
                    if (collision != null && box.intersectsWith(collision)) {
                        return false;
                    }
                }
            }
        }
        if (reserved != null) {
            for (AxisAlignedBB other : reserved) {
                if (other != null && box.intersectsWith(other)) {
                    return false;
                }
            }
        }
        return true;
    }

    public static AxisAlignedBB boxAt(double x, double y, double z, Entity entity) {
        double width = entity == null ? PLAYER_WIDTH : Math.max(0.25F, entity.width);
        double height = entity == null ? PLAYER_HEIGHT : Math.max(0.5F, entity.height);
        return AxisAlignedBB
            .getBoundingBox(x - width / 2.0D, y, z - width / 2.0D, x + width / 2.0D, y + height, z + width / 2.0D);
    }

    /** Where a pocket rift may open in front of the player, or null. */
    public static Vec3 portalSpot(World world, EntityPlayer player) {
        if (world == null || player == null) {
            return null;
        }
        double yaw = Math.toRadians(player.rotationYaw);
        double dirX = -Math.sin(yaw);
        double dirZ = Math.cos(yaw);
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        int baseY = MathHelper.floor_double(player.posY + 0.01D);
        for (double distance : PORTAL_DISTANCES) {
            double x = player.posX + dirX * distance;
            double z = player.posZ + dirZ * distance;
            Vec3 ground = ground(world, x, baseY, z);
            if (ground != null) {
                Vec3 target = ground.addVector(0.0D, 1.0D, 0.0D);
                if (lineClear(world, eye, target)) {
                    return ground;
                }
            }
        }
        return null;
    }

    private static Vec3 ground(World world, double x, int baseY, double z) {
        int blockX = MathHelper.floor_double(x);
        int blockZ = MathHelper.floor_double(z);
        for (int offset = 1; offset >= -3; offset--) {
            int y = baseY + offset;
            if (!world.blockExists(blockX, y - 1, blockZ) || !world.blockExists(blockX, y, blockZ)) {
                continue;
            }
            Block below = world.getBlock(blockX, y - 1, blockZ);
            if (below == null || !below.isSideSolid(world, blockX, y - 1, blockZ, ForgeDirection.UP)) {
                continue;
            }
            if (room(world, blockX, y, blockZ)) {
                return Vec3.createVectorHelper(x, y, z);
            }
        }
        if (world.blockExists(blockX, baseY, blockZ) && room(world, blockX, baseY, blockZ)) {
            return Vec3.createVectorHelper(x, baseY, z);
        }
        return null;
    }

    /** The original 0.6 x 1.9 x 0.6 room check for a pocket rift. */
    public static boolean room(World world, int x, int y, int z) {
        if (world == null || y <= 0 || y + 2 > 256) {
            return false;
        }
        if (!world.blockExists(x, y, z) || !world.blockExists(x, y + 1, z)) {
            return false;
        }
        Block feet = world.getBlock(x, y, z);
        Block head = world.getBlock(x, y + 1, z);
        if (feet == null || head == null || isHazard(feet) || isHazard(head)) {
            return false;
        }
        if (feet.getMaterial() == Material.lava || head.getMaterial() == Material.lava) {
            return false;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + 0.2D, y, z + 0.2D, x + 0.8D, y + 1.9D, z + 0.8D);
        int minX = MathHelper.floor_double(box.minX + 0.001D);
        int maxX = MathHelper.floor_double(box.maxX - 0.001D);
        int minY = MathHelper.floor_double(box.minY + 0.001D);
        int maxY = MathHelper.floor_double(box.maxY - 0.001D);
        int minZ = MathHelper.floor_double(box.minZ + 0.001D);
        int maxZ = MathHelper.floor_double(box.maxZ - 0.001D);
        for (int bx = minX; bx <= maxX; bx++) {
            for (int by = minY; by <= maxY; by++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    if (!world.blockExists(bx, by, bz)) {
                        return false;
                    }
                    Block block = world.getBlock(bx, by, bz);
                    if (block == null) {
                        return false;
                    }
                    AxisAlignedBB collision = block.getCollisionBoundingBoxFromPool(world, bx, by, bz);
                    if (collision != null && box.intersectsWith(collision)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Ray from eye to target, stopping at any collidable block; never loads chunks. */
    static boolean lineClear(World world, Vec3 from, Vec3 to) {
        double dx = to.xCoord - from.xCoord;
        double dy = to.yCoord - from.yCoord;
        double dz = to.zCoord - from.zCoord;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 0.01D) {
            return true;
        }
        int steps = Math.max(2, (int) Math.ceil(length * 8.0D));
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        int lastZ = Integer.MIN_VALUE;
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            int bx = MathHelper.floor_double(from.xCoord + dx * t);
            int by = MathHelper.floor_double(from.yCoord + dy * t);
            int bz = MathHelper.floor_double(from.zCoord + dz * t);
            if (bx == lastX && by == lastY && bz == lastZ) {
                continue;
            }
            lastX = bx;
            lastY = by;
            lastZ = bz;
            if (!world.blockExists(bx, by, bz)) {
                return false;
            }
            Block block = world.getBlock(bx, by, bz);
            if (block == null) {
                continue;
            }
            // Original clip uses ClipContext.Fluid.NONE: fluids have no collision and do not stop the ray.
            AxisAlignedBB collision = block.getCollisionBoundingBoxFromPool(world, bx, by, bz);
            if (collision != null) {
                return false;
            }
        }
        return true;
    }

    static boolean isHazard(Block block) {
        if (block == null) {
            return true;
        }
        if (block instanceof BlockFire) {
            return true;
        }
        Material material = block.getMaterial();
        if (material == Material.fire || material == Material.lava) {
            return true;
        }
        String name = block.getUnlocalizedName();
        return name != null && name.toLowerCase(java.util.Locale.ROOT)
            .contains("campfire");
    }
}
