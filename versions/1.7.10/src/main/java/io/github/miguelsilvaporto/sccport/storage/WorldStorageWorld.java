package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;

/** {@link StorageWorld} backed by a real 1.7.10 {@link World}. Never loads a chunk. */
public final class WorldStorageWorld implements StorageWorld {

    private final World world;

    public WorldStorageWorld(World world) {
        this.world = world;
    }

    public World world() {
        return world;
    }

    @Override
    public StorageWorld other(int dimension) {
        World there = world.isRemote ? null : net.minecraftforge.common.DimensionManager.getWorld(dimension);
        return there == null || there.isRemote ? null : new WorldStorageWorld(there);
    }

    @Override
    public boolean isLoaded(int x, int y, int z) {
        return world.blockExists(x, y, z);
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
    public String getBlockName(int x, int y, int z) {
        return Block.blockRegistry.getNameForObject(world.getBlock(x, y, z));
    }

    @Override
    public boolean isNetworkNode(int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        return NetworkBlocks.isNode(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
    }

    @Override
    public boolean isCable(int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        return block instanceof BlockCable && BlockCable.hasCable(world.getBlockMetadata(x, y, z));
    }

    @Override
    public Object worldKey() {
        return world;
    }

    @Override
    public int dimension() {
        return world == null || world.provider == null ? 0 : world.provider.dimensionId;
    }

    @Override
    public long worldTick() {
        return world == null ? -1L : world.getTotalWorldTime();
    }
}
