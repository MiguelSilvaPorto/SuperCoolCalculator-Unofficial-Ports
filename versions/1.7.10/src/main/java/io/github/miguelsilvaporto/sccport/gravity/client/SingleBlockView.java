/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The world with nothing but one block in it, so that a carried block can be drawn like a placed one.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class SingleBlockView implements IBlockAccess {

    private final IBlockAccess world;
    private final int x;
    private final int y;
    private final int z;
    private final Block block;
    private final int meta;

    SingleBlockView(IBlockAccess world, int x, int y, int z, Block block, int meta) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.block = block;
        this.meta = meta;
    }

    private boolean here(int bx, int by, int bz) {
        return bx == x && by == y && bz == z;
    }

    @Override
    public Block getBlock(int bx, int by, int bz) {
        return here(bx, by, bz) ? block : Blocks.air;
    }

    @Override
    public TileEntity getTileEntity(int bx, int by, int bz) {
        return null;
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int bx, int by, int bz, int least) {
        return world.getLightBrightnessForSkyBlocks(x, y, z, least);
    }

    @Override
    public int getBlockMetadata(int bx, int by, int bz) {
        return here(bx, by, bz) ? meta : 0;
    }

    @Override
    public int isBlockProvidingPowerTo(int bx, int by, int bz, int side) {
        return 0;
    }

    @Override
    public boolean isAirBlock(int bx, int by, int bz) {
        return !here(bx, by, bz);
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int bx, int bz) {
        return world.getBiomeGenForCoords(bx, bz);
    }

    @Override
    public int getHeight() {
        return world.getHeight();
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return false;
    }

    @Override
    public boolean isSideSolid(int bx, int by, int bz, ForgeDirection side, boolean fallback) {
        return here(bx, by, bz) ? block.isSideSolid(this, bx, by, bz, side) : fallback;
    }
}
