/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.breaking.BreakingDropWorld;

/**
 * A garden that exists only while a plant is worked out: endless flat soil under open sky in full light, with water
 * beside the plant. Plants grow in it by their own code, so that every mod decides itself what its plants become.
 */
final class GrowthWorld extends BreakingDropWorld {

    static final int GROUND = 63;
    /** No tree of any mod needs more; a runaway generator ends here. */
    private static final int MOST_BLOCKS = 60000;

    static final class Cell {

        final int x;
        final int y;
        final int z;
        Block block;
        int meta;
        TileEntity tile;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private final Map<Long, Cell> cells = new LinkedHashMap<Long, Cell>();
    private final Chunk chunk;
    private Block soil;
    private int soilMeta;
    private BiomeGenBase biome;
    private WorldChunkManager climate;
    private BiomeGenBase climateOf;
    private long changes;
    private int light = 15;

    GrowthWorld(World real) {
        super(real);
        chunk = new EmptyChunk(this, 0, 0);
    }

    void clear(World real, Block ground, int groundMeta, BiomeGenBase climate) {
        prepare(real, null, 0);
        cells.clear();
        changes = 0L;
        soil = ground;
        soilMeta = groundMeta;
        light = 15;
        biome = climate == null ? BiomeGenBase.plains : climate;
        put(-1, GROUND, 0, Blocks.water, 0);
        changes = 0L;
    }

    /** Some crops only grow in the dark. */
    void light(int level) {
        light = level;
    }

    /** Puts a block under the soil; ores of GregTech have far higher numbers than the game itself knows. */
    void lay(Block block, int meta) {
        put(0, GROUND - 1, 0, block, 0);
        Cell cell = cell(0, GROUND - 1, 0);
        if (cell != null) {
            cell.meta = meta;
        }
    }

    long changes() {
        return changes;
    }

    /** All that stands above the ground, the lowest and oldest first. */
    List<Cell> plants() {
        List<Cell> result = new ArrayList<Cell>();
        for (Cell cell : cells.values()) {
            if (cell.y > GROUND && cell.block != Blocks.air) {
                result.add(cell);
            }
        }
        return result;
    }

    List<ItemStack> drops() {
        return captured();
    }

    void end() {
        finish();
        cells.clear();
    }

    private static Long at(int x, int y, int z) {
        return Long.valueOf((x + 33554432L & 0x3FFFFFFL) << 36 | (z + 33554432L & 0x3FFFFFFL) << 10 | y & 0x3FFL);
    }

    private Cell cell(int x, int y, int z) {
        return cells.get(at(x, y, z));
    }

    private boolean put(int x, int y, int z, Block block, int meta) {
        if (y < 0 || y > 255) {
            return false;
        }
        Block next = block == null ? Blocks.air : block;
        if (getBlock(x, y, z) == next && getBlockMetadata(x, y, z) == meta) {
            return false;
        }
        Cell cell = cell(x, y, z);
        if (cell == null) {
            if (cells.size() >= MOST_BLOCKS) {
                throw new IllegalStateException("The plant does not stop growing");
            }
            cell = new Cell(x, y, z);
            cells.put(at(x, y, z), cell);
        }
        if (cell.block != next) {
            cell.tile = null;
        }
        cell.block = next;
        cell.meta = meta & 15;
        changes++;
        return true;
    }

    // ------------------------------------------------------------------ blocks

    @Override
    public Block getBlock(int x, int y, int z) {
        if (cells == null) {
            return Blocks.air;
        }
        Cell cell = cell(x, y, z);
        if (cell != null) {
            return cell.block;
        }
        return y > GROUND || soil == null ? Blocks.air : y == GROUND ? soil : y > 0 ? Blocks.dirt : Blocks.bedrock;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Cell cell = cells == null ? null : cell(x, y, z);
        return cell != null ? cell.meta : y == GROUND ? soilMeta : 0;
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        return getBlock(x, y, z).isAir(this, x, y, z);
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block, int metadata, int flags) {
        return put(x, y, z, block, metadata);
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block) {
        return put(x, y, z, block, 0);
    }

    @Override
    public boolean setBlockToAir(int x, int y, int z) {
        return put(x, y, z, Blocks.air, 0);
    }

