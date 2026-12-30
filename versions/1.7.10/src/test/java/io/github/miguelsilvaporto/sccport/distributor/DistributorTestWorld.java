package io.github.miguelsilvaporto.sccport.distributor;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;

import foreign.test.DistributorTestBlocks;
import sun.misc.Unsafe;

/** Minimal world for distributor scan, tick and drop tests: loaded chunks never load new ones. */
public final class DistributorTestWorld extends World {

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
    private Map<Long, Chunk> chunks;
    List<Entity> spawned;
    List<int[]> updates;
    long time;
    private ChunkProviderServer chunkProvider;
    private Block emptyBlock;

    private DistributorTestWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    public static DistributorTestWorld create() {
        try {
            DistributorTestWorld world = (DistributorTestWorld) UNSAFE.allocateInstance(DistributorTestWorld.class);
            init(world);
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void init(DistributorTestWorld world) {
        // Unsafe bypasses field initialisers; set every collection explicitly.
        world.blocks = new HashMap<Long, Block>();
        world.metadata = new HashMap<Long, Integer>();
        world.tiles = new HashMap<Long, TileEntity>();
        world.chunks = new HashMap<Long, Chunk>();
        world.spawned = new ArrayList<Entity>();
        world.updates = new ArrayList<int[]>();
        world.isRemote = false;
        world.rand = new Random(0x5CC0L);
        world.time = 0L;
        world.emptyBlock = DistributorTestBlocks.AIR;
        try {
            world.chunkProvider = new ChunkProviderServer(null, null, null);
        } catch (Throwable ignored) {
            world.chunkProvider = null;
        }
        try {
            Field providerField = World.class.getDeclaredField("provider");
            long offset = UNSAFE.objectFieldOffset(providerField);
            WorldProvider provider = new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "DistributorTest";
                }
            };
            provider.setDimension(0);
            UNSAFE.putObject(world, offset, provider);
        } catch (Throwable ignored) {
            // Dimension handling falls back to 0 when provider is null.
        }
    }

    /** Saved data of this dimension, empty as in a new world. */
    public void emptySavedData() {
        try {
            Field field = World.class.getDeclaredField("perWorldStorage");
            UNSAFE.putObject(this, UNSAFE.objectFieldOffset(field), new net.minecraft.world.storage.MapStorage(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
    }

    private static long chunkKey(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) << 32 | (cz & 0xFFFFFFFFL);
    }

    ChunkProviderServer provider() {
        return chunkProvider;
    }

    public void loadChunk(int cx, int cz) {
        long key = chunkKey(cx, cz);
        if (chunks.containsKey(Long.valueOf(key))) {
            return;
        }
        Chunk chunk = new Chunk(this, cx, cz);
        chunks.put(Long.valueOf(key), chunk);
        if (chunkProvider != null) {
            chunkProvider.loadedChunks.add(chunk);
            chunkProvider.loadedChunkHashMap.add(ChunkCoordIntPair.chunkXZ2Int(cx, cz), chunk);
        }
    }

    public void putBlock(int x, int y, int z, Block block, int meta) {
        loadChunk(x >> 4, z >> 4);
        blocks.put(Long.valueOf(key(x, y, z)), block);
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
    }

    public void putTile(int x, int y, int z, Block block, int meta, TileEntity tile) {
        putBlock(x, y, z, block, meta);
        if (tile == null) {
            return;
        }
        tiles.put(Long.valueOf(key(x, y, z)), tile);
        Chunk chunk = chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        if (chunk != null) {
            chunk.chunkTileEntityMap.put(new ChunkPosition(x, y, z), tile);
        }
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        tile.blockType = block;
        tile.setWorldObj(this);
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        if (y < 0 || y >= 256) {
            return false;
        }
        return chunks.containsKey(Long.valueOf(chunkKey(x >> 4, z >> 4)));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block block = blocks.get(Long.valueOf(key(x, y, z)));
        return block == null ? emptyBlock : block;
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
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        return true;
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {
        updates.add(new int[] { x, y, z });
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        spawned.add(entity);
        return true;
    }

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {
        // Test world has no disk chunks.
    }

    @Override
    public void func_147453_f(int x, int y, int z, Block block) {
        // No neighbour updates in the test world.
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        long key = key(x, y, z);
        tiles.remove(Long.valueOf(key));
        Chunk chunk = chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        if (chunk != null) {
            chunk.chunkTileEntityMap.remove(new ChunkPosition(x, y, z));
        }
    }

    @Override
    public long getTotalWorldTime() {
        return time;
    }

    @Override
    public IChunkProvider createChunkProvider() {
        return chunkProvider;
    }

    @Override
    public IChunkProvider getChunkProvider() {
        return chunkProvider;
    }

    @Override
    public Chunk getChunkFromChunkCoords(int cx, int cz) {
        return chunks.get(Long.valueOf(chunkKey(cx, cz)));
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
