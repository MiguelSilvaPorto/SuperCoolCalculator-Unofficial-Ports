/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client key binding for the Stellar Pocket (default G, category SCC).
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Pocket key binding. */
@SideOnly(Side.CLIENT)
public final class ToolsClientKeys {

    public static final KeyBinding POCKET = new KeyBinding("key.scc.pocket", Keyboard.KEY_G, "key.categories.scc");

    private ToolsClientKeys() {}

    public static void init() {
        ClientRegistry.registerKeyBinding(POCKET);
    }
}
