/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Settings carried by block items so dismantling and replacing blocks keeps their configuration.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.settings;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Implemented by block tile entities whose settings travel in the block item. */
public interface BlockSettingsHost {

    /** Settings only (never contents); null or an empty tag means everything is at its defaults. */
    NBTTagCompound captureSettings();

    /** Applies settings from an item; missing fields return to their defaults. */
    void applySettings(NBTTagCompound settings);

    /** Reads the settings carried by a block item; the default format is BlockEntityTag.settings. */
    default NBTTagCompound settingsFromItem(ItemStack stack) {
        return BlockSettings.settingsOfItem(stack);
    }

    /** Writes the current settings into a block item; the default format is BlockEntityTag.settings. */
    default void writeSettingsToItem(ItemStack stack) {
        BlockSettings.putSettings(stack, captureSettings());
    }
}
