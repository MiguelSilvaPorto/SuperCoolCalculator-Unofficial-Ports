package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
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
import net.minecraft.world.storage.IPlayerFileData;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.WorldInfo;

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
    private ISaveHandler saveHandlerOverride;

    private static final class TestSaveHandler implements ISaveHandler {

        private final File directory;

        TestSaveHandler(File directory) {
            this.directory = directory;
        }

        @Override
        public WorldInfo loadWorldInfo() {
            return null;
        }

        @Override
        public void checkSessionLock() {}

        @Override
        public net.minecraft.world.chunk.storage.IChunkLoader getChunkLoader(
            net.minecraft.world.WorldProvider provider) {
            return null;
        }

        @Override
        public void saveWorldInfoWithPlayer(WorldInfo info, net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void saveWorldInfo(WorldInfo info) {}

        @Override
        public IPlayerFileData getSaveHandler() {
            return null;
        }

        @Override
        public void flush() {}

        @Override
        public File getWorldDirectory() {
            return directory;
        }

        @Override
        public File getMapFileFromName(String name) {
            return null;
        }

        @Override
        public String getWorldDirectoryName() {
            return directory == null ? "test" : directory.getName();
        }
    }

    private VaultBlockWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    static VaultBlockWorld create() {
        return create(null);
    }

    /** A world of its own dimension in a shared world folder, as every WorldServer of one game has. */
    static VaultBlockWorld create(File worldDirectory, final int dimension) {
        VaultBlockWorld world = create(worldDirectory);
        WorldProvider provider = new WorldProvider() {

            @Override
            public String getDimensionName() {
                return "test " + dimension;
            }
        };
        provider.setDimension(dimension);
        try {
            UNSAFE.putObject(world, UNSAFE.objectFieldOffset(World.class.getField("provider")), provider);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
        return world;
    }

    static VaultBlockWorld create(File worldDirectory) {
        try {
            VaultBlockWorld world = (VaultBlockWorld) UNSAFE.allocateInstance(VaultBlockWorld.class);
            world.blocks = new HashMap<Long, Block>();
            world.tiles = new HashMap<Long, TileEntity>();
            world.metadata = new HashMap<Long, Integer>();
            world.rules = new GameRules();
            world.isRemote = false;
            world.rand = new Random(0x5CC0L);
            if (worldDirectory != null) {
                world.saveHandlerOverride = new TestSaveHandler(worldDirectory);
            }
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public ISaveHandler getSaveHandler() {
        return saveHandlerOverride != null ? saveHandlerOverride : super.getSaveHandler();
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
    }

    /** The tile entities of one chunk by position, as the chunk holds them. */
    Map<net.minecraft.world.ChunkPosition, TileEntity> tilesIn(int chunkX, int chunkZ) {
        Map<net.minecraft.world.ChunkPosition, TileEntity> found = new HashMap<net.minecraft.world.ChunkPosition, TileEntity>();
        for (TileEntity tile : tiles.values()) {
            if (tile.xCoord >> 4 == chunkX && tile.zCoord >> 4 == chunkZ) {
                found.put(new net.minecraft.world.ChunkPosition(tile.xCoord & 15, tile.yCoord, tile.zCoord & 15), tile);
            }
        }
        return found;
    }

    /** The end of loading a chunk: only now the blocks of it can be asked for. */
    void appear(TileEntity tile, Block block) {
        long key = key(tile.xCoord, tile.yCoord, tile.zCoord);
        blocks.put(Long.valueOf(key), block);
        metadata.put(Long.valueOf(key), Integer.valueOf(0));
        tiles.put(Long.valueOf(key), tile);
    }

    /** Takes a tile entity away with its chunk: nothing is broken. */
    void vanish(TileEntity tile) {
        long key = key(tile.xCoord, tile.yCoord, tile.zCoord);
        blocks.remove(Long.valueOf(key));
        metadata.remove(Long.valueOf(key));
        tiles.remove(Long.valueOf(key));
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
        TileEntity removed = tiles.remove(Long.valueOf(key(x, y, z)));
        if (removed != null) {
            removed.invalidate();
        }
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

    /** What lies on the ground; every question for entities is answered with all of it. */
    java.util.List<Entity> entities;

    @Override
    @SuppressWarnings("rawtypes")
    public java.util.List getEntitiesWithinAABB(Class type, net.minecraft.util.AxisAlignedBB box) {
        return entities == null ? new java.util.ArrayList<Entity>() : entities;
    }

    @Override
    public void checkSessionLock() {}

    @Override
    public void markBlockForUpdate(int x, int y, int z) {}

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void func_147453_f(int x, int y, int z, Block block) {}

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
    public void playSoundEffect(double x, double y, double z, String name, float volume, float pitch) {}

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
