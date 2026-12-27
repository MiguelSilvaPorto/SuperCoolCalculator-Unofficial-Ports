/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads GregTech's own EU/RF conversion settings without linking against GregTech at compile
 * time. Without GregTech installed nothing of it is loaded and the pack default 1 EU = 3.6 FE
 * applies. Values are read from gregtech.api.GregTechAPI.mEUtoRF / mRFtoEU (per 100 EU/RF).
 */
package io.github.miguelsilvaporto.sccport.processing;

/** Optional GregTech access kept behind class-name checks so GregTech stays optional. */
public final class GregTechPower {

    /** GTNH 2.9.3 pack default: 360 RF per 100 EU, i.e. 1 EU = 3.6 FE. */
    public static final long DEFAULT_EU_TO_RF_PER_100 = 360L;

    private static volatile boolean probed;
    private static volatile int cachedEuToRf = (int) DEFAULT_EU_TO_RF_PER_100;

    private GregTechPower() {}

    /** True when GregTech's GregTechAPI is on the classpath (not initialized by this check). */
    public static boolean available() {
        try {
            Class.forName("gregtech.api.GregTechAPI", false, GregTechPower.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** RF/FE gained per 100 EU from GregTech's config; 360 when GregTech is absent. */
    public static long euToRfPer100() {
        if (!probed) {
            probed = true;
            cachedEuToRf = readInt("mEUtoRF", (int) DEFAULT_EU_TO_RF_PER_100);
        }
        int value = cachedEuToRf;
        return value > 0 ? value : DEFAULT_EU_TO_RF_PER_100;
    }

    /** EU gained per 100 RF from GregTech's config; 20 when GregTech is absent. */
    public static long rfToEuPer100() {
        int value = readInt("mRFtoEU", 20);
        return value > 0 ? value : 20L;
    }

    /** Clears the cached value so a config reload or a test sees the live GregTech field. */
    public static void refresh() {
        probed = false;
    }

    private static int readInt(String fieldName, int fallback) {
        try {
            Class<?> api = Class.forName("gregtech.api.GregTechAPI", false, GregTechPower.class.getClassLoader());
            return (int) readRateField(api, fieldName, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    /**
     * Reads one public static rate field from a GregTech API class; package-visible so tests can
     * exercise the field parsing with a stand-in class without initializing the real GregTech API.
     */
    static long readRateField(Class<?> api, String fieldName, long fallback) {
        if (api == null || fieldName == null) {
            return fallback;
        }
        try {
            java.lang.reflect.Field field = api.getField(fieldName);
            Object value = field.get(null);
            if (value instanceof Number) {
                long rate = ((Number) value).longValue();
                return rate > 0L ? rate : fallback;
            }
        } catch (Throwable ignored) {
            // Missing field or a class that is not loaded yet: keep the pack default.
        }
        return fallback;
    }
}
