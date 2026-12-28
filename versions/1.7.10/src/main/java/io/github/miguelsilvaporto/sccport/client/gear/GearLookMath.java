/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Numbers, colours and blade/spark positions adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/gear/GearLook.java (held, alongBlade, spark, color, drillSparks,
 * onAttack). See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

/**
 * Pure numbers of the client-side Stellar Blade and Stellar Drill visuals: blade key, tier
 * colours, tiered spark selection, the first-person and third-person point along the blade,
 * and the drill crumb/bite velocities. No Minecraft classes, so tests can check every value.
 */
public final class GearLookMath {

    /** Original GearLook.tick: players farther than 24 blocks (squared 576) get no blade spark. */
    public static final double BLADE_SPARK_RANGE_SQ = 576.0D;
    /** Original GearLook.tick: one spark roll in four ticks. */
    public static final int BLADE_SPARK_CHANCE = 4;

    private static final double DEG_TO_RAD = Math.PI / 180.0D;

    private GearLookMath() {}

    /**
     * Original GearLook.held key: -1 when the item is not a Stellar Blade or is tier 0 (Basic);
     * otherwise selected slot * 8 + tier.
     */
    public static int heldBladeKey(boolean blade, int selectedSlot, int tier) {
        if (!blade || tier <= 0) {
            return -1;
        }
        return selectedSlot * 8 + tier;
    }

    /** Original GearLook.color switch; Basic (0) and Singularity (5) use the default pair. */
    public static int bladeColor(int tier, boolean bright) {
        switch (tier) {
            case 1:
                return bright ? 16747630 : 13781050;
            case 2:
                return bright ? 16771194 : 15777324;
            case 3:
                return bright ? 10274047 : 4161010;
            case 4:
                return bright ? 16051455 : 11570416;
            default:
                return bright ? 16756312 : 9059536;
        }
    }

    /** Original GearLook.spark: every third spark is electric, except on Singularity. */
    public static boolean bladeSparkIsElectric(int tier, int roll) {
        return tier != 5 && roll % 3 == 0;
    }

    /** Original GearLook.spark: dust size 0.3 .. 0.5 from a 0..1 random value. */
    public static float bladeSparkDustSize(float random01) {
        return 0.3F + clamp01(random01) * 0.2F;
    }

    public static final float ATTACK_DUST_SIZE = 0.7F;
    public static final int ATTACK_STEPS = 12;
    public static final float ATTACK_JITTER = 0.18F;
    public static final float DRILL_DUST_SIZE = 0.45F;

    /** Original GearLook.onAttack: lerp from the blade to the target with a sine-shaped jitter. */
    public static void attackPoint(double[] from, double[] to, double t, double[] out) {
        double weight = clamp01((float) t);
        out[0] = from[0] + (to[0] - from[0]) * weight;
        out[1] = from[1] + (to[1] - from[1]) * weight;
        out[2] = from[2] + (to[2] - from[2]) * weight;
    }

    public static double attackJitter(double t) {
        return Math.sin(clamp01((float) t) * Math.PI) * ATTACK_JITTER;
    }

    /** Normal vector (one axis 0/-1) of a 1.7.10 side hit (0 down, 1 up, 2 north, 3 south, 4 west, 5 east). */
    public static void sideNormal(int side, double[] out) {
        out[0] = 0.0D;
        out[1] = 0.0D;
        out[2] = 0.0D;
        switch (side) {
            case 0:
                out[1] = -1.0D;
                break;
            case 1:
                out[1] = 1.0D;
                break;
            case 2:
                out[2] = -1.0D;
                break;
            case 3:
                out[2] = 1.0D;
                break;
            case 4:
                out[0] = -1.0D;
                break;
            case 5:
                out[0] = 1.0D;
                break;
            default:
                break;
        }
    }

    /** Original GearLook.drillSparks block crumb velocity. */
    public static void crumbVelocity(double nx, double ny, double nz, double rx, double ry, double rz, double[] out) {
        out[0] = nx * 0.25D + (rx - 0.5D) * 0.3D;
        out[1] = ny * 0.25D + ry * 0.25D;
        out[2] = nz * 0.25D + (rz - 0.5D) * 0.3D;
    }

