/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Key binding that opens the black hole dialog on the item under the mouse or on the cursor,
 * ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/SccKeyMappings.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Key binding of the black hole dialog (right bracket by default, rebindable under Controls). */
@SideOnly(Side.CLIENT)
public final class HoleKey {

    public static final KeyBinding HOLE = new KeyBinding("key.scc.hole", Keyboard.KEY_RBRACKET, "key.categories.scc");

    private HoleKey() {}

    public static int keyCode() {
        return HOLE.getKeyCode();
    }

    public static String keyName() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.gameSettings != null) {
                String name = mc.gameSettings.getKeyDisplayString(HOLE.getKeyCode());
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
            // fall back to LWJGL's key name
        }
        try {
            String name = Keyboard.getKeyName(HOLE.getKeyCode());
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // no keyboard
        }
        return "]";
    }
}
