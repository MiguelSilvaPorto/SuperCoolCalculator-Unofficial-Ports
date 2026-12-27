package io.github.miguelsilvaporto.sccport.fluid;

/** One reported tank of a handler: its fluid (or null), amount and capacity. */
public final class TankState {

    private final FluidKey fluid;
    private final long amount;
    private final long capacity;

    public TankState(FluidKey fluid, long amount, long capacity) {
        this.fluid = fluid;
        this.amount = amount;
        this.capacity = capacity;
    }

    /** Fluid and NBT of the tank, or null for an unrestricted empty tank. */
    public FluidKey getFluid() {
        return fluid;
    }

    public long getAmount() {
        return amount;
    }

    public long getCapacity() {
        return capacity;
    }
}
