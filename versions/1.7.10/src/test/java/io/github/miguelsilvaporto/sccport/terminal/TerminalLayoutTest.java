package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void draggedWindowSnapsToCentreAndEdgesWithSevenPixelMargin() {
        assertEquals(100, TerminalLayout.snapWindow(93, 100, 400));
        assertEquals(100, TerminalLayout.snapWindow(107, 100, 400));
        assertEquals(92, TerminalLayout.snapWindow(92, 100, 400));
        assertEquals(108, TerminalLayout.snapWindow(108, 100, 400));
        assertEquals(0, TerminalLayout.snapWindow(7, 100, 400));
        assertEquals(0, TerminalLayout.snapWindow(-5, 100, 400));
        assertEquals(400, TerminalLayout.snapWindow(393, 100, 400));
        assertEquals(400, TerminalLayout.snapWindow(500, 100, 400));
        assertEquals(200, TerminalLayout.snapWindow(200, 100, 400));
    }

    @Test
    void savedWindowStaysOnScreenAfterWindowOrGuiScaleChanges() {
        assertEquals(153, TerminalLayout.windowCenterX(194, 500));
        assertEquals(86, TerminalLayout.windowCenterY(228, 400));
        assertEquals(13, TerminalLayout.clampWindowX(0, 194, 500, 13), "left rail stays visible");
        assertEquals(306, TerminalLayout.clampWindowX(999, 194, 500, 13), "right edge stays on screen");
        assertEquals(150, TerminalLayout.clampWindowX(150, 194, 500, 13));
        assertEquals(172, TerminalLayout.clampWindowY(999, 228, 400));
        assertEquals(0, TerminalLayout.clampWindowY(-20, 228, 400));
        assertEquals(120, TerminalLayout.clampWindowY(120, 228, 400));

        int wideOffset = 150;
        int widePosition = TerminalLayout.windowCenterX(194, 700) + wideOffset;
        assertEquals(403, widePosition);
        int afterShrink = TerminalLayout.clampWindowX(widePosition, 194, 360, 13);
        assertEquals(166, afterShrink, "the window is pulled back inside a smaller screen");
        assertTrue(afterShrink + 194 <= 360);
        assertTrue(afterShrink >= 13);

        int tallPosition = TerminalLayout.windowCenterY(228, 700) + 200;
        int shrunkY = TerminalLayout.clampWindowY(tallPosition, 228, 300);
        assertEquals(72, shrunkY);
        assertEquals(0, TerminalLayout.clampWindowX(50, 194, 120, 13));
        assertEquals(0, TerminalLayout.clampWindowY(50, 228, 200));
    }
}
