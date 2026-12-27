package io.github.miguelsilvaporto.sccport.sky.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

class BeamShapeTest {

    @Test
    void beamHasItsWidthAndFacesTheCamera() {
        Random random = new Random(7L);
        for (int i = 0; i < 500; i++) {
            double[] from = point(random);
            double[] to = point(random);
            double[][] q = BeamShape.ribbon(from, to, 0.2D, 0.6D);
            assertEquals(0.2D, distance(q[0], q[1]), 1.0E-9D);
            assertEquals(0.6D, distance(q[2], q[3]), 1.0E-9D);
            double[] width = minus(q[1], q[0]);
            assertEquals(0.0D, dot(width, minus(to, from)), 1.0E-6D);
            assertEquals(0.0D, dot(width, from), 1.0E-6D);
        }
    }

    @Test
    void nearAndFarPartJoinWithoutAGap() {
        double[] a = { 4.0D, 3.0D, 5.0D };
        double[] b = { 4.0D + 12.0D, 3.0D + 20.0D, 5.0D - 6.0D };
        double[] c = { 4.0D + 120.0D, 3.0D + 200.0D, 5.0D - 60.0D };
        double[][] near = BeamShape.ribbon(a, b, 0.1D, 0.15D);
        double[][] far = BeamShape.ribbon(b, c, 0.15D, 0.5D);
        assertArrayEquals(near[3], far[0], 1.0E-9D);
        assertArrayEquals(near[2], far[1], 1.0E-9D);
    }

    @Test
    void textureFlowsWithoutAJump() {
        for (long time : new long[] { 399L, 1_999_999_999L * 400L + 399L }) {
            float before = BeamShape.flow(time, 1.0F);
            float after = BeamShape.flow(time + 1L, 0.0F);
            for (float factor : new float[] { 1.0F, 2.0F, 0.5F }) {
                double jump = (before - after) * factor;
                assertEquals(Math.rint(jump), jump, 1.0E-4D);
            }
        }
    }

    private static double[] point(Random random) {
        return new double[] { random.nextDouble() * 60.0D - 30.0D, random.nextDouble() * 60.0D + 1.0D,
            random.nextDouble() * 60.0D - 30.0D };
    }

    private static double[] minus(double[] a, double[] b) {
        return new double[] { a[0] - b[0], a[1] - b[1], a[2] - b[2] };
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double distance(double[] a, double[] b) {
        double[] d = minus(a, b);
        return Math.sqrt(dot(d, d));
    }
}
