package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TerminalLayoutTest {

    @Test
    void defaultLayoutMatchesTheOriginalNineBySixWindow() {
        assertEquals(9, TerminalLayout.clampColumns(9));
        assertEquals(6, TerminalLayout.clampRows(6));
        assertEquals(194, TerminalLayout.windowWidth(9));
        assertEquals(228, TerminalLayout.windowHeight(6));
        assertEquals(162, TerminalLayout.gridWidth(9));
        assertEquals(108, TerminalLayout.gridHeight(6));
        assertEquals(54, TerminalLayout.visibleSlots(9, 6));
        assertEquals(8, TerminalLayout.inventoryX(9));
        assertEquals(146, TerminalLayout.playerMainY(6));
        assertEquals(204, TerminalLayout.playerHotbarY(6));
        assertEquals(172, TerminalLayout.scrollX(9));
        assertEquals(148, TerminalLayout.searchFieldWidth(9));
        assertEquals(157, TerminalLayout.filterX(9));
        assertEquals(186, TerminalLayout.filterAnchorX(9));
    }

    @Test
    void clampsAndScalesEverySlotPositionWithTheWindow() {
        assertEquals(9, TerminalLayout.clampColumns(0));
        assertEquals(18, TerminalLayout.clampColumns(99));
        assertEquals(3, TerminalLayout.clampRows(0));
        assertEquals(18, TerminalLayout.clampRows(99));

        assertEquals(356, TerminalLayout.windowWidth(18));
        assertEquals(444, TerminalLayout.windowHeight(18));
        assertEquals(89, TerminalLayout.inventoryX(18));
        assertEquals(362, TerminalLayout.playerMainY(18));
        assertEquals(420, TerminalLayout.playerHotbarY(18));
        assertEquals(310, TerminalLayout.searchFieldWidth(18));
        assertEquals(319, TerminalLayout.filterX(18));

        assertEquals(212, TerminalLayout.windowWidth(10));
        assertEquals(17, TerminalLayout.inventoryX(10), "player inventory stays centred under the grid");
        assertEquals(174, TerminalLayout.windowHeight(3));
        assertEquals(92, TerminalLayout.playerMainY(3));
        assertEquals(150, TerminalLayout.playerHotbarY(3));
        assertEquals(324, TerminalLayout.visibleSlots(18, 18));
    }

    @Test
    void fitLimitsRespectTheScreen() {
        assertEquals(6, TerminalLayout.maxRowsForScreen(228));
        assertEquals(8, TerminalLayout.maxRowsForScreen(264));
        assertEquals(3, TerminalLayout.maxRowsForScreen(120));
        assertEquals(18, TerminalLayout.maxRowsForScreen(1000));
        assertEquals(9, TerminalLayout.maxColumnsForScreen(194));
        assertEquals(11, TerminalLayout.maxColumnsForScreen(250));
        assertEquals(18, TerminalLayout.maxColumnsForScreen(1000));
    }
}
