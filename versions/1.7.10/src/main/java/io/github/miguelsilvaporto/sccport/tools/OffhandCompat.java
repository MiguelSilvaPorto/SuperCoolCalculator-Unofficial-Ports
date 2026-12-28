/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional Backhand 1.8.18 offhand access, loaded reflectively so the mod runs without Backhand.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.lang.reflect.Method;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** Optional offhand accessor; every call is safe when Backhand is absent. */
public final class OffhandCompat {

    private static final String API = "xonin.backhand.api.core.BackhandUtils";
    private static Boolean loaded;
    private static Method getOffhand;

    private OffhandCompat() {}

    public static synchronized boolean available() {
        if (loaded == null) {
            try {
                Class<?> type = Class.forName(API, false, OffhandCompat.class.getClassLoader());
                getOffhand = type.getMethod("getOffhandItem", EntityPlayer.class);
                loaded = Boolean.TRUE;
            } catch (Throwable ignored) {
                getOffhand = null;
                loaded = Boolean.FALSE;
            }
        }
        return loaded.booleanValue();
    }

    /** The offhand stack when Backhand is present, otherwise null. */
    public static ItemStack getOffhand(EntityPlayer player) {
        if (player == null || !available() || getOffhand == null) {
            return null;
        }
        try {
            Object value = getOffhand.invoke(null, player);
            return value instanceof ItemStack ? (ItemStack) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
