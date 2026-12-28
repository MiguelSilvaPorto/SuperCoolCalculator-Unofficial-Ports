package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Plasma Shield diamond geometry, colours and HUD anchors at every GUI scale. */
class ExoClientTest {

    @Test
    void diamondColoursAndRowGeometryMatchTheOriginal() {
        assertEquals(3, ExoClient.DIAMONDS);
        assertEquals(-15984077, ExoClient.DIAMOND_EDGE);
        assertEquals(-11559937, ExoClient.DIAMOND_FILLED_CHARGED);
        assertEquals(-10853773, ExoClient.DIAMOND_FILLED_EMPTY);
        assertEquals(1612722240, ExoClient.DIAMOND_EMPTY);
        assertEquals(-1510145, ExoClient.DIAMOND_SHINE);
        assertEquals(10, ExoClient.ROW_HEIGHT);
        for (int row = -3; row <= 3; row++) {
            assertEquals(3 - Math.abs(row), ExoClient.diamondHalfWidth(row));
        }
        assertEquals(0, ExoClient.diamondHalfWidth(-3));
        assertEquals(3, ExoClient.diamondHalfWidth(0));
        assertEquals(0, ExoClient.diamondHalfWidth(3));
    }

    @Test
    void diamondCentresUseTheOriginalRightOfHotbarAnchorsAtEveryGuiScale() {
        // 1920x1080 at GUI scale 1..4, plus 854x480 at scale 1..2.
        int[][] scaled = { { 1920, 1080 }, { 960, 540 }, { 640, 360 }, { 480, 270 }, { 854, 480 }, { 427, 240 } };
        for (int[] size : scaled) {
            int width = size[0];
            int height = size[1];
            int baseX = width / 2 + 91;
            for (int i = 0; i < ExoClient.DIAMONDS; i++) {
                assertEquals(baseX - 4 - i * 9, ExoClient.diamondCenterX(width, i));
                assertEquals(width / 2 + 91 - 4 - i * 9, ExoClient.diamondCenterX(width, i));
            }
            assertEquals(baseX - 4, ExoClient.diamondCenterX(width, 0));
            assertEquals(baseX - 13, ExoClient.diamondCenterX(width, 1));
            assertEquals(baseX - 22, ExoClient.diamondCenterX(width, 2));
            // Vanilla Forge right_height starts around the armour/air rows; the diamond row sits above it.
            int rightHeight = 39;
            assertEquals(height - rightHeight + 4, ExoClient.diamondCenterY(height, rightHeight));
            assertEquals(height - rightHeight + 4 + 0, ExoClient.diamondCenterY(height, rightHeight));
            assertEquals(height - 49 + 4, ExoClient.diamondCenterY(height, 49));
        }
    }

    @Test
    void diamondsAreSpacedNinePixelsAndNeverNegativeOnStandardScreens() {
        int width = 320;
        for (int i = 0; i < ExoClient.DIAMONDS; i++) {
            int x = ExoClient.diamondCenterX(width, i);
            assertEquals(160 + 91 - 4 - i * 9, x);
            assertEquals(-9, ExoClient.diamondCenterX(width, i + 1) - x);
            assertTrue(x > 0);
        }
    }
}
