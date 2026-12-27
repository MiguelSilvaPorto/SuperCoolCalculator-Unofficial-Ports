/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Timelines and positions adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/star/SkyHarvesterRenderer.java, client/star/GreatHarvesterRenderer.java,
 * star/GreatHarvester.java and star/SkyHarvesterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.assembly;

/**
 * Pure timelines, curves and part positions of the small, big and huge Sky Harvester. No GL
 * and no Minecraft classes: the renderer only applies the returned numbers and the tests
 * check them against the original formulas.
 */
public final class HarvesterAssembly {

    public static final double SMALL_LENS_Y = 3.15D;
    public static final double TOWER_FOLD_TICKS = 30.0D;
    public static final double GREAT_DONE_TICKS = 70.0D;
    public static final int BIG = 3;
    public static final int HUGE = 5;

    private static final double[] BIG_RING_INNER = { 0.36D };
    private static final double[] BIG_RING_LENGTH = { 1.5D };
    private static final double[] BIG_RING_TILT = { 34.0D };
    private static final double[] BIG_RING_RISE = { 0.3D };
    private static final double[] BIG_RING_SPIN = { 1.0D };
    private static final double[] HUGE_RING_INNER = { 0.62D, 2.3D };
    private static final double[] HUGE_RING_LENGTH = { 1.95D, 1.7D };
    private static final double[] HUGE_RING_TILT = { 26.0D, 50.0D };
    private static final double[] HUGE_RING_RISE = { 0.75D, 1.6D };
    private static final double[] HUGE_RING_SPIN = { 1.0D, -0.7D };
    private static final int[] BIG_RING_COUNT = { 8 };
    private static final int[] HUGE_RING_COUNT = { 8, 12 };

    private HarvesterAssembly() {}

    // ------------------------------------------------------------------ small harvester

    public static double smallLensY(double time) {
        return SMALL_LENS_Y + Math.sin(time * 0.06D) * 0.03D;
    }

    /** Lens rotation when animations run. */
    public static double smallLensRotationY(double time, boolean anim) {
        return anim ? time * 1.5D : 30.0D;
    }

    public static double smallLensRotationX(double time, boolean anim) {
        return anim ? time * 0.7D : 20.0D;
    }

    public static double smallTowerSpin(double time, boolean anim) {
        return anim ? time * 0.35D % 360.0D : 0.0D;
    }

    public static double smallArmFoldTicks(double sinceFormed, boolean anim) {
        return anim ? AssemblyMath.clamp01(sinceFormed / TOWER_FOLD_TICKS) : 1.0D;
    }

    public static double smallArmBasePitchDegrees(double sinceFormed, boolean anim) {
        double t = smallArmFoldTicks(sinceFormed, anim);
        return -85.0D + 61.0D * AssemblyMath.easeBack(t);
    }

    /**
     * Arm pitch (degrees around X) used as {@code rotateX(radians(-pitch))}. While the
     * harvester is working the arm sways by 4 degrees around the base curve.
     */
    public static double smallArmPitchDegrees(double sinceFormed, double time, int arm, boolean working,
        boolean anim) {
        double pitch = smallArmBasePitchDegrees(sinceFormed, anim);
        if (working && anim) {
            pitch += 4.0D * Math.sin(time * 0.2D + arm * 1.6D);
        }
        return pitch;
    }

    public static double smallArmX(double spinDegrees, int arm) {
        double angle = Math.toRadians(spinDegrees + 45.0D + 90.0D * arm);
        return 0.5D + 0.4D * Math.sin(angle);
    }

    public static double smallArmZ(double spinDegrees, int arm) {
        double angle = Math.toRadians(spinDegrees + 45.0D + 90.0D * arm);
        return 0.5D + 0.4D * Math.cos(angle);
    }

    /** Yaw in radians; original passes it straight to rotateY. */
    public static double smallArmYaw(double armX, double armZ) {
        return Math.atan2(-(0.5D - armX), -(0.5D - armZ));
    }

