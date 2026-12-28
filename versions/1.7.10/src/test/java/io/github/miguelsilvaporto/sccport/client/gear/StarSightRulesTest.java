package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearMining;

/** Star Sight ranges, rescan rule, pulse colours, nearest-400 limit and ore classification. */
class StarSightRulesTest {

    @Test
    void rangesFollowLevelsAndClampToTwentyFour() {
        assertEquals(0, StarSightRules.rangeForLevel(-1));
        assertEquals(0, StarSightRules.rangeForLevel(0));
        assertEquals(8, StarSightRules.rangeForLevel(1));
        assertEquals(16, StarSightRules.rangeForLevel(2));
        assertEquals(24, StarSightRules.rangeForLevel(3));
        assertEquals(24, StarSightRules.rangeForLevel(4));
        assertEquals(24, StarSightRules.rangeForLevel(99));
        for (int level = 0; level < StarSightRules.RANGE_BY_LEVEL.length; level++) {
            assertEquals(StarSightRules.RANGE_BY_LEVEL[level], StarSightRules.rangeForLevel(level));
        }
    }

    @Test
    void rescanEveryTwentyTicksOrAfterMovingMoreThanFourBlocks() {
        assertFalse(StarSightRules.shouldRescan(19L, 0L, 0));
        assertTrue(StarSightRules.shouldRescan(20L, 0L, 0));
        assertTrue(StarSightRules.shouldRescan(30L, 10L, 0));
        assertFalse(StarSightRules.shouldRescan(29L, 10L, 0));
        assertFalse(StarSightRules.shouldRescan(5L, 0L, 4));
        assertTrue(StarSightRules.shouldRescan(5L, 0L, 5));
        assertEquals(20L, StarSightRules.SCAN_EVERY_TICKS);
        assertEquals(4, StarSightRules.SCAN_MOVE_LIMIT);
    }

    @Test
    void pulseAndOreAlphaUseOriginalSineFormula() {
        assertEquals(0.65F, StarSightRules.pulse(0L), 1.0E-6F);
        assertEquals(1.0F, StarSightRules.pulse(Math.round(300.0D * Math.PI / 2.0D)), 1.0E-5F);
        assertEquals(0.3F, StarSightRules.pulse(Math.round(300.0D * Math.PI * 1.5D)), 1.0E-5F);
        assertEquals(0.85F * 0.65F, StarSightRules.oreAlpha(0L), 1.0E-6F);
        assertEquals(0.85F * StarSightRules.pulse(12345L), StarSightRules.oreAlpha(12345L), 1.0E-6F);
        assertEquals(0.65F, StarSightRules.PULSE_MIN, 0.0F);
        assertEquals(0.35F, StarSightRules.PULSE_AMPLITUDE, 0.0F);
        assertEquals(300.0D, StarSightRules.PULSE_PERIOD_MS, 0.0D);
    }

    @Test
    void coloursLineWidthAndInsetMatchTheOriginalValues() {
        assertEquals(1.0F, StarSightRules.ORE_RED, 0.0F);
        assertEquals(0.82F, StarSightRules.ORE_GREEN, 0.0F);
        assertEquals(0.35F, StarSightRules.ORE_BLUE, 0.0F);
        assertEquals(0.85F, StarSightRules.ORE_ALPHA_FACTOR, 0.0F);
        assertEquals(0.06F, StarSightRules.ORE_INSET, 0.0F);
        assertEquals(1.0F, StarSightRules.HOSTILE_RED, 0.0F);
        assertEquals(0.35F, StarSightRules.HOSTILE_GREEN, 0.0F);
        assertEquals(0.4F, StarSightRules.HOSTILE_BLUE, 0.0F);
        assertEquals(0.45F, StarSightRules.PASSIVE_RED, 0.0F);
        assertEquals(0.8F, StarSightRules.PASSIVE_GREEN, 0.0F);
        assertEquals(1.0F, StarSightRules.PASSIVE_BLUE, 0.0F);
        assertEquals(0.9F, StarSightRules.MOB_ALPHA, 0.0F);
        assertEquals(2.5F, StarSightRules.LINE_WIDTH, 0.0F);
        assertEquals(400, StarSightRules.MAX_ORES);
    }

