/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Liquid experience rules for the table stations. Experience fluid names follow the common
 * 1.7.10 mods (xpjuice, liquid experience); 1.7.10 has no Neoforge c:experience fluid tag, so the
 * registry name is matched instead.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/** Experience point math and liquid experience matching for the enchanting station. */
public final class StationXp {

    /** One experience point is 20 mB of liquid experience, as in SCC 1.7.3 XpRepair. */
    public static final int MB_PER_XP = 20;

    private StationXp() {}

    public static long pointsForLevel(int level) {
        long points = 0L;
        for (int i = 0; i < level; i++) {
            points += i >= 30 ? 112L + (i - 30) * 9L : (i >= 15 ? 37L + (i - 15) * 5L : 7L + i * 2L);
        }
        return points;
    }

    public static long mbForPoints(long points) {
        return points <= 0L ? 0L : points * MB_PER_XP;
    }

    /** True for fluid names commonly used for liquid experience. */
    public static boolean isExperienceName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        // Not every name with "xp" in it: explosives have that too.
        return lower.contains("experience") || lower.contains("xpjuice")
            || lower.matches("(.*[^a-z])?xp([^a-z].*)?")
            || lower.equals("liquidxp")
            || lower.equals("fluidxp");
    }

    /** Every registered fluid that is liquid experience. */
    public static List<Fluid> experienceFluids() {
        List<Fluid> result = new ArrayList<Fluid>();
        try {
            if (net.minecraft.init.Blocks.water != null && net.minecraft.init.Blocks.lava != null) {
                for (Fluid fluid : FluidRegistry.getRegisteredFluids()
                    .values()) {
                    if (fluid != null && isExperienceName(fluid.getName()) && !result.contains(fluid)) {
                        result.add(fluid);
                    }
                }
            }
        } catch (Throwable ignored) {
            // fluid registry absent in a headless test
        }
        try {
            for (Fluid fluid : FluidNames.seen()) {
                if (fluid != null && isExperienceName(fluid.getName()) && !result.contains(fluid)) {
                    result.add(fluid);
                }
            }
        } catch (Throwable ignored) {
            // names never queried
        }
        return result;
    }
}
