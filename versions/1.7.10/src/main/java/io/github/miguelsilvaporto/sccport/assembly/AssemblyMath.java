/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Curves, colours and wrapping adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/star/StarForgeRenderer.java, client/star/SkyHarvesterRenderer.java and
 * client/star/GreatHarvesterRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.assembly;

/** Pure arithmetic shared by the pure assembly timelines and the renderers. No GL, no Minecraft. */
public final class AssemblyMath {

    private AssemblyMath() {}

    public static double clamp01(double value) {
        if (value < 0.0D) {
            return 0.0D;
        }
        if (value > 1.0D) {
            return 1.0D;
        }
        return value;
    }

    /** Original easeBack with overshoot 1.4. Input is not clamped by the original callers. */
    public static double easeBack(double value) {
        double overshoot = 1.4D;
        double shifted = value - 1.0D;
        return 1.0D + (overshoot + 1.0D) * shifted * shifted * shifted + overshoot * shifted * shifted;
    }

    /** Original ease used by the great harvester build: clamp 0..1, then ease-out cubic. */
    public static double ease(double value) {
        double t = clamp01(value);
        double left = 1.0D - t;
        return 1.0D - left * left * left;
    }

    /** Original StarFx.wrap: modulo 720000. */
    public static double wrap(double time) {
        return time % 720000.0D;
    }

    public static double frac(double value) {
        return value - Math.floor(value);
    }

    public static double floorMod(double value, double mod) {
        double result = value % mod;
        return result < 0.0D ? result + mod : result;
    }

    /** Original StarFx.mix: clamp amount, truncate channels (no rounding). */
    public static int mix(int from, int to, float amount) {
        float a = Math.max(0.0F, Math.min(1.0F, amount));
        int result = 0;
        for (byte shift = 0; shift < 32; shift += 8) {
            int left = from >>> shift & 0xFF;
            int right = to >>> shift & 0xFF;
            int channel = (int) (left * (1.0F - a) + right * a);
            result |= channel << shift;
        }
        return result;
    }

    /** Original StarForgeRenderer.scale: round each channel and cap at 255. */
    public static int scale(int rgb, float factor) {
        int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * factor));
        int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * factor));
        int b = Math.min(255, Math.round((rgb & 0xFF) * factor));
        return r << 16 | g << 8 | b;
    }

    /** Original SkyHarvesterRenderer.towerColour working brightness. */
    public static int towerColourScale(int rgb, double time) {
        float factor = 0.85F + 0.15F * (float) Math.sin(time * 0.3D);
        int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * factor));
        int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * factor));
        int b = Math.min(255, Math.round((rgb & 0xFF) * factor));
        return r << 16 | g << 8 | b;
    }

    /** Rotates a vector around a unit axis by an angle using Rodrigues' formula. */
    public static void rotateAxisAngle(double vx, double vy, double vz, double ax, double ay, double az, double angle,
        double[] out) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        double dot = ax * vx + ay * vy + az * vz;
        double cx = ay * vz - az * vy;
        double cy = az * vx - ax * vz;
        double cz = ax * vy - ay * vx;
        out[0] = vx * c + cx * s + ax * dot * (1.0D - c);
        out[1] = vy * c + cy * s + ay * dot * (1.0D - c);
        out[2] = vz * c + cz * s + az * dot * (1.0D - c);
    }

    /** Rotates (X, Y, Z) by JOML's rotateX convention: y'=c*y-s*z, z'=s*y+c*z. */
    public static void rotateX(double vx, double vy, double vz, double angle, double[] out) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        out[0] = vx;
        out[1] = c * vy - s * vz;
        out[2] = s * vy + c * vz;
    }

    /** Rotates (X, Y, Z) by JOML's rotateY convention: x'=c*x+s*z, z'=-s*x+c*z. */
    public static void rotateY(double vx, double vy, double vz, double angle, double[] out) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        out[0] = c * vx + s * vz;
        out[1] = vy;
        out[2] = -s * vx + c * vz;
    }

    /** Rotates (X, Y, Z) by JOML's rotateZ convention: x'=c*x-s*y, y'=s*x+c*y. */
    public static void rotateZ(double vx, double vy, double vz, double angle, double[] out) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        out[0] = c * vx - s * vy;
        out[1] = s * vx + c * vy;
        out[2] = vz;
    }
}
