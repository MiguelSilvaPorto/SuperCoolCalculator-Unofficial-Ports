package io.github.miguelsilvaporto.sccport.sky;

/**
 * Pure rendering mathematics of the celestial sky: colours, alpha, twinkle, basis vectors, texture coordinates,
 * conjunction overlay values and camera look conversion.
 *
 * <p>
 * Ported from Super Cool Calculator 1.7.3 (MIT) by XxRonaldxX: StarSkyRenderer.java and StarFx.java. See
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt. No OpenGL or Minecraft classes are referenced here.
 */
public final class SkyRenderMath {

    public static final double DISTANCE = 100.0;
    public static final int CORE_FRAMES = 4;
    public static final float CORE_U0 = 0.0F;
    public static final float CORE_U1 = 1.0F;
    public static final int SINGULARITY_FRAMES = 8;
    public static final float SINGULARITY_U0 = 1.0F;
    public static final float SINGULARITY_U1 = 0.0F;
    public static final float FLAT_U0 = 0.0F;
    public static final float FLAT_U1 = 1.0F;
    public static final float FLAT_V0 = 0.0F;
    public static final float FLAT_V1 = 1.0F;

    private SkyRenderMath() {}

    /** {@code air} factor: 0 at the zenith, 1 at or below the horizon. */
    public static float air(double directionY) {
        double dirY = Math.max(0.0, directionY);
        return (float) Math.pow(1.0 - Math.min(1.0, dirY * 2.2), 2.0);
    }

    public static float twinkle(double time, int ordinal, float air) {
        double product = Math.sin(time * 0.31 + ordinal * 4.1) * Math.sin(time * 0.173 + ordinal);
        return 1.0F + (0.04F + 0.16F * air) * (float) product;
    }

    /** Base brightness (alpha) of an object for the current visibility and direction.y. */
    public static float alpha(float visibility, double directionY) {
        double dirY = Math.max(0.0, directionY);
        float altitudeFactor = (float) Math.min(1.0, 0.55 + dirY * 1.6);
        return visibility * altitudeFactor;
    }

    public static float faint(float alpha, float factor, float night) {
        return alpha * factor * (0.15F + 0.85F * night);
    }

    /** Horizon tint: warms red and removes green and blue near the horizon. */
    public static int tint(int color, float air) {
        float k = air * 0.55F;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        r = Math.round(r + (255 - r) * k * 0.2F);
        g = Math.round(g * (1.0F - k * 0.35F));
        b = Math.round(b * (1.0F - k * 0.6F));
        return r << 16 | g << 8 | b;
    }

    /** Adds a clamped alpha byte to an RGB colour. */
    public static int argb(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        return a << 24 | color & 0xFFFFFF;
    }

    /** Linearly mixes the RGB bytes of two colours. */
    public static int mix(int a, int b, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        int r = (int) (((a >> 16) & 0xFF) * (1.0F - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1.0F - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1.0F - t) + (b & 0xFF) * t);
        return r << 16 | g << 8 | bl;
    }

    /**
     * Billboard basis of a direction. Writes normalized right and top vectors into {@code rightOut[0..2]} and
     * {@code topOut[0..2]}; mirrors StarSkyRenderer.basis.
     */
    public static void basis(double dx, double dy, double dz, double[] rightOut, double[] topOut) {
        double ux;
        double uy;
        double uz;
        if (Math.abs(dy) > 0.98) {
            ux = 0.0;
            uy = 0.0;
            uz = -1.0;
        } else {
            ux = 0.0;
            uy = 1.0;
            uz = 0.0;
        }

        double rx = uy * dz - uz * dy;
        double ry = uz * dx - ux * dz;
        double rz = ux * dy - uy * dx;
        double rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rl != 0.0) {
            rx /= rl;
            ry /= rl;
            rz /= rl;
        } else {
            rx = 0.0;
            ry = 0.0;
            rz = 0.0;
        }