    /** Original GearLook.drillSparks bite velocity of the two sparks. */
    public static void biteVelocity(double nx, double ny, double nz, double rx, double ry, double rz, double[] out) {
        out[0] = nx * 0.08D + (rx - 0.5D) * 0.12D;
        out[1] = ny * 0.08D + ry * 0.08D;
        out[2] = nz * 0.08D + (rz - 0.5D) * 0.12D;
    }

    /**
     * Camera up vector of a 1.21 entity for the given yaw/pitch in degrees: the view vector
     * pitched up by 90 degrees, i.e. calculateViewVector(pitch - 90, yaw).
     */
    public static void cameraUp(double yawDegrees, double pitchDegrees, double[] out) {
        double yaw = yawDegrees * DEG_TO_RAD;
        double pitch = pitchDegrees * DEG_TO_RAD;
        out[0] = -Math.sin(yaw) * Math.sin(pitch);
        out[1] = Math.cos(pitch);
        out[2] = Math.cos(yaw) * Math.sin(pitch);
    }

    /** Right-hand cross product this x other, normalized. */
    public static void crossNormalized(double[] a, double[] b, double[] out) {
        double x = a[1] * b[2] - a[2] * b[1];
        double y = a[2] * b[0] - a[0] * b[2];
        double z = a[0] * b[1] - a[1] * b[0];
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length > 1.0E-9D) {
            x /= length;
            y /= length;
            z /= length;
        }
        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    /**
     * Original GearClient.onFov: while the Stellar Bow is being drawn the FOV narrows by
     * 15 % * (clamped pull)^2.
     */
    public static float bowFovReduction(int usedTicks, int drawTicks) {
        if (usedTicks <= 0 || drawTicks <= 0) {
            return 0.0F;
        }
        float ratio = (float) usedTicks / (float) drawTicks;
        if (ratio > 1.0F) {
            ratio = 1.0F;
        }
        return ratio * ratio * 0.15F;
    }

    /** Original GearLook.alongBlade first-person branch. */
    public static void alongBladeFirstPerson(double[] view, double[] up, double[] cross, double[] eye, double t,
        double[] out) {
        double baseX = eye[0] + view[0] * 0.75D + cross[0] * 0.42D + up[0] * -0.32D;
        double baseY = eye[1] + view[1] * 0.75D + cross[1] * 0.42D + up[1] * -0.32D;
        double baseZ = eye[2] + view[2] * 0.75D + cross[2] * 0.42D + up[2] * -0.32D;
        out[0] = baseX + up[0] * t * 0.62D + view[0] * t * 0.18D + cross[0] * -t * 0.2D;
        out[1] = baseY + up[1] * t * 0.62D + view[1] * t * 0.18D + cross[1] * -t * 0.2D;
        out[2] = baseZ + up[2] * t * 0.62D + view[2] * t * 0.18D + cross[2] * -t * 0.2D;
    }

    /** Original GearLook.alongBlade third-person branch (also used for other players). */
    public static void alongBladeThirdPerson(double posX, double posY, double posZ, double bodyYawDegrees,
        boolean crouching, double t, double[] out) {
        double yaw = bodyYawDegrees * DEG_TO_RAD;
        double forwardX = -Math.sin(yaw);
        double forwardY = 0.0D;
        double forwardZ = Math.cos(yaw);
        double sideX = -Math.cos(yaw);
        double sideY = 0.0D;
        double sideZ = -Math.sin(yaw);
        double height = crouching ? 1.1D : 1.4D;
        double baseX = posX + sideX * 0.36D + forwardX * 0.12D;
        double baseY = posY + height - 0.62D;
        double baseZ = posZ + sideZ * 0.36D + forwardZ * 0.12D;
        double dirX = forwardX;
        double dirY = forwardY + 0.3D;
        double dirZ = forwardZ;
        double length = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        dirX /= length;
        dirY /= length;
        dirZ /= length;
        out[0] = baseX + dirX * (0.15D + t * 1.0D);
        out[1] = baseY + dirY * (0.15D + t * 1.0D);
        out[2] = baseZ + dirZ * (0.15D + t * 1.0D);
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
