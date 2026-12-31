/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit positions and sizes of the satellites,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitTicker.java (offset) and
 * client/gear/OrbitLook.java (offset, scale).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

/** Pure orbit geometry, independent of the game and of the client. */
public final class OrbitPose {

    public static final String STYLE_CLASSIC = "classic";
    public static final String STYLE_CONSTELLATION = "constellation";
    public static final String STYLE_HALO = "halo";
    public static final String SIZE_SMALL = "small";
    public static final String SIZE_NORMAL = "normal";
    public static final String SIZE_LARGE = "large";

    private OrbitPose() {}

    /** The classic ring of the original {@code OrbitTicker.offset}. */
    public static double[] classic(int index, int count, float time) {
        double angle = time * 0.06D + index * 2.0D * Math.PI / Math.max(1, count);
        double y = 1.25D + 0.12D * Math.sin(time * 0.11D + index * 1.7D);
        return new double[] { Math.cos(angle) * 0.95D, y, Math.sin(angle) * 0.95D };
    }

    /**
     * Position relative to the player's feet in the given orbit style, already adjusted for the
     * first-person view like the original, before the crouch scaling.
     */
    public static double[] offset(String style, int index, int count, float time, boolean ownFirstPerson) {
        double step = 2.0D * Math.PI / Math.max(1, count);
        double[] position;
        if (STYLE_HALO.equals(style)) {
            double angle = time * 0.04D + index * step;
            position = new double[] { Math.cos(angle) * 0.42D, 2.18D + 0.04D * Math.sin(time * 0.1D + index),
                Math.sin(angle) * 0.42D };
        } else if (STYLE_CONSTELLATION.equals(style)) {
            double angle = time * 0.045D + index * step;
            position = new double[] { Math.cos(angle) * 1.05D,
                1.25D + 0.42D * Math.sin(angle + 0.6D) + 0.06D * Math.sin(time * 0.11D + index),
                Math.sin(angle) * 1.05D };
        } else {
            position = classic(index, count, time);
        }
        if (ownFirstPerson && !STYLE_HALO.equals(style)) {
            position[0] *= 1.6D;
            position[1] -= 0.75D;
            position[2] *= 1.6D;
        }
        return position;
    }

    /** Crouch scaling from the original OrbitLook.posed (loop only scales the y part). */
    public static double[] crouched(double[] offset, float playerHeight, boolean crouching) {
        if (offset == null || !crouching) {
            return offset == null ? new double[] { 0.0D, 0.0D, 0.0D } : offset;
        }
        double factor = Math.max(0.3D, Math.min(1.2D, playerHeight / 1.8D));
        return new double[] { offset[0], offset[1] * factor, offset[2] };
    }

    public static float scale(String size, String style, int index, float time) {
        float base = SIZE_SMALL.equals(size) ? 0.3F : (SIZE_LARGE.equals(size) ? 0.56F : 0.42F);
        if (STYLE_HALO.equals(style)) {
            base *= 0.7F;
        }
        return base + 0.025F * (float) Math.sin(time * 0.2F + index);
    }

    public static String cleanStyle(String style) {
        return STYLE_HALO.equals(style) || STYLE_CLASSIC.equals(style) ? style : STYLE_CONSTELLATION;
    }

    public static String cleanSize(String size) {
        return SIZE_SMALL.equals(size) || SIZE_LARGE.equals(size) ? size : SIZE_NORMAL;
    }
}