        double tx = dy * rz - dz * ry;
        double ty = dz * rx - dx * rz;
        double tz = dx * ry - dy * rx;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl != 0.0) {
            tx /= tl;
            ty /= tl;
            tz /= tl;
        } else {
            tx = 0.0;
            ty = 0.0;
            tz = 0.0;
        }

        rightOut[0] = rx;
        rightOut[1] = ry;
        rightOut[2] = rz;
        topOut[0] = tx;
        topOut[1] = ty;
        topOut[2] = tz;
    }

    public static void normalize(double x, double y, double z, double[] out) {
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length == 0.0) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        out[0] = x / length;
        out[1] = y / length;
        out[2] = z / length;
    }

    public static double separation(double ax, double ay, double az, double bx, double by, double bz) {
        double dot = ax * bx + ay * by + az * bz;
        return Math.acos(Math.max(-1.0, Math.min(1.0, dot)));
    }

    /** Frame index 0..3 of the four-frame core strips. */
    public static int coreFrame(double time, int ordinal) {
        return (int) ((time / 7.0 + ordinal * 3.0) % 4.0);
    }

    public static float coreV0(int frame) {
        return frame / (float) CORE_FRAMES;
    }

    public static float coreV1(int frame) {
        return (frame + 1) / (float) CORE_FRAMES;
    }

    /** Frame index 0..7 of the eight-frame Singularity sprite. */
    public static int singularityFrame(double time) {
        return (int) ((long) (time / 5.0) % 8L);
    }

    public static float singularityV0(int frame) {
        return frame / (float) SINGULARITY_FRAMES;
    }

    public static float singularityV1(int frame) {
        return (frame + 1) / (float) SINGULARITY_FRAMES;
    }

    public static float pulsarPulse(double time, boolean fullMoon) {
        double period = fullMoon ? 40.0 : 50.0;
        double q = 0.5 + 0.5 * Math.sin(time / period * Math.PI * 2.0);
        return (float) (q * q * (3.0 - 2.0 * q));
    }

    public static float blueGiantPulse(double time) {
        return 1.0F + 0.045F * (float) Math.sin(time * Math.PI * 2.0 / 200.0);
    }

    /** Progress 0..1 through the 600-tick Red Dwarf flare cycle. */
    public static double redDwarfFlarePhase(double time) {
        return time % 600.0 / 600.0;
    }

    public static float redDwarfFlarePulse(double phase) {
        return (float) Math.sin(phase / 0.1 * Math.PI);
    }

    public static double redDwarfFlareAngle(double time) {
        return Math.floor(time / 600.0) * 2.39996;
    }

    public static float conjunctionEnvelope(long dayTime, long peak) {
        double env = 1.0 - Math.abs(dayTime - peak) / 6000.0;
        env = Math.max(0.0, Math.min(1.0, env));
        return (float) (0.35 + 0.65 * env * env * (3.0 - 2.0 * env));
    }

    public static float conjunctionPulse(double time) {
        return 0.85F + 0.15F * (float) Math.sin(time * 0.08);
    }

    public static float conjunctionRadius(double separation, SkyObject a, SkyObject b) {
        return (float) (Math.tan(separation / 2.0) * 100.0) + (a.size + b.size) * 0.5F;
    }

    public static double halfDiagonal(float projectionM00, float projectionM11) {
        return Math.atan(Math.sqrt(1.0 / (projectionM00 * projectionM00) + 1.0 / (projectionM11 * projectionM11)));
    }

    /** FOV culling test used for the Singularity sprite. */
    public static boolean inView(double dirX, double dirY, double dirZ, double lookX, double lookY, double lookZ,
        double halfDiagonal, double radius) {
        double dl = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        double ll = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ);
        if (dl == 0.0 || ll == 0.0) {
            return false;
        }
        double dot = (dirX * lookX + dirY * lookY + dirZ * lookZ) / (dl * ll);
        double angle = Math.acos(Math.max(-1.0, Math.min(1.0, dot)));
        return angle < halfDiagonal + Math.atan(radius * 1.3 / 100.0);
    }

    /** Minecraft yaw (degrees) that looks along the given direction. */
    public static float yawForDirection(double dx, double dy, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Minecraft pitch (degrees, positive looks down) that looks along the given direction. */
    public static float pitchForDirection(double dy) {
        double clamped = Math.max(-1.0, Math.min(1.0, dy));
        return (float) -Math.toDegrees(Math.asin(clamped));
    }

    /** Look vector for the Minecraft yaw/pitch convention, matching EntityLivingBase.getLook with partial tick 1. */
    public static void directionForLook(float yaw, float pitch, double[] out) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        out[0] = -Math.sin(yawRad) * cosPitch;
        out[1] = -Math.sin(pitchRad);
        out[2] = Math.cos(yawRad) * cosPitch;
    }
}