    /** Shockwave disc t in [0,1], or NaN while that disc is not active. */
    public static double smallShockwaveT(double sinceFormed, int index) {
        if (sinceFormed < 0.0D || sinceFormed >= 18.0D) {
            return Double.NaN;
        }
        double t = (sinceFormed - index * 5.0D) / 13.0D;
        if (t < 0.0D || t > 1.0D) {
            return Double.NaN;
        }
        return t;
    }

    public static double smallShockwaveRadius(double t) {
        double left = 1.0D - t;
        return 0.3D + 1.6D * (1.0D - left * left * left);
    }

    public static double smallShockwaveAlpha(double t) {
        return 0.9D * (1.0D - t);
    }

    public static double smallSparkleFrac(double time, int index) {
        return AssemblyMath.frac(time * 0.025D + index / 3.0D);
    }

    public static double smallSparkleY(double frac) {
        return 0.95D + frac * 2.15D;
    }

    public static double smallSparkleAlpha(double frac) {
        return Math.sin(frac * Math.PI) * 0.85D;
    }

    public static double smallGimbalScale(int index) {
        return index == 0 ? 0.62D : (index == 1 ? 0.52D : 0.42D);
    }

    public static double smallGimbalTilt(int index) {
        return index == 0 ? 90.0D : (index == 1 ? 62.0D : 24.0D);
    }

    public static double smallGimbalSpinSign(int index) {
        return index == 0 ? 1.0D : (index == 1 ? -1.35D : 1.8D);
    }

    public static double smallGimbalAngle(double time, int index, boolean working, boolean anim) {
        double speed = working ? 3.2D : 0.6D;
        return (anim ? time * speed * smallGimbalSpinSign(index) : 0.0D) + index * 40.0D;
    }

    /** Beam width factor of the lens tier and harvester size. */
    public static float beamFactor(int size) {
        return size >= 5 ? 2.2F : (size >= 3 ? 1.5F : 1.0F);
    }

    // ------------------------------------------------------------------ great harvester sizes

    public static int normalizedSize(int size) {
        return size >= HUGE ? HUGE : (size >= BIG ? BIG : 1);
    }

    public static int reach(int size) {
        return size / 2;
    }

    public static int masts(int size) {
        return size <= 1 ? 2 : size;
    }

    public static double lensHeight(int size) {
        switch (normalizedSize(size)) {
            case BIG:
                return 6.1D;
            case HUGE:
                return 10.2D;
            default:
                return SMALL_LENS_Y;
        }
    }

    public static double matterFactor(int size) {
        return matterFactor(size, 400, 1200);
    }

    public static double matterFactor(int size, int bigPercent, int hugePercent) {
        switch (normalizedSize(size)) {
            case BIG:
                return bigPercent / 100.0D;
            case HUGE:
                return hugePercent / 100.0D;
            default:
                return 1.0D;
        }
    }

    public static double photonFactor(int size) {
        return photonFactor(size, 800, 2500);
    }

    public static double photonFactor(int size, int bigPercent, int hugePercent) {
        switch (normalizedSize(size)) {
            case BIG:
                return bigPercent / 100.0D;
            case HUGE:
                return hugePercent / 100.0D;
            default:
                return 1.0D;
        }
    }

    /** Original {@code Math.max(1, matterFactor * 0.75)}. */
    public static double energyFactor(int size) {
        return size <= 1 ? 1.0D : Math.max(1.0D, matterFactor(size) * 0.75D);
    }

    /** Height of the dish base: {@code masts + 1 + (huge ? 0.75 : 0.45)}. */
    public static double dishBase(int size) {
        return masts(size) + 1.0D + (normalizedSize(size) == HUGE ? 0.75D : 0.45D);
    }

    public static double dishDrop(int size) {
        return normalizedSize(size) == HUGE ? 0.75D : 0.3D;
    }

    public static double dishStart(int size) {
        return 8.0D + (masts(size) + 1) * 5.0D;
    }

    public static double since(double gameTime, long formedAt, boolean anim) {
        return anim ? gameTime - formedAt : 1000.0D;
    }

    // ------------------------------------------------------------------ great build progress

    public static double mastProgress(int size, double since, int mastIndex) {
        return AssemblyMath.ease((since - 4.0D - mastIndex * 5.0D) / 8.0D);
    }

