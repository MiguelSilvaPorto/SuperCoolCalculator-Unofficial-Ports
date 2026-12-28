package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Module HUD layout at every GUI scale and all four corners, plus its original colours. */
class ModuleHudRulesTest {

    private static final String[] CORNERS = { "top_left", "top_right", "bottom_left", "bottom_right" };

    @Test
    void layoutMatchesOriginalFormulasForEveryCornerAndGuiScale() {
        // 1920x1080 at GUI scale 1..4, plus the classic 854x480 and the minimum GUI size.
        int[][] sizes = { { 1920, 1080 }, { 960, 540 }, { 640, 360 }, { 480, 270 }, { 854, 480 }, { 320, 240 } };
        for (String corner : CORNERS) {
            boolean right = corner.endsWith("right");
            boolean bottom = corner.startsWith("bottom");
            for (int[] size : sizes) {
                int guiW = size[0];
                int guiH = size[1];
                for (int count = 1; count <= 12; count++) {
                    ModuleHudRules.Layout layout = ModuleHudRules.layout(count, guiW, guiH, corner);
                    int available = bottom ? guiW / 2 - 91 - 12 : guiW - 8;
                    int cols = Math.max(1, Math.min(count, (available - 3) / 13));
                    int rows = (count + cols - 1) / cols;
                    int width = cols * 13 + 3;
                    int height = rows * 16;
                    int expectedX = right ? guiW - width - 4 : 4;
                    int expectedY = bottom ? guiH - height - (right ? 4 : 52) : 4;
                    assertEquals(cols, layout.cols, corner + " " + guiW + "x" + guiH + " n=" + count);
                    assertEquals(rows, layout.rows);
                    assertEquals(width, layout.width);
                    assertEquals(height, layout.height);
                    assertEquals(expectedX, layout.x, corner + " x");
                    assertEquals(expectedY, layout.y, corner + " y");
                    if (right) {
                        assertEquals(guiW - 4, layout.x + layout.width, "right edge");
                    } else {
                        assertEquals(4, layout.x, "left edge");
                    }
                    if (bottom) {
                        assertEquals(guiH - (right ? 4 : 52), layout.y + layout.height, "bottom edge");
                    } else {
                        assertEquals(4, layout.y, "top edge");
                    }
                    for (int i = 0; i < count; i++) {
                        int cellX = layout.x + 2 + (i % cols) * 13;
                        int cellY = layout.y + (i / cols) * 16;
                        assertEquals(cellX, layout.cellX(i));
                        assertEquals(cellY, layout.cellY(i));
                        assertTrue(cellX >= layout.x + 2);
                        assertTrue(cellX + 12 <= layout.x + layout.width, "cell x inside the HUD box");
                        assertTrue(cellY >= layout.y);
                        assertTrue(cellY + 15 <= layout.y + layout.height, "cell y inside the HUD box");
                    }
                    assertTrue(layout.x >= 0, "HUD left edge off-screen at " + guiW + "x" + guiH);
                    assertTrue(layout.x + layout.width <= guiW, "HUD right edge off-screen at " + guiW + "x" + guiH);
                    assertTrue(layout.y >= 0, "HUD top edge off-screen at " + guiW + "x" + guiH);
                    assertTrue(layout.y + layout.height <= guiH, "HUD bottom edge off-screen at " + guiW + "x" + guiH);
                }
            }
        }
    }

    @Test
    void knownLayoutsAtEachGuiScaleMatchExactExpectedRectangles() {
        // Six active modules, 1920x1080 at GUI scale 1..4.
        int[][] scaled = { { 1920, 1080 }, { 960, 540 }, { 640, 360 }, { 480, 270 } };
        int[] expectedTopCols = { 6, 6, 6, 6 };
        for (int i = 0; i < scaled.length; i++) {
            int w = scaled[i][0];
            int h = scaled[i][1];
            ModuleHudRules.Layout topLeft = ModuleHudRules.layout(6, w, h, "top_left");
            assertEquals(expectedTopCols[i], topLeft.cols);
            assertEquals(1, topLeft.rows);
            assertEquals(4, topLeft.x);
            assertEquals(4, topLeft.y);
            assertEquals(81, topLeft.width);
            assertEquals(16, topLeft.height);

            ModuleHudRules.Layout topRight = ModuleHudRules.layout(6, w, h, "top_right");
            assertEquals(w - 81 - 4, topRight.x);
            assertEquals(4, topRight.y);

            ModuleHudRules.Layout bottomRight = ModuleHudRules.layout(6, w, h, "bottom_right");
            assertEquals(w - 81 - 4, bottomRight.x);
            assertEquals(h - 16 - 4, bottomRight.y);

            ModuleHudRules.Layout bottomLeft = ModuleHudRules.layout(6, w, h, "bottom_left");
            assertEquals(4, bottomLeft.x);
            assertEquals(h - 16 - 52, bottomLeft.y);
        }
    }

    @Test
    void narrowAndEmptyCasesClampToOneColumnAndZeroBox() {
        ModuleHudRules.Layout tiny = ModuleHudRules.layout(4, 30, 100, "top_left");
        assertEquals(1, tiny.cols);
        assertEquals(4, tiny.rows);
        assertEquals(16, tiny.width);
        assertEquals(64, tiny.height);
        assertEquals(4, tiny.x);
        assertEquals(4, tiny.y);

        ModuleHudRules.Layout bottomTiny = ModuleHudRules.layout(2, 120, 100, "bottom_right");
        // available = 60 - 103 = -43, (available - 3) / 13 = -3, clamped to 1.
        assertEquals(1, bottomTiny.cols);
        assertEquals(2, bottomTiny.rows);
        assertEquals(16, bottomTiny.width);
        assertEquals(32, bottomTiny.height);

        ModuleHudRules.Layout empty = ModuleHudRules.layout(0, 480, 270, "bottom_right");
        assertEquals(0, empty.cols);
        assertEquals(0, empty.rows);
        assertEquals(0, empty.width);
        assertEquals(0, empty.height);
    }

