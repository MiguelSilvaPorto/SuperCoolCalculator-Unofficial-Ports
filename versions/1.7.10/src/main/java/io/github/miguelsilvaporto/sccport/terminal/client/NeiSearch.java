package io.github.miguelsilvaporto.sccport.terminal.client;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Bridge to the optional Not Enough Items search sync. The class holding the actual NEI access
 * is only loaded after NEI is detected, so a game without NEI never touches it.
 */
@SideOnly(Side.CLIENT)
public final class NeiSearch {

    public static final String MOD_ID = "NotEnoughItems";
    private static final String SYNC_CLASS = "io.github.miguelsilvaporto.sccport.terminal.client.NeiSearchSync";
    private static boolean warned;

    private NeiSearch() {}

    public static boolean available() {
        try {
            return Loader.isModLoaded(MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void sync(String query) {
        if (!available()) {
            return;
        }
        try {
            Class<?> syncClass = Class.forName(SYNC_CLASS);
            syncClass.getMethod("apply", String.class)
                .invoke(null, query == null ? "" : query);
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not sync the terminal search with NEI", error);
            }
        }
    }
}
