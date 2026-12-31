/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Path of one Gravity Lift ride,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLift.java (Ride).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

/** One ride: which lift blocks of the shaft let the rider through and where he gets off. */
public final class LiftRide {

    public final int x;
    public final int z;
    public final int passMin;
    public final int passMax;
    public final double targetY;
    public final boolean up;
    public final long until;

    public LiftRide(int x, int z, int passMin, int passMax, double targetY, boolean up, long until) {
        this.x = x;
        this.z = z;
        this.passMin = passMin;
        this.passMax = passMax;
        this.targetY = targetY;
        this.up = up;
        this.until = until;
    }

    /** @param feet height of the feet, never posY: that is the height of the eyes in the player's own game */
    public boolean passes(int bx, int by, int bz, double feet) {
        if (bx != x || bz != z || by < passMin || by > passMax) {
            return false;
        }
        return !up || by + 1.0D < targetY - 0.001D || feet < targetY - 0.001D;
    }

    /** Squared distance from the middle of the shaft. */
    public double offCentre(double px, double pz) {
        return offCentre(x, z, px, pz);
    }

    static double offCentre(int x, int z, double px, double pz) {
        double dx = px - (x + 0.5D);
        double dz = pz - (z + 0.5D);
        return dx * dx + dz * dz;
    }
}
