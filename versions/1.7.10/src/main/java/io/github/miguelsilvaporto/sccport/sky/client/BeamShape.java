/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT), files
 * de/scc/calculator/client/star/StarFx.java and SkyHarvesterRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

/** Shape of a beam as seen from the camera, which stands at 0, 0, 0. Without OpenGL, so it can be tested. */
public final class BeamShape {

    /** All texture offsets of the beam are whole numbers again after this many ticks. */
    private static final long PERIOD = 400L;

    private BeamShape() {}

    /** Movement of the texture along the beam; stays exact however old the world is. */
    public static float flow(long worldTime, float partialTicks) {
        return -((worldTime % PERIOD) + partialTicks) * 0.035F;
    }

    /** Direction of a beam's width at a point: across the beam and across the line of sight. */
    public static double[] side(double[] along, double[] point) {
        double[] side = cross(along, new double[] { -point[0], -point[1], -point[2] });
        if (length(side) < 1.0E-4D) {
            side = cross(along, new double[] { 0.0D, 1.0D, 0.001D });
        }
        double length = length(side);
        return new double[] { side[0] / length, side[1] / length, side[2] / length };
    }

    /** Four corners: from minus, from plus, to plus, to minus. Widths are whole widths. */
    public static double[][] ribbon(double[] from, double[] to, double startWidth, double endWidth) {
        double[] along = { to[0] - from[0], to[1] - from[1], to[2] - from[2] };
        if (length(along) < 1.0E-3D) {
            return null;
        }
        double[] a = side(along, from);
        double[] b = side(along, to);
        double s = startWidth / 2.0D;
        double e = endWidth / 2.0D;
        return new double[][] { { from[0] - a[0] * s, from[1] - a[1] * s, from[2] - a[2] * s },
            { from[0] + a[0] * s, from[1] + a[1] * s, from[2] + a[2] * s },
            { to[0] + b[0] * e, to[1] + b[1] * e, to[2] + b[2] * e },
            { to[0] - b[0] * e, to[1] - b[1] * e, to[2] - b[2] * e } };
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] { a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0] };
    }

    private static double length(double[] a) {
        return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
    }
}
