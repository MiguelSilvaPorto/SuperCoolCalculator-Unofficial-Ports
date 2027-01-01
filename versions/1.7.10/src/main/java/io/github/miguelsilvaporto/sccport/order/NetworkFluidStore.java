package io.github.miguelsilvaporto.sccport.order;

import java.util.HashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/** The tanks of a network as autocrafting sees them. */
public final class NetworkFluidStore implements FluidStore {

    private final TerminalFluids tanks;

    /** For crafting on the server thread. */
    public NetworkFluidStore(TerminalFluids tanks) {
        this.tanks = tanks;
    }

    /** A copy of the amounts, safe for planning on another thread; nothing can be moved with it. */
    public static FluidStore snapshot(TerminalFluids tanks) {
        final Map<FluidKey, Long> amounts = new HashMap<FluidKey, Long>();
        for (Map.Entry<TerminalFluidKey, Long> entry : tanks.list()
            .entrySet()) {
            amounts.put(
                FluidKey.of(
                    entry.getKey()
                        .getFluid(),
                    entry.getKey()
                        .getTag()),
                entry.getValue());
        }
        return new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                Long amount = amounts.get(fluid);
                return amount == null ? 0L : amount.longValue();
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                return simulate ? Math.max(0L, Math.min(amount, getAmount(fluid))) : 0L;
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }
        };
    }

    @Override
    public long getAmount(FluidKey fluid) {
        Long amount = tanks.list()
            .get(key(fluid));
        return amount == null ? 0L : amount.longValue();
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        return tanks.drain(key(fluid), amount, simulate);
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        return tanks.fill(key(fluid), amount, simulate);
    }

    private static TerminalFluidKey key(FluidKey fluid) {
        return TerminalFluidKey.of(fluid.getFluid(), fluid.getTag());
    }
}
