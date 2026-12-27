/*
 * Part of Super Cool Calculator (Unofficial Port).
 * CoFH-only helper: creates/registers the RF tile subclass and resolves the receiver above.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.registry.GameRegistry;

/** Direct CoFH references, loaded only after SocketCompat.available() returned true. */
final class SocketCoFh {

    private SocketCoFh() {}

    static TileEntityEnergizingSocket createTile() {
        return new TileEntityEnergizingSocketCoFh();
    }

    static void registerTileEntities() {
        GameRegistry.registerTileEntity(
            TileEntityEnergizingSocketCoFh.class,
            ToolsMod.MODID + ":energizing_socket_rf");
    }

    static SocketEnergyTarget targetAbove(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return SocketEnergyTarget.NONE;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof IEnergyReceiver)) {
            return SocketEnergyTarget.NONE;
        }
        final IEnergyReceiver receiver = (IEnergyReceiver) tile;
        return new SocketEnergyTarget() {

            @Override
            public boolean targetAvailable() {
                try {
                    return receiver.canConnectEnergy(ForgeDirection.DOWN);
                } catch (Throwable ignored) {
                    return false;
                }
            }

            @Override
            public boolean targetReady() {
                try {
                    return receiver.receiveEnergy(ForgeDirection.DOWN, 1, true) > 0;
                } catch (Throwable ignored) {
                    return false;
                }
            }

            @Override
            public int fillTarget(int amount, boolean simulate) {
                if (amount <= 0) {
                    return 0;
                }
                try {
                    int accepted = receiver.receiveEnergy(ForgeDirection.DOWN, amount, simulate);
                    return Math.max(0, Math.min(amount, accepted));
                } catch (Throwable ignored) {
                    return 0;
                }
            }
        };
    }
}
