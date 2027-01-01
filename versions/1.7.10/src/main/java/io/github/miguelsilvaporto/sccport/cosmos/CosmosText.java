/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Translation helper of the cosmos package.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.util.StatCollector;

/** Small translation helper for keys loaded from assets/scc_cosmos/lang/. */
public final class CosmosText {

    private CosmosText() {}

    public static String tr(String key, String fallback) {
        String value = StatCollector.translateToLocal(key);
        return value == null || value.equals(key) ? fallback : value;
    }

    public static String trf(String key, String fallback, Object... args) {
        String value = StatCollector.translateToLocalFormatted(key, args);
        if (value != null && !value.equals(key)) {
            return value;
        }
        if (fallback == null) {
            return "";
        }
        if (args == null || args.length == 0) {
            return fallback;
        }
        try {
            return String.format(java.util.Locale.ROOT, fallback, args);
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
