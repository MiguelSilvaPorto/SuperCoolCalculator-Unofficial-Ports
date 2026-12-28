package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Lines and rings of the module windows. */
class StarFxShapesTest {

    @Test
    void anEllipseIsOnlyAnOutline() {
        for (int[] radii : new int[][] { { 36, 5 }, { 92, 92 }, { 40, 40 }, { 1, 3 } }) {
            List<int[]> points = StarFx.ellipsePoints(100, 50, radii[0], radii[1]);
            int right = 0;
            int bottom = 0;
            for (int[] point : points) {
                double x = (point[0] - 100) / (double) radii[0];
                double y = (point[1] - 50) / (double) radii[1];
                double slack = 1.0D / Math.min(radii[0], radii[1]);
                assertEquals(1.0D, Math.sqrt(x * x + y * y), slack, "inside or outside of the ring");
                right = Math.max(right, point[0]);
                bottom = Math.max(bottom, point[1]);
            }
            assertEquals(100 + radii[0], right);
            assertEquals(50 + radii[1], bottom);
        }
    }

    @Test
    void aWireTouchesBothEndsWithoutGaps() {
        for (int[] end : new int[][] { { 30, 7 }, { -30, 7 }, { 5, -40 }, { 0, 0 }, { -9, -9 } }) {
            List<int[]> points = StarFx.wirePoints(3, 4, 3 + end[0], 4 + end[1]);
            assertArrayEquals(new int[] { 3, 4 }, points.get(0));
            assertArrayEquals(new int[] { 3 + end[0], 4 + end[1] }, points.get(points.size() - 1));
            assertEquals(Math.max(Math.abs(end[0]), Math.abs(end[1])) + 1, points.size());
            for (int i = 1; i < points.size(); i++) {
                assertTrue(Math.abs(points.get(i)[0] - points.get(i - 1)[0]) <= 1);
                assertTrue(Math.abs(points.get(i)[1] - points.get(i - 1)[1]) <= 1);
            }
        }
    }
}
