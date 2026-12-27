package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;
import sun.misc.Unsafe;

/**
 * Formation timestamp timing and sync of the Big/Huge Calculation Crafter. formedAt is set on
 * the server when complete false -> true, persisted, sent in the description packet, and never
 * restarted by a late join or a chunk reload; removing and rebuilding sets a new timestamp.
 */
class GreatCrafterSyncTest {

    static {
        try {
            net.minecraft.tileentity.TileEntity.addMapping(TileEntityGreatCrafter.class, "scc_test_great_crafter");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test registered the same mapping
        }
    }

    private static final class MapWorld extends World {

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
        private GameRules rules;
        private long time;

        private MapWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static MapWorld create() {
            try {
                MapWorld world = (MapWorld) UNSAFE.allocateInstance(MapWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.rules = new GameRules();
                world.isRemote = false;
                world.rand = new Random(7L);
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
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
            }
        }

        void remove(int x, int y, int z) {
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), Blocks.air);
            metadata.put(Long.valueOf(key), Integer.valueOf(0));
            tiles.remove(Long.valueOf(key));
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
        public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
            if (!blocks.containsKey(Long.valueOf(key(x, y, z)))) {
                return false;
            }
            metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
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

    @Test
    void completeTransitionSetsPersistedSynchronizedFormedAtAndRebuildGetsNewOne() {
        MapWorld world = MapWorld.create();
        BlockGreatCrafter coreBlock = new BlockGreatCrafter(SccTier.YELLOW_STAR, 3);
        TileEntityGreatCrafter tile = new TileEntityGreatCrafter(SccTier.YELLOW_STAR, 3);
        world.put(0, 0, 0, coreBlock, tile);
        Block lattice = new BlockCrafterLattice();
        Block spire = new BlockCrafterSpire();
        world.put(1, 0, 0, lattice, null);
        // Complete the 3x3 structure around the core.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    world.put(dx, 0, dz, lattice, null);
                }
            }
        }
        world.put(1, 1, 1, spire, null);
        world.put(1, 1, -1, spire, null);
        world.put(-1, 1, 1, spire, null);
        world.put(-1, 1, -1, spire, null);
        world.time = 77L;

        tile.surveyNow();
        assertTrue(tile.isComplete());
        assertEquals(77L, tile.formedAt());

        // A later survey while still complete must not restart the build pulse.
        world.time = 95L;
        tile.surveyNow();
        assertTrue(tile.isComplete());
        assertEquals(77L, tile.formedAt());

        // Save/load keeps the original timestamp.
        NBTTagCompoundHolder holder = new NBTTagCompoundHolder();
        tile.writeToNBT(holder.tag);
        assertEquals(77L, holder.tag.getLong("gcFormedAt"));
        TileEntityGreatCrafter loaded = new TileEntityGreatCrafter();
        loaded.readFromNBT(holder.tag);
        assertTrue(loaded.isComplete());
        assertEquals(77L, loaded.formedAt());

        // The description packet carries the timestamp; a late client does not invent a new one.
        NBTTagCompoundHolder sync = new NBTTagCompoundHolder();
        tile.writeSync(sync.tag);
        assertEquals(77L, sync.tag.getLong("gcFormedAt"));
        TileEntityGreatCrafter client = new TileEntityGreatCrafter(SccTier.YELLOW_STAR, 3);
        client.readSync(sync.tag);
        assertTrue(client.isComplete());
        assertEquals(77L, client.formedAt());

        // A legacy save without gcFormedAt loads with no replay pulse.
        NBTTagCompoundHolder legacy = new NBTTagCompoundHolder();
        legacy.tag.setBoolean("gcComplete", true);
        legacy.tag.setInteger("gcSize", 3);
        TileEntityGreatCrafter old = new TileEntityGreatCrafter();
        old.readFromNBT(legacy.tag);
        assertTrue(old.isComplete());
        assertEquals(Long.MIN_VALUE, old.formedAt());

        // Breaking a part clears formedAt; rebuilding sets a new server timestamp.
        world.remove(1, 0, 0);
        world.time = 100L;
        tile.surveyNow();
        assertFalse(tile.isComplete());
        assertEquals(Long.MIN_VALUE, tile.formedAt());
        world.put(1, 0, 0, lattice, null);
        world.time = 123L;
        tile.surveyNow();
        assertTrue(tile.isComplete());
        assertEquals(123L, tile.formedAt());
    }

    private static final class NBTTagCompoundHolder {

        final net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
    }
}
