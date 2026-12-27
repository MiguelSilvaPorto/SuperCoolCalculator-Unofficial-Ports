package io.github.miguelsilvaporto.sccport.vault;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import sun.misc.Unsafe;

/**
 * Minimal world for block break/drop unit tests. It bypasses the World constructor (which needs a
 * save handler and a real chunk provider) and implements only the calls the vault block makes.
 */
final class VaultBlockWorld extends World {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (Unsafe) unsafeField.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private Map<Long, Block> blocks;
    private Map<Long, TileEntity> tiles;
    private Map<Long, Integer> metadata;
    private GameRules rules;

    private VaultBlockWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    static VaultBlockWorld create() {
        try {
            VaultBlockWorld world = (VaultBlockWorld) UNSAFE.allocateInstance(VaultBlockWorld.class);
            world.blocks = new HashMap<Long, Block>();
            world.tiles = new HashMap<Long, TileEntity>();
            world.metadata = new HashMap<Long, Integer>();
            world.rules = new GameRules();
            world.isRemote = false;
            world.rand = new Random(0x5CC0L);
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
    }

    void put(int x, int y, int z, Block block, TileEntity tile) {
        long key = key(x, y, z);
        blocks.put(Long.valueOf(key), block);
        metadata.put(Long.valueOf(key), Integer.valueOf(0));
        if (tile != null) {
            tiles.put(Long.valueOf(key), tile);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.blockType = block;
            tile.setWorldObj(this);
            tile.validate();
        }
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        return blocks.containsKey(Long.valueOf(key(x, y, z)));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block block = blocks.get(Long.valueOf(key(x, y, z)));
        return block == null ? Blocks.air : block;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Integer meta = metadata.get(Long.valueOf(key(x, y, z)));
        return meta == null ? 0 : meta.intValue();
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return tiles.get(Long.valueOf(key(x, y, z)));
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        tiles.remove(Long.valueOf(key(x, y, z)));
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        return true;
    }

    @Override
    public boolean setBlockToAir(int x, int y, int z) {
        long key = key(x, y, z);
        Block block = blocks.remove(Long.valueOf(key));
        if (block == null) {
            return false;
        }
        Integer meta = metadata.remove(Long.valueOf(key));
        block.breakBlock(this, x, y, z, block, meta == null ? 0 : meta.intValue());
        tiles.remove(Long.valueOf(key));
        return true;
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        long key = key(x, y, z);
        blocks.put(Long.valueOf(key), block);
        metadata.put(Long.valueOf(key), Integer.valueOf(meta));
        return true;
    }

    @Override
    public GameRules getGameRules() {
        return rules;
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {}

    @Override
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

    @Override
    public long getTotalWorldTime() {
        return 0L;
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        return true;
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return null;
    }

    @Override
    protected int func_152379_p() {
        return 0;
    }

    @Override
    public Entity getEntityByID(int id) {
        return null;
    }
}
