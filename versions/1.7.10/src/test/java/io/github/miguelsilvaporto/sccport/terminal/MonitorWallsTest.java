package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MonitorWallsTest {

    private static final class Grid implements MonitorWalls.Lookup {

        final Map<String, MonitorCell> cells = new HashMap<String, MonitorCell>();

        Grid add(int x, int y, int z, int side, MonitorKind kind, int facing) {
            cells.put(x + "," + y + "," + z, new MonitorCell(x, y, z, side, kind, facing));
            return this;
        }

        @Override
        public MonitorCell cellFacing(int x, int y, int z, int facing, MonitorKind kind) {
            MonitorCell cell = cells.get(x + "," + y + "," + z);
            return cell != null && cell.facing() == facing && cell.kind() == kind ? cell : null;
        }
    }

    @Test
    void rightAndUpMatchTheOriginalForAllSixFacings() {
        int[] right = { 4, 4, 4, 5, 3, 2 };
        int[] up = { 2, 3, 1, 1, 1, 1 };
        for (int facing = 0; facing < 6; facing++) {
            assertEquals(right[facing], MonitorWalls.right(facing), "right of " + facing);
            assertEquals(up[facing], MonitorWalls.up(facing), "up of " + facing);
        }
    }

    @Test
    void horizontalWallIsPackedIntoOneRectangleWithTheTopLeftAsMaster() {
        // Facing north: screen right is west (-X), screen up is +Y.
        Grid grid = new Grid();
        grid.add(0, 1, 0, -1, MonitorKind.STORAGE, 2); // top-left
        grid.add(-1, 1, 0, -1, MonitorKind.STORAGE, 2); // top-right
        grid.add(0, 0, 0, -1, MonitorKind.STORAGE, 2); // bottom-left
        grid.add(-1, 0, 0, -1, MonitorKind.STORAGE, 2); // bottom-right
        // Different kind on the same plane and different facing do not join.
        grid.add(1, 1, 0, -1, MonitorKind.CALCULATOR, 2);
        grid.add(1, 0, 0, -1, MonitorKind.STORAGE, 5);

        MonitorCell start = new MonitorCell(0, 0, 0, -1, MonitorKind.STORAGE, 2);
        List<MonitorCell> component = MonitorWalls.flood(start, grid);
        assertEquals(4, component.size());
        List<MonitorWalls.Wall> walls = MonitorWalls.pack(start, component);
        assertEquals(1, walls.size());
        MonitorWalls.Wall wall = walls.get(0);
        assertEquals(2, wall.width());
        assertEquals(2, wall.height());
        assertEquals(
            0,
            wall.master()
                .x());
        assertEquals(
            1,
            wall.master()
                .y());
        assertEquals(
            0,
            wall.master()
                .z());
        assertEquals(
            4,
            wall.members()
                .size());
        assertTrue(wall.isMaster(0, 1, 0, -1));

        MonitorCell topLeft = new MonitorCell(0, 1, 0, -1, MonitorKind.STORAGE, 2);
        MonitorCell topRight = new MonitorCell(-1, 1, 0, -1, MonitorKind.STORAGE, 2);
        MonitorCell bottomLeft = new MonitorCell(0, 0, 0, -1, MonitorKind.STORAGE, 2);
        MonitorCell bottomRight = new MonitorCell(-1, 0, 0, -1, MonitorKind.STORAGE, 2);
        assertEquals(MonitorWalls.LINK_RIGHT | MonitorWalls.LINK_DOWN, MonitorWalls.linkMask(wall, topLeft));
        assertEquals(MonitorWalls.LINK_LEFT | MonitorWalls.LINK_DOWN, MonitorWalls.linkMask(wall, topRight));
        assertEquals(MonitorWalls.LINK_UP | MonitorWalls.LINK_RIGHT, MonitorWalls.linkMask(wall, bottomLeft));
        assertEquals(MonitorWalls.LINK_UP | MonitorWalls.LINK_LEFT, MonitorWalls.linkMask(wall, bottomRight));
    }

    @Test
    void askingFromAnyMemberFindsTheSameTopLeftMaster() {
        Grid grid = new Grid();
        grid.add(0, 0, 0, -1, MonitorKind.STORAGE, 2);
        grid.add(-1, 0, 0, -1, MonitorKind.STORAGE, 2);
        grid.add(0, 1, 0, -1, MonitorKind.STORAGE, 2);
        grid.add(-1, 1, 0, -1, MonitorKind.STORAGE, 2);
        MonitorCell bottomRight = new MonitorCell(-1, 0, 0, -1, MonitorKind.STORAGE, 2);
        List<MonitorCell> component = MonitorWalls.flood(bottomRight, grid);
        List<MonitorWalls.Wall> walls = MonitorWalls.pack(bottomRight, component);
        assertEquals(1, walls.size());
        MonitorWalls.Wall wall = walls.get(0);
        assertEquals(2, wall.width());
        assertEquals(2, wall.height());
        assertEquals(
            0,
            wall.master()
                .x());
        assertEquals(
            1,
            wall.master()
                .y());
    }

    @Test
    void wallSizeIsCappedAtEightBlocksPerSide() {
        Grid grid = new Grid();
        for (int col = 0; col < 9; col++) {
            grid.add(-col, 0, 0, -1, MonitorKind.STORAGE, 2);
        }
        MonitorCell start = new MonitorCell(0, 0, 0, -1, MonitorKind.STORAGE, 2);
        List<MonitorCell> component = MonitorWalls.flood(start, grid);
        assertEquals(9, component.size());
        List<MonitorWalls.Wall> walls = MonitorWalls.pack(start, component);
        assertEquals(2, walls.size());
        int total = 0;
        for (MonitorWalls.Wall wall : walls) {
            assertTrue(wall.width() <= 8, "width " + wall.width());
            assertTrue(wall.height() <= 8, "height " + wall.height());
            total += wall.members()
                .size();
        }
        assertEquals(9, total);
        assertEquals(
            8,
            walls.get(0)
                .width());
        assertEquals(
            1,
            walls.get(1)
                .width());
    }

    @Test
    void ceilingWallUsesWestAsRightAndSouthAsUp() {
        // Facing up: screen right is west (-X), screen up is south (+Z).
        Grid grid = new Grid();
        grid.add(0, 0, 1, 1, MonitorKind.STORAGE, 1); // top-left
        grid.add(-1, 0, 1, 1, MonitorKind.STORAGE, 1); // top-right
        grid.add(0, 0, 0, 1, MonitorKind.STORAGE, 1); // bottom-left
        grid.add(-1, 0, 0, 1, MonitorKind.STORAGE, 1); // bottom-right
        MonitorCell start = new MonitorCell(0, 0, 0, 1, MonitorKind.STORAGE, 1);
        List<MonitorCell> component = MonitorWalls.flood(start, grid);
        assertEquals(4, component.size());
        MonitorWalls.Wall wall = MonitorWalls.pack(start, component)
            .get(0);
        assertEquals(2, wall.width());
        assertEquals(2, wall.height());
        assertEquals(
            0,
            wall.master()
                .x());
        assertEquals(
            1,
            wall.master()
                .z());
        assertEquals(
            1,
            wall.master()
                .side());
    }

    @Test
    void standaloneBlocksAndCablePanelsShareTheSamePlane() {
        Grid grid = new Grid();
        grid.add(0, 0, 0, -1, MonitorKind.STORAGE, 2);
        grid.add(-1, 0, 0, 2, MonitorKind.STORAGE, 2); // cable panel facing north on side 2
        MonitorCell start = new MonitorCell(0, 0, 0, -1, MonitorKind.STORAGE, 2);
        List<MonitorCell> component = MonitorWalls.flood(start, grid);
        assertEquals(2, component.size());
        MonitorWalls.Wall wall = MonitorWalls.pack(start, component)
            .get(0);
        assertEquals(2, wall.width());
        assertEquals(1, wall.height());
        assertEquals(
            0,
            wall.master()
                .x());
        assertEquals(
            -1,
            wall.master()
                .side());
        List<Integer> sides = new ArrayList<Integer>();
        for (MonitorCell cell : wall.members()) {
            sides.add(Integer.valueOf(cell.side()));
        }
        assertTrue(sides.containsAll(Arrays.asList(Integer.valueOf(-1), Integer.valueOf(2))));
    }
}