    public static double crownProgress(int size, double since) {
        return AssemblyMath.ease((since - 4.0D - (masts(size) + 1) * 5.0D) / 8.0D);
    }

    public static double strutsProgress(double since) {
        return AssemblyMath.ease((since - 12.0D) / 22.0D);
    }

    public static double spiresProgress(double since) {
        return AssemblyMath.ease((since - 2.0D) / 20.0D);
    }

    public static double petalProgress(int size, double since, int ring, int petal) {
        return AssemblyMath.clamp01((since - dishStart(size) - petal * 1.6D - ring * 8.0D) / 22.0D);
    }

    public static boolean petalVisible(int size, double since, int ring, int petal) {
        double p = petalProgress(size, since, ring, petal);
        return p > 0.0D || since >= dishStart(size);
    }

    public static double lensProgress(int size, double since) {
        return AssemblyMath.ease((since - dishStart(size) - 22.0D) / 10.0D);
    }

    public static boolean done(double since) {
        return since > GREAT_DONE_TICKS;
    }

    public static double mastY(int mastIndex, double progress) {
        return mastIndex - (1.0D - progress);
    }

    public static double mastRotationY(int mastIndex, double progress, double spin) {
        return (mastIndex % 2 == 0 ? -spin : spin) + (1.0D - progress) * 90.0D;
    }

    public static float mastScaleX(int size) {
        return normalizedSize(size) == HUGE ? 1.35F : 1.15F;
    }

    public static float mastScaleY(double progress) {
        return (float) Math.max(0.05D, progress);
    }

    public static double crownY(int size, double progress) {
        return masts(size) + 1.0D - (1.0D - progress) * 0.8D;
    }

    public static float crownScale(int size, double progress) {
        return (normalizedSize(size) == HUGE ? 2.1F : 1.35F) * (float) (0.4D + 0.6D * progress);
    }

    public static double crownRotationY(double spin) {
        return spin * 0.5D;
    }

    // ------------------------------------------------------------------ dish rings

    public static int ringCount(int size) {
        return normalizedSize(size) == HUGE ? 2 : 1;
    }

    public static int ringPetals(int size, int ring) {
        if (normalizedSize(size) == HUGE) {
            return ring >= 1 ? HUGE_RING_COUNT[1] : HUGE_RING_COUNT[0];
        }
        return BIG_RING_COUNT[0];
    }

    public static double ringInner(int size, int ring) {
        if (normalizedSize(size) == HUGE) {
            return ring >= 1 ? HUGE_RING_INNER[1] : HUGE_RING_INNER[0];
        }
        return BIG_RING_INNER[0];
    }

    public static double ringLength(int size, int ring) {
        if (normalizedSize(size) == HUGE) {
            return ring >= 1 ? HUGE_RING_LENGTH[1] : HUGE_RING_LENGTH[0];
        }
        return BIG_RING_LENGTH[0];
    }

    public static double ringTilt(int size, int ring) {
        if (normalizedSize(size) == HUGE) {
            return ring >= 1 ? HUGE_RING_TILT[1] : HUGE_RING_TILT[0];
        }
        return BIG_RING_TILT[0];
    }

    public static double ringRise(int size, int ring) {
        if (normalizedSize(size) == HUGE) {
            return ring >= 1 ? HUGE_RING_RISE[1] : HUGE_RING_RISE[0];
        }
        return BIG_RING_RISE[0];
    }

    public static double ringSpin(int size, int ring) {
        if (normalizedSize(size) == HUGE) {
            return ring >= 1 ? HUGE_RING_SPIN[1] : HUGE_RING_SPIN[0];
        }
        return BIG_RING_SPIN[0];
    }

    public static double dishSpinAngle(double time, boolean working, boolean anim) {
        return anim ? time * (working ? 0.6D : 0.15D) % 360.0D : 0.0D;
    }

    public static double petalTiltDegrees(int size, double since, int ring, int petal, double time, boolean working,
        boolean anim) {
        double p = anim ? petalProgress(size, since, ring, petal) : 1.0D;
        double tilt = -78.0D + (ringTilt(size, ring) + 78.0D) * AssemblyMath.easeBack(p);
        if (working && anim) {
            tilt += 2.5D * Math.sin(time * 0.08D + petal * 0.9D + ring);
        }
        return tilt;
    }

