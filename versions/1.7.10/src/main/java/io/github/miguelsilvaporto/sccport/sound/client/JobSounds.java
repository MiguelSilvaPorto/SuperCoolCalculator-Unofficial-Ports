/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job sound gating adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/screen/JobSounds.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sound.SoundRules;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** Client-side admission of server job sounds: jobSound, jobSoundVolume, mute list and 500 ms gap. */
@SideOnly(Side.CLIENT)
public final class JobSounds {

    private static long last = -1L;

    private JobSounds() {}

    /** Returns the effective volume of a job sound packet, or 0 when it must stay silent. */
    public static synchronized float packetVolume(String path, float packetVolume, long now) {
        boolean success = "job_done".equals(path);
        String key = success ? "job_done" : "job_stuck";
        io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences preferences;
        try {
            preferences = TerminalClientConfig.get();
        } catch (Throwable ignored) {
            return 0.0F;
        }
        if (!SoundRules.jobGateAllows(
            preferences.isSounds(),
            preferences.isJobSound(),
            preferences.isMuted(key),
            preferences.getJobSoundVolume(),
            last,
            now)) {
            return 0.0F;
        }
        last = now;
        return packetVolume * SoundRules.jobVolume(preferences.getJobSoundVolume());
    }

    public static synchronized void reset() {
        last = -1L;
    }
}
