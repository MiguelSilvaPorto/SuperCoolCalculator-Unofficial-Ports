package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockStorageHub;

/** {@link StorageWorld} backed by a real Minecraft world. */
final class WorldStorageWorld implements StorageWorld {

    private final World world;

    WorldStorageWorld(World world) {
        this.world = world;
    }

    @Override
    public boolean isLoaded(int x, int y, int z) {
        return world.blockExists(x, y, z);
    }

    @Override
    public boolean isHub(int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof BlockStorageHub;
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
        try {
            Block block = world.getBlock(x, y, z);
            if (block == null) {
                return null;
            }
            Object name = Block.blockRegistry.getNameForObject(block);
            return name == null ? null : String.valueOf(name);
        } catch (RuntimeException ignored) {
            return null;
        } catch (LinkageError ignored) {
            return null;
        }
    }
}
