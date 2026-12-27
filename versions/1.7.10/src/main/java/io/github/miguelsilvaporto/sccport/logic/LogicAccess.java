/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Permission rules of the Logic Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/SccSecurity.java. The 1.7.10 port has no controller rights tree, so
 * the block owner and ops (permission level 2) may edit and remove surplus.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public final class LogicAccess {

    public static final double REACH = 12.0D;

    private LogicAccess() {}

    /** Pure owner/op rule; used by the tile and by tests without a running Minecraft. */
    public static boolean mayEdit(UUID player, boolean operator, UUID owner) {
        if (operator) {
            return true;
        }
        return owner == null || (player != null && owner.equals(player));
    }

    public static boolean mayEdit(EntityPlayer player, TileEntityLogicCalculator tile) {
        if (player == null || tile == null) {
            return false;
        }
        boolean operator = false;
        try {
            operator = player.canCommandSenderUseCommand(2, "scc");
        } catch (Throwable ignored) {
            operator = false;
        }
        UUID id = null;
        try {
            id = player.getUniqueID();
        } catch (Throwable ignored) {
            id = null;
        }
        return mayEdit(id, operator, tile.owner());
    }

    /** In this port the Take right is the same owner/op rule as editing. */
    public static boolean mayTake(EntityPlayer player, TileEntityLogicCalculator tile) {
        return mayEdit(player, tile);
    }

    public static boolean inReach(EntityPlayer player, int x, int y, int z) {
        if (player == null) {
            return false;
        }
        World world = player.worldObj;
        if (world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        double dx = player.posX - (x + 0.5D);
        double dy = player.posY - (y + 0.5D);
        double dz = player.posZ - (z + 0.5D);
        return dx * dx + dy * dy + dz * dz <= REACH * REACH;
    }
}
