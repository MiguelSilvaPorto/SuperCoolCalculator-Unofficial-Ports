/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Player-facing names of key bindings, so punctuation keys show their character instead of
 * LWJGL's symbolic name (for example "]" instead of "RBRACKET").
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.settings.GameSettings;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Player-facing names of keyboard keys used by the mod's key bindings. */
@SideOnly(Side.CLIENT)
public final class KeyNames {

    private KeyNames() {}

    /** Turns LWJGL's key name into the character or name the player sees on the key. */
    public static String displayName(String lwjglName) {
        if (lwjglName == null || lwjglName.isEmpty()) {
            return "";
        }
        switch (lwjglName) {
            case "RBRACKET":
                return "]";
            case "LBRACKET":
                return "[";
            case "BACKSLASH":
                return "\\";
            case "SLASH":
                return "/";
            case "SEMICOLON":
                return ";";
            case "APOSTROPHE":
                return "'";
            case "GRAVE":
                return "`";
            case "COMMA":
                return ",";
            case "PERIOD":
                return ".";
            case "MINUS":
                return "-";
            case "EQUALS":
                return "=";
            default:
                return lwjglName;
        }
    }

    /** Display name of a key code, falling back to {@code fallback} when no keyboard is available. */
    public static String keyName(int keyCode, String fallback) {
        if (keyCode < 0) {
            try {
                String mouse = GameSettings.getKeyDisplayString(keyCode);
                if (mouse != null && !mouse.isEmpty()) {
                    return mouse;
                }
            } catch (Throwable ignored) {
                // Fall through to the caller's default.
            }
            return fallback;
        }
        try {
            String raw = Keyboard.getKeyName(keyCode);
            String name = displayName(raw);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // no keyboard
        }
        return fallback;
    }
}
