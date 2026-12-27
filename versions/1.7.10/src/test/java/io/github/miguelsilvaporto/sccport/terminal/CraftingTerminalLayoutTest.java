package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CraftingTerminalLayoutTest {

    @Test
    void defaultWindowMatchesTheOriginalGridResultAndClearPositions() {
        assertEquals(58, CraftingTerminalLayout.EXTRA_HEIGHT);
        assertEquals(26, CraftingTerminalLayout.gridX(9));
        assertEquals(144, CraftingTerminalLayout.gridY(6));
        assertEquals(116, CraftingTerminalLayout.resultX(9));
        assertEquals(162, CraftingTerminalLayout.resultY(6));
        assertEquals(83, CraftingTerminalLayout.clearX(9));
        assertEquals(143, CraftingTerminalLayout.clearY(6));
        assertEquals(286, CraftingTerminalLayout.windowHeight(6));
        assertEquals(204, CraftingTerminalLayout.playerMainY(6));
        assertEquals(262, CraftingTerminalLayout.playerHotbarY(6));
        assertEquals(286 - 228, CraftingTerminalLayout.windowHeight(6) - TerminalLayout.windowHeight(6));
    }

    @Test
    void layoutStaysInsideTheWindowForEveryClampedSize() {
        for (int columns = 0; columns <= 24; columns++) {
            for (int rows = 0; rows <= 24; rows++) {
                int parsedColumns = TerminalLayout.clampColumns(columns);
                int parsedRows = TerminalLayout.clampRows(rows);
                int resultRight = CraftingTerminalLayout.resultX(columns) + TerminalLayout.CELL;
                int gridRight = CraftingTerminalLayout.gridX(columns) + CraftingTerminalLayout.GRID_PIXELS;
                int gridBottom = CraftingTerminalLayout.gridY(rows) + CraftingTerminalLayout.GRID_PIXELS;
                int width = TerminalLayout.windowWidth(columns);
                int height = CraftingTerminalLayout.windowHeight(rows);
                assertTrue(
                    CraftingTerminalLayout
                        .insideWindow(resultRight - 1, CraftingTerminalLayout.resultY(rows), columns, rows),
                    "result inside " + parsedColumns + "x" + parsedRows);
                assertTrue(
                    CraftingTerminalLayout.insideWindow(
                        CraftingTerminalLayout.clearX(columns) + 11,
                        CraftingTerminalLayout.clearY(rows) + 11,
                        columns,
                        rows),
                    "clear inside " + parsedColumns + "x" + parsedRows);
                assertTrue(resultRight <= width, "result width at " + parsedColumns);
                assertTrue(gridRight <= width, "grid width at " + parsedColumns);
                assertTrue(gridBottom + 6 <= CraftingTerminalLayout.playerMainY(rows), "player inventory gap");
                assertTrue(CraftingTerminalLayout.playerMainY(rows) + 54 <= CraftingTerminalLayout.playerHotbarY(rows));
                assertTrue(CraftingTerminalLayout.playerHotbarY(rows) + 18 <= height);
            }
        }
    }

    @Test
    void slotResultAndClearHitTestsUseTheirBoxes() {
        int left = CraftingTerminalLayout.gridX(9);
        int top = CraftingTerminalLayout.gridY(6);
        for (int slot = 0; slot < 9; slot++) {
            int col = slot % 3;
            int row = slot / 3;
            assertEquals(slot, CraftingTerminalLayout.slotAt(left + col * 18, top + row * 18, 9, 6));
            assertEquals(slot, CraftingTerminalLayout.slotAt(left + col * 18 + 17, top + row * 18 + 17, 9, 6));
        }
        assertEquals(-1, CraftingTerminalLayout.slotAt(left - 1, top, 9, 6));
        assertEquals(-1, CraftingTerminalLayout.slotAt(left, top - 1, 9, 6));
        assertEquals(-1, CraftingTerminalLayout.slotAt(left + 54, top, 9, 6));
        assertEquals(-1, CraftingTerminalLayout.slotAt(left, top + 54, 9, 6));

        int resultX = CraftingTerminalLayout.resultX(9);
        int resultY = CraftingTerminalLayout.resultY(6);
        assertTrue(CraftingTerminalLayout.overResult(resultX, resultY, 9, 6));
        assertTrue(CraftingTerminalLayout.overResult(resultX + 17, resultY + 17, 9, 6));
        assertFalse(CraftingTerminalLayout.overResult(resultX - 1, resultY, 9, 6));
        assertFalse(CraftingTerminalLayout.overResult(resultX, resultY + 18, 9, 6));

        int clearX = CraftingTerminalLayout.clearX(9);
        int clearY = CraftingTerminalLayout.clearY(6);
        assertTrue(CraftingTerminalLayout.overClear(clearX, clearY, 9, 6));
        assertTrue(CraftingTerminalLayout.overClear(clearX + 11, clearY + 11, 9, 6));
        assertFalse(CraftingTerminalLayout.overClear(clearX + 12, clearY, 9, 6));
        assertFalse(CraftingTerminalLayout.overClear(clearX, clearY - 1, 9, 6));
    }
}
