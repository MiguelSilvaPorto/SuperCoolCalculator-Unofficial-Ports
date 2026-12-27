package io.github.miguelsilvaporto.sccport.fluid;

import net.minecraftforge.fluids.FluidStack;

/**
 * Creates a Forge FluidStack from a key. The production factory uses the normal Forge
 * constructor; tests can pass the same idea without starting the game's fluid registry.
 */
interface FluidStackFactory {

    FluidStack create(FluidKey fluid, int amount);

    FluidStackFactory FORGE = new FluidStackFactory() {

        @Override
        public FluidStack create(FluidKey fluid, int amount) {
            return fluid.toStack(amount);
        }
    };
}
