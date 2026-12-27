package io.github.miguelsilvaporto.sccport.craft;

/**
 * A small fluid inventory, measured in mB. Fluids are equal only when both the fluid and the NBT
 * tag are equal (see {@link FluidKey}).
 */
public interface FluidStore {

    /** Returns the stored amount in mB, never negative. */
    long getAmount(FluidKey fluid);

    /** Removes up to {@code amount} mB and returns how much was removed. */
    long drain(FluidKey fluid, long amount, boolean simulate);

    /** Adds up to {@code amount} mB and returns how much was added. */
    long fill(FluidKey fluid, long amount, boolean simulate);

    /** The default store without any fluid. */
    static FluidStore empty() {
        return EmptyFluidStore.INSTANCE;
    }
}

final class EmptyFluidStore implements FluidStore {

    static final EmptyFluidStore INSTANCE = new EmptyFluidStore();

    private EmptyFluidStore() {}

    @Override
    public long getAmount(FluidKey fluid) {
        return 0L;
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        return 0L;
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        return 0L;
    }
}
