package io.github.miguelsilvaporto.sccport.fluid;

/**
 * Adapter with the same three methods as the autocrafting branch's {@code FluidStore}:
 * {@code getAmount(FluidKey)}, {@code drain(FluidKey, long, boolean)} and
 * {@code fill(FluidKey, long, boolean)}. The autocrafting branch has its own key/interface files;
 * when both branches are merged, implement {@code craft.FluidStore} by converting
 * {@code craft.FluidKey} with {@code FluidKey.of(key.getFluid(), key.getTag())} and forwarding to
 * this adapter.
 */
public final class FluidStoreAdapter {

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
}
