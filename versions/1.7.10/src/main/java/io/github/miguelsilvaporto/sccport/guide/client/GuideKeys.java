/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Key binding that opens the SCC Manual or jumps to the hovered item's page in it.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.KeyNames;

/** Key binding that opens the manual page of the item under the mouse (G by default). */
@SideOnly(Side.CLIENT)
public final class GuideKeys {

    public static final KeyBinding OPEN = new KeyBinding("key.scc.guide", Keyboard.KEY_G, "key.categories.scc");

    private GuideKeys() {}

    public static int keyCode() {
        return OPEN.getKeyCode();
    }

    public static String keyName() {
        return KeyNames.keyName(OPEN.getKeyCode(), "G");
    }
}
