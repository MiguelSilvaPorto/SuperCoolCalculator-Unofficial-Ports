/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Runtime detection of CoFH RF so a dedicated server without CoFH never loads its classes.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Optional CoFH bridge dispatcher; direct CoFH classes live in SocketCoFh only. */
public final class SocketCompat {

    private static Boolean available;

    private SocketCompat() {}

    public static synchronized boolean available() {
        if (available == null) {
            try {
                Class.forName(
                    "cofh.api.energy.IEnergyReceiver",
                    false,
                    SocketCompat.class.getClassLoader());
                Class.forName(
                    "cofh.api.energy.IEnergyContainerItem",
                    false,
                    SocketCompat.class.getClassLoader());
                available = Boolean.TRUE;
            } catch (Throwable ignored) {
                available = Boolean.FALSE;
            }
        }
        return available.booleanValue();
    }

    /** Returns a CoFH-capable tile entity when CoFH is present, otherwise the base tile entity. */
    public static TileEntityEnergizingSocket createTile() {
        if (available()) {
            try {
                return SocketCoFh.createTile();
            } catch (Throwable ignored) {
                // Missing/broken CoFH API falls back to the base socket without RF input.
            }
        }
        return new TileEntityEnergizingSocket();
    }

    public static void registerTileEntities() {
        if (available()) {
            try {
                SocketCoFh.registerTileEntities();
            } catch (Throwable ignored) {
                // Never prevent the base tile entity from working.
            }
        }
    }

    /** Optional RF input on the socket tile; no direct CoFH reference here. */
    public static int receiveEnergy(TileEntityEnergizingSocket tile, int maxReceive, boolean simulate) {
        return tile.receiveExternal(maxReceive, simulate);
    }

    /** Resolves the block above the socket as a target, without loading CoFH classes when absent. */
    public static SocketEnergyTarget targetAbove(World world, int x, int y, int z) {
        if (!available() || world == null || !world.blockExists(x, y + 1, z)) {
            return SocketEnergyTarget.NONE;
        }
        try {
            return SocketCoFh.targetAbove(world, x, y + 1, z);
        } catch (Throwable ignored) {
            return SocketEnergyTarget.NONE;
        }
    }

}
