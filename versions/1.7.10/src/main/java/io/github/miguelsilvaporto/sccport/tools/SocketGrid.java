/*
 * Part of Super Cool Calculator (Unofficial Port).
 * SCC network power source for the Energizing Socket (fake in tests).
 */
package io.github.miguelsilvaporto.sccport.tools;

/** Draws up to {@code amount} from the SCC network, returning what was actually drawn. */
public interface SocketGrid {

    SocketGrid NONE = new SocketGrid() {

        @Override
        public long drawPower(long amount) {
            return 0L;
        }
    };

    long drawPower(long amount);
}
