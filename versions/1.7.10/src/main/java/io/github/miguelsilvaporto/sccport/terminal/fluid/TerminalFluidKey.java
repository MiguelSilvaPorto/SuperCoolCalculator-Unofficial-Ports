package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.Objects;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * Immutable identity of a network fluid: the Forge fluid and its NBT tag, without an amount.
 * Two NBT variants of the same fluid are different keys, matching Forge's isFluidEqual.
 */
public final class TerminalFluidKey {

    private final Fluid fluid;
    private final NBTTagCompound tag;

    private TerminalFluidKey(Fluid fluid, NBTTagCompound tag) {
        this.fluid = fluid;
        this.tag = tag == null ? null : (NBTTagCompound) tag.copy();
    }

    public static TerminalFluidKey of(FluidStack stack) {
        if (stack == null) {
            return null;
        }
        return of(stack.getFluid(), stack.tag);
    }

    public static TerminalFluidKey of(Fluid fluid) {
        return of(fluid, null);
    }

    public static TerminalFluidKey of(Fluid fluid, NBTTagCompound tag) {
        if (fluid == null) {
            return null;
        }
        return new TerminalFluidKey(fluid, tag);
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

    public boolean matches(FluidStack stack) {
        if (stack == null || stack.getFluid() != fluid) {
            return false;
        }
        if (tag == null) {
            return stack.tag == null;
        }
        return tag.equals(stack.tag);
    }

    /** Deterministic sort key used as a last tie break in lists. */
    public String sortKey() {
        return tag == null ? fluid.getName() : fluid.getName() + "|" + tag;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof TerminalFluidKey)) {
            return false;
        }
        TerminalFluidKey other = (TerminalFluidKey) obj;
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
