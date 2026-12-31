/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Which invisible light blocks stay and the optional Little Star light blocks,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/GadgetLights.java and
 * gear/LittleStarEntity.java (light).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;

/** Keeps Orbit Light blocks alive while an orbit or a glowing Little Star needs them. */
public final class OrbitLightSupport {

    /** Another gadget (for example the Mini Sun of the Stellar Cradle) that keeps Orbit Light blocks alive. */
    public interface LightKeeper {

        boolean lightsHere(World world, int x, int y, int z);
    }

    private static final List<LightKeeper> KEEPERS = new CopyOnWriteArrayList<LightKeeper>();

    private OrbitLightSupport() {}

    public static void registerKeeper(LightKeeper keeper) {
        if (keeper != null && !KEEPERS.contains(keeper)) {
            KEEPERS.add(keeper);
        }
    }

    public static boolean unregisterKeeper(LightKeeper keeper) {
        return keeper != null && KEEPERS.remove(keeper);
    }

    public static boolean lightsHere(World world, int x, int y, int z) {
        if (OrbitTicker.lightsHere(world, x, y, z)) {
            return true;
        }
        for (LightKeeper keeper : KEEPERS) {
            try {
                if (keeper.lightsHere(world, x, y, z)) {
                    return true;
                }
            } catch (Throwable ignored) {
                // A broken keeper must not keep a light block alive forever.
            }
        }
        if (!ControllerConfig.get()
            .littleStarLightBlocks()) {
            return false;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D)
            .expand(1.5D, 1.5D, 1.5D);
        List<?> stars;
        try {
            stars = world.getEntitiesWithinAABB(LittleStarEntity.class, box);
        } catch (Throwable ignored) {
            return false;
        }
        if (stars != null) {
            for (Object each : stars) {
                if (each instanceof LittleStarEntity && ((LittleStarEntity) each).isEntityAlive()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Places level-13 light at a Little Star every 10 ticks when the server setting allows it. */
    public static void tickLittleStars(MinecraftServer server) {
        if (server == null || !ControllerConfig.get()
            .littleStarLightBlocks() || OrbitContent.ORBIT_LIGHT == null) {
            return;
        }
        World[] worlds = server.worldServers;
        if (worlds == null) {
            return;
        }
        for (World world : worlds) {
            tickLittleStars(world);
        }
    }

    /** Single-world part of {@link #tickLittleStars(MinecraftServer)}, testable without a server. */
    static void tickLittleStars(World world) {
        if (world == null || world.isRemote || world.loadedEntityList == null) {
            return;
        }
        if (!ControllerConfig.get()
            .littleStarLightBlocks() || OrbitContent.ORBIT_LIGHT == null) {
            return;
        }
        for (Object each : new ArrayList<Object>(world.loadedEntityList)) {
            if (!(each instanceof LittleStarEntity)) {
                continue;
            }
            LittleStarEntity star = (LittleStarEntity) each;
            if (star.isDead || !star.isEntityAlive() || star.ticksExisted % 10 != 0) {
                continue;
            }
            int x = MathHelper.floor_double(star.posX);
            int y = MathHelper.floor_double(star.posY);
            int z = MathHelper.floor_double(star.posZ);
            if (!world.blockExists(x, y, z)) {
                continue;
            }
            Block block = world.getBlock(x, y, z);
            if (block == null || !block.isAir(world, x, y, z) || world.getBlockLightValue(x, y, z) >= 13) {
                continue;
            }
            Entity owner = star.getOwner();
            if (!(owner instanceof EntityPlayer)) {
                continue;
            }
            if (!OrbitProtection.mayPlace((EntityPlayer) owner, world, x, y, z)) {
                continue;
            }
            world.setBlock(x, y, z, OrbitContent.ORBIT_LIGHT, 13, 3);
        }
    }
}
