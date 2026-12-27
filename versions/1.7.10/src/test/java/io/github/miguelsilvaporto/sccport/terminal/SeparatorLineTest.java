package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SeparatorLineTest {

    @Test
    void lineLiesBetweenListAndCraftingGrid() {
        for (int rows = 3; rows <= 12; rows++) {
            int line = CraftingTerminalLayout.sectionY(rows) + 4;
            assertTrue(line >= TerminalLayout.GRID_Y + TerminalLayout.clampRows(rows) * TerminalLayout.CELL);
            assertTrue(line < CraftingTerminalLayout.gridY(rows));
        }
    }
}