    @Test
    void coloursSizesAndAnimationConstantsMatchTheOriginal() {
        assertEquals(1879443986, ModuleHudRules.HUD_BG);
        assertEquals(1090519039, ModuleHudRules.HUD_TOP_LINE);
        assertEquals(5923443, ModuleHudRules.UNDERLINE_OFF_RGB);
        assertEquals(0.9F, ModuleHudRules.UNDERLINE_POWERED_ALPHA, 0.0F);
        assertEquals(0.5F, ModuleHudRules.UNDERLINE_OFF_ALPHA, 0.0F);
        assertEquals(-1609558752, ModuleHudRules.OFF_OVERLAY);
        assertEquals(-1, ModuleHudRules.ROMAN_POWERED);
        assertEquals(-7497813, ModuleHudRules.ROMAN_OFF);
        assertEquals(0.6875F, ModuleHudRules.ICON_SCALE, 0.0F);
        assertEquals(13, ModuleHudRules.CELL_W);
        assertEquals(16, ModuleHudRules.CELL_H);

        assertEquals(0, ModuleHudRules.speedTrailCount(0));
        assertEquals(1, ModuleHudRules.speedTrailCount(1));
        assertEquals(2, ModuleHudRules.speedTrailCount(2));
        assertEquals(3, ModuleHudRules.speedTrailCount(3));
        assertEquals(3, ModuleHudRules.speedTrailCount(9));
        assertEquals(0.55F, ModuleHudRules.SPEED_TRAIL_DUST_SIZE, 0.0F);
        assertEquals(0.3D, ModuleHudRules.SPEED_TRAIL_PUSH, 0.0D);
        assertEquals(14, ModuleHudRules.JUMP_RING_COUNT);
        assertEquals(0.55D, ModuleHudRules.JUMP_RING_RADIUS, 0.0D);
        assertEquals(0.05D, ModuleHudRules.JUMP_RING_Y, 0.0D);
        assertEquals(0.06D, ModuleHudRules.JUMP_RING_SPEED, 0.0D);
        assertEquals(0.7F, ModuleHudRules.JUMP_RING_DUST_SIZE, 0.0F);
        assertEquals(0.3D, ModuleHudRules.JUMP_MIN_VELOCITY, 0.0D);
        assertEquals(40, ModuleHudRules.GLINT_CHANCE);
        assertEquals(0.45F, ModuleHudRules.GLINT_DUST_SIZE, 0.0F);
        assertEquals(1.65D, ModuleHudRules.GLINT_HEIGHT[0], 0.0D);
        assertEquals(1.15D, ModuleHudRules.GLINT_HEIGHT[1], 0.0D);
        assertEquals(0.65D, ModuleHudRules.GLINT_HEIGHT[2], 0.0D);
        assertEquals(0.15D, ModuleHudRules.GLINT_HEIGHT[3], 0.0D);
        assertEquals(3, ModuleHudRules.GLINT_ARMOR_INDEX[0]);
        assertEquals(2, ModuleHudRules.GLINT_ARMOR_INDEX[1]);
        assertEquals(1, ModuleHudRules.GLINT_ARMOR_INDEX[2]);
        assertEquals(0, ModuleHudRules.GLINT_ARMOR_INDEX[3]);
    }

    @Test
    void glintHeightScalesWithEntityHeightWithMinimumThirtyPercent() {
        assertEquals(1.65D * 1.0D, ModuleHudRules.glintHeight(0, 1.8D), 1.0E-9D);
        assertEquals(1.65D * 0.5D, ModuleHudRules.glintHeight(0, 0.9D), 1.0E-9D);
        assertEquals(0.15D * 0.3D, ModuleHudRules.glintHeight(3, 0.1D), 1.0E-9D);
        assertEquals(1.15D * 2.0D, ModuleHudRules.glintHeight(1, 3.6D), 1.0E-9D);
        assertEquals(1.15D * 1.0D, ModuleHudRules.glintHeight(1, 1.8D), 1.0E-9D);
        assertEquals(1.15D, ModuleHudRules.glintHeight(1, 1.8D), 1.0E-9D);
        // Out of range picks clamp instead of throwing.
        assertEquals(1.65D * 1.0D, ModuleHudRules.glintHeight(-4, 1.8D), 1.0E-9D);
        assertEquals(0.15D * 1.0D, ModuleHudRules.glintHeight(99, 1.8D), 1.0E-9D);
    }

    @Test
    void cornerHelpersOnlyAcceptExactPrefixesAndSuffixes() {
        assertTrue(ModuleHudRules.isRight("top_right"));
        assertTrue(ModuleHudRules.isRight("bottom_right"));
        assertFalse(ModuleHudRules.isRight("top_left"));
        assertTrue(ModuleHudRules.isBottom("bottom_left"));
        assertTrue(ModuleHudRules.isBottom("bottom_right"));
        assertFalse(ModuleHudRules.isBottom("top_right"));
        assertFalse(ModuleHudRules.isRight(null));
        assertFalse(ModuleHudRules.isBottom(null));
    }
}
