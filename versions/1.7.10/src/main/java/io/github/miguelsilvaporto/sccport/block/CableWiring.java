package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.storage.BlockAccessStorageWorld;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;

/**
 * Link rule of the Network Cable: it joins another SCC network block on each of its six sides and
 * never a chest or other foreign block. Links are computed from the neighbour blocks on both the
 * server and the client, so no packets are needed when a neighbour appears or disappears. Adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), CableWiring.java.
 */
public final class CableWiring {

    private CableWiring() {}

    public static boolean connects(StorageWorld world, int x, int y, int z, int side) {
        ForgeDirection direction = ForgeDirection.getOrientation(side);
        int nx = x + direction.offsetX;
        int ny = y + direction.offsetY;
        int nz = z + direction.offsetZ;
        return world != null && world.isLoaded(nx, ny, nz) && world.isNetworkNode(nx, ny, nz);
    }

    /** The arm rule for a world or a render {@link IBlockAccess} such as a ChunkCache. */
    public static int armMaskForRender(IBlockAccess world, int x, int y, int z) {
        if (world == null) {
            return 0;
        }
        StorageWorld storage = world instanceof World ? new WorldStorageWorld((World) world)
            : new BlockAccessStorageWorld(world);
        return armMask(storage, x, y, z);
    }

    /** Bit mask of the six arms, bit side = ForgeDirection ordinal (down, up, north, south, west, east). */
    public static int armMask(StorageWorld world, int x, int y, int z) {
        int mask = 0;
        for (int side = 0; side < 6; side++) {
            if (connects(world, x, y, z, side)) {
                mask |= 1 << side;
            }
        }
        return mask;
    }

    public static int armMask(boolean[] links) {
        int mask = 0;
        if (links != null) {
            for (int side = 0; side < 6 && side < links.length; side++) {
                if (links[side]) {
                    mask |= 1 << side;
                }
            }
        }
        return mask;
    }

    /** The arms of a plate on its own block: every linked side but the one the plate covers. */
    public static int wiresBehind(int mask, int facing) {
        return mask & 0x3f & ~(1 << facing);
    }

    public static int armCount(int mask) {
        return Integer.bitCount(mask & 0x3f);
    }
}
