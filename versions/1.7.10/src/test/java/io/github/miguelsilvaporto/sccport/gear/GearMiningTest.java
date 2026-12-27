package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

class GearMiningTest {

    private static final class Cell {

        float hardness;
        Object key;
        boolean airLiquid;
        boolean tile;
        boolean loaded;
        boolean canHarvest;
        boolean vein;
        boolean throwHardness;
        boolean throwKey;
        boolean throwTile;

        Cell(float hardness, String key, boolean airLiquid, boolean tile, boolean loaded, boolean canHarvest,
            boolean vein) {
            this.hardness = hardness;
            this.key = key;
            this.airLiquid = airLiquid;
            this.tile = tile;
            this.loaded = loaded;
            this.canHarvest = canHarvest;
            this.vein = vein;
        }

        static Cell stone(float hardness) {
            return new Cell(hardness, "stone", false, false, true, true, false);
        }

        static Cell ore() {
            return new Cell(3.0F, "ore", false, false, true, true, true);
        }

        static Cell air() {
            return new Cell(0.0F, "air", true, false, true, false, false);
        }
    }

    private static final class Grid implements GearMining.WorldView {

        private final Cell fallback;
        private final Map<GearMining.Pos, Cell> cells = new HashMap<GearMining.Pos, Cell>();

        Grid(Cell fallback) {
            this.fallback = fallback;
        }

        static Grid stone() {
            return new Grid(Cell.stone(3.0F));
        }

        static Grid empty() {
            return new Grid(Cell.air());
        }

        Grid set(int x, int y, int z, Cell cell) {
            cells.put(new GearMining.Pos(x, y, z), cell);
            return this;
        }

        private Cell at(int x, int y, int z) {
            Cell cell = cells.get(new GearMining.Pos(x, y, z));
            return cell == null ? fallback : cell;
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            return at(x, y, z).loaded;
        }

        @Override
        public boolean isAirOrLiquid(int x, int y, int z) {
            return at(x, y, z).airLiquid;
        }

        @Override
        public float hardness(int x, int y, int z) {
            Cell cell = at(x, y, z);
            if (cell.throwHardness) {
                throw new IllegalStateException("foreign hardness");
            }
            return cell.hardness;
        }

        @Override
        public boolean hasTileEntity(int x, int y, int z) {
            Cell cell = at(x, y, z);
            if (cell.throwTile) {
                throw new IllegalStateException("foreign tile");
            }
            return cell.tile;
        }

        @Override
        public Object blockKey(int x, int y, int z) {
            Cell cell = at(x, y, z);
            if (cell.throwKey) {
                throw new IllegalStateException("foreign key");
            }
            return cell.key;
        }

        @Override
        public boolean canHarvest(int x, int y, int z) {
            return at(x, y, z).canHarvest;
        }

        @Override
        public boolean isVeinBlock(int x, int y, int z) {
            return at(x, y, z).vein;
        }
    }

    private static void assertPositions(List<GearMining.Pos> list, int... xyz) {
        assertEquals(xyz.length / 3, list.size(), "count");
        for (int i = 0; i < list.size(); i++) {
            GearMining.Pos pos = list.get(i);
            assertEquals(xyz[i * 3], pos.x, "x of " + i);
            assertEquals(xyz[i * 3 + 1], pos.y, "y of " + i);
            assertEquals(xyz[i * 3 + 2], pos.z, "z of " + i);
        }
    }

    @Test
    void areaOnVerticalFaceUsesExactLayerISkipOriginOrder() {
        List<GearMining.Pos> list = GearMining
            .area(Grid.stone(), new GearMining.Pos(0, 10, 0), ForgeDirection.UP, 3, false, false);
        assertPositions(list, -1, 10, -1, -1, 10, 0, -1, 10, 1, 0, 10, -1, 0, 10, 1, 1, 10, -1, 1, 10, 0, 1, 10, 1);
    }

    @Test
    void areaOnHorizontalFaceUsesSizeFiveAndDepthThreeInOriginalOrder() {
        List<GearMining.Pos> list = GearMining
            .area(Grid.stone(), new GearMining.Pos(10, 20, 30), ForgeDirection.EAST, 5, true, false);
        assertEquals(74, list.size());
        assertPositions(list.subList(0, 6), 10, 19, 28, 10, 20, 28, 10, 21, 28, 10, 22, 28, 10, 23, 28, 10, 19, 29);
        GearMining.Pos last = list.get(list.size() - 1);
        assertEquals(8, last.x);
        assertEquals(23, last.y);
        assertEquals(32, last.z);
        Set<GearMining.Pos> unique = new HashSet<GearMining.Pos>(list);
        assertEquals(list.size(), unique.size());
        assertFalse(unique.contains(new GearMining.Pos(10, 20, 30)));
        for (GearMining.Pos pos : list) {
            assertTrue(pos.x >= 8 && pos.x <= 10);
            assertTrue(pos.y >= 19 && pos.y <= 23);
            assertTrue(pos.z >= 28 && pos.z <= 32);
        }
    }

