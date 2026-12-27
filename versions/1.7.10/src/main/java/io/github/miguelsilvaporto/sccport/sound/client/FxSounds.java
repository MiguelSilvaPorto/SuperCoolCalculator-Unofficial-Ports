/*
 * Part of Super Cool Calculator (Unofficial Port).
 * UI sound playback adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/SccSoundGate.java (ui / SimpleSoundInstance.forUI).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sound.SoundCue;

/**
 * Non-positional UI playback for the calculated replacement sounds and vanilla 1.7.10 sounds
 * (these replace modern vanilla SoundEvents, so the SCC sound switch does not hide them).
 */
@SideOnly(Side.CLIENT)
public final class FxSounds {

    private FxSounds() {}

    public static void playUi(SoundCue cue) {
        if (cue != null) {
            playUi(cue.target, cue.volume, cue.pitch);
        }
    }

    public static void playUi(String event, float volume, float pitch) {
        if (event == null) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.getSoundHandler() == null) {
                return;
            }
            mc.getSoundHandler()
                .playSound(new UiSound(resolve(event), volume, pitch));
        } catch (Throwable ignored) {
            // Missing LWJGL in unit tests or a broken sound handler must never break a screen.
        }
    }

    public static ResourceLocation resolve(String event) {
        int colon = event.indexOf(':');
        if (colon > 0) {
            return new ResourceLocation(event.substring(0, colon), event.substring(colon + 1));
        }
        // Vanilla sound events of 1.7.10 live in the "minecraft" domain (e.g. note.bass).
        return new ResourceLocation("minecraft", event);
    }

    /** Plays at the given volume with no positional attenuation, as SimpleSoundInstance.forUI. */
    private static final class UiSound extends PositionedSoundRecord {

        private UiSound(ResourceLocation sound, float volume, float pitch) {
            super(sound, volume, pitch, 0.0F, 0.0F, 0.0F);
            this.field_147666_i = ISound.AttenuationType.NONE;
        }
    }
}
