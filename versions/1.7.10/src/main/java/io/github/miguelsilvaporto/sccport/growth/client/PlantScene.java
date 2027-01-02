/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.growth.PlantLook;

/** One picture of a plant as a tiny world of its own, from which its blocks draw themselves. */
@SideOnly(Side.CLIENT)
final class PlantScene implements IBlockAccess {

    /** Height of the lowest block; some blocks look strange at the bottom of the world. */
    static final int FLOOR = 64;

    private final Map<Integer, PlantLook.Kind> cells = new HashMap<Integer, PlantLook.Kind>();
    private final Map<PlantLook.Kind, TileEntity> tiles = new HashMap<PlantLook.Kind, TileEntity>();
    private final World world;
    private final int light;

    PlantScene(World world, PlantLook look, byte[] frame, int light) {
        this.world = world;
        this.light = light;
        for (int at = 0; at < frame.length; at += 4) {
            PlantLook.Kind kind = look.kinds()
                .get(frame[at + 3]);
            int y = frame[at + 1] + FLOOR;
            cells.put(key(frame[at], y, frame[at + 2]), kind);
            if (!tiles.containsKey(kind) && kind.block()
                .hasTileEntity(kind.meta())) {
                tiles.put(kind, tile(kind, frame[at], y, frame[at + 2]));
            }
        }
    }

    private TileEntity tile(PlantLook.Kind kind, int x, int y, int z) {
        TileEntity tile = kind.block()
            .createTileEntity(world, kind.meta());
        if (tile != null) {
            if (kind.data() != null) {
                tile.readFromNBT(kind.data());
            }
            tile.setWorldObj(world);
            tile.blockType = kind.block();
            tile.blockMetadata = kind.meta();
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
        }
        return tile;
    }

    private static Integer key(int x, int y, int z) {
        return Integer.valueOf((x + 512 & 1023) << 20 | (z + 512 & 1023) << 10 | y & 1023);
    }

    private PlantLook.Kind cell(int x, int y, int z) {
        return cells.get(key(x, y, z));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        PlantLook.Kind kind = cell(x, y, z);
        return kind != null ? kind.block() : y < FLOOR ? Blocks.dirt : Blocks.air;
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        PlantLook.Kind kind = cell(x, y, z);
        return kind == null ? null : tiles.get(kind);
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int least) {
        return light;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        PlantLook.Kind kind = cell(x, y, z);
        return kind == null ? 0 : kind.meta();
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
        return 0;
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        return getBlock(x, y, z) == Blocks.air;
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return BiomeGenBase.plains;
    }

    @Override
    public int getHeight() {
        return 256;
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return false;
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean otherwise) {
        return y < FLOOR;
    }
}
