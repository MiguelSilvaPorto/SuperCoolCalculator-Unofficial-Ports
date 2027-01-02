package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.tileentity.TileEntity;

/**
 * Read-only seam over the world used by {@link NetworkScanner}, {@link StorageAccess} and the
 * connector logic. Tests provide an in-memory implementation; the game uses
 * {@link WorldStorageWorld}. Callers must check {@link #isLoaded(int, int, int)} before reading
 * anything else at a position.
 */
public interface StorageWorld {

    boolean isLoaded(int x, int y, int z);

    TileEntity getTileEntity(int x, int y, int z);

    /** Returns the chest type of the block, or null when the block is not a chest. */
    Integer getChestType(int x, int y, int z);

    /** Registry name of the block, or null when unknown. */
    default String getBlockName(int x, int y, int z) {
        return null;
    }

    /** True for a block of this mod that takes part in a network (cable/host or connector). */
    boolean isNetworkNode(int x, int y, int z);

    /** True for a cable block that actually carries a cable (used for the asleep list). */
    boolean isCable(int x, int y, int z);

    /** Identity of the world; two positions in different worlds never compare equal. */
    Object worldKey();

    /** Dimension id of this world; in-memory test worlds use 0. */
    default int dimension() {
        return 0;
    }

    /** Another dimension that is loaded now, or null; never loads one. */
    default StorageWorld other(int dimension) {
        return null;
    }

    /** Game time of this world, or a negative number when the world has no clock. */
    default long worldTick() {
        return -1L;
    }
}
