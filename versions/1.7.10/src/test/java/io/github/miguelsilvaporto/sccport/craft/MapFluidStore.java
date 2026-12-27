package io.github.miguelsilvaporto.sccport.craft;

import java.util.LinkedHashMap;
import java.util.Map;

/** Map-backed fluid store, keyed by fluid and NBT. */
final class MapFluidStore implements FluidStore {

    private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

    MapFluidStore set(FluidKey fluid, long amount) {
        if (amount <= 0L) {
            amounts.remove(fluid);
        } else {
            amounts.put(fluid, Long.valueOf(amount));
        }
        return this;
    }

    Map<FluidKey, Long> snapshot() {
        return new LinkedHashMap<FluidKey, Long>(amounts);
    }

    @Override
    public long getAmount(FluidKey fluid) {
        Long amount = amounts.get(fluid);
        return amount == null ? 0L : amount.longValue();
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        if (amount <= 0L) {
            return 0L;
        }
        long current = getAmount(fluid);
        long actual = Math.min(current, amount);
        if (!simulate && actual > 0L) {
            set(fluid, current - actual);
        }
        return actual;
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        if (amount <= 0L) {
            return 0L;
        }
        long current = getAmount(fluid);
        long capacity = Long.MAX_VALUE - current;
        long actual = Math.min(capacity, amount);
        if (!simulate && actual > 0L) {
            set(fluid, current + actual);
        }
        return actual;
    }
}
