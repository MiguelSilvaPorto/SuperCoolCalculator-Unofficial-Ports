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
 * SCC key bindings that do not already exist elsewhere in this port. Defaults are unbound
 * (KEY_NONE) so they never collide with GTNH keys; the player binds them in Controls.
 *
 * <p>
 * Left out (already registered elsewhere): POCKET ({@code ToolsClientKeys}), GUIDE
 * ({@code GuideKeys}), MODULE_MENU ({@code ModuleHud}). Left out (function not present in this
 * port tree): OPEN (no cost calculator screen), SEARCH (no item picker screen), WIRELESS /
 * WIRELESS_CRAFTING (no wireless-open packet), SETTINGS (no settings screen), TOGGLE_MAGNET (no
 * magnet toggle packet), HOLE (no terminal hole key hook), LOCK_SLOT (no hotbar lock system).
 * WRENCH_MENU is registered when the wrench radial is wired (step 2).
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class SccKeyMappings {

    public static final String CATEGORY = "key.categories.scc";

    public static final KeyBinding TOGGLE_ANIMATIONS = new KeyBinding(
        "key.scc.toggle_animations",
        Keyboard.KEY_NONE,
        CATEGORY);
    public static final KeyBinding TOGGLE_SOUNDS = new KeyBinding("key.scc.toggle_sounds", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding WRENCH_MENU = new KeyBinding("key.scc.wrench_menu", Keyboard.KEY_NONE, CATEGORY);

    private SccKeyMappings() {}

    public static void init() {
        ClientRegistry.registerKeyBinding(TOGGLE_ANIMATIONS);
        ClientRegistry.registerKeyBinding(TOGGLE_SOUNDS);
        ClientRegistry.registerKeyBinding(WRENCH_MENU);
    }
}
