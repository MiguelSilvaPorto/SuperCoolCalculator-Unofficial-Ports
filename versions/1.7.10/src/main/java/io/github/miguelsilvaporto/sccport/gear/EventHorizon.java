package io.github.miguelsilvaporto.sccport.gear;

/** Pure Event Horizon rules adapted from Super Cool Calculator 1.7.3, ExoEvents.horizon/hostileShot. */
public final class EventHorizon {

    private EventHorizon() {}

    /**
     * A projectile is hostile when its owner is not the player, is not the player's pet, and is
     * not on the player's team. An ownerless projectile counts as hostile, as in the original.
     */
    public static boolean hostile(boolean samePlayer, boolean petOfPlayer, boolean sameTeam, boolean hasOwner) {
        if (samePlayer) {
            return false;
        }
        if (petOfPlayer) {
            return false;
        }
        if (hasOwner && sameTeam) {
            return false;
        }
        return true;
    }

    /** True when the projectile is still moving and heading towards the player's centre. */
    public static boolean approaching(double px, double py, double pz, double vx, double vy, double vz, double cx,
        double cy, double cz) {
        double lengthSq = vx * vx + vy * vy + vz * vz;
        if (lengthSq < 0.01D) {
            return false;
        }
        return vx * (cx - px) + vy * (cy - py) + vz * (cz - pz) > 0.0D;
    }
}