    public static double petalYawDegrees(int size, int ring, int petal, double time, boolean working, boolean anim) {
        double spin = dishSpinAngle(time, working, anim);
        return spin * ringSpin(size, ring) + 360.0D / ringPetals(size, ring) * (petal + ring * 0.5D);
    }

    /** White mix amount squared, as in the original working petal shimmer. */
    public static float petalColourMix(int size, int ring, int petal, double time, boolean working, boolean anim) {
        if (!working || !anim) {
            return 0.0F;
        }
        double yaw = petalYawDegrees(size, ring, petal, time, true, true);
        double cos = Math.cos(Math.toRadians(yaw) - time * 0.09D * (ring == 0 ? 1.0D : -1.0D));
        float value = (float) Math.max(0.0D, cos) * 0.55F;
        return value * value;
    }

    public static double petalY(int size, int ring) {
        return dishBase(size) + ringRise(size, ring) - dishDrop(size);
    }

    /**
     * Petal tip in dish-local space (after the dish turn). The original tip helper uses the
     * static ring tilt, not the animated tilt.
     */
    public static void petalTip(int size, int ring, int petal, double time, boolean working, double[] out3) {
        double spin = dishSpinAngle(time, working, working); // working controls the 0.6 / 0.15 speed
        double yaw = spin * ringSpin(size, ring) + 360.0D / ringPetals(size, ring) * (petal + ring * 0.5D);
        double angle = Math.toRadians(yaw);
        double tilt = Math.toRadians(ringTilt(size, ring));
        double radial = ringInner(size, ring) + ringLength(size, ring) * Math.cos(tilt);
        double y = dishBase(size) + ringRise(size, ring) - dishDrop(size) + ringLength(size, ring) * Math.sin(tilt);
        out3[0] = 0.5D - radial * Math.sin(angle);
        out3[1] = y;
        out3[2] = 0.5D - radial * Math.cos(angle);
    }

    public static double sparkleFraction(double time, int petal, int ring) {
        return AssemblyMath.frac(time * 0.03D + petal * 0.37D + ring * 0.5D);
    }

    public static double sparkleRadius(int size, double frac) {
        return Math.sin(frac * Math.PI) * 0.9D * (normalizedSize(size) == HUGE ? 0.22D : 0.16D);
    }

    // ------------------------------------------------------------------ lens / gimbal / glows

    public static double lensScale(int size, double lensProgress) {
        return (normalizedSize(size) == HUGE ? 1.9D : 1.15D) * lensProgress;
    }

    public static double lensBob(double time, boolean working, boolean anim) {
        return working && anim ? Math.sin(time * 0.05D) * 0.06D : 0.0D;
    }

    public static double lensRotationY(double time, boolean anim) {
        return anim ? time * 1.2D : 30.0D;
    }

    public static double lensRotationX(double time, boolean anim) {
        return anim ? time * 0.55D : 20.0D;
    }

    public static int gimbalRingCount(int size) {
        return normalizedSize(size) == HUGE ? 4 : 3;
    }

    public static double gimbalScale(int size, int index) {
        if (normalizedSize(size) == HUGE) {
            return index == 0 ? 2.3D : (index == 1 ? 1.95D : (index == 2 ? 1.62D : 1.32D));
        }
        return index == 0 ? 1.3D : (index == 1 ? 1.08D : 0.88D);
    }

    public static double gimbalTilt(int size, int index) {
        if (normalizedSize(size) == HUGE) {
            return index == 0 ? 90.0D : (index == 1 ? 62.0D : (index == 2 ? 28.0D : 0.0D));
        }
        return index == 0 ? 90.0D : (index == 1 ? 60.0D : 24.0D);
    }

    public static double gimbalSpin(int size, int index) {
        if (normalizedSize(size) == HUGE) {
            return index == 0 ? 1.0D : (index == 1 ? -1.3D : (index == 2 ? 1.75D : -2.2D));
        }
        return index == 0 ? 1.0D : (index == 1 ? -1.35D : 1.8D);
    }

