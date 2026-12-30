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

    private OrbitLightSupport() {}

    public static boolean lightsHere(World world, int x, int y, int z) {
        if (OrbitTicker.lightsHere(world, x, y, z)) {
            return true;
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
