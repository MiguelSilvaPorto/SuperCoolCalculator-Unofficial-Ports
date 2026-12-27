package io.github.miguelsilvaporto.sccport.fluid;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;

/**
 * Creates a Forge FluidStack from a key and reads one back from NBT. The production factory uses
 * the normal Forge constructor/loader; tests can pass the same idea without starting the game's
 * fluid registry.
 */
public interface FluidStackFactory {

    FluidStack create(FluidKey fluid, int amount);

    /** Reads a saved tank row; returns null when the fluid is unknown. */
    default FluidStack load(NBTTagCompound row) {
        return FluidStack.loadFluidStackFromNBT(row);
    }

    FluidStackFactory FORGE = new FluidStackFactory() {

        @Override
        public FluidStack create(FluidKey fluid, int amount) {
            return fluid.toStack(amount);
        }
    };
}