    public static double gimbalAngle(int size, double time, int index, boolean working, boolean anim) {
        double speed = working ? 2.6D : 0.5D;
        double angle = index * 40.0D;
        if (anim) {
            angle += time * speed * gimbalSpin(size, index);
        }
        return angle;
    }

    public static double lensGlowPulse(double time) {
        return 0.85D + 0.15D * Math.sin(time * 0.22D);
    }

    public static double dishGlowAlpha(double time) {
        return 0.55D * (0.75D + 0.25D * Math.sin(time * 0.12D));
    }

    public static double dishGlowRadius(int size) {
        return normalizedSize(size) == HUGE ? 3.6D : 1.8D;
    }

    public static double dishGlowY(int size) {
        return dishBase(size) + (normalizedSize(size) == HUGE ? 0.9D : 0.35D);
    }

    // ------------------------------------------------------------------ build light

    public static boolean buildLightActive(double since) {
        return since >= 0.0D && since <= 90.0D;
    }

    public static double buildShockT(double since, int index) {
        return (since - index * 6.0D) / 18.0D;
    }

    public static double buildShockRadius(int size, double t) {
        double left = 1.0D - t;
        return 0.5D + (reach(size) + 2.5D) * (1.0D - left * left * left);
    }

    public static double buildShockAlpha(double t) {
        return 0.9D * (1.0D - t);
    }

    public static double buildLightDropT(int size, double since) {
        return (since - 4.0D) / (dishStart(size) + 22.0D - 4.0D);
    }

    public static double buildLightDropY(int size, double t) {
        return 0.6D + t * (lensHeight(size) - 0.6D);
    }

    public static float buildLightDropRadius(int size) {
        return normalizedSize(size) == HUGE ? 0.9F : 0.6F;
    }

    public static double buildLensShockT(int size, double since) {
        return (since - dishStart(size) - 22.0D) / 18.0D;
    }

    public static double buildLensShockRadius(int size, double t) {
        return 0.5D + (reach(size) + 2.5D) * 1.4D * t;
    }

    public static double buildLensShockAlpha(double t) {
        return 0.85D * (1.0D - t);
    }

    // ------------------------------------------------------------------ aim and positions

    public static void pivot(int size, double[] out3) {
        out3[0] = 0.5D;
        out3[1] = masts(size) + 1.4D;
        out3[2] = 0.5D;
    }

    /**
     * Updates the original aim smoothing state {@code {x, y, z, lastTick}} once per game tick
     * and returns a unit vector in {@code out3}. The state starts unset (lastTick = Long.MIN_VALUE),
     * like the original WeakHashMap entry which starts at the current target.
     */
    public static void updateAim(double[] state, double targetX, double targetY, double targetZ, long gameTime,
        double[] out3) {
        double length = Math.sqrt(targetX * targetX + targetY * targetY + targetZ * targetZ);
        if (length <= 1.0E-6D) {
            targetX = 0.0D;
            targetY = 1.0D;
            targetZ = 0.0D;
        } else {
            targetX /= length;
            targetY /= length;
            targetZ /= length;
        }
        if (state[3] != (double) gameTime) {
            if (state[3] < 0.0D) {
                state[0] = targetX;
                state[1] = targetY;
                state[2] = targetZ;
            } else {
                state[0] += (targetX - state[0]) * 0.05D;
                state[1] += (targetY - state[1]) * 0.05D;
                state[2] += (targetZ - state[2]) * 0.05D;
            }
            state[3] = (double) gameTime;
        }
        double x = state[0];
        double y = state[1];
        double z = state[2];
        double current = Math.sqrt(x * x + y * y + z * z);
        if (current < 1.0E-6D) {
            out3[0] = 0.0D;
            out3[1] = 1.0D;
            out3[2] = 0.0D;
        } else {
            out3[0] = x / current;
            out3[1] = y / current;
            out3[2] = z / current;
        }
    }

