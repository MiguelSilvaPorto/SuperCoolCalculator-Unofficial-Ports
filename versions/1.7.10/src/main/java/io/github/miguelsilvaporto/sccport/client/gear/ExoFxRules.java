/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Colours, probabilities, sizes and offsets adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/gear/ExoFx.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

/**
 * Pure numbers of the Exo armour aura and thrusters: tier colours, emission chances, dust
 * sizes and the position/velocity formulas. No Minecraft classes.
 */
public final class ExoFxRules {

    /** Original ExoFx.GLOW; index 0 is used by the tier 1..5 thrusters of Basic armour. */
    public static final int[] GLOW = { 16758062, 16738858, 16765498, 5031167, 11836671, 10774271 };

    public static final double EFFECT_RANGE_SQ = 1024.0D;

    private ExoFxRules() {}

    public static int clampTier(int tier) {
        return tier < 0 ? 0 : (tier > 5 ? 5 : tier);
    }

    public static int glowColor(int tier) {
        return GLOW[clampTier(tier)];
    }

    /** Original aura switch: nextInt(chance) must be 0; tier 0 and unknown emit nothing. */
    public static int auraChanceDenominator(int tier) {
        switch (tier) {
            case 1:
                return 3;
            case 2:
                return 4;
            case 3:
                return 5;
            case 4:
                return 4;
            case 5:
                return 2;
            default:
                return 0;
        }
    }

    public static boolean auraEmits(int tier, int roll) {
        int denominator = auraChanceDenominator(tier);
        return denominator > 0 && roll % denominator == 0;
    }

    /** Original ExoFx.aura dust size per tier; tier 5 uses Portal and has no dust size. */
    public static float auraDustSize(int tier) {
        switch (tier) {
            case 1:
                return 0.5F;
            case 2:
                return 0.6F;
            case 3:
                return 0.5F;
            case 4:
                return 0.5F;
            default:
                return 0.0F;
        }
    }

    public static boolean auraIsDust(int tier) {
        return tier >= 1 && tier <= 4;
    }

    /** Original thrusters: tiers 3 and 4 use soul fire flame. */
    public static boolean thrusterSoulFlame(int tier) {
        return tier == 3 || tier == 4;
    }

    /**
     * Original ExoFx.thrusters trigger: not in water and either fall flying (1.7.10: flying
     * with Exo Star Wings in elytra mode) or moving fast while sprinting or flying.
     */
    public static boolean thrustersActive(boolean inWater, double horizontalSpeedSq, boolean sprinting, boolean flying,
        boolean wingsGlide) {
        if (inWater) {
            return false;
        }
        return wingsGlide || horizontalSpeedSq > 0.004D && (sprinting || flying);
    }

    public static void auraTier1(double[] base, double rx, double ry, double rz, double[] out) {
        out[0] = base[0] + (rx - 0.5D) * 0.6D;
        out[1] = base[1] + 0.3D + ry * 1.3D;
        out[2] = base[2] + (rz - 0.5D) * 0.6D;
    }

    public static void auraTier2(double[] base, double[] forward, double[] side, double sideSign, double sideRandom,
        double heightRandom, double[] out) {
        double s = sideSign * (0.35D + sideRandom * 0.5D);
        out[0] = base[0] + forward[0] * 0.45D + side[0] * s;
        out[1] = base[1] + 1.15D + heightRandom * 0.5D;
        out[2] = base[2] + forward[2] * 0.45D + side[2] * s;
    }

    public static void auraTier3(double[] base, double[] forward, double[] side, double sideSign, boolean sideBranch,
        double sideRandom, double heightRandom, double[] out) {
        if (sideBranch) {
            out[0] = base[0] + side[0] * (sideSign * 0.48D);
            out[1] = base[1] + 0.75D + heightRandom * 0.2D;
            out[2] = base[2] + side[2] * (sideSign * 0.48D);
        } else {
            double s = (sideRandom - 0.5D) * 0.8D;
            out[0] = base[0] + forward[0] * 0.4D + side[0] * s;
            out[1] = base[1] + 1.65D + heightRandom * 0.5D;
            out[2] = base[2] + forward[2] * 0.4D + side[2] * s;
        }
    }

    public static void auraTier4(double[] base, double[] side, double sideSign, boolean topBranch, double xRandom,
        double heightRandom, double zRandom, double[] out) {
        if (topBranch) {
            out[0] = base[0] + side[0] * (sideSign * 0.25D);
            out[1] = base[1] + 2.15D + heightRandom * 0.2D;
            out[2] = base[2] + side[2] * (sideSign * 0.25D);
        } else {
            out[0] = base[0] + side[0] * (sideSign * 0.12D) + (xRandom - 0.5D) * 0.5D;
            out[1] = base[1] + 0.15D;
            out[2] = base[2] + side[2] * (sideSign * 0.12D) + (zRandom - 0.5D) * 0.5D;
        }
    }

    public static void auraTier5(double[] base, double[] forward, double[] out) {
        out[0] = base[0] + forward[0] * 0.54D;
        out[1] = base[1] + 1.26D;
        out[2] = base[2] + forward[2] * 0.54D;
    }

    public static void portalVelocity(double rx, double ry, double rz, double[] out) {
        out[0] = (rx - 0.5D) * 1.4D;
        out[1] = (ry - 0.5D) * 1.0D;
        out[2] = (rz - 0.5D) * 1.4D;
    }

    public static void thrusterPoint(double[] base, double[] forward, double[] side, double sideSign, double[] out) {
        out[0] = base[0] + forward[0] * 0.3D + side[0] * (sideSign * 0.125D);
        out[1] = base[1] + 0.86D;
        out[2] = base[2] + forward[2] * 0.3D + side[2] * (sideSign * 0.125D);
    }

    public static void thrusterVelocity(double[] forward, double random, double[] out) {
        double forwardSpeed = 0.04D + random * 0.03D;
        out[0] = forward[0] * forwardSpeed;
        out[1] = -0.05D - random * 0.03D;
        out[2] = forward[2] * forwardSpeed;
    }
}