    @Test
    void areaOnNorthFaceUsesZAxisMapping() {
        List<GearMining.Pos> list = GearMining
            .area(Grid.stone(), new GearMining.Pos(5, 6, 7), ForgeDirection.NORTH, 3, true, false);
        assertPositions(list.subList(0, 3), 4, 5, 7, 4, 6, 7, 4, 7, 7);
        assertEquals(new GearMining.Pos(6, 7, 9), list.get(list.size() - 1));
        assertEquals(26, list.size());
    }

    @Test
    void areaSizeSevenDeepHasHundredFortySixBlocksAndLimitsVein() {
        List<GearMining.Pos> list = GearMining
            .area(Grid.stone(), new GearMining.Pos(0, 10, 0), ForgeDirection.UP, 7, true, false);
        assertEquals(146, list.size());
        assertFalse(list.contains(new GearMining.Pos(0, 10, 0)));
    }

    @Test
    void areaFiltersAirLiquidBedrockTilesHarvestHardnessLoadedAndForeignThrowers() {
        Grid grid = Grid.empty();
        grid.set(0, 10, 0, Cell.stone(3.0F));
        Cell throwing = Cell.stone(3.0F);
        throwing.throwHardness = true;
        grid.set(-1, 10, -1, throwing);
        Cell liquid = Cell.air();
        grid.set(-1, 10, 0, liquid);
        grid.set(-1, 10, 1, Cell.stone(4.5F));
        Cell bedrock = Cell.stone(-1.0F);
        grid.set(0, 10, -1, bedrock);
        Cell tile = Cell.stone(3.0F);
        tile.tile = true;
        grid.set(0, 10, 1, tile);
        Cell wrongTool = Cell.stone(3.0F);
        wrongTool.canHarvest = false;
        grid.set(1, 10, -1, wrongTool);
        grid.set(1, 10, 0, Cell.stone(3.0F));
        grid.set(1, 10, 1, Cell.stone(5.0F));
        Cell unloaded = Cell.stone(3.0F);
        unloaded.loaded = false;
        grid.set(0, 10, 0, Cell.stone(3.0F));
        List<GearMining.Pos> list = GearMining
            .area(grid, new GearMining.Pos(0, 10, 0), ForgeDirection.UP, 3, false, false);
        assertPositions(list, -1, 10, 1, 1, 10, 0);

        Grid unloadedGrid = Grid.empty();
        unloadedGrid.set(0, 10, 0, Cell.stone(3.0F));
        unloadedGrid.set(-1, 10, -1, unloaded);
        assertTrue(
            GearMining.area(unloadedGrid, new GearMining.Pos(0, 10, 0), ForgeDirection.UP, 3, false, false)
                .isEmpty());
    }

    @Test
    void plasmaCutterLetsHardBlocksThroughButStillSkipsUnbreakable() {
        Grid grid = Grid.empty();
        grid.set(0, 10, 0, Cell.stone(3.0F));
        grid.set(-1, 10, -1, Cell.stone(10.0F));
        grid.set(1, 10, 1, Cell.stone(-1.0F));
        GearMining.Pos origin = new GearMining.Pos(0, 10, 0);
        assertTrue(
            GearMining.area(grid, origin, ForgeDirection.UP, 3, false, false)
                .isEmpty());
        List<GearMining.Pos> cutter = GearMining.area(grid, origin, ForgeDirection.UP, 3, false, true);
        assertPositions(cutter, -1, 10, -1);
    }

    @Test
    void negativeOriginHardnessIsTreatedAsFifty() {
        Grid grid = Grid.empty();
        grid.set(0, 10, 0, Cell.stone(-1.0F));
        grid.set(1, 10, 0, Cell.stone(50.0F));
        grid.set(1, 10, 1, Cell.stone(52.0F));
        List<GearMining.Pos> list = GearMining
            .area(grid, new GearMining.Pos(0, 10, 0), ForgeDirection.UP, 3, false, false);
        assertPositions(list, 1, 10, 0);
    }

