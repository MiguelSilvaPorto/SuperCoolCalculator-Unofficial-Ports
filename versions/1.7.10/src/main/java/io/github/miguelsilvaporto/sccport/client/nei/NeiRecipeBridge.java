/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional Not Enough Items bridge for the Star Forge, Star Anvil and Sky Harvester recipe pages.
 * NEI is never required; the reflective adapter and page index load only after NEI is found.
 */
package io.github.miguelsilvaporto.sccport.client.nei;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

@SideOnly(Side.CLIENT)
public final class NeiRecipeBridge {

    public static final String MOD_ID = "NotEnoughItems";
    private static boolean attempted;
    private static boolean installed;
    private static boolean warned;

    private NeiRecipeBridge() {}

    public static boolean available() {
        try {
            return Loader.isModLoaded(MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void ensure() {
        if (attempted || !available()) {
            return;
        }
        attempted = true;
        try {
            Class<?> adapter = Class.forName(
                "io.github.miguelsilvaporto.sccport.client.nei.NeiRecipeAdapter",
                true,
                NeiRecipeBridge.class.getClassLoader());
            Object result = adapter.getMethod("install")
                .invoke(null);
            installed = Boolean.TRUE.equals(result);
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not connect the NEI recipe pages: {}", error.toString());
            }
        }
    }

    public static boolean installed() {
        return installed;
    }
}
