/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tells whether a remembered tile entity is still the one the world uses. After a chunk was
 * unloaded and loaded again the world holds NEW tile entity objects: putting items into an old
 * object loses them, taking items out of it doubles them.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Identity checks of remembered tile entities against the loaded world. Never loads a chunk. */
final class LiveTiles {

    private LiveTiles() {}

    static World worldOf(Object tile) {
        return tile instanceof TileEntity ? ((TileEntity) tile).getWorldObj() : null;
    }

    /** False only when the tile knows its world and its chunk is not loaded there. */
    static boolean chunkLoaded(Object tile) {
        World world = worldOf(tile);
        if (world == null) {
            return true;
        }
        TileEntity entity = (TileEntity) tile;
        return world.blockExists(entity.xCoord, entity.yCoord, entity.zCoord);
    }

    /** The tile entity the loaded world holds at the place of this one; null without a world. */
    static TileEntity inWorld(Object tile) {
        World world = worldOf(tile);
        if (world == null || !chunkLoaded(tile)) {
            return null;
        }
        TileEntity entity = (TileEntity) tile;
        return world.getTileEntity(entity.xCoord, entity.yCoord, entity.zCoord);
    }

    /** True when this very object is in use: loaded, not removed and not replaced by a reload. */
    static boolean current(Object tile) {
        if (!(tile instanceof TileEntity)) {
            return true;
        }
        if (((TileEntity) tile).isInvalid()) {
            return false;
        }
        return worldOf(tile) == null || inWorld(tile) == tile;
    }
}