    @Test
    void nearestFourHundredAreKeptInDistanceOrder() {
        List<GearMining.Pos> all = new ArrayList<GearMining.Pos>();
        // 405 positions with strictly increasing distance from the origin.
        all.add(new GearMining.Pos(0, 0, 0));
        for (int d = 1; d <= 404; d++) {
            all.add(new GearMining.Pos(d, 0, 0));
        }
        List<GearMining.Pos> limited = StarSightRules.limitNearest(all, 0, 0, 0);
        assertEquals(400, limited.size());
        assertEquals(new GearMining.Pos(0, 0, 0), limited.get(0));
        assertEquals(new GearMining.Pos(399, 0, 0), limited.get(399));
        assertFalse(limited.contains(new GearMining.Pos(400, 0, 0)));
        assertFalse(limited.contains(new GearMining.Pos(404, 0, 0)));

        // Input order does not matter: the 400 nearest are sorted by distance.
        List<GearMining.Pos> shuffled = new ArrayList<GearMining.Pos>();
        for (int d = 404; d >= 0; d--) {
            shuffled.add(new GearMining.Pos(0, d, 0));
        }
        List<GearMining.Pos> sorted = StarSightRules.limitNearest(shuffled, 0, 0, 0);
        assertEquals(400, sorted.size());
        assertEquals(
            Math.round(Math.sqrt(399.0D * 399.0D)),
            Math.round(Math.sqrt(distanceSq(sorted.get(399), 0, 0, 0))));
        assertTrue(distanceSq(sorted.get(0), 0, 0, 0) <= distanceSq(sorted.get(1), 0, 0, 0));
        assertTrue(distanceSq(sorted.get(398), 0, 0, 0) <= distanceSq(sorted.get(399), 0, 0, 0));

        assertTrue(
            StarSightRules.limitNearest(null, 0, 0, 0)
                .isEmpty());
        assertTrue(
            StarSightRules.limitNearest(new ArrayList<GearMining.Pos>(), 0, 0, 0)
                .isEmpty());
        List<GearMining.Pos> few = new ArrayList<GearMining.Pos>();
        few.add(new GearMining.Pos(10, 0, 0));
        few.add(new GearMining.Pos(1, 0, 0));
        assertEquals(
            new GearMining.Pos(1, 0, 0),
            StarSightRules.limitNearest(few, 0, 0, 0)
                .get(0));
    }

    private static double distanceSq(GearMining.Pos pos, int x, int y, int z) {
        double dx = pos.x - x;
        double dy = pos.y - y;
        double dz = pos.z - z;
        return dx * dx + dy * dy + dz * dz;
    }

    @Test
    void blockOreSubclassIsDetectedAndPlainBlocksAreNot() {
        // No Bootstrap/LaunchClassLoader in plain JUnit; vanilla BlockOre instances and a
        // non-ore Block exercise the same type check without the registry.
        assertTrue(StarSightClient.isOreBlock(new BlockOre(), 0));
        assertTrue(StarSightClient.isOreBlock(new BlockOre(), 7));
        Block plain = new Block(Material.rock) {};
        assertFalse(StarSightClient.isOreBlock(plain, 0));
        assertFalse(StarSightClient.isOreBlock(plain, 3));
        assertFalse(StarSightClient.isOreBlock(null, 0));
    }

    private static final class ScanWorld extends World {

        private static final sun.misc.Unsafe UNSAFE;
        static {
            try {
                Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                field.setAccessible(true);
                UNSAFE = (sun.misc.Unsafe) field.get(null);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        Map<GearMining.Pos, Block> blocks;
        Set<Long> unloadedColumns;

        private ScanWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static ScanWorld create() {
            try {
                ScanWorld world = (ScanWorld) UNSAFE.allocateInstance(ScanWorld.class);
                world.blocks = new HashMap<GearMining.Pos, Block>();
                world.unloadedColumns = new HashSet<Long>();
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        void ore(int x, int y, int z) {
            blocks.put(new GearMining.Pos(x, y, z), new BlockOre());
        }

        void unloadColumn(int x, int z) {
            unloadedColumns.add(Long.valueOf(((long) x << 32) ^ (z & 0xFFFFFFFFL)));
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

        @Override
        public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {}

        @Override
        public boolean blockExists(int x, int y, int z) {
            return !unloadedColumns.contains(Long.valueOf(((long) x << 32) ^ (z & 0xFFFFFFFFL)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return blocks.get(new GearMining.Pos(x, y, z));
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return 0;
        }
    }

    @Test
    void scanFindsOresOnlyInsideTheCubeAndLoadedChunks() {
        ScanWorld world = ScanWorld.create();
        world.ore(8, 16, 0); // exactly at +range on X: included
        world.ore(-8, 16, 8); // two faces at range: included
        world.ore(0, 16, 0); // player column
        world.ore(9, 16, 0); // outside X range
        world.ore(0, 8, 0); // exactly -range on Y: included
        world.ore(0, 7, 0); // outside Y range
        world.ore(0, 24, 0); // exactly +range on Y: included
        world.ore(0, 25, 0); // outside Y range
        world.ore(3, 16, 3);
        world.unloadColumn(3, 3); // ore in unloaded column must be skipped
        StarSightClient.clear();
        StarSightClient.scan(world, 0, 16, 0, 8);
        assertEquals(5, StarSightClient.oreCount());
        StarSightClient.clear();
        assertEquals(0, StarSightClient.oreCount());
        StarSightClient.scan(world, 0, 16, 0, 0);
        assertEquals(0, StarSightClient.oreCount(), "range 0 clears and scans nothing");
        StarSightClient.clear();
    }

    /** Ores of GregTech from the world generator carry a metadata that no dictionary entry has. */
    @Test
    void gregTechOresAreKnownByTheirName() {
        assertTrue(StarSightRules.gregTechOre("gt.blockores"));
        assertTrue(StarSightRules.gregTechOre("gt.blockores2"));
        assertTrue(StarSightRules.gregTechOre("tile.bw.blockores.01"));
        assertFalse(StarSightRules.gregTechOre("gt.blockstones"));
        assertFalse(StarSightRules.gregTechOre("tile.stone"));
        assertFalse(StarSightRules.gregTechOre(null));
    }
}
