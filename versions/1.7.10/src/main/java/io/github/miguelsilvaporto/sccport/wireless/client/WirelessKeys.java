/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client key binding of the wireless magnet toggle.
 * The default is unbound (KEY_NONE), as in the original 1.7.3 and so it can never collide with
 * a GTNH key. See docs/research/wireless-restock.md.
 */
package io.github.miguelsilvaporto.sccport.wireless.client;

import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Client key binding: toggle the wireless terminal magnet (unbound by default). */
@SideOnly(Side.CLIENT)
public final class WirelessKeys {

    public static final KeyBinding TOGGLE_MAGNET = new KeyBinding(
        "key.scc.toggle_magnet",
        Keyboard.KEY_NONE,
        "key.categories.scc");

    public static final KeyBinding LOCK_SLOT = new KeyBinding(
        "key.scc.lock_slot",
        Keyboard.KEY_NONE,
        "key.categories.scc");

    private WirelessKeys() {}

    public static void init() {
        ClientRegistry.registerKeyBinding(TOGGLE_MAGNET);
        ClientRegistry.registerKeyBinding(LOCK_SLOT);
    }
}
