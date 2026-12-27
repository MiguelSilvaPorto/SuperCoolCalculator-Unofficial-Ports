/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound gating adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/SccSoundGate.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.audio.ISound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.sound.SoundRules;
import io.github.miguelsilvaporto.sccport.sound.client.JobSounds;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

/**
 * Applies the original sound settings (all sounds, muted list, star sounds, network hum and job
 * sounds) to server-sent and client SCC sounds, as 1.7.3's SccSoundGate did.
 */
@SideOnly(Side.CLIENT)
public final class SccSoundGate {

    public static final SccSoundGate INSTANCE = new SccSoundGate();

    private SccSoundGate() {}

    @SubscribeEvent
    public void onPlaySound(PlaySoundEvent17 event) {
        if (event == null || event.sound == null) {
            return;
        }
        ResourceLocation location = event.sound.getPositionedSoundLocation();
        if (location == null || !SccPort.MODID.equals(location.getResourceDomain())) {
            return;
        }
        String path = location.getResourcePath();
        if ("job_done".equals(path) || "job_stuck".equals(path)) {
            float scaled = JobSounds.packetVolume(path, event.sound.getVolume(), System.currentTimeMillis());
            if (scaled <= 0.0F) {
                event.result = null;
            } else {
                event.result = new ScaledSound(event.sound, scaled);
            }
            return;
        }
        TerminalPreferences preferences;
        try {
            preferences = TerminalClientConfig.get();
        } catch (Throwable ignored) {
            return;
        }
        if (SoundRules.shouldSilence(
            preferences.isSounds(),
            preferences.isMuted(path),
            preferences.isStarSounds(),
            preferences.isNetworkHum(),
            path)) {
            event.result = null;
        }
    }

    public static boolean shouldSilence(ResourceLocation location, boolean soundsEnabled) {
        return !soundsEnabled && location != null && SccPort.MODID.equals(location.getResourceDomain());
    }

    public static boolean isStar(String path) {
        return SoundRules.isStar(path);
    }

    /** Same sound, with the job volume preference applied. */
    private static final class ScaledSound implements ISound {

        private final ISound delegate;
        private final float volume;

        ScaledSound(ISound delegate, float volume) {
            this.delegate = delegate;
            this.volume = volume;
        }

        @Override
        public ResourceLocation getPositionedSoundLocation() {
            return delegate.getPositionedSoundLocation();
        }

        @Override
        public boolean canRepeat() {
            return delegate.canRepeat();
        }

        @Override
        public int getRepeatDelay() {
            return delegate.getRepeatDelay();
        }

        @Override
        public float getVolume() {
            return volume;
        }

        @Override
        public float getPitch() {
            return delegate.getPitch();
        }

        @Override
        public float getXPosF() {
            return delegate.getXPosF();
        }

        @Override
        public float getYPosF() {
            return delegate.getYPosF();
        }

        @Override
        public float getZPosF() {
            return delegate.getZPosF();
        }

        @Override
        public ISound.AttenuationType getAttenuationType() {
            return delegate.getAttenuationType();
        }
    }
}
