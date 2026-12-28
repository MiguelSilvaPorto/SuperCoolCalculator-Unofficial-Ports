/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Settings copy/paste hook of the Settings Card, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), SettingsCardItem.java and NetworkBlockEntity copySettings/pasteSettings.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;

/** Implemented by part tile entities that copy configuration without duplicating stock. */
public interface SettingsCardHost extends BlockSettingsHost {

    /** Configuration only: no stored items, cooldowns or ownership. */
    NBTTagCompound copySettings();

    /** Applies configuration while keeping this block's current stored items. */
    boolean pasteSettings(NBTTagCompound settings);

    @Override
    default NBTTagCompound captureSettings() {
        NBTTagCompound settings = copySettings();
        return settings == null || settings.hasNoTags() ? null : settings;
    }

    @Override
    default void applySettings(NBTTagCompound settings) {
        if (settings != null) {
            pasteSettings(settings);
        }
    }
}
