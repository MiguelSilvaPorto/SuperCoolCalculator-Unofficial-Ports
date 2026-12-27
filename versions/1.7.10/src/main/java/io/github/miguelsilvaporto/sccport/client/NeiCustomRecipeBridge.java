/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional Not Enough Items bridge of the own-recipe editor: ghost drag and the recipe transfer
 * button. NEI is never required; the reflective adapter is loaded only after NEI is found.
 */
package io.github.miguelsilvaporto.sccport.client;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

@SideOnly(Side.CLIENT)
public final class NeiCustomRecipeBridge {

    public static final String MOD_ID = "NotEnoughItems";
    private static boolean attempted;
    private static boolean installed;
    private static boolean warned;

    private NeiCustomRecipeBridge() {}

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
            Class<?> adapter = Class.forName("io.github.miguelsilvaporto.sccport.client.NeiCustomRecipeAdapter");
            Object result = adapter.getMethod("install")
                .invoke(null);
            installed = Boolean.TRUE.equals(result);
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not connect the own-recipe editor to NEI: {}", error.toString());
            }
        }
    }

    public static boolean installed() {
        return installed;
    }
}
