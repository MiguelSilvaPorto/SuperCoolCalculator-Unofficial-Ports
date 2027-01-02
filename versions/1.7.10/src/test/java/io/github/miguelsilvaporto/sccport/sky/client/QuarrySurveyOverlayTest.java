package io.github.miguelsilvaporto.sccport.sky.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class QuarrySurveyOverlayTest {

    /** From play: the cut end of the thousand block box walked along with the player. */
    @Test
    void farPointsKeepTheirDirectionAndStayInView() {
        assertArrayEquals(
            new double[] { 110.0D, 64.0D, 5.0D },
            QuarrySurveyOverlay.pull(110.0D, 64.0D, 5.0D, 100.0D, 64.0D, 5.0D, 300.0D),
            1.0E-9D,
            "what is near is not moved");
        double[] point = QuarrySurveyOverlay.pull(1100.0D, 64.0D, 1005.0D, 100.0D, 64.0D, 5.0D, 300.0D);
        double dx = point[0] - 100.0D;
        double dz = point[2] - 5.0D;
        assertEquals(300.0D, Math.sqrt(dx * dx + dz * dz), 1.0E-6D);
        assertEquals(dx, dz, 1.0E-9D, "still seen at the same angle");
    }
}
