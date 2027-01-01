/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Which magic mods make the Magic Ward satellite visible and craftable,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), compat/magic/MagicMods.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import cpw.mods.fml.common.Loader;

/**
 * The 1.7.10 mod ids of the magic mods that list has for modern versions. When none of them is
 * installed the Magic Ward satellite is hidden from the creative tab and has no recipe, as in the
 * original.
 */
public final class OrbitMagic {

    public static final String[] IDS = { "Thaumcraft", "Botania", "BloodMagic", "witchery", "arsmagica2",
        "ForbiddenMagic", "ThaumicHorizons", "ThaumicTinkerer", "Sanguimancy", "EMT", "AWWayofTime" };

    /** For tests; null asks the mod loader. */
    static Boolean testLoaded;

    private OrbitMagic() {}

    public static boolean anyLoaded() {
        if (testLoaded != null) {
            return testLoaded.booleanValue();
        }
        try {
            for (String id : IDS) {
                if (Loader.isModLoaded(id)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // No mod loader (headless unit tests) means no optional magic mod.
        }
        return false;
    }
}
