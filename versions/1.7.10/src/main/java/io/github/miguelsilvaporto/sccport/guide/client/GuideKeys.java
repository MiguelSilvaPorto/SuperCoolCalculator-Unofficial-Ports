/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Key binding that opens the SCC Manual or jumps to the hovered item's page in it.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Key binding that opens the manual page of the item under the mouse (G by default). */
@SideOnly(Side.CLIENT)
public final class GuideKeys {

    public static final KeyBinding OPEN = new KeyBinding("key.scc.guide", Keyboard.KEY_G, "key.categories.scc");

    private GuideKeys() {}

    public static int keyCode() {
        return OPEN.getKeyCode();
    }

    public static String keyName() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.gameSettings != null) {
                return mc.gameSettings.getKeyDisplayString(OPEN.getKeyCode());
            }
        } catch (Throwable ignored) {
            // fall back to LWJGL's key name
        }
        try {
            String name = Keyboard.getKeyName(OPEN.getKeyCode());
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // no keyboard
        }
        return "G";
    }
}
