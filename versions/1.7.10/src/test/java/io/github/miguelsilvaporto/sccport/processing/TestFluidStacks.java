package io.github.miguelsilvaporto.sccport.processing;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** Fluid stacks without a started game, for tests of other packages. */
public final class TestFluidStacks {

    private TestFluidStacks() {}

    public static FluidStack of(Fluid fluid, int amount) {
        return ProcessingTestSupport.fluidStack(fluid, amount);
    }
}
