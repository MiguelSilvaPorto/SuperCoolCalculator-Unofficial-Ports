package io.github.miguelsilvaporto.sccport.fluid;

/**
 * Adapter between the fluid network and the autocrafting {@code craft.FluidStore}: converts
 * {@code craft.FluidKey} with {@code FluidKey.of(key.getFluid(), key.getTag())} and forwards to
 * the network.
 */
public final class FluidStoreAdapter implements io.github.miguelsilvaporto.sccport.craft.FluidStore {

    private final FluidNetwork network;

    public FluidStoreAdapter(FluidNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("network is missing");
        }
        this.network = network;
    }

    public long getAmount(FluidKey fluid) {
        return network.count(fluid);
    }

    public long drain(FluidKey fluid, long amount, boolean simulate) {
        return network.drain(fluid, amount, simulate);
    }

    public long fill(FluidKey fluid, long amount, boolean simulate) {
        return network.fill(fluid, amount, simulate);
    }

    @Override
    public long getAmount(io.github.miguelsilvaporto.sccport.craft.FluidKey fluid) {
        return getAmount(convert(fluid));
    }

    @Override
    public long drain(io.github.miguelsilvaporto.sccport.craft.FluidKey fluid, long amount, boolean simulate) {
        return drain(convert(fluid), amount, simulate);
    }

    @Override
    public long fill(io.github.miguelsilvaporto.sccport.craft.FluidKey fluid, long amount, boolean simulate) {
        return fill(convert(fluid), amount, simulate);
    }

    private static FluidKey convert(io.github.miguelsilvaporto.sccport.craft.FluidKey fluid) {
        return fluid == null ? null : FluidKey.of(fluid.getFluid(), fluid.getTag());
    }
}
