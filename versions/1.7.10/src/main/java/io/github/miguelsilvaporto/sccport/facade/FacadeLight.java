/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facade positioning/light helper adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/FacadeFaces.java and network/Facades.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * Light helpers for facade hosts. A clear facade must not darken its cell or its neighbours, and
 * existing worlds that already stored dark light are repaired once when the tile entity loads.
 */
public final class FacadeLight {

    private FacadeLight() {}

    /** What the facade block itself answers for its position, or 0 if it cannot answer. */
    public static int opacity(IBlockAccess world, int x, int y, int z, Block facade) {
        if (facade == null) {
            return 0;
        }
        try {
            int value = facade.getLightOpacity(FacadeBlockAccess.of(world), x, y, z);
            return Math.min(15, Math.max(0, value));
        } catch (RuntimeException | LinkageError ignored) {
            return 0;
        }
    }

    /**
     * Recomputes the column height map from the current block opacities and refreshes sky and
     * block light at the cell. Safe to call from tile validation/loading: it never creates tiles.
     */
    public static void refresh(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        refreshHeightMap(world, x, y, z);
        try {
            world.func_147451_t(x, y, z);
        } catch (RuntimeException | LinkageError ignored) {
            // A headless test world may not have a light engine at all.
        }
        try {
            world.func_147479_m(x, y, z);
        } catch (RuntimeException | LinkageError ignored) {
            // Server worlds may have no client render listeners.
        }
    }

    /**
     * Called once from a facade host's validate(). The chunk invokes validate() before putting
     * the tile entity into chunkTileEntityMap, so install the tile there first to let positional
     * facade opacity and the light engine see it during the one refresh.
     */
    public static void refreshLoaded(TileEntity tile) {
        if (tile == null) {
            return;
        }
        World world = tile.getWorldObj();
        if (world == null || world.isRemote) {
            return;
        }
        int x = tile.xCoord;
        int y = tile.yCoord;
        int z = tile.zCoord;
        if (!world.blockExists(x, y, z)) {
            return;
        }
        Chunk chunk = null;
        try {
            chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
        } catch (RuntimeException ignored) {
            // Headless worlds have no chunk provider.
        }
        if (chunk == null) {
            return;
        }
        ChunkPosition position = new ChunkPosition(x & 15, y, z & 15);
        if (!chunk.chunkTileEntityMap.containsKey(position)) {
            chunk.chunkTileEntityMap.put(position, tile);
        }
        refresh(world, x, y, z);
    }

    private static void refreshHeightMap(World world, int x, int y, int z) {
        Chunk chunk;
        try {
            chunk = world.getChunkFromBlockCoords(x, z);
        } catch (RuntimeException ignored) {
            return;
        }
        if (chunk == null || chunk.heightMap == null) {
            return;
        }
        int localX = x & 15;
        int localZ = z & 15;
        int index = localZ << 4 | localX;
        int oldHeight = chunk.heightMap[index] & 255;
        int height = Math.min(255, Math.max(oldHeight, y + 1));
        try {
            while (height > 0 && chunk.func_150808_b(localX, height - 1, localZ) == 0) {
                height--;
            }
        } catch (RuntimeException | LinkageError ignored) {
            return;
        }
        if (height == oldHeight) {
            return;
        }
        chunk.heightMap[index] = height;
        if (chunk.precipitationHeightMap != null) {
            chunk.precipitationHeightMap[index] = -999;
        }
        if (height < chunk.heightMapMinimum) {
            chunk.heightMapMinimum = height;
        }
        try {
            world.markBlocksDirtyVertical(x, z, Math.min(oldHeight, height), Math.max(oldHeight, height));
        } catch (RuntimeException | LinkageError ignored) {
            // No sky provider or headless world.
        }
    }
}
