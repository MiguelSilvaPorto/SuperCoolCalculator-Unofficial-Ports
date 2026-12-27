package io.github.miguelsilvaporto.sccport.crafter;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Registry names of the crafter families, matching the 1.7.3 ids (Basic has no suffix). */
public final class CrafterNames {

    private CrafterNames() {}

    public static String calculation(SccTier tier) {
        return "calculation_crafter" + suffix(tier);
    }

    public static String big(SccTier tier) {
        return "big_calculation_crafter" + suffix(tier);
    }

    public static String huge(SccTier tier) {
        return "huge_calculation_crafter" + suffix(tier);
    }

    public static String suffix(SccTier tier) {
        return tier == null || tier == SccTier.BASIC ? "" : "_" + tier.id();
    }
}
