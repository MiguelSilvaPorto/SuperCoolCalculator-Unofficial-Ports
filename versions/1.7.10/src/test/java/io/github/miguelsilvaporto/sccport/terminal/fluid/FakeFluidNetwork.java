package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.LinkedHashMap;
import java.util.Map;

/** Invented TerminalFluids implementation used to test the terminal without the fluid engine. */
final class FakeFluidNetwork implements TerminalFluids {

    final Map<TerminalFluidKey, Long> amounts = new LinkedHashMap<TerminalFluidKey, Long>();
    Long capacity;
    Long simulateDrainOverride;
    Long simulateFillOverride;
    Long realDrainReturn;
    Long realFillReturn;
    boolean throwList;
    boolean throwSimulateDrain;
    boolean throwSimulateFill;
    boolean throwRealDrain;
    boolean throwRealFill;
    boolean mutateDrainThenThrow;
    boolean mutateFillThenThrow;
    boolean drainReturnWithoutMoving;
    boolean fillReturnWithoutMoving;
    Long realDrainLimit;
    int listCalls;
    int drainCalls;
    int fillCalls;

    FakeFluidNetwork put(TerminalFluidKey key, long amount) {
        if (amount <= 0L) {
            amounts.remove(key);
        } else {
            amounts.put(key, Long.valueOf(amount));
        }
        return this;
    }

    long total(TerminalFluidKey key) {
        Long value = amounts.get(key);
        return value == null ? 0L : value.longValue();
    }

    @Override
    public Map<TerminalFluidKey, Long> list() {
        listCalls++;
        if (throwList) {
            throw new IllegalStateException("list throws");
        }
        return new LinkedHashMap<TerminalFluidKey, Long>(amounts);
    }

    @Override
    public long drain(TerminalFluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        long available = total(fluid);
        if (simulate) {
            if (throwSimulateDrain) {
                throw new IllegalStateException("simulate drain throws");
            }
            if (simulateDrainOverride != null) {
                return simulateDrainOverride.longValue();
            }
            return Math.min(available, amount);
        }
        drainCalls++;
        if (throwRealDrain) {
            throw new IllegalStateException("real drain throws");
        }
        long moved = Math.min(available, amount);
        if (realDrainLimit != null) {
            moved = Math.min(moved, realDrainLimit.longValue());
        }
        if (drainReturnWithoutMoving) {
            return realDrainReturn == null ? amount : realDrainReturn.longValue();
        }
        if (mutateDrainThenThrow) {
            put(fluid, available - moved);
            throw new IllegalStateException("real drain throws after mutating");
        }
        put(fluid, available - moved);
        if (realDrainReturn != null) {
            return realDrainReturn.longValue();
        }
        return moved;
    }

    @Override
    public long fill(TerminalFluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        long current = total(fluid);
        long space = capacity == null ? amount : Math.max(0L, capacity.longValue() - current);
        long accepted = Math.min(amount, space);
        if (simulate) {
            if (throwSimulateFill) {
                throw new IllegalStateException("simulate fill throws");
            }
            if (simulateFillOverride != null) {
                return simulateFillOverride.longValue();
            }
            return accepted;
        }
        fillCalls++;
        if (throwRealFill) {
            throw new IllegalStateException("real fill throws");
        }
        if (fillReturnWithoutMoving) {
            return realFillReturn == null ? amount : realFillReturn.longValue();
        }
        put(fluid, current + accepted);
        if (mutateFillThenThrow) {
            throw new IllegalStateException("real fill throws after mutating");
        }
        if (realFillReturn != null) {
            return realFillReturn.longValue();
        }
        return accepted;
    }
}
