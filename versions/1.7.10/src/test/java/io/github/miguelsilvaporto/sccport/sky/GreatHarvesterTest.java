package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;
import io.github.miguelsilvaporto.sccport.structure.StructureWorld;
import sun.misc.Unsafe;

class GreatHarvesterTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SkyTestSupport.init();
    }

    @Test
    void skyHarvesterRenderBoundsAndDistanceFollowSize() {
        TileEntitySkyHarvester single = new TileEntitySkyHarvester(1);
        single.xCoord = 1;
        single.yCoord = 64;
        single.zCoord = 2;
        AxisAlignedBB singleBox = single.getRenderBoundingBox();
        assertEquals(1.0D, singleBox.minX, 0.0D);
        assertEquals(64.0D, singleBox.minY, 0.0D);
        assertEquals(2.0D, singleBox.minZ, 0.0D);
        assertEquals(2.0D, singleBox.maxX, 0.0D);
        assertEquals(69.0D, singleBox.maxY, 0.0D);
        assertEquals(3.0D, singleBox.maxZ, 0.0D);
        assertEquals(256.0D * 256.0D, single.getMaxRenderDistanceSquared(), 0.0D);

        TileEntitySkyHarvester big = new TileEntitySkyHarvester(3);
        big.xCoord = 10;
        big.yCoord = 64;
        big.zCoord = 20;
        AxisAlignedBB bigBox = big.getRenderBoundingBox();
        assertEquals(10.0D - 2.1D, bigBox.minX, 0.0D);
        assertEquals(64.0D, bigBox.minY, 0.0D);
        assertEquals(20.0D - 2.1D, bigBox.minZ, 0.0D);
        assertEquals(11.0D + 2.1D, bigBox.maxX, 0.0D);
        assertEquals(
            64.0D + 1.0D
                + big.core()
                    .lensHeight()
                + 3.0D,
            bigBox.maxY,
            0.0D);
        assertEquals(21.0D + 2.1D, bigBox.maxZ, 0.0D);
        assertEquals(256.0D * 256.0D, big.getMaxRenderDistanceSquared(), 0.0D);

        TileEntitySkyHarvester huge = new TileEntitySkyHarvester(5);
        huge.xCoord = 0;
        huge.yCoord = 64;
        huge.zCoord = 0;
        AxisAlignedBB hugeBox = huge.getRenderBoundingBox();
        assertEquals(-6.0D, hugeBox.minX, 0.0D);
        assertEquals(7.0D, hugeBox.maxX, 0.0D);
        assertEquals(
            64.0D + 1.0D
                + huge.core()
                    .lensHeight()
                + 3.0D,
            hugeBox.maxY,
            0.0D);
        assertEquals(256.0D * 256.0D, huge.getMaxRenderDistanceSquared(), 0.0D);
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
        private Set<Long> unloaded;
        private GameRules rules;

        private MapWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static MapWorld create() {
            try {
                MapWorld world = (MapWorld) UNSAFE.allocateInstance(MapWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.unloaded = new HashSet<Long>();
                world.rules = new GameRules();
                world.isRemote = false;
                world.rand = new Random(1L);
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        void put(int x, int y, int z, Block block) {
            put(x, y, z, block, 0);
        }

        void put(int x, int y, int z, Block block, int meta) {
            long key = key(x, y, z);
            unloaded.remove(Long.valueOf(key));
            if (block == null || block == Blocks.air) {
                blocks.remove(Long.valueOf(key));
                metadata.remove(Long.valueOf(key));
                return;
            }
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
        }

        void unload(int x, int y, int z) {
            unloaded.add(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            long key = key(x, y, z);
            return !unloaded.contains(Long.valueOf(key));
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
        public GameRules getGameRules() {
            return rules;
        }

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

    private static void placeMasts(MapWorld world, int x, int y, int z, int masts) {
        for (int i = 1; i <= masts; i++) {
            world.put(x, y + i, z, new BlockHarvesterMast(), 0);
        }
    }

    @Test
    void surveyCountsMissingMirrorsMastsAndOverlapAndNeverLoadsChunks() {
        MapWorld world = MapWorld.create();
        BlockSkyHarvester core = new BlockGreatHarvester(3);
        BlockHarvesterMirror mirror = new BlockHarvesterMirror();
        int x = 0;
        int y = 64;
        int z = 0;
        world.put(x, y, z, core);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    world.put(x + dx, y, z + dz, mirror);
                }
            }
        }
        placeMasts(world, x, y, z, 3);

        GreatHarvester.Survey complete = GreatHarvester.survey(world, x, y, z, 3);
        assertNotNull(complete);
        assertEquals(0, complete.mirrors());
        assertEquals(0, complete.masts());
        assertFalse(complete.blocked());
        assertTrue(complete.complete());

        world.put(1, y, 1, null);
        GreatHarvester.Survey missingMirror = GreatHarvester.survey(world, x, y, z, 3);
        assertNotNull(missingMirror);
        assertEquals(1, missingMirror.mirrors());
        assertEquals(0, missingMirror.masts());
        assertTrue(missingMirror.hasFirst());
        assertEquals(1, missingMirror.firstX());
        assertEquals(y, missingMirror.firstY());
        assertEquals(1, missingMirror.firstZ());
        assertFalse(missingMirror.complete());

        world.put(1, y, 1, mirror);
        world.put(x, y + 3, z, null);
        GreatHarvester.Survey missingMast = GreatHarvester.survey(world, x, y, z, 3);
        assertNotNull(missingMast);
        assertEquals(0, missingMast.mirrors());
        assertEquals(1, missingMast.masts());
        assertEquals(x, missingMast.firstX());
        assertEquals(y + 3, missingMast.firstY());
        assertEquals(z, missingMast.firstZ());
        placeMasts(world, x, y, z, 3);

        // Another great core two blocks away shares the dish row and blocks formation.
        world.put(2, y, 0, new BlockGreatHarvester(3));
        GreatHarvester.Survey overlap = GreatHarvester.survey(world, x, y, z, 3);
        assertNotNull(overlap);
        assertTrue(overlap.blocked());
        assertFalse(overlap.complete());
        world.put(2, y, 0, null);

        // The single harvester at the same position is not a great overlap.
        world.put(2, y, 0, new BlockSkyHarvester());
        assertFalse(
            GreatHarvester.survey(world, x, y, z, 3)
                .blocked());
        world.put(2, y, 0, null);

        // An unloaded footprint answers null instead of forcing the chunk to load.
        world.unload(1, y, 0);
        assertNull(GreatHarvester.survey(world, x, y, z, 3));
        world.put(1, y, 0, mirror);
        assertTrue(
            GreatHarvester.survey(world, x, y, z, 3)
                .complete());
    }

    @Test
    void applyFormedAndUnformTouchOnlyDeckMirrorsMastsAndCoreMetadata() {
        MapWorld world = MapWorld.create();
        BlockSkyHarvester big = new BlockGreatHarvester(3);
        BlockHarvesterMirror mirror = new BlockHarvesterMirror();
        int x = 5;
        int y = 70;
        int z = -3;
        world.put(x, y, z, big);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    world.put(x + dx, y, z + dz, mirror);
                }
            }
        }
        placeMasts(world, x, y, z, 3);

        GreatHarvester.applyFormed(world, x, y, z, 3, true);
        assertTrue(BlockSkyHarvester.isFormed(world.getBlockMetadata(x, y, z)));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    assertTrue(BlockHarvesterMirror.isFormed(world.getBlockMetadata(x + dx, y, z + dz)));
                }
            }
        }
        for (int i = 1; i <= 3; i++) {
            assertTrue(BlockHarvesterMast.isFormed(world.getBlockMetadata(x, y + i, z)));
        }

        // A formed mirror finds its core when clicked.
        int[] core = GreatHarvester.coreFor(world, x + 1, y, z - 1);
        assertArrayEquals(new int[] { x, y, z }, core);

        // Five masts belong to a huge core; three masts do not belong to a big core.
        int[] top = GreatHarvester.coreBelowMast(world, x, y + 3, z);
        assertArrayEquals(new int[] { x, y, z }, top);
        world.put(x, y + 4, z, new BlockHarvesterMast(), 0);
        world.put(x, y + 5, z, new BlockHarvesterMast(), 0);
        assertNull(GreatHarvester.coreBelowMast(world, x, y + 4, z));
        world.put(x, y, z, new BlockGreatHarvester(5));
        assertArrayEquals(new int[] { x, y, z }, GreatHarvester.coreBelowMast(world, x, y + 4, z));

        GreatHarvester.unform(world, x, y, z, 5);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    assertFalse(
                        BlockHarvesterMirror.isFormed(world.getBlockMetadata(x + dx, y, z + dz)),
                        "unexpected mirror formed state");
                }
            }
        }
        assertFalse(BlockHarvesterMast.isFormed(world.getBlockMetadata(x, y + 1, z)));
        assertFalse(BlockHarvesterMast.isLit(world.getBlockMetadata(x, y + 5, z)));
    }

    @Test
    void worldAdapterHandlesGreatAndSingleFormationWithoutLoadedFootprint() {
        MapWorld world = MapWorld.create();
        BlockSkyHarvester big = new BlockGreatHarvester(3);
        BlockHarvesterMirror mirror = new BlockHarvesterMirror();
        world.put(0, 64, 0, big);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    world.put(dx, 64, dz, mirror);
                }
            }
        }
        placeMasts(world, 0, 64, 0, 3);
        SkyHarvesterWorldImpl adapter = new SkyHarvesterWorldImpl(world, 0, 64, 0);
        assertTrue(adapter.isFormed(0, 64, 0));
        world.unload(1, 64, 0);
        assertFalse(adapter.isFormed(0, 64, 0), "unloaded deck keeps the last metadata state (not formed yet)");
        adapter.setFormed(0, 64, 0, true);
        assertTrue(BlockSkyHarvester.isFormed(world.getBlockMetadata(0, 64, 0)));
        assertTrue(adapter.isFormed(0, 64, 0), "unloaded deck falls back to the core formed metadata");
        world.put(1, 64, 0, mirror);
        assertEquals(
            0,
            world.getBlockMetadata(1, 64, 0) & BlockHarvesterMirror.META_FORMED,
            "unloaded mirror was not written");
        assertTrue(adapter.isFormed(0, 64, 0));
        world.put(1, 64, 0, null);
        assertFalse(adapter.isFormed(0, 64, 0));

        world.put(10, 64, 10, new BlockSkyHarvester());
        placeMasts(world, 10, 64, 10, 2);
        SkyHarvesterWorldImpl single = new SkyHarvesterWorldImpl(world, 10, 64, 10);
        assertTrue(single.isFormed(10, 64, 10));
        world.put(10, 65, 10, null);
        assertFalse(single.isFormed(10, 64, 10));
    }

    @Test
    void surveyUsesTheSharedGhostDefinitionForEverySizeAndOrientation() {
        for (int size : new int[] { 3, 5 }) {
            for (int orientation = 0; orientation < 4; orientation++) {
                MapWorld world = MapWorld.create();
                world.put(0, 64, 0, new BlockGreatHarvester(size));
                java.util.List<StructureRequirement> requirements = StructureKind.SKY_HARVESTER
                    .requirements(size, orientation);
                for (StructureRequirement requirement : requirements) {
                    Block part = requirement.kind() == StructurePartKind.HARVESTER_MIRROR
                        ? new BlockHarvesterMirror() : new BlockHarvesterMast();
                    world.put(
                        requirement.dx(),
                        64 + requirement.dy(),
                        requirement.dz(),
                        part);
                }
                GreatHarvester.Survey complete = GreatHarvester.survey(world, 0, 64, 0, size);
                assertNotNull(complete, "size " + size + " orientation " + orientation);
                assertTrue(complete.complete());
                assertEquals(0, complete.mirrors());
                assertEquals(0, complete.masts());
                assertFalse(complete.blocked());

                StructureRequirement mirrorReq = requirements.stream()
                    .filter(r -> r.kind() == StructurePartKind.HARVESTER_MIRROR)
                    .findFirst()
                    .get();
                StructureRequirement mastReq = requirements.stream()
                    .filter(r -> r.kind() == StructurePartKind.HARVESTER_MAST)
                    .findFirst()
                    .get();
                for (StructureRequirement missing : new StructureRequirement[] { mirrorReq, mastReq }) {
                    world.put(missing.dx(), 64 + missing.dy(), missing.dz(), null);
                    GreatHarvester.Survey server = GreatHarvester.survey(world, 0, 64, 0, size);
                    StructureSurvey shared = StructureKind.SKY_HARVESTER
                        .survey(StructureWorld.of(world), 0, 64, 0, size);
                    assertNotNull(server);
                    assertEquals(shared.missingCount(StructurePartKind.HARVESTER_MIRROR), server.mirrors());
                    assertEquals(shared.missingCount(StructurePartKind.HARVESTER_MAST), server.masts());
                    assertFalse(server.complete());
                    assertTrue(server.hasFirst());
                    assertEquals(missing.dx(), server.firstX());
                    assertEquals(64 + missing.dy(), server.firstY());
                    assertEquals(missing.dz(), server.firstZ());
                    Block part = missing.kind() == StructurePartKind.HARVESTER_MIRROR
                        ? new BlockHarvesterMirror() : new BlockHarvesterMast();
                    world.put(missing.dx(), 64 + missing.dy(), missing.dz(), part);
                }
            }
        }

        for (int orientation = 0; orientation < 4; orientation++) {
            MapWorld world = MapWorld.create();
            world.put(0, 64, 0, new BlockSkyHarvester());
            java.util.List<StructureRequirement> requirements = StructureKind.SKY_HARVESTER
                .requirements(1, orientation);
            assertEquals(2, requirements.size());
            for (StructureRequirement requirement : requirements) {
                assertEquals(StructurePartKind.HARVESTER_MAST, requirement.kind());
                world.put(requirement.dx(), 64 + requirement.dy(), requirement.dz(), new BlockHarvesterMast());
            }
            SkyHarvesterWorldImpl adapter = new SkyHarvesterWorldImpl(world, 0, 64, 0);
            assertTrue(adapter.isFormed(0, 64, 0));
            StructureRequirement missing = requirements.get(0);
            world.put(missing.dx(), 64 + missing.dy(), missing.dz(), null);
            assertFalse(adapter.isFormed(0, 64, 0));
            world.put(missing.dx(), 64 + missing.dy(), missing.dz(), new BlockHarvesterMast());
            world.unload(missing.dx(), 64 + missing.dy(), missing.dz());
            assertFalse(adapter.isFormed(0, 64, 0), "unloaded mast is not loaded to check");
        }
    }

    @Test
    void sizeFactorsAndDefaultsMatchTheOriginal() {
        SkyConfig.reset();
        assertEquals(4.0D, GreatHarvester.matterFactor(3), 0.0D);
        assertEquals(12.0D, GreatHarvester.matterFactor(5), 0.0D);
        assertEquals(8.0D, GreatHarvester.photonFactor(3), 0.0D);
        assertEquals(25.0D, GreatHarvester.photonFactor(5), 0.0D);
        assertEquals(3.0D, GreatHarvester.energyFactor(3), 0.0D);
        assertEquals(9.0D, GreatHarvester.energyFactor(5), 0.0D);
        assertEquals(1.0D, GreatHarvester.matterFactor(1), 0.0D);
        assertEquals(1.0D, GreatHarvester.energyFactor(1), 0.0D);
        assertEquals(6.1D, GreatHarvester.lensHeight(3), 0.0D);
        assertEquals(10.2D, GreatHarvester.lensHeight(5), 0.0D);
        SkyConfig.setBigHarvesterMatter(200);
        assertEquals(2.0D, GreatHarvester.matterFactor(3), 0.0D);
        assertEquals(1.5D, GreatHarvester.energyFactor(3), 0.0D);
        SkyConfig.reset();
    }
}
