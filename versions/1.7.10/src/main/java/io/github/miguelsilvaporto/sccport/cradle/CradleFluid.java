/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid container lookup for the black hole diet filter.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.ForgeFluidContainerAccess;

/** Wraps the port's Forge fluid container lookup for the black hole filter. */
public final class CradleFluid {

    private CradleFluid() {}

    public static boolean isFluidItem(Item item) {
        return fluidOf(item) != null;
    }

    public static FluidContainerAccess.ItemFluid fluidOf(Item item) {
        if (item == null) {
            return null;
        }
        try {
            return ForgeFluidContainerAccess.INSTANCE.fluidOf(new ItemStack(item, 1, 0));
        } catch (Throwable ignored) {
            return null;
        }
    }
}
