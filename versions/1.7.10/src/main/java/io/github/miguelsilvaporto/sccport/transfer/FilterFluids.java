/*
 * Fluid contents lookup for Transfer Calculator filter icons, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) fluidOf; see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.ForgeFluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Reads the fluid inside a filter icon (bucket, cell, tank item) without touching the world. */
public final class FilterFluids {

    interface Lookup {

        FluidKey fluidOf(ItemStack stack);
    }

    private static final Lookup FORGE = new Lookup() {

        @Override
        public FluidKey fluidOf(ItemStack stack) {
            io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess.ItemFluid content = ForgeFluidContainerAccess.INSTANCE
                .fluidOf(stack);
            TerminalFluidKey key = content == null ? null : content.getKey();
            return key == null ? null : FluidKey.of(key.getFluid(), key.getTag());
        }
    };

    private static volatile Lookup lookup = FORGE;

    private FilterFluids() {}

    /** Returns the fluid inside the stack, or null when it is empty or holds no fluid. */
    public static FluidKey fluidOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        try {
            return lookup.fluidOf(stack);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Test hook: replace the fluid container lookup. */
    static void setLookup(Lookup next) {
        lookup = next == null ? FORGE : next;
    }
}
