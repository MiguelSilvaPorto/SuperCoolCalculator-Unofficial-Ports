package io.github.miguelsilvaporto.sccport.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.TileEntityJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;
import sun.misc.Unsafe;

class FacadeLightTest {

    private static final Unsafe UNSAFE;
    private static final int BASE = 4000;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class AirBlock extends SecurityTestSupport.TestBlock {

        AirBlock() {
            super(Material.air);
            withBounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return false;
        }

        @Override
        public int getLightOpacity() {
            return 0;
        }

        @Override
        public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
            return 0;
        }
    }

    private static final class LightBlock extends SecurityTestSupport.TestBlock {

        LightBlock() {
            super(Material.rock);
            withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public int getLightValue() {
            return 14;
        }
    }

    private static final class ClearGlassBlock extends SecurityTestSupport.TestBlock {

        ClearGlassBlock() {
            super(Material.glass);
            withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    private static final class PositionalBlock extends SecurityTestSupport.TestBlock {

        private final int opacity;

        PositionalBlock(int opacity) {
            super(Material.glass);
            this.opacity = opacity;
            withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public int getLightOpacity() {
            return 0;
        }

        @Override
        public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
            return opacity;
        }
    }

    /** A small world with real chunks, so the vanilla light engine runs during these tests. */
    private static final class LightWorld extends World {

        private Map<Long, Chunk> chunks;
        private Map<Long, TileEntity> tiles;
        private List<Object> accesses;
        int lightChecks;
        private long time;
        Block stone;
        Block glass;
        Block positional;
        Block source;

        private LightWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static LightWorld create(Block stone, Block glass, Block positional, Block source) {
            try {
                LightWorld world = (LightWorld) UNSAFE.allocateInstance(LightWorld.class);
                init(world, stone, glass, positional, source);
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static void init(LightWorld world, Block stone, Block glass, Block positional, Block source) {
            world.chunks = new HashMap<Long, Chunk>();
            world.tiles = new HashMap<Long, TileEntity>();
            world.accesses = new ArrayList<Object>();
            world.isRemote = false;
            world.rand = new Random(7L);
            world.time = 0L;
            world.lightChecks = 0;
            world.stone = stone;
            world.glass = glass;
            world.positional = positional;
            world.source = source;
            put(world, "theProfiler", new Profiler());
            put(world, "worldAccesses", world.accesses);
            put(world, "lightUpdateBlockList", new int[32768]);
            put(world, "collidingBoundingBoxes", new ArrayList<Object>());
            put(world, "loadedEntityList", new ArrayList<Object>());
            put(world, "playerEntities", new ArrayList<Object>());
            WorldProvider provider = new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "FacadeLightTest";
                }
            };
            provider.setDimension(0);
            put(world, "provider", provider);
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    Chunk chunk = new Chunk(world, cx, cz);
                    world.chunks.put(Long.valueOf(chunkKey(cx, cz)), chunk);
                }
            }
        }

        private static void put(World world, String name, Object value) {
            try {
                UNSAFE.putObject(world, UNSAFE.objectFieldOffset(World.class.getDeclaredField(name)), value);
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | ((long) z & 0x3FFFFFFL);
        }

        private static long chunkKey(int cx, int cz) {
            return ((long) cx & 0xFFFFFFFFL) << 32 | ((long) cz & 0xFFFFFFFFL);
        }

        Chunk chunkAt(int x, int z) {
            return chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return y >= 0 && y < 256 && chunkAt(x, z) != null;
        }

        @Override
        public boolean chunkExists(int cx, int cz) {
            return chunks.containsKey(Long.valueOf(chunkKey(cx, cz)));
        }

        @Override
        public Chunk getChunkFromChunkCoords(int cx, int cz) {
            return chunks.get(Long.valueOf(chunkKey(cx, cz)));
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public void setTileEntity(int x, int y, int z, TileEntity tile) {
            if (tile == null) {
                removeTileEntity(x, y, z);
                return;
            }
            long key = key(x, y, z);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.setWorldObj(this);
            tiles.put(Long.valueOf(key), tile);
            Chunk chunk = chunkAt(x, z);
            if (chunk != null) {
                chunk.chunkTileEntityMap.put(new ChunkPosition(x & 15, y, z & 15), tile);
            }
        }

        @Override
        public void removeTileEntity(int x, int y, int z) {
            tiles.remove(Long.valueOf(key(x, y, z)));
            Chunk chunk = chunkAt(x, z);
            if (chunk != null) {
                chunk.chunkTileEntityMap.remove(new ChunkPosition(x & 15, y, z & 15));
            }
        }

        @Override
        public boolean func_147451_t(int x, int y, int z) {
            lightChecks++;
            return super.func_147451_t(x, y, z);
        }

        @Override
        public void notifyBlockChange(int x, int y, int z, Block block) {}

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {}

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int side) {}

        @Override
        public void markBlockForUpdate(int x, int y, int z) {}

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void func_147453_f(int x, int y, int z, Block block) {}

        @Override
        public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {}

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            return false;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }
    }

    private static Block airBlock;
    private static Block originalAir;
    private static boolean airSaved;

    private static synchronized void ensureAir() {
        if (airBlock == null) {
            airBlock = new AirBlock();
            SecurityTestSupport.registerBlock(airBlock, "minecraft:air", 0);
        }
        if (!airSaved) {
            originalAir = Blocks.air;
            airSaved = true;
        }
        setAir(airBlock);
        assertNotNull(Blocks.air, "air block must be installed");
        assertNotNull(Block.getBlockById(0), "block id 0 must resolve");
    }

    private static synchronized void restoreAir() {
        if (airSaved) {
            setAir(originalAir);
        }
    }

    private static void setAir(Block value) {
        try {
            Field field = Blocks.class.getDeclaredField("air");
            field.setAccessible(true);
            UNSAFE.putObject(UNSAFE.staticFieldBase(field), UNSAFE.staticFieldOffset(field), value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private BlockCable oldCable;
    private BlockCableCovered oldCovered;
    private BlockCableCovered oldClear;
    private FacadeItem oldFacade;
    private BlockCable cable;
    private BlockCableCovered covered;
    private BlockCableCovered clear;
    private FacadeItem facade;
    private Block stone;
    private Block glass;
    private Block positional3;
    private Block source;
    private int nextId = BASE;

    @BeforeEach
    void setUp() {
        ensureAir();
        oldCable = SccPort.cable;
        oldCovered = SccPort.cableCovered;
        oldClear = SccPort.cableCoveredClear;
        oldFacade = SccPort.facade;
        cable = new BlockCable();
        covered = new BlockCableCovered();
        clear = new BlockCableCovered(false, 1);
        facade = new FacadeItem();
        SccPort.cable = cable;
        SccPort.cableCovered = covered;
        SccPort.cableCoveredClear = clear;
        SccPort.facade = facade;
        stone = register(
            new SecurityTestSupport.TestBlock(Material.rock).withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F),
            "stone");
        glass = register(new ClearGlassBlock(), "glass");
        positional3 = register(new PositionalBlock(3), "positional");
        source = register(new LightBlock(), "source");
        register(cable, "cable");
        register(covered, "covered");
        register(clear, "clear");
    }

    @AfterEach
    void tearDown() {
        restoreAir();
        SccPort.cable = oldCable;
        SccPort.cableCovered = oldCovered;
        SccPort.cableCoveredClear = oldClear;
        SccPort.facade = oldFacade;
    }

    private Block register(Block block, String name) {
        int id = nextId++;
        SecurityTestSupport.registerBlock(block, "scc_light_test:" + name + "_" + id, id);
        return block;
    }

    private LightWorld newWorld() {
        return LightWorld.create(stone, glass, positional3, source);
    }

    private static void placeFloorAndSource(LightWorld world) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                world.setBlock(x, 63, z, world.stone, 0, 3);
            }
        }
        world.setBlock(-1, 64, 0, world.source, 0, 3);
        world.setBlock(1, 64, 0, world.glass, 0, 3);
    }

    @Test
    void clearVariantLetsLightThroughAndDelegatesPositionalOpacity() {
        LightWorld world = newWorld();
        TileEntityCable tile = placeCableAt(world, 0, 64, 0);
        assertTrue(tile.setFacade(glass, 0));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        Block clearCovered = world.getBlock(0, 64, 0);
        assertEquals(clear, clearCovered);
        assertEquals(0, clearCovered.getLightOpacity());
        assertEquals(0, clearCovered.getLightOpacity(world, 0, 64, 0));

        TileEntityCable second = placeCableAt(world, 4, 64, 4);
        assertTrue(second.setFacade(positional3, 0));
        assertTrue(BlockCable.applyCovered(world, 4, 64, 4, true));
        assertEquals(
            3,
            world.getBlock(4, 64, 4)
                .getLightOpacity(world, 4, 64, 4));

        TileEntityCable opaqueTile = placeCableAt(world, -4, 64, -4);
        assertTrue(opaqueTile.setFacade(stone, 0));
        assertTrue(BlockCable.applyCovered(world, -4, 64, -4, true));
        Block opaqueCovered = world.getBlock(-4, 64, -4);
        assertEquals(covered, opaqueCovered);
        assertEquals(15, opaqueCovered.getLightOpacity());
        assertEquals(15, opaqueCovered.getLightOpacity(world, -4, 64, -4));
    }

    @Test
    void glassFacadeKeepsSkyAndBlockLightAtItselfAndItsNeighbour() {
        LightWorld world = newWorld();
        placeFloorAndSource(world);
        TileEntityCable tile = placeCableAt(world, 0, 64, 0);
        FakePlayer player = FakePlayer.create(world, "Builder", "00000000-0000-0000-0000-000000000101", false);
        ItemStack stack = FacadeItem.of(glass, 0);
        player.inventory.mainInventory[0] = stack;
        player.inventory.currentItem = 0;
        assertTrue(facade.onItemUse(stack, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));

        assertTrue(tile.hasFacade());
        assertEquals(64, world.getHeightValue(0, 0), "glass facade must not raise the height map");
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0), "sky light at glass facade");
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 1, 64, 0), "sky light at real glass neighbour");
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0), "block light at glass facade");
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0), "block light at real glass neighbour");
    }

    @Test
    void changingBetweenOpaqueAndClearFacadeUpdatesHeightMapAndLight() {
        LightWorld world = newWorld();
        placeFloorAndSource(world);
        TileEntityCable tile = placeCableAt(world, 0, 64, 0);
        assertTrue(tile.setFacade(stone, 0));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        assertEquals(65, world.getHeightValue(0, 0), "opaque facade is solid for the height map");
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        // The open cell above lets the source reach the neighbour around the opaque cube: 14-4.
        assertEquals(10, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        assertTrue(tile.setFacade(glass, 0));
        assertEquals(clear, world.getBlock(0, 64, 0));
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 1, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        assertTrue(tile.setFacade(stone, 0));
        assertEquals(65, world.getHeightValue(0, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
    }

    @Test
    void wrenchingAndExplosionRestoreLightAndHeightMap() {
        LightWorld world = newWorld();
        placeFloorAndSource(world);
        TileEntityCable tile = placeCableAt(world, 0, 64, 0);
        assertTrue(tile.setFacade(stone, 0));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        FakePlayer player = FakePlayer.create(world, "Builder", "00000000-0000-0000-0000-000000000102", false);
        assertTrue(PartWrenchLogic.dismantle(world, 0, 64, 0, player));
        assertEquals(cable, world.getBlock(0, 64, 0));
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        TileEntityCable exploded = (TileEntityCable) world.getTileEntity(0, 64, 0);
        assertNotNull(exploded);
        assertTrue(exploded.setFacade(stone, 0));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        world.getBlock(0, 64, 0)
            .onBlockExploded(world, 0, 64, 0, null);
        assertTrue(
            world.getBlock(0, 64, 0)
                .getMaterial() == Material.air);
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));
    }

    @Test
    void reloadingAnOldDarkWorldRefreshesLightOnce() {
        LightWorld world = newWorld();
        placeFloorAndSource(world);
        TileEntityCable tile = placeCableAt(world, 0, 64, 0);
        assertTrue(tile.setFacade(glass, 0));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        Chunk chunk = world.chunkAt(0, 0);
        chunk.heightMap[0] = 65;
        chunk.setLightValue(EnumSkyBlock.Sky, 0, 64, 0, 0);
        chunk.setLightValue(EnumSkyBlock.Block, 0, 64, 0, 0);
        chunk.setLightValue(EnumSkyBlock.Sky, 1, 64, 0, 0);
        chunk.setLightValue(EnumSkyBlock.Block, 1, 64, 0, 0);
        world.lightChecks = 0;

        tile.validate();

        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 1, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));
        assertEquals(1, world.lightChecks, "loading a covered tile refreshes its light once");
    }

    @Test
    void jobAcceleratorFacadeLightFollowsGlassAndStone() {
        LightWorld world = newWorld();
        placeFloorAndSource(world);
        BlockJobAccelerator hostBlock = (BlockJobAccelerator) register(new BlockJobAccelerator(), "job");
        world.setBlock(0, 64, 0, hostBlock, 0, 3);
        TileEntityJobAccelerator tile = (TileEntityJobAccelerator) world.getTileEntity(0, 64, 0);
        assertNotNull(tile);
        assertEquals(0, hostBlock.getLightOpacity());

        assertTrue(tile.setFacade(glass, 0));
        assertEquals(0, hostBlock.getLightOpacity(world, 0, 64, 0));
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        assertTrue(tile.setFacade(stone, 0));
        assertEquals(15, hostBlock.getLightOpacity(world, 0, 64, 0));
        assertEquals(65, world.getHeightValue(0, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(10, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        tile.clearFacade();
        assertEquals(0, hostBlock.getLightOpacity(world, 0, 64, 0));
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        assertTrue(tile.setFacade(stone, 0));
        world.getBlock(0, 64, 0)
            .onBlockExploded(world, 0, 64, 0, null);
        assertTrue(
            world.getBlock(0, 64, 0)
                .getMaterial() == Material.air);
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
    }

    @Test
    void wormholeGateFacadeLightFollowsGlassAndStone() {
        LightWorld world = newWorld();
        placeFloorAndSource(world);
        BlockWormholeGate hostBlock = (BlockWormholeGate) register(new BlockWormholeGate(), "gate");
        world.setBlock(0, 64, 0, hostBlock, 0, 3);
        TileEntityWormholeGate tile = (TileEntityWormholeGate) world.getTileEntity(0, 64, 0);
        assertNotNull(tile);
        assertTrue(tile.setFacade(glass, 0));
        assertEquals(0, hostBlock.getLightOpacity(world, 0, 64, 0));
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        assertTrue(tile.setFacade(stone, 0));
        assertEquals(15, hostBlock.getLightOpacity(world, 0, 64, 0));
        assertEquals(65, world.getHeightValue(0, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(10, world.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));

        tile.clearFacade();
        assertEquals(15, hostBlock.getLightOpacity(world, 0, 64, 0));
        assertEquals(65, world.getHeightValue(0, 0));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));

        tile.setFacade(stone, 0);
        world.getBlock(0, 64, 0)
            .onBlockExploded(world, 0, 64, 0, null);
        assertTrue(
            world.getBlock(0, 64, 0)
                .getMaterial() == Material.air);
        assertEquals(64, world.getHeightValue(0, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, world.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
    }

    @Test
    void reloadingAHostFacadeRepairsDarkOrOldLightOnce() {
        LightWorld gateWorld = newWorld();
        placeFloorAndSource(gateWorld);
        BlockWormholeGate gateBlock = (BlockWormholeGate) register(new BlockWormholeGate(), "gate_load");
        gateWorld.setBlock(0, 64, 0, gateBlock, 0, 3);
        TileEntityWormholeGate gate = (TileEntityWormholeGate) gateWorld.getTileEntity(0, 64, 0);
        assertNotNull(gate);
        assertTrue(gate.setFacade(glass, 0));
        Chunk gateChunk = gateWorld.chunkAt(0, 0);
        gateChunk.heightMap[0] = 65;
        gateChunk.setLightValue(EnumSkyBlock.Sky, 0, 64, 0, 0);
        gateChunk.setLightValue(EnumSkyBlock.Block, 0, 64, 0, 0);
        gateChunk.setLightValue(EnumSkyBlock.Sky, 1, 64, 0, 0);
        gateChunk.setLightValue(EnumSkyBlock.Block, 1, 64, 0, 0);
        gateWorld.lightChecks = 0;
        gate.validate();
        assertEquals(64, gateWorld.getHeightValue(0, 0));
        assertEquals(15, gateWorld.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, gateWorld.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(12, gateWorld.getSavedLightValue(EnumSkyBlock.Block, 1, 64, 0));
        assertEquals(1, gateWorld.lightChecks);

        LightWorld acceleratorWorld = newWorld();
        placeFloorAndSource(acceleratorWorld);
        BlockJobAccelerator acceleratorBlock = (BlockJobAccelerator) register(new BlockJobAccelerator(), "job_load");
        acceleratorWorld.setBlock(0, 64, 0, acceleratorBlock, 0, 3);
        TileEntityJobAccelerator accelerator = (TileEntityJobAccelerator) acceleratorWorld.getTileEntity(0, 64, 0);
        assertNotNull(accelerator);
        assertTrue(accelerator.setFacade(stone, 0));
        Chunk acceleratorChunk = acceleratorWorld.chunkAt(0, 0);
        acceleratorChunk.heightMap[0] = 64;
        acceleratorChunk.setLightValue(EnumSkyBlock.Sky, 0, 64, 0, 15);
        acceleratorChunk.setLightValue(EnumSkyBlock.Block, 0, 64, 0, 13);
        acceleratorChunk.setLightValue(EnumSkyBlock.Sky, 1, 64, 0, 15);
        acceleratorChunk.setLightValue(EnumSkyBlock.Block, 1, 64, 0, 12);
        acceleratorWorld.lightChecks = 0;
        accelerator.validate();
        assertEquals(65, acceleratorWorld.getHeightValue(0, 0));
        assertEquals(0, acceleratorWorld.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(0, acceleratorWorld.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
        assertEquals(1, acceleratorWorld.lightChecks);
    }

    @Test
    void wrenchingAHostFacadeUpdatesHeightMapAndLight() {
        LightWorld gateWorld = newWorld();
        placeFloorAndSource(gateWorld);
        BlockWormholeGate gateBlock = (BlockWormholeGate) register(new BlockWormholeGate(), "gate_wrench");
        gateWorld.setBlock(0, 64, 0, gateBlock, 0, 3);
        TileEntityWormholeGate gate = (TileEntityWormholeGate) gateWorld.getTileEntity(0, 64, 0);
        assertNotNull(gate);
        assertTrue(gate.setFacade(glass, 0));
        assertEquals(64, gateWorld.getHeightValue(0, 0));
        FakePlayer player = FakePlayer.create(gateWorld, "Builder", "00000000-0000-0000-0000-000000000103", false);
        assertTrue(PartWrenchLogic.dismantle(gateWorld, 0, 64, 0, player));
        assertEquals(gateBlock, gateWorld.getBlock(0, 64, 0));
        assertEquals(65, gateWorld.getHeightValue(0, 0));
        assertEquals(0, gateWorld.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));

        LightWorld acceleratorWorld = newWorld();
        placeFloorAndSource(acceleratorWorld);
        BlockJobAccelerator acceleratorBlock = (BlockJobAccelerator) register(new BlockJobAccelerator(), "job_wrench");
        acceleratorWorld.setBlock(0, 64, 0, acceleratorBlock, 0, 3);
        TileEntityJobAccelerator accelerator = (TileEntityJobAccelerator) acceleratorWorld.getTileEntity(0, 64, 0);
        assertNotNull(accelerator);
        assertTrue(accelerator.setFacade(stone, 0));
        assertEquals(65, acceleratorWorld.getHeightValue(0, 0));
        FakePlayer builder = FakePlayer
            .create(acceleratorWorld, "Builder", "00000000-0000-0000-0000-000000000104", false);
        assertTrue(PartWrenchLogic.dismantle(acceleratorWorld, 0, 64, 0, builder));
        assertEquals(acceleratorBlock, acceleratorWorld.getBlock(0, 64, 0));
        assertEquals(64, acceleratorWorld.getHeightValue(0, 0));
        assertEquals(15, acceleratorWorld.getSavedLightValue(EnumSkyBlock.Sky, 0, 64, 0));
        assertEquals(13, acceleratorWorld.getSavedLightValue(EnumSkyBlock.Block, 0, 64, 0));
    }

    private TileEntityCable placeCableAt(LightWorld world, int x, int y, int z) {
        world.setBlock(x, y, z, cable, BlockCable.META_CABLE, 3);
        TileEntity tile = world.getTileEntity(x, y, z);
        assertNotNull(tile, "cable tile");
        return (TileEntityCable) tile;
    }
}
