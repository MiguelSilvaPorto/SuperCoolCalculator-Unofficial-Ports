package io.github.miguelsilvaporto.sccport.gear;

/**
 * Water Walk movement rule, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * ModuleEvents.waterWalk. 1.7.10 has no gravity attribute, so standing is enforced by keeping
 * the player on the water surface, zeroing downward motion and marking the player on ground.
 */
public final class WaterWalk {

    public static final double BOB_UP = 0.12D;
    public static final double SNAP_DISTANCE = 0.3D;

    public static final class Step {

        public final boolean standing;
        public final double motionY;
        public final boolean snap;
        public final double snapY;
        public final boolean onGround;
        public final boolean clearFall;

        Step(boolean standing, double motionY, boolean snap, double snapY, boolean onGround, boolean clearFall) {
            this.standing = standing;
            this.motionY = motionY;
            this.snap = snap;
            this.snapY = snapY;
            this.onGround = onGround;
            this.clearFall = clearFall;
        }
    }

    private WaterWalk() {}

    public static Step step(boolean moduleActive, boolean sneaking, boolean flying, boolean riding,
        boolean eyeInWater, boolean belowWater, boolean aboveWater, double motionY, double posY,
        double surfaceTop) {
        boolean standing = false;
        boolean snap = false;
        boolean clearFall = false;
        double newMotionY = motionY;
        boolean enabled = moduleActive && !sneaking && !flying && !riding && !eyeInWater;
        if (enabled) {
            if (belowWater && !aboveWater) {
                standing = true;
                if (newMotionY < 0.0D) {
                    newMotionY = 0.0D;
                }
                if (posY < surfaceTop && surfaceTop - posY < SNAP_DISTANCE) {
                    snap = true;
                }
                clearFall = true;
            } else if (aboveWater && newMotionY < BOB_UP) {
                newMotionY = BOB_UP;
                clearFall = true;
            }
        }
        return new Step(standing, newMotionY, snap, surfaceTop, standing, clearFall);
    }

    /** Server energy payment cadence: 40 FE once per second while standing on the surface. */
    public static boolean payTick(boolean standing, boolean client, int ticksExisted) {
        return standing && !client && ticksExisted % 20 == 0;
    }
}
