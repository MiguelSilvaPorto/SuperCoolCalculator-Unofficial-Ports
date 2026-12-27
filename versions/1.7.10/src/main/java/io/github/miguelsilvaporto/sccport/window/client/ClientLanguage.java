/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads the language chosen in the game so numbers follow it like every other text.
 */
package io.github.miguelsilvaporto.sccport.window.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.Language;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/** Client-side bridge to the game's current language code (for example {@code pt_BR}). */
@SideOnly(Side.CLIENT)
public final class ClientLanguage {

    private ClientLanguage() {}

    public static String code() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.getLanguageManager() != null) {
                Language language = mc.getLanguageManager()
                    .getCurrentLanguage();
                if (language != null && language.getLanguageCode() != null
                    && !language.getLanguageCode()
                        .isEmpty()) {
                    return language.getLanguageCode();
                }
            }
        } catch (Throwable ignored) {
            // Fall back to the default code when the client language is unavailable.
        }
        return "en_US";
    }

    public static String grouped(long value) {
        return WindowNumbers.grouped(value, code());
    }
}
