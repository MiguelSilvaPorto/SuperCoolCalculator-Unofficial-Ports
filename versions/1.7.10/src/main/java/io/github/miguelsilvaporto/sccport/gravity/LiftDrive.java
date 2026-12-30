/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Speed of a Gravity Lift ride,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/cosmos/LiftClient.java (drive).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

/** The movement of the rider for one tick; no Minecraft class, so a whole ride can be tested. */
public final class LiftDrive {

    public static final double MAX_SPEED = 1.3D;
    public static final int MAX_TICKS = 400;
    public static final double LEAVE = 6.25D;

    private LiftDrive() {}

    /** Blocks still to go. */
    public static double left(LiftRide ride, double feet) {
        return ride.up ? ride.targetY - feet : feet - ride.targetY;
    }

    public static boolean ended(LiftRide ride, int ticks, double px, double feet, double pz, boolean onGround,
        long now) {
        double left = left(ride, feet);
        return ride.up && left <= 0.0D || !ride.up && onGround && left < 0.6D && ticks > 2
            || now > ride.until
            || ticks > MAX_TICKS
            || ride.offCentre(px, pz) > LEAVE;
    }

    /** Vertical speed, up positive: soft start, at most 1.3 blocks per tick, soft stop. */
    public static double speed(LiftRide ride, int ticks, double feet) {
        double speed = Math.min(MAX_SPEED, 0.2D + ticks * 0.12D);
        speed = Math.min(speed, 0.12D + Math.max(0.0D, left(ride, feet)) * 0.45D);
        return ride.up ? speed : -speed;
    }
}
