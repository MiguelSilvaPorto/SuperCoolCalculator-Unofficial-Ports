/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Key bindings adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/SccKeyMappings.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * All SCC key bindings. Defaults are left unbound (Keyboard.KEY_NONE) on purpose: the keys of
 * GTNH already occupy most letters, so an unbound default never collides and the player binds
 * them in the controls screen. Only the Stellar Pocket keeps G for compatibility with the port.
 */
@SideOnly(Side.CLIENT)
public final class SccKeyMappings {

    public static final String CATEGORY = "key.categories.scc";

    public static final KeyBinding OPEN = new KeyBinding("key.scc.open", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding SEARCH = new KeyBinding("key.scc.search", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding WIRELESS = new KeyBinding("key.scc.wireless", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding WIRELESS_CRAFTING = new KeyBinding(
        "key.scc.wireless_crafting",
        Keyboard.KEY_NONE,
        CATEGORY);
    public static final KeyBinding WRENCH_MENU = new KeyBinding("key.scc.wrench_menu", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding SETTINGS = new KeyBinding("key.scc.settings", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding TOGGLE_ANIMATIONS = new KeyBinding(
        "key.scc.toggle_animations",
        Keyboard.KEY_NONE,
        CATEGORY);
    public static final KeyBinding TOGGLE_SOUNDS = new KeyBinding("key.scc.toggle_sounds", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding TOGGLE_MAGNET = new KeyBinding("key.scc.toggle_magnet", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding POCKET = new KeyBinding("key.scc.pocket", Keyboard.KEY_G, CATEGORY);
    public static final KeyBinding HOLE = new KeyBinding("key.scc.hole", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding LOCK_SLOT = new KeyBinding("key.scc.lock_slot", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding GUIDE = new KeyBinding("key.scc.guide", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding MODULE_MENU = new KeyBinding("key.scc.module_menu", Keyboard.KEY_NONE, CATEGORY);

    private SccKeyMappings() {}

    public static void init() {
        ClientRegistry.registerKeyBinding(OPEN);
        ClientRegistry.registerKeyBinding(SEARCH);
        ClientRegistry.registerKeyBinding(WIRELESS);
        ClientRegistry.registerKeyBinding(WIRELESS_CRAFTING);
        ClientRegistry.registerKeyBinding(WRENCH_MENU);
        ClientRegistry.registerKeyBinding(SETTINGS);
        ClientRegistry.registerKeyBinding(TOGGLE_ANIMATIONS);
        ClientRegistry.registerKeyBinding(TOGGLE_SOUNDS);
        ClientRegistry.registerKeyBinding(TOGGLE_MAGNET);
        ClientRegistry.registerKeyBinding(POCKET);
        ClientRegistry.registerKeyBinding(HOLE);
        ClientRegistry.registerKeyBinding(LOCK_SLOT);
        ClientRegistry.registerKeyBinding(GUIDE);
        ClientRegistry.registerKeyBinding(MODULE_MENU);
    }
}