    /**
     * Fills {@code out4} with the dish turn axis (first three values) and angle (radians);
     * returns false for identity.
     */
    public static boolean dishAxisAngle(double aimX, double aimY, double aimZ, double[] out4) {
        double clamped = Math.max(-1.0D, Math.min(1.0D, aimY));
        double angle = Math.min(Math.toRadians(30.0D), Math.acos(clamped) * 0.55D);
        double ax = aimZ;
        double az = -aimX;
        double lengthSquared = ax * ax + az * az;
        if (lengthSquared < 1.0E-6D || angle < 1.0E-4D) {
            out4[0] = 0.0D;
            out4[1] = 1.0D;
            out4[2] = 0.0D;
            out4[3] = 0.0D;
            return false;
        }
        double inv = 1.0D / Math.sqrt(lengthSquared);
        out4[0] = ax * inv;
        out4[1] = 0.0D;
        out4[2] = az * inv;
        out4[3] = angle;
        return true;
    }

    /** Lens position in local block coordinates after the dish turn. */
    public static void lensPosition(int size, double lensY, double aimX, double aimY, double aimZ, double[] out3) {
        double pivotY = masts(size) + 1.4D;
        double dy = lensY - pivotY;
        double vx = 0.0D;
        double vy = dy;
        double vz = 0.0D;
        double clamped = Math.max(-1.0D, Math.min(1.0D, aimY));
        double angle = Math.min(Math.toRadians(30.0D), Math.acos(clamped) * 0.55D);
        double ax = aimZ;
        double az = -aimX;
        double lengthSquared = ax * ax + az * az;
        if (lengthSquared >= 1.0E-6D && angle >= 1.0E-4D) {
            double inv = 1.0D / Math.sqrt(lengthSquared);
            ax *= inv;
            az *= inv;
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            // k = (ax, 0, az), v = (0, dy, 0): k x v = (-az*dy, 0, ax*dy)
            vx = -az * dy * s;
            vy = dy * c;
            vz = ax * dy * s;
        }
        out3[0] = 0.5D + vx;
        out3[1] = pivotY + vy;
        out3[2] = 0.5D + vz;
    }

    /** Fan point: lens position plus the aim vector times 14 (big) or 24 (huge). */
    public static void fanPoint(int size, double lensY, double aimX, double aimY, double aimZ, double[] out3) {
        double pivotY = masts(size) + 1.4D;
        double dy = lensY - pivotY;
        double vx = 0.0D;
        double vy = dy;
        double vz = 0.0D;
        double clamped = Math.max(-1.0D, Math.min(1.0D, aimY));
        double angle = Math.min(Math.toRadians(30.0D), Math.acos(clamped) * 0.55D);
        double ax = aimZ;
        double az = -aimX;
        double lengthSquared = ax * ax + az * az;
        if (lengthSquared >= 1.0E-6D && angle >= 1.0E-4D) {
            double inv = 1.0D / Math.sqrt(lengthSquared);
            ax *= inv;
            az *= inv;
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            vx = -az * dy * s;
            vy = dy * c;
            vz = ax * dy * s;
        }
        double distance = normalizedSize(size) == HUGE ? 24.0D : 14.0D;
        double length = Math.sqrt(aimX * aimX + aimY * aimY + aimZ * aimZ);
        if (length < 1.0E-6D) {
            aimX = 0.0D;
            aimY = 1.0D;
            aimZ = 0.0D;
            length = 1.0D;
        }
        out3[0] = 0.5D + vx + aimX / length * distance;
        out3[1] = pivotY + vy + aimY / length * distance;
        out3[2] = 0.5D + vz + aimZ / length * distance;
    }

    // ------------------------------------------------------------------ orbit rings / satellites

    public static void orbitRingPoint(int size, int ring, double lensProgress, double time, boolean working,
        boolean anim, double theta, double[] out3) {
        double radius = (ring == 0 ? 4.2D : 3.8D) * lensProgress;
        double tilt = Math.toRadians(ring == 0 ? 14.0D : -11.0D);
        double spinTime = anim ? time : 0.0D;
        double rotation = Math.toRadians(
            spinTime * (working ? 0.5D : 0.12D) * (ring == 0 ? 1.0D : -1.4D) + ring * 40.0D);
        double height = dishBase(HUGE) + 1.5D + ring * 0.4D;
        double x0 = radius * Math.cos(theta);
        double z0 = radius * Math.sin(theta);
        double y1 = -z0 * Math.sin(tilt);
        double z1 = z0 * Math.cos(tilt);
        double x2 = x0 * Math.cos(rotation) - z1 * Math.sin(rotation);
        double z2 = x0 * Math.sin(rotation) + z1 * Math.cos(rotation);
        out3[0] = 0.5D + x2;
        out3[1] = height + y1;
        out3[2] = 0.5D + z2;
    }

