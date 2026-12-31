/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Protected areas for the orbital light, the pedestal and collected items,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/SccProtection.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.mojang.authlib.GameProfile;

import io.github.miguelsilvaporto.sccport.parts.PartProtection;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Asks the protection mods the same way the wrench and the machines of this mod do. */
final class OrbitProtection {

    interface Guard {

        boolean allowsPlacing(EntityPlayer player, World world, int x, int y, int z);

        boolean allowsBreaking(EntityPlayer player, World world, int x, int y, int z, Block block, int meta);
    }

    static final Guard FORGE = new Guard() {

        @Override
        public boolean allowsPlacing(EntityPlayer player, World world, int x, int y, int z) {
            return PartProtection.canPlace(world, x, y, z, world.getBlock(x, y - 1, z), player, null);
        }

        @Override
        public boolean allowsBreaking(EntityPlayer player, World world, int x, int y, int z, Block block, int meta) {
            return PartProtection.canBreak(world, x, y, z, block, meta, player, null);
        }
    };

    static Guard guard = FORGE;

    private OrbitProtection() {}

    /** Spawn protection and claims: may the player change something here? */
    static boolean mayPlace(EntityPlayer player, World world, int x, int y, int z) {
        if (world == null) {
            return false;
        }
        if (player != null && !SccSecurity.checkNear(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return false;
        }
        if (player != null && spawnProtected(player, world, x, y, z)) {
            return false;
        }
        try {
            return guard.allowsPlacing(player, world, x, y, z);
        } catch (Throwable error) {
            return false;
        }
    }

    static boolean mayPlaceAt(EntityPlayer player, World world, double x, double y, double z) {
        return mayPlace(
            player,
            world,
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
    }

    /** For an item still in flight; its thrower may have left the game. */
    static boolean mayPlace(UUID owner, String name, World world, int x, int y, int z) {
        if (owner == null) {
            return false;
        }
        if (!SccSecurity.mayNear(owner, world, x, y, z, SccSecurity.Right.BUILD)) {
            return false;
        }
        EntityPlayer actor = null;
        if (world != null && world.playerEntities != null) {
            for (Object each : (List<?>) world.playerEntities) {
                if (owner.equals(((EntityPlayer) each).getUniqueID())) {
                    actor = (EntityPlayer) each;
                }
            }
        }
        if (actor == null && world instanceof WorldServer) {
            actor = FakePlayerFactory
                .get((WorldServer) world, new GameProfile(owner, name == null || name.isEmpty() ? "[SCC]" : name));
        }
        return mayPlace(actor, world, x, y, z);
    }

    private static boolean spawnProtected(EntityPlayer player, World world, int x, int y, int z) {
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && server.isBlockProtected(world, x, y, z, player);
    }
}
