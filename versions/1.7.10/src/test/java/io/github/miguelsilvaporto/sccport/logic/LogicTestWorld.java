package io.github.miguelsilvaporto.sccport.logic;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;

import sun.misc.Unsafe;

/** Minimal in-memory World for Logic Calculator tile, network, redstone and persistence tests. */
final class LogicTestWorld extends World {

    private static final Unsafe UNSAFE;
    private static final long PROVIDER_OFFSET;
    private static final long STORAGE_OFFSET;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
            PROVIDER_OFFSET = UNSAFE.objectFieldOffset(World.class.getDeclaredField("provider"));
            STORAGE_OFFSET = UNSAFE.objectFieldOffset(World.class.getDeclaredField("perWorldStorage"));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private Map<Long, Block> blocks;
    private Map<Long, Integer> metadata;
    private Map<Long, TileEntity> tiles;
    private Map<Long, Chunk> chunks;
    private Map<Long, Integer> indirectPower;
    private ChunkProviderServer chunkProvider;
    private Block emptyBlock;
    List<Entity> spawned = new ArrayList<Entity>();
    List<int[]> updates = new ArrayList<int[]>();
    int notifications;
    private net.minecraft.world.storage.WorldInfo info;
    long time;
    boolean powered;

    private LogicTestWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    static LogicTestWorld create() {
        try {
            LogicTestWorld world = (LogicTestWorld) UNSAFE.allocateInstance(LogicTestWorld.class);
            init(world);
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void init(LogicTestWorld world) {
        world.blocks = new HashMap<Long, Block>();
        world.metadata = new HashMap<Long, Integer>();
        world.tiles = new HashMap<Long, TileEntity>();
        world.chunks = new HashMap<Long, Chunk>();
        world.indirectPower = new HashMap<Long, Integer>();
        world.spawned = new ArrayList<Entity>();
        world.updates = new ArrayList<int[]>();
        world.isRemote = false;
        world.rand = new Random(0x5CC0BEA7L);
        world.emptyBlock = Material.air == null ? null : net.minecraft.init.Blocks.air;
        world.powered = false;
        world.time = 0L;
        world.playerEntities = new ArrayList<net.minecraft.entity.player.EntityPlayer>();
        try {
            world.chunkProvider = new ChunkProviderServer(null, null, null);
        } catch (Throwable ignored) {
            world.chunkProvider = null;
        }
        try {
            WorldProvider provider = new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "LogicTest";
                }
            };
            provider.setDimension(0);
            UNSAFE.putObject(world, PROVIDER_OFFSET, provider);
        } catch (Throwable ignored) {
            // dimension falls back to 0
        }
        try {
            ISaveHandler handler = (ISaveHandler) Proxy.newProxyInstance(
                LogicTestWorld.class.getClassLoader(),
                new Class<?>[] { ISaveHandler.class },
                new InvocationHandler() {

                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Class<?> type = method.getReturnType();
                        if (type == boolean.class) {
                            return Boolean.FALSE;
                        }
                        if (type == int.class) {
                            return Integer.valueOf(0);
                        }
                        if (type == long.class) {
                            return Long.valueOf(0L);
                        }
                        return null;
                    }
                });
            UNSAFE.putObject(world, STORAGE_OFFSET, new MapStorage(handler));
        } catch (Throwable ignored) {
            // order tests requiring per-world storage are skipped when null
        }
        try {
            world.info = new net.minecraft.world.storage.WorldInfo(
                new WorldSettings(12345L, WorldSettings.GameType.SURVIVAL, true, false, WorldType.DEFAULT),
                "logic_test");
            world.info.setServerInitialized(true);
            world.info.setSpawnPosition(0, 64, 0);
            world.info.getGameRulesInstance()
                .setOrCreateGameRule("doTileDrops", "false");
        } catch (Throwable ignored) {
            world.info = null;
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
    }

    private static long chunkKey(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) << 32 | (cz & 0xFFFFFFFFL);
    }

    void loadChunk(int cx, int cz) {
        long key = chunkKey(cx, cz);
        if (chunks.containsKey(Long.valueOf(key))) {
            return;
        }
        Chunk chunk = new Chunk(this, cx, cz);
        chunks.put(Long.valueOf(key), chunk);
        if (chunkProvider != null) {
            chunkProvider.loadedChunks.add(chunk);
        }
    }

    void putBlock(int x, int y, int z, Block block, int meta) {
        loadChunk(x >> 4, z >> 4);
        blocks.put(Long.valueOf(key(x, y, z)), block);
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
    }

    void putTile(int x, int y, int z, Block block, int meta, TileEntity tile) {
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

    void removeBlock(int x, int y, int z) {
        long key = key(x, y, z);
        blocks.put(Long.valueOf(key), net.minecraft.init.Blocks.air);
        metadata.put(Long.valueOf(key), Integer.valueOf(0));
        removeTileEntity(x, y, z);
    }

    void setIndirectPower(int x, int y, int z, int side, int level) {
        loadChunk(x >> 4, z >> 4);
        indirectPower.put(Long.valueOf(key(x, y, z) * 8L + side), Integer.valueOf(level));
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
        return block == null ? net.minecraft.init.Blocks.air : block;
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
    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        removeTileEntity(x, y, z);
        putBlock(x, y, z, block == null ? net.minecraft.init.Blocks.air : block, meta);
        return true;
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        return true;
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
    public void setTileEntity(int x, int y, int z, TileEntity tile) {
        if (tile == null) {
            removeTileEntity(x, y, z);
            return;
        }
        tiles.put(Long.valueOf(key(x, y, z)), tile);
        Chunk chunk = chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        if (chunk != null) {
            chunk.chunkTileEntityMap.put(new ChunkPosition(x, y, z), tile);
        }
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {
        updates.add(new int[] { x, y, z });
    }

    @Override
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void func_147453_f(int x, int y, int z, Block block) {}

    @Override
    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {
        notifications++;
    }

    @Override
    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int side) {
        notifications++;
    }

    @Override
    public void notifyBlockChange(int x, int y, int z, Block block) {
        notifications++;
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        spawned.add(entity);
        return true;
    }

    @Override
    public boolean isBlockIndirectlyGettingPowered(int x, int y, int z) {
        return powered;
    }

    @Override
    public int getIndirectPowerLevelTo(int x, int y, int z, int side) {
        Integer value = indirectPower.get(Long.valueOf(key(x, y, z) * 8L + side));
        return value == null ? 0 : value.intValue();
    }

    @Override
    public net.minecraft.world.storage.WorldInfo getWorldInfo() {
        return info;
    }

    @Override
    public ChunkCoordinates getSpawnPoint() {
        return new ChunkCoordinates(0, 64, 0);
    }

    @Override
    public GameRules getGameRules() {
        return info.getGameRulesInstance();
    }

    @Override
    public long getTotalWorldTime() {
        return time;
    }

    @Override
    public long getWorldTime() {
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
