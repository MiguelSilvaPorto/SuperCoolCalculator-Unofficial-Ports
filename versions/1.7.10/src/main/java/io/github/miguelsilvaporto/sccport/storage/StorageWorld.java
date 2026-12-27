package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.tileentity.TileEntity;

/**
 * Read-only view of the blocks used by {@link StorageNetworkFinder}. Callers must check
 * {@link #isLoaded(int, int, int)} before reading anything else at a position.
 */
interface StorageWorld {

    boolean isLoaded(int x, int y, int z);

    boolean isHub(int x, int y, int z);

    TileEntity getTileEntity(int x, int y, int z);

    /** Returns the chest type of the block, or null when the block is not a chest. */
    Integer getChestType(int x, int y, int z);

    /** Registry name of the block, or null when unknown. */
    default String getBlockName(int x, int y, int z) {
        return null;
    }
}
