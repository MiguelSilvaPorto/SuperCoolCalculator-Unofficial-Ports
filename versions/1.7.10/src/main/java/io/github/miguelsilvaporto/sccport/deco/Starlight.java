/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Starlight decoration rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/Cosmos.java, client/cosmos/CosmosTooltips.java and x/data/scc/recipe/starlight_*.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Shared constants of the five star-coloured starlight block families. */
public final class Starlight {

    /** The five star colours of the original {@code Cosmos.STAR_COLOURS}; Basic has none. */
    public static final List<SccTier> TIERS = Collections.unmodifiableList(
        Arrays.asList(
            SccTier.RED_DWARF,
            SccTier.YELLOW_STAR,
            SccTier.BLUE_GIANT,
            SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY));

    public static final String TIP = "scc.starlight.tip";
    public static final String TIP_DYE = "scc.starlight.tip2";

    private Starlight() {}

    public static String suffix(SccTier tier) {
        return tier == null ? SccTier.BASIC.id() : tier.id();
    }

    public static String lampName(SccTier tier) {
        return "starlight_lamp_" + suffix(tier);
    }

    public static String glassName(SccTier tier) {
        return "starlight_glass_" + suffix(tier);
    }

    public static String pathName(SccTier tier) {
        return "starlight_path_" + suffix(tier);
    }

    public static String matterOreTier(SccTier tier) {
        return tier == null ? "basic" : tier.id();
    }

    /** Closest 1.7.10 chat colour to {@code SccTier.color()} (1.7.10 has no RGB chat colours). */
    public static EnumChatFormatting chatColor(SccTier tier) {
        if (tier == null) {
            return EnumChatFormatting.GRAY;
        }
        switch (tier) {
            case RED_DWARF:
                return EnumChatFormatting.RED;
            case YELLOW_STAR:
                return EnumChatFormatting.YELLOW;
            case BLUE_GIANT:
                return EnumChatFormatting.BLUE;
            case NEUTRON_STAR:
                return EnumChatFormatting.AQUA;
            case SINGULARITY:
                return EnumChatFormatting.GOLD;
            default:
                return EnumChatFormatting.GRAY;
        }
    }

    /** Adds the two original tooltip lines to a starlight item. */
    @SuppressWarnings("unchecked")
    public static void addTooltip(SccTier tier, List tooltip) {
        if (tooltip == null) {
            return;
        }
        TooltipLines.add(tooltip, chatColor(tier) + StatCollector.translateToLocal(TIP));
        TooltipLines.add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal(TIP_DYE));
    }
}
