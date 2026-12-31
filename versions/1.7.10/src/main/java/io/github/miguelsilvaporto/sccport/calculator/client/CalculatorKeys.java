/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Key bindings of the cost calculator and item search. The original 1.7.3 used C for the
 * calculator and left the item search unbound; C is a common pack binding (sort/open), so this
 * port defaults the calculator to the apostrophe key, which vanilla 1.7.10 and the GTNH default
 * set (NEI R/U/O, map J, backpack B, tools and gear on letters) do not use. Search stays unbound
 * like the original and can be assigned in Controls; the Item button always opens the picker.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Calculator key bindings (category SCC). */
@SideOnly(Side.CLIENT)
public final class CalculatorKeys {

    public static final KeyBinding OPEN = new KeyBinding("key.scc.open", Keyboard.KEY_APOSTROPHE, "key.categories.scc");
    public static final KeyBinding SEARCH = new KeyBinding("key.scc.search", Keyboard.KEY_NONE, "key.categories.scc");

    private CalculatorKeys() {}

    public static int openKeyCode() {
        return OPEN == null ? Keyboard.KEY_NONE : OPEN.getKeyCode();
    }

    public static int searchKeyCode() {
        return SEARCH == null ? Keyboard.KEY_NONE : SEARCH.getKeyCode();
    }

    public static boolean openBound() {
        return openKeyCode() != Keyboard.KEY_NONE && openKeyCode() > 0;
    }

    public static boolean searchBound() {
        return searchKeyCode() != Keyboard.KEY_NONE && searchKeyCode() > 0;
    }

    /** Player-facing name of the calculator key, for hints. */
    public static String openKeyName() {
        return nameOf(openKeyCode(), "'");
    }

    /** Player-facing name of the search key, or empty when unbound. */
    public static String searchKeyName() {
        return nameOf(searchKeyCode(), "");
    }


    private static String displayName(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        switch (raw) {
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
                return raw;
        }
    }

    private static String nameOf(int code, String fallback) {
        if (code <= 0) {
            return fallback;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.gameSettings != null) {
                String display = mc.gameSettings.getKeyDisplayString(code);
                if (display != null && !display.isEmpty()) {
                    return displayName(display);
                }
            }
        } catch (Throwable ignored) {
            // fall back to LWJGL
        }
        try {
            String raw = Keyboard.getKeyName(code);
            String display = displayName(raw);
            if (display != null && !display.isEmpty()) {
                return display;
            }
        } catch (Throwable ignored) {
            // no keyboard
        }
        return fallback;
    }
}
