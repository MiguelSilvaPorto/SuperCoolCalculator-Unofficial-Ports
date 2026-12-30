package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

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

/** Minimal in-memory world for chunk unload, calculator sync and probe tests. */
final class FakeWorldMap extends World {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private Map<Long, Block> blocks;
    private Map<Long, Integer> metadata;
    private Map<Long, TileEntity> tiles;
    private Set<Long> unloaded;
    private GameRules rules;
    private long time;

    private FakeWorldMap() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    static FakeWorldMap create() {
        try {
            FakeWorldMap world = (FakeWorldMap) UNSAFE.allocateInstance(FakeWorldMap.class);
            world.blocks = new HashMap<Long, Block>();
            world.metadata = new HashMap<Long, Integer>();
            world.tiles = new HashMap<Long, TileEntity>();
            world.unloaded = new HashSet<Long>();
            world.rules = new GameRules();
            world.isRemote = false;
            world.rand = new Random(11L);
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    void put(int x, int y, int z, Block block, TileEntity tile) {
        time++;
        long key = key(x, y, z);
        blocks.put(Long.valueOf(key), block);
        metadata.put(Long.valueOf(key), Integer.valueOf(0));
        unloaded.remove(Long.valueOf(key));
        if (tile != null) {
            tiles.put(Long.valueOf(key), tile);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.blockType = block;
            tile.setWorldObj(this);
        }
    }

    void remove(int x, int y, int z) {
        time++;
        long key = key(x, y, z);
        blocks.remove(Long.valueOf(key));
        TileEntity tile = tiles.remove(Long.valueOf(key));
        if (tile != null) {
            tile.invalidate();
        }
    }

    void unload(int x, int y, int z) {
        time++;
        unloaded.add(Long.valueOf(key(x, y, z)));
    }

    void load(int x, int y, int z) {
        time++;
        unloaded.remove(Long.valueOf(key(x, y, z)));
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        return !unloaded.contains(Long.valueOf(key(x, y, z)));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block block = blocks.get(Long.valueOf(key(x, y, z)));
        return block == null ? Blocks.air : block;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Integer value = metadata.get(Long.valueOf(key(x, y, z)));
        return value == null ? 0 : value.intValue();
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return tiles.get(Long.valueOf(key(x, y, z)));
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        long at = key(x, y, z);
        if (!blocks.containsKey(Long.valueOf(at))) {
            return false;
        }
        metadata.put(Long.valueOf(at), Integer.valueOf(meta));
        return true;
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {}

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void func_147453_f(int x, int y, int z, Block block) {}

    @Override
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

    @Override
    public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {}

    @Override
    public long getTotalWorldTime() {
        return time;
    }

    @Override
    public long getWorldTime() {
        return time;
    }

    @Override
    public GameRules getGameRules() {
        return rules;
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        return false;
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