    public static double orbitRingGlowAngle(int ring, double time, boolean anim, int point) {
        double spinTime = anim ? time : 0.0D;
        return Math.PI * 2.0D * point / 4.0D + spinTime * 0.05D * (ring == 0 ? 1.0D : -1.3D);
    }

    public static void satellitePosition(int size, double lensY, double time, int index, boolean anim, double[] out3) {
        double spin = anim ? time * 0.9D % 360.0D : 0.0D;
        double angle = Math.toRadians(spin + 120.0D * index);
        double x = -2.75D * Math.sin(angle);
        double z = -2.75D * Math.cos(angle);
        double tilt = Math.toRadians(18.0D);
        out3[0] = 0.5D + x * Math.cos(tilt);
        out3[1] = lensY + x * Math.sin(tilt);
        out3[2] = 0.5D + z;
    }

    // ------------------------------------------------------------------ colours

    /** Original towerColour: lens null dark; idle mixes 45 % with dark; working scales. */
    public static int towerColour(Integer lensRgb, boolean working, double time) {
        if (lensRgb == null) {
            return 0x2A3A38;
        }
        int base = lensRgb.intValue() & 0xFFFFFF;
        if (!working) {
            return AssemblyMath.mix(base, 0x202A30, 0.45F);
        }
        return AssemblyMath.towerColourScale(base, time);
    }

    public static int greatColour(Integer lensRgb, boolean working, boolean photonMode, double time) {
        if (lensRgb == null) {
            return 0x2A3A38;
        }
        int base;
        if (photonMode) {
            base = 0xFFD24A;
        } else if ((lensRgb.intValue() & 0xFFFFFF) == 0xFFAE58) {
            base = 0xFFAE58;
        } else {
            base = lensRgb.intValue() & 0xFFFFFF;
        }
        if (!working) {
            return AssemblyMath.mix(base, 0x202A30, 0.45F);
        }
        float factor = 0.85F + 0.15F * (float) Math.sin(time * 0.3D);
        return AssemblyMath.mix(0, base, factor);
    }

    /** Working sparkle along the dish: returns the interpolated point in out3. */
    public static void sparklePoint(int size, int ring, int petal, double time, double lensY, double[] out3) {
        double frac = sparkleFraction(time, petal, ring);
        double spin = dishSpinAngle(time, true, true);
        double yaw = spin * ringSpin(size, ring) + 360.0D / ringPetals(size, ring) * (petal + ring * 0.5D);
        double angle = Math.toRadians(yaw);
        double tilt = Math.toRadians(ringTilt(size, ring));
        double radial = ringInner(size, ring) + ringLength(size, ring) * Math.cos(tilt);
        double tipX = 0.5D - radial * Math.sin(angle);
        double tipY = dishBase(size) + ringRise(size, ring) - dishDrop(size) + ringLength(size, ring) * Math.sin(tilt);
        double tipZ = 0.5D - radial * Math.cos(angle);
        double weight = frac * frac;
        out3[0] = tipX + (0.5D - tipX) * weight;
        out3[1] = tipY + (lensY - tipY) * weight;
        out3[2] = tipZ + (0.5D - tipZ) * weight;
    }

    // ------------------------------------------------------------------ beam helpers

    public static float beamWidth(double heightFactor, float factor) {
        return (float) (0.07D + 0.09D * heightFactor) * factor;
    }

    public static float beamAlpha(double heightFactor, float visibility) {
        return (float) Math.min(1.0D, 0.45D + 0.4D * heightFactor) * (0.55F + 0.45F * visibility);
    }

    public static float neutronBeamAlpha(double time) {
        return 0.6F + 0.4F * (float) Math.pow(Math.abs(Math.sin(time * Math.PI / 20.0D)), 6.0D);
    }
}
