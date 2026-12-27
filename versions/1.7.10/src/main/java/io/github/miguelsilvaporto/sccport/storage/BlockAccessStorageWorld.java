package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;

/**
 * {@link StorageWorld} over any {@link IBlockAccess}. The renderer receives a {@code ChunkCache}
 * instead of a {@code World}; wrapping it here keeps the link rule identical to the server for
 * every network block kind.
 */
public final class BlockAccessStorageWorld implements StorageWorld {

    private final IBlockAccess world;

    public BlockAccessStorageWorld(IBlockAccess world) {
        this.world = world;
    }

    @Override
    public boolean isLoaded(int x, int y, int z) {
        if (world == null || y < 0 || y >= 256) {
            return false;
        }
        try {
            return world.getBlock(x, y, z) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return world.getTileEntity(x, y, z);
    }

    @Override
    public Integer getChestType(int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockChest)) {
            return null;
        }
        return Integer.valueOf(((BlockChest) block).field_149956_a);
    }

    @Override
    public boolean isNetworkNode(int x, int y, int z) {
        if (world == null || y < 0 || y >= 256) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!NetworkBlocks.isNetworkBlock(block)) {
            return false;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice
            || block instanceof io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire) {
            try {
                return io.github.miguelsilvaporto.sccport.crafter.CrafterMeta.formed(world.getBlockMetadata(x, y, z));
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean isCable(int x, int y, int z) {
        if (!isLoaded(x, y, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        return block instanceof BlockCable && BlockCable.hasCable(world.getBlockMetadata(x, y, z));
    }

    @Override
    public Object worldKey() {
        return world;
    }
}
