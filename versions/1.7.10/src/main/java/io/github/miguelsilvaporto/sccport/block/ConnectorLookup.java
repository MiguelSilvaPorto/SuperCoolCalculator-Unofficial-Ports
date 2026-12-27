package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage;

/** Finds the connector at a position/side for packets, containers and commands. Never loads a chunk. */
public final class ConnectorLookup {

    public static final int STANDALONE = 6;

    private ConnectorLookup() {}

    /**
     * @param encodedSide 0..5 for a connector part on a cable, {@link #STANDALONE} (or -1) for a
     *                    standalone connector block
     */
    public static ConnectorRef find(World world, int x, int y, int z, int encodedSide) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        net.minecraft.block.Block block = world.getBlock(x, y, z);
        WorldStorageWorld storageWorld = new WorldStorageWorld(world);
        if (block instanceof BlockCable) {
            if (encodedSide < 0 || encodedSide > 5) {
                return null;
            }
            TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            return cable == null ? null : cable.connectorRef(storageWorld, x, y, z, encodedSide);
        }
        if (block instanceof BlockStorageConnector) {
            if (encodedSide != STANDALONE && encodedSide != -1) {
                return null;
            }
            TileEntityStorageConnector connector = BlockStorageConnector.connectorAt(world, x, y, z);
            return connector == null ? null : connector.connectorRef(storageWorld, x, y, z);
        }
        if (block instanceof BlockVaultStorage) {
            if (encodedSide != STANDALONE && encodedSide != -1) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityVaultStorage
                ? ((TileEntityVaultStorage) tile).connectorRef(storageWorld, x, y, z)
                : null;
        }
        return null;
    }

    public static boolean isPresent(World world, int x, int y, int z, int encodedSide) {
        return find(world, x, y, z, encodedSide) != null;
    }
}