    @Test
    void veinWalksSameBlockUpTo63AdditionalBlocksAndManhattanLimit() {
        Grid line = Grid.empty();
        line.set(0, 0, 0, Cell.ore());
        for (int x = 1; x <= 30; x++) {
            line.set(x, 0, 0, Cell.ore());
        }
        List<GearMining.Pos> reachable = GearMining.vein(line, new GearMining.Pos(0, 0, 0), StellarGear.VEIN_MAX - 1);
        assertEquals(24, reachable.size());
        for (int i = 0; i < reachable.size(); i++) {
            assertEquals(i + 1, reachable.get(i).x);
            assertEquals(0, reachable.get(i).y);
            assertEquals(0, reachable.get(i).z);
        }
        assertFalse(reachable.contains(new GearMining.Pos(25, 0, 0)));

        Grid cube = Grid.empty();
        for (int x = -2; x <= 2; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -2; z <= 2; z++) {
                    cube.set(x, y, z, Cell.ore());
                }
            }
        }
        List<GearMining.Pos> limited = GearMining.vein(cube, new GearMining.Pos(0, 0, 0), 63);
        assertEquals(63, limited.size());
        assertFalse(limited.contains(new GearMining.Pos(0, 0, 0)));
        List<GearMining.Pos> five = GearMining.vein(cube, new GearMining.Pos(0, 0, 0), 5);
        assertEquals(5, five.size());
        assertTrue(
            GearMining.vein(cube, new GearMining.Pos(0, 0, 0), 0)
                .isEmpty());
    }

    @Test
    void veinRejectsDifferentBlockNonVeinTileUnbreakableAndForeignThrowers() {
        Grid empty = Grid.empty();
        empty.set(0, 0, 0, Cell.ore());
        Grid different = Grid.empty();
        different.set(0, 0, 0, Cell.ore());
        different.set(1, 0, 0, new Cell(3.0F, "diamond", false, false, true, true, true));
        assertTrue(
            GearMining.vein(different, new GearMining.Pos(0, 0, 0), 63)
                .isEmpty());

        Grid notVein = Grid.empty();
        notVein.set(0, 0, 0, Cell.stone(3.0F));
        notVein.set(1, 0, 0, Cell.stone(3.0F));
        assertTrue(
            GearMining.vein(notVein, new GearMining.Pos(0, 0, 0), 63)
                .isEmpty());

        Grid bad = Grid.empty();
        bad.set(0, 0, 0, Cell.ore());
        Cell tile = Cell.ore();
        tile.tile = true;
        bad.set(1, 0, 0, tile);
        Cell rock = Cell.ore();
        rock.hardness = -1.0F;
        bad.set(0, 1, 0, rock);
        Cell throwing = Cell.ore();
        throwing.throwKey = true;
        bad.set(0, 0, 1, throwing);
        bad.set(-1, 0, 0, Cell.ore());
        List<GearMining.Pos> result = GearMining.vein(bad, new GearMining.Pos(0, 0, 0), 63);
        assertEquals(1, result.size());
        assertEquals(new GearMining.Pos(-1, 0, 0), result.get(0));
    }

    @Test
    void breakInOrderStopsOnHeldItemProtectedAndForeignThrowers() {
        final List<GearMining.Pos> positions = new ArrayList<GearMining.Pos>();
        positions.add(new GearMining.Pos(1, 0, 0));
        positions.add(new GearMining.Pos(2, 0, 0));
        positions.add(new GearMining.Pos(3, 0, 0));
        final List<Integer> checkedAt = new ArrayList<Integer>();
        final List<Integer> brokenAt = new ArrayList<Integer>();
        int broken = GearMining.breakInOrder(positions, new GearMining.HeldCheck() {

            @Override
            public boolean canBreak(int x, int y, int z, int cost) {
                checkedAt.add(x);
                assertEquals(100, cost);
                return x < 3;
            }
        }, new GearMining.BlockBreaker() {

            @Override
            public boolean breakAt(int x, int y, int z) {
                brokenAt.add(x);
                if (x == 2) {
                    throw new IllegalStateException("block owner threw");
                }
                return true;
            }
        }, 100);
        assertEquals(1, broken);
        assertEquals(java.util.Arrays.asList(1, 2, 3), checkedAt);
        assertEquals(java.util.Arrays.asList(1, 2), brokenAt);

        final List<Integer> protectedOrder = new ArrayList<Integer>();
        int protectedCount = GearMining.breakInOrder(positions, new GearMining.HeldCheck() {

            @Override
            public boolean canBreak(int x, int y, int z, int cost) {
                return true;
            }
        }, new GearMining.BlockBreaker() {

            @Override
            public boolean breakAt(int x, int y, int z) {
                protectedOrder.add(x);
                return x != 2;
            }
        }, 100);
        assertEquals(2, protectedCount);
        assertEquals(java.util.Arrays.asList(1, 2, 3), protectedOrder);
    }

    @Test
    void hitFaceDetectsSideTopAndFallsBackOppositeLook() {
        assertEquals(ForgeDirection.WEST, GearMining.hitFace(0.0D, 0.5D, 0.5D, 1.0D, 0.0D, 0.0D, 1, 0, 0));
        assertEquals(ForgeDirection.UP, GearMining.hitFace(0.5D, 2.0D, 0.5D, 0.0D, -1.0D, 0.0D, 0, 0, 0));
        assertEquals(ForgeDirection.WEST, GearMining.hitFace(0.0D, 100.0D, 0.0D, 1.0D, 0.0D, 0.0D, 0, 0, 0));
        assertEquals(ForgeDirection.SOUTH, GearMining.hitFace(0.0D, 100.0D, 0.0D, 0.0D, 0.0D, -1.0D, 0, 0, 0));
    }
}
