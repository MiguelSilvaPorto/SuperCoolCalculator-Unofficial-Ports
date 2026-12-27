package io.github.miguelsilvaporto.sccport.sky;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Lens balance table from data/scc/scc_balance/lens/*.json (1.7.3):
 * objects reached, speed, FE/t, photons/t.
 */
public final class LensStats {

    private static final int[] OBJECTS = { 1, 2, 3, 4, 5, 5 };
    private static final double[] SPEED = { 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 3.5D };
    private static final int[] ENERGY = { 40, 160, 500, 1500, 4000, 12000 };
    private static final int[] PHOTONS = { 50, 120, 300, 600, 1000, 1600 };

    private LensStats() {}

    private static int index(SccTier tier) {
        int ordinal = tier == null ? 0 : tier.ordinal();
        return Math.max(0, Math.min(OBJECTS.length - 1, ordinal));
    }

    public static int objects(SccTier tier) {
        return OBJECTS[index(tier)];
    }

    public static double speed(SccTier tier) {
        return SPEED[index(tier)];
    }

    public static int energyPerTick(SccTier tier) {
        return ENERGY[index(tier)];
    }

    public static int photonPerTick(SccTier tier) {
        return PHOTONS[index(tier)];
    }

    public static boolean reaches(SccTier tier, SkyObject object) {
        return object.ordinal() < objects(tier);
    }

    public static String speedText(double speed) {
        if (speed == Math.rint(speed)) {
            return Long.toString((long) speed);
        }
        String text = String.format(java.util.Locale.ROOT, "%.2f", speed);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }
}
