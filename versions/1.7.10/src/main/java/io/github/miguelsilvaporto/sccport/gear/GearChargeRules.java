/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Low charge warning thresholds adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/GearChargeWarning.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashSet;
import java.util.Set;

/** Low-charge warning rules: below 10 %, re-armed only after reaching 25 %, once per slot and item. */
public final class GearChargeRules {

    public static final float LOW = 0.1F;
    public static final float RESET = 0.25F;

    private final Set<String> warned = new HashSet<String>();

    public static float ratio(int energy, int capacity) {
        if (capacity <= 0) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, (float) energy / (float) capacity));
    }

    public static boolean shouldWarn(float ratio) {
        return ratio < LOW;
    }

    public static boolean shouldReset(float ratio) {
        return ratio >= RESET;
    }

    public static String key(String slot, String itemName) {
        return slot + "|" + itemName;
    }

    /** Returns true only on the update where this key crosses the warning threshold. */
    public boolean update(String key, float ratio) {
        if (shouldReset(ratio)) {
            warned.remove(key);
            return false;
        }
        if (shouldWarn(ratio)) {
            return warned.add(key);
        }
        return false;
    }

    public void clear() {
        warned.clear();
    }

    public boolean isWarned(String key) {
        return warned.contains(key);
    }
}
