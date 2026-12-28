package io.github.miguelsilvaporto.sccport.fluid;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** Fluid stacks without Forge's registry, for the tests of other packages. */
public final class FluidTestStacks {

    private FluidTestStacks() {}

    public static FluidStack stack(Fluid fluid, int amount) {
        return TestFluids.stack(fluid, amount, null);
    }
}
