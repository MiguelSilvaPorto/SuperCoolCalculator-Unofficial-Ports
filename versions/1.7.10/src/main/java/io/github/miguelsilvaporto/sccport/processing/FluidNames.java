/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Forge fluid registry names used by own-recipe storage, guarded so a missing or half-loaded
 * fluid registry (unit tests, optional mods) never throws out of a tile entity.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

final class FluidNames {

    private static final Map<String, Fluid> SEEN = new ConcurrentHashMap<String, Fluid>();

    private FluidNames() {}

    static java.util.Collection<Fluid> seen() {
        return SEEN.values();
    }

    static String nameOf(Fluid fluid) {
        if (fluid == null) {
            return null;
        }
        try {
            if (net.minecraft.init.Blocks.water != null && net.minecraft.init.Blocks.lava != null) {
                String name = FluidRegistry.getFluidName(fluid);
                if (name != null && !name.isEmpty()) {
                    SEEN.put(name, fluid);
                    return name;
                }
            }
        } catch (Throwable ignored) {
            // registry not available in a plain unit test
        }
        String fallback = fluid.getName();
        if (fallback == null || fallback.isEmpty()) {
            return null;
        }
        SEEN.put(fallback, fluid);
        return fallback;
    }

    static Fluid byName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            if (net.minecraft.init.Blocks.water != null && net.minecraft.init.Blocks.lava != null) {
                Fluid fluid = FluidRegistry.getFluid(name);
                if (fluid != null) {
                    return fluid;
                }
            }
        } catch (Throwable ignored) {
            // fall through to a fluid already named in this session
        }
        return SEEN.get(name);
    }
}
