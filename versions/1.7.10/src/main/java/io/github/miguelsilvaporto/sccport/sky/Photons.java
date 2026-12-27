/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Formulas adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/Photons.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

/**
 * Photon mode rates and sharing: the mean harvest factor of all objects a lens reaches,
 * multiplied by the lens photon rate and the server photon output percentage.
 */
public final class Photons {

    private Photons() {}

    public static double skyFactor(int objects, long dayTime) {
        double turn = SkyObject.turn(dayTime, 0.0F);
        double sum = 0.0D;
        int count = 0;
        for (SkyObject object : SkyObject.values()) {
            if (object.ordinal() < objects) {
                sum += object.heightFactor(turn) * object.bonus(dayTime) * Conjunctions.factor(object, dayTime);
                count++;
            }
        }
        return count == 0 ? 0.0D : sum / count;
    }

    public static double rate(int photonPerTick, int objects, long dayTime) {
        int output = SkyConfig.photonOutput();
        if (output <= 0) {
            return 0.0D;
        }
        return photonPerTick * skyFactor(objects, dayTime) * output / 100.0D;
    }

    public static boolean allowed() {
        return SkyConfig.photonOutput() > 0;
    }

    /**
     * Share multiplier of one harvester: 0.5 ^ (number of nearby active harvesters with a
     * strictly higher raw rate, or equal rate and a lower packed position), capped at 30.
     * Inputs are raw rates of the other active photon harvesters already filtered by range.
     */
    public static double share(double ownRate, long ownPos, double[] otherRates, long[] otherPositions) {
        if (ownRate <= 0.0D || otherRates == null) {
            return ownRate <= 0.0D ? 1.0D : 1.0D;
        }
        int ahead = 0;
        int count = Math.min(otherRates.length, otherPositions == null ? 0 : otherPositions.length);
        for (int i = 0; i < count; i++) {
            double other = otherRates[i];
            if (other <= 0.0D) {
                continue;
            }
            if (other > ownRate || (other == ownRate && otherPositions[i] < ownPos)) {
                ahead++;
            }
        }
        return Math.pow(0.5D, Math.min(ahead, 30));
    }
}
