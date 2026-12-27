/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Loop start/stop rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/NetworkHum.java and client/gear/GearLook.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound;

/** Pure start, continue and tuning rules of the network hum and drill whir loops. */
public final class LoopRules {

    public static final double HUM_START_RANGE_SQ = 256.0D;
    public static final double HUM_STOP_RANGE_SQ = 576.0D;
    public static final int HUM_MAX = 3;
    public static final int HUM_SCAN_EVERY = 20;

    public static final double DRILL_START_RANGE_SQ = 576.0D;
    public static final float SPIN_MAX = 0.025F;
    public static final float DRILL_START_VOLUME = 0.01F;
    public static final float DRILL_START_PITCH = 0.5F;

    private LoopRules() {}

    public static boolean networkHumSetting(boolean sounds, boolean networkHum, boolean muted) {
        return sounds && networkHum && !muted;
    }

    public static boolean humStartable(boolean settingsOn, boolean chunkLoaded, boolean blockActive,
        double distanceSqToPlayer, boolean alreadyRunning, int runningCount) {
        return settingsOn && chunkLoaded
            && blockActive
            && distanceSqToPlayer <= HUM_START_RANGE_SQ
            && !alreadyRunning
            && runningCount < HUM_MAX;
    }

    public static boolean humContinues(boolean settingsOn, boolean chunkLoaded, boolean blockActive,
        double distanceSqToPlayer) {
        return settingsOn && chunkLoaded && blockActive && distanceSqToPlayer <= HUM_STOP_RANGE_SQ;
    }

    public static boolean drillWhirSetting(boolean sounds, boolean muted) {
        return sounds && !muted;
    }

    public static boolean drillSpinning(boolean holdingDrill, boolean activeUse) {
        return holdingDrill && activeUse;
    }

    public static boolean drillLoopStartable(boolean settingsOn, boolean holdingDrill, float speed,
        boolean alreadyPlaying, double distanceSqToPlayer) {
        return settingsOn && holdingDrill
            && speed > 0.0F
            && !alreadyPlaying
            && distanceSqToPlayer <= DRILL_START_RANGE_SQ;
    }

    public static boolean drillLoopContinues(boolean settingsOn, boolean holdingDrill, float speed,
        boolean entityAlive) {
        return settingsOn && holdingDrill && speed > 0.0F && entityAlive;
    }

    public static float drillFraction(float speed) {
        return Math.max(0.0F, Math.min(1.0F, speed / SPIN_MAX));
    }

    public static float drillVolume(float speed) {
        return 0.08F + 0.5F * drillFraction(speed);
    }

    public static float drillPitch(float speed, float heat) {
        return 0.55F + 0.55F * drillFraction(speed) + 0.15F * Math.max(0.0F, Math.min(1.0F, heat));
    }
}