    @Override
    public boolean func_147480_a(int x, int y, int z, boolean drop) {
        Block block = getBlock(x, y, z);
        if (block == Blocks.air) {
            return false;
        }
        if (drop) {
            block.dropBlockAsItem(this, x, y, z, getBlockMetadata(x, y, z), 0);
        }
        return put(x, y, z, Blocks.air, 0);
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int metadata, int flags) {
        return put(x, y, z, getBlock(x, y, z), metadata);
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        Cell cell = cell(x, y, z);
        if (cell == null) {
            return null;
        }
        if (cell.tile == null && cell.block.hasTileEntity(cell.meta)) {
            TileEntity made = cell.block.createTileEntity(this, cell.meta);
            if (made != null) {
                setTileEntity(x, y, z, made);
            }
        }
        return cell.tile;
    }

    @Override
    public void setTileEntity(int x, int y, int z, TileEntity tile) {
        Cell cell = cell(x, y, z);
        if (cell != null) {
            cell.tile = tile;
            if (tile != null) {
                tile.setWorldObj(this);
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
            }
        }
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        Cell cell = cell(x, y, z);
        if (cell != null) {
            cell.tile = null;
        }
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean otherwise) {
        return getBlock(x, y, z).isSideSolid(this, x, y, z, side);
    }

    @Override
    public boolean canPlaceEntityOnSide(Block block, int x, int y, int z, boolean ignoreEntities, int side,
        Entity entity, ItemStack stack) {
        return getBlock(x, y, z).isReplaceable(this, x, y, z) && block.canReplace(this, x, y, z, side, stack);
    }

    // ------------------------------------------------------------------ the surroundings

    @Override
    public boolean blockExists(int x, int y, int z) {
        return y >= 0 && y < 256;
    }

    @Override
    public boolean checkChunksExist(int x1, int y1, int z1, int x2, int y2, int z2) {
        return y2 >= 0 && y1 < 256;
    }

    @Override
    public boolean doChunksNearChunkExist(int x, int y, int z, int range) {
        return true;
    }

    @Override
    public boolean chunkExists(int x, int z) {
        return true;
    }

    @Override
    public Chunk getChunkFromChunkCoords(int x, int z) {
        return chunk;
    }

    @Override
    public Chunk getChunkFromBlockCoords(int x, int z) {
        return chunk;
    }

    /** Trees of Forestry ask here for the climate. */
    @Override
    public WorldChunkManager getWorldChunkManager() {
        if (biome == null) {
            return super.getWorldChunkManager();
        }
        if (climate == null || climateOf != biome) {
            climate = new WorldChunkManagerHell(biome, biome.rainfall);
            climateOf = biome;
        }
        return climate;
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return biome;
    }

    @Override
    public BiomeGenBase getBiomeGenForCoordsBody(int x, int z) {
        return biome;
    }

    @Override
    public int getBlockLightValue(int x, int y, int z) {
        return light;
    }

    @Override
    public int getFullBlockLightValue(int x, int y, int z) {
        return light;
    }

    @Override
    public int getBlockLightValue_do(int x, int y, int z, boolean checkingNeighbor) {
        return light;
    }

    @Override
    public int getSavedLightValue(EnumSkyBlock type, int x, int y, int z) {
        return light;
    }

    @Override
    public float getLightBrightness(int x, int y, int z) {
        return 1.0F;
    }

    @Override
    public boolean canBlockSeeTheSky(int x, int y, int z) {
        return true;
    }

    @Override
    public boolean isDaytime() {
        return true;
    }

    @Override
    public int getHeightValue(int x, int z) {
        for (int y = 255; y > GROUND; y--) {
            Cell cell = cell(x, y, z);
            if (cell != null && cell.block != Blocks.air) {
                return y + 1;
            }
        }
        return GROUND + 1;
    }

    @Override
    public int getTopSolidOrLiquidBlock(int x, int z) {
        return getHeightValue(x, z);
    }

    @Override
    public int getPrecipitationHeight(int x, int z) {
        return getHeightValue(x, z);
    }

    // ------------------------------------------------------------------ nobody lives here

    @Override
    public boolean checkNoEntityCollision(AxisAlignedBB box) {
        return true;
    }

    @Override
    public boolean checkNoEntityCollision(AxisAlignedBB box, Entity entity) {
        return true;
    }

    @Override
    public <T> List<T> getEntitiesWithinAABB(Class<T> type, AxisAlignedBB box) {
        return Collections.emptyList();
    }

    @Override
    public List<Entity> getEntitiesWithinAABBExcludingEntity(Entity entity, AxisAlignedBB box) {
        return Collections.emptyList();
    }

    @Override
    public EntityPlayer getClosestPlayer(double x, double y, double z, double distance) {
        return null;
    }
}
