package io.github.miguelsilvaporto.sccport.fluid;

import java.util.Objects;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** Immutable identity of a fluid: the fluid and its NBT tag, without an amount. */
public final class FluidKey {

    private final Fluid fluid;
    private final NBTTagCompound tag;

    private FluidKey(Fluid fluid, NBTTagCompound tag) {
        this.fluid = fluid;
        this.tag = tag == null ? null : (NBTTagCompound) tag.copy();
    }

    /** Returns the key of a stack, or null when it has no fluid. */
    public static FluidKey of(FluidStack stack) {
        if (stack == null) {
            return null;
        }
        Fluid fluid = stack.getFluid();
        if (fluid == null) {
            return null;
        }
        return new FluidKey(fluid, stack.tag);
    }

    public static FluidKey of(Fluid fluid, NBTTagCompound tag) {
        if (fluid == null) {
            return null;
        }
        return new FluidKey(fluid, tag);
    }

    public Fluid getFluid() {
        return fluid;
    }

    /** Returns a copy of the NBT tag, or null when the fluid has none. */
    public NBTTagCompound getTag() {
        return tag == null ? null : (NBTTagCompound) tag.copy();
    }

    public String getName() {
        return fluid.getName();
    }

    /** Whether the given stack has this fluid and the same NBT tag. Amount is ignored. */
    public boolean matches(FluidStack stack) {
        if (stack == null || stack.getFluid() != fluid) {
            return false;
        }
        return tag == null ? stack.tag == null : tag.equals(stack.tag);
    }

    public FluidStack toStack(int amount) {
        FluidStack stack = new FluidStack(fluid, Math.max(0, amount));
        if (tag != null) {
            stack.tag = (NBTTagCompound) tag.copy();
        }
        return stack;
    }

    /** Same shape as the autocraft fluid key; clamps to a Forge FluidStack amount. */
    public FluidStack toFluidStack(long amount) {
        int clamped = amount <= 0L ? 0 : (amount > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) amount);
        return toStack(clamped);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof FluidKey)) {
            return false;
        }
        FluidKey other = (FluidKey) obj;
        return fluid == other.fluid && Objects.equals(tag, other.tag);
    }

    @Override
    public int hashCode() {
        return 31 * System.identityHashCode(fluid) + (tag == null ? 0 : tag.hashCode());
    }

    @Override
    public String toString() {
        return tag == null ? fluid.getName() : fluid.getName() + tag;
    }
}
