/*
 * Fluid store bridge of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX) network fluid storage rules; see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/** The tanks visible to a Transfer Calculator as an autocrafting {@link FluidStore}. */
public final class TransferFluidStore implements FluidStore {

    private final TerminalFluids tanks;

    public TransferFluidStore(TerminalFluids tanks) {
        this.tanks = tanks == null ? TerminalFluids.EMPTY : tanks;
    }

    @Override
    public long getAmount(FluidKey fluid) {
        if (fluid == null) {
            return 0L;
        }
        Long amount = tanks.list()
            .get(key(fluid));
        return amount == null ? 0L : Math.max(0L, amount.longValue());
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        return Math.max(0L, tanks.drain(key(fluid), amount, simulate));
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        return Math.max(0L, tanks.fill(key(fluid), amount, simulate));
    }

    /** Immutable amount copy for planning on the worker thread; nothing can be moved with it. */
    public FluidStore snapshot() {
        final Map<FluidKey, Long> amounts = new HashMap<FluidKey, Long>();
        for (Map.Entry<TerminalFluidKey, Long> entry : tanks.list()
            .entrySet()) {
            TerminalFluidKey key = entry.getKey();
            Long value = entry.getValue();
            if (key == null || value == null || value.longValue() <= 0L) {
                continue;
            }
            amounts.put(FluidKey.of(key.getFluid(), key.getTag()), value);
        }
        final Map<FluidKey, Long> copy = Collections.unmodifiableMap(amounts);
        return new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                Long value = copy.get(fluid);
                return value == null ? 0L : value.longValue();
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                if (!simulate || fluid == null || amount <= 0L) {
                    return 0L;
                }
                return Math.max(0L, Math.min(amount, getAmount(fluid)));
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }
        };
    }

    private static TerminalFluidKey key(FluidKey fluid) {
        return TerminalFluidKey.of(fluid.getFluid(), fluid.getTag());
    }
}
