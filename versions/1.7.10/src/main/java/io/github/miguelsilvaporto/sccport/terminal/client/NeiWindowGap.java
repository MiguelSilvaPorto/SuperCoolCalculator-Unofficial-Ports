/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional Not Enough Items bridge so the item list never covers an SCC window and does not
 * take the mouse from its grip. NEI is never required.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.gui.inventory.GuiContainer;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Lazy bridge to the optional NEI API. The class holding the reflective NEI access is only
 * loaded after NEI is detected, so a game without NEI never touches it.
 */
@SideOnly(Side.CLIENT)
public final class NeiWindowGap {

    public static final String MOD_ID = "NotEnoughItems";
    private static final String ADAPTER_CLASS = "io.github.miguelsilvaporto.sccport.terminal.client.NeiWindowGapAdapter";
    private static boolean installed;
    private static boolean warned;

    private NeiWindowGap() {}

    public static boolean available() {
        try {
            return Loader.isModLoaded(MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Registers the hide-slot handler once, after NEI is ready. */
    public static void ensure() {
        if (installed || !available()) {
            return;
        }
        try {
            Class<?> adapter = Class.forName(ADAPTER_CLASS);
            Object result = adapter.getMethod("install")
                .invoke(null);
            installed = Boolean.TRUE.equals(result);
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not connect the SCC windows to NEI", error);
            }
        }
    }

    /** Lets NEI handle a click that is outside our window. Returns true when NEI took it. */
    public static boolean mouseClicked(GuiContainer gui, int mouseX, int mouseY, int mouseButton) {
        if (!available()) {
            return false;
        }
        ensure();
        if (!installed) {
            return false;
        }
        try {
            Class<?> adapter = Class.forName(ADAPTER_CLASS);
            Object result = adapter.getMethod("mouseClicked", GuiContainer.class, int.class, int.class, int.class)
                .invoke(null, gui, Integer.valueOf(mouseX), Integer.valueOf(mouseY), Integer.valueOf(mouseButton));
            return Boolean.TRUE.equals(result);
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not pass a click to NEI", error);
            }
            return false;
        }
    }
}
