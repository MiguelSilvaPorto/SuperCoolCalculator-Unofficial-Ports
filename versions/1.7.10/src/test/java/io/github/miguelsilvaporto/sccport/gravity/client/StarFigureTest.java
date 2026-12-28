package io.github.miguelsilvaporto.sccport.gravity.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StarFigureTest {

    /** 216 for the body and five spikes of 8; the sixth side is the face. */
    @Test
    void theStarHasABodyFiveSpikesAndAFace() {
        assertEquals(
            216 + 40,
            StarFigure.cubes()
                .size());
        int eyes = 0;
        for (int[] face : StarFigure.FACES) {
            assertTrue(face[3] >= 0 && face[3] < 6);
            // Only the front side of an eye is visible, unless it lies at an edge.
            eyes += face[2] == 2 && face[3] == 3
                && face[4] == ((int) ((3807752 >> 16) * 0.82F) << 16 | (int) ((3807752 >> 8 & 255) * 0.82F) << 8
                    | (int) ((3807752 & 255) * 0.82F)) ? 1 : 0;
        }
        assertEquals(4, eyes);
    }

    @Test
    void theHaloGrowsInTheDark() {
        assertEquals(0.0F, LittleStarRenderer.darkness(15));
        assertEquals(0.0F, LittleStarRenderer.darkness(11));
        assertEquals(0.5F, LittleStarRenderer.darkness(7));
        assertEquals(1.0F, LittleStarRenderer.darkness(0));
    }
}
