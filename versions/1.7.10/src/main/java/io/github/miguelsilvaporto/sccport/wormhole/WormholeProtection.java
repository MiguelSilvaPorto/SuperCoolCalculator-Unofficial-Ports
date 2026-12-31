/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Protection checks adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccProtection.java (as used by GravityProtection in this port).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.parts.PartProtection;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Asks the port's protection rules before a pocket rift is placed. */
final class WormholeProtection {

    interface Guard {

        boolean allowsPlacing(EntityPlayer player, World world, int x, int y, int z);
    }

    static final Guard FORGE = new Guard() {

        @Override
        public boolean allowsPlacing(EntityPlayer player, World world, int x, int y, int z) {
            return PartProtection.canPlace(world, x, y, z, world.getBlock(x, y - 1, z), player, null);
        }
    };

    static Guard guard = FORGE;

    private WormholeProtection() {}

    static boolean mayPlace(EntityPlayer player, World world, int x, int y, int z) {
        if (!SccSecurity.checkNear(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return false;
        }
        return !spawnProtected(player, world, x, y, z) && guard.allowsPlacing(player, world, x, y, z);
    }

    static boolean mayPlaceAt(EntityPlayer player, World world, double x, double y, double z) {
        return mayPlace(
            player,
            world,
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
    }

    static boolean mayPlace(EntityPlayer player, World world, Block below, int x, int y, int z) {
        return mayPlace(player, world, x, y, z);
    }

    private static boolean spawnProtected(EntityPlayer player, World world, int x, int y, int z) {
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && server.isBlockProtected(world, x, y, z, player);
    }
}
