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
 * SCC key bindings that do not already exist elsewhere in this port.
 *
 * <p>
 * Left out (already registered elsewhere): POCKET ({@code ToolsClientKeys}), GUIDE
 * ({@code GuideKeys}), MODULE_MENU ({@code ModuleHud}). Left out (feature not present in this
 * port tree): OPEN (no cost calculator screen), SEARCH (no item picker screen), SETTINGS (no
 * settings screen), TOGGLE_MAGNET (no magnet toggle packet), HOLE (no terminal hole key hook),
 * LOCK_SLOT (no hotbar lock system).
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
    public static final KeyBinding WIRELESS = new KeyBinding("key.scc.wireless", Keyboard.KEY_B, CATEGORY);
    public static final KeyBinding WIRELESS_CRAFTING = new KeyBinding(
        "key.scc.wireless_crafting",
        Keyboard.KEY_NONE,
        CATEGORY);

    private SccKeyMappings() {}

    public static void init() {
        ClientRegistry.registerKeyBinding(TOGGLE_ANIMATIONS);
        ClientRegistry.registerKeyBinding(TOGGLE_SOUNDS);
        ClientRegistry.registerKeyBinding(WRENCH_MENU);
        ClientRegistry.registerKeyBinding(WIRELESS);
        ClientRegistry.registerKeyBinding(WIRELESS_CRAFTING);
    }
}
