/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound gate and job sound rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/SccSoundGate.java and client/screen/JobSounds.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound;

/** Pure settings-dependent sound rules shared by the client gate and the tests. */
public final class SoundRules {

    private SoundRules() {}

    public static boolean isStar(String path) {
        return path != null
            && (path.startsWith("forge_") || path.startsWith("harvester_") || "lens_insert".equals(path));
    }

    /** Original SccSoundGate rules for an SCC event path (the mod namespace). */
    public static boolean shouldSilence(boolean sounds, boolean muted, boolean starSounds, boolean networkHum,
        String path) {
        if (path == null) {
            return false;
        }
        if (!sounds || muted) {
            return true;
        }
        if (!starSounds && isStar(path)) {
            return true;
        }
        return "network_hum".equals(path) && !networkHum;
    }

    /** Original JobSounds: cancelled jobs stay silent, every other end chimes. */
    public static boolean jobShouldSound(boolean success, String reason) {
        return success || !"cancelled".equals(reason);
    }

    public static float jobVolume(float configured) {
        return Math.max(0.0F, Math.min(1.0F, configured));
    }

    public static boolean jobGateAllows(boolean sounds, boolean jobSound, boolean muted, float configuredVolume,
        long lastMillis, long nowMillis) {
        if (!sounds || !jobSound || muted) {
            return false;
        }
        if (jobVolume(configuredVolume) <= 0.0F) {
            return false;
        }
        return lastMillis < 0L || nowMillis - lastMillis >= SoundCues.JOB_GAP_MS;
    }
}
