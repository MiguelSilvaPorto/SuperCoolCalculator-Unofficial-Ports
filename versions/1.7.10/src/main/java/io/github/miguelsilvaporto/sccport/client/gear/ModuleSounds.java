/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Module UI sounds adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/ModuleSounds.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.FxSounds;

/** The four short chimes of the module window, with the original pitch/volume pairs. */
@SideOnly(Side.CLIENT)
public final class ModuleSounds {

    private ModuleSounds() {}

    public static void install() {
        FxSounds.playUi(SoundCues.MODULE_SOUNDS_INSTALL_RESONATE);
        FxSounds.playUi(SoundCues.MODULE_SOUNDS_INSTALL_BEACON);
    }

    public static void remove() {
        FxSounds.playUi(SoundCues.MODULE_SOUNDS_REMOVE_BEACON);
    }

    public static void toggle(boolean on) {
        if (on) {
            FxSounds.playUi(SoundCues.MODULE_SOUNDS_TOGGLE_ON_BEACON);
            FxSounds.playUi(SoundCues.MODULE_SOUNDS_TOGGLE_ON_CHIME);
        } else {
            FxSounds.playUi(SoundCues.MODULE_SOUNDS_TOGGLE_OFF_BEACON);
            FxSounds.playUi(SoundCues.MODULE_SOUNDS_TOGGLE_OFF_CHIME);
        }
    }

    public static void refused() {
        FxSounds.playUi(SoundCues.MODULE_SOUNDS_REFUSED_BASS);
    }
}
