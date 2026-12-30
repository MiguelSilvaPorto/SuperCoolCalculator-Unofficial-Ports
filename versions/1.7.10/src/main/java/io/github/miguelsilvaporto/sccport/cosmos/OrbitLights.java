/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Bookkeeping of invisible Orbit Light blocks and the littleStarLightBlocks setting.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;

/** Orbit lights expire unless the ticker or a glowing Little Star keeps them alive. */
final class OrbitLights {

    private static final Map<String, Long> LIGHTS = new ConcurrentHashMap<String, Long>();

    private OrbitLights() {}

    static void clear() {
        LIGHTS.clear();
    }

    private static String key(World world, int x, int y, int z) {
        int dim = world == null || world.provider == null ? 0 : world.provider.dimensionId;
        return dim + ":" + x + ":" + y + ":" + z;
    }

    static void mark(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        LIGHTS.put(key(world, x, y, z), Long.valueOf(world.getTotalWorldTime() + 25L));
    }

    static boolean lightsHere(World world, int x, int y, int z) {
        if (world == null) {
            return false;
        }
        Long expiry = LIGHTS.get(key(world, x, y, z));
        if (expiry != null && expiry.longValue() >= world.getTotalWorldTime()) {
            return true;
        }
        if (LIGHTS.remove(key(world, x, y, z)) != null) {
            // fall through to the Little Star check
        }
        if (!ControllerConfig.get()
            .littleStarLightBlocks()) {
            return false;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            x + 0.5D - 1.5D,
            y + 0.5D - 1.5D,
            z + 0.5D - 1.5D,
            x + 0.5D + 1.5D,
            y + 0.5D + 1.5D,
            z + 0.5D + 1.5D);
        return !world.getEntitiesWithinAABB(LittleStarEntity.class, box)
            .isEmpty();
    }

    static void tickPlayer(EntityPlayerMP player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        if (!ControllerConfig.get()
            .littleStarLightBlocks() || player.ticksExisted % 10 != 0) {
            return;
        }
        World world = player.worldObj;
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            player.posX - 16.0D,
            player.posY - 8.0D,
            player.posZ - 16.0D,
            player.posX + 16.0D,
            player.posY + 8.0D,
            player.posZ + 16.0D);
        for (Object object : world.getEntitiesWithinAABB(LittleStarEntity.class, box)) {
            if (!(object instanceof LittleStarEntity)) {
                continue;
            }
            LittleStarEntity star = (LittleStarEntity) object;
            if (!star.isEntityAlive()) {
                continue;
            }
            int bx = (int) Math.floor(star.posX);
            int by = (int) Math.floor(star.posY + 0.5D);
            int bz = (int) Math.floor(star.posZ);
            Block block = world.getBlock(bx, by, bz);
            if (block == Blocks.air && world.getBlockLightValue(bx, by, bz) < 12) {
                world.setBlock(bx, by, bz, CosmosContent.ORBIT_LIGHT, 12, 2);
                mark(world, bx, by, bz);
            }
        }
    }

    static boolean blockIsOrbitLight(World world, int x, int y, int z) {
        return world != null && world.blockExists(x, y, z) && world.getBlock(x, y, z) == CosmosContent.ORBIT_LIGHT;
    }

    static void clearLight(World world, int x, int y, int z) {
        if (blockIsOrbitLight(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
        }
        LIGHTS.remove(key(world, x, y, z));
    }

    static void markAtPlayer(World world, int x, int y, int z) {
        mark(world, x, y, z);
    }

    /** Used by tests to check that a tile entity never holds lights; kept minimal. */
    static int tracked() {
        return LIGHTS.size();
    }

    static void removeWorldLights(World world) {
        if (world == null) {
            return;
        }
        int dim = world.provider == null ? 0 : world.provider.dimensionId;
        String prefix = dim + ":";
        for (String key : LIGHTS.keySet()) {
            if (key != null && key.startsWith(prefix)) {
                LIGHTS.remove(key);
            }
        }
    }
}
