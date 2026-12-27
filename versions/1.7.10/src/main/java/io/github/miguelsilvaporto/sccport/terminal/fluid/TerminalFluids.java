package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.Collections;
import java.util.Map;

/**
 * Narrow view of the network's fluid storage used by the terminal. An adapter around the fluid
 * engine only has to implement these three calls; amounts are millibuckets and never truncated to
 * int. The simulated calls must not change anything; the real calls must return the amount really
 * moved.
 */
public interface TerminalFluids {

    TerminalFluids EMPTY = new TerminalFluids() {

        @Override
        public Map<TerminalFluidKey, Long> list() {
            return Collections.emptyMap();
        }

        @Override
        public long drain(TerminalFluidKey fluid, long amount, boolean simulate) {
            return 0L;
        }

        @Override
        public long fill(TerminalFluidKey fluid, long amount, boolean simulate) {
            return 0L;
        }
    };

    /** Fluids currently stored, with positive millibucket amounts. */
    Map<TerminalFluidKey, Long> list();

    /** Moves fluid out of the network; returns the amount really moved (never more than amount). */
    long drain(TerminalFluidKey fluid, long amount, boolean simulate);

    /** Moves fluid into the network; returns the amount really accepted (never more than amount). */
    long fill(TerminalFluidKey fluid, long amount, boolean simulate);
}
