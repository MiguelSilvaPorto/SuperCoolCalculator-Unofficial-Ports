/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Target above the Energizing Socket (CoFH IEnergyReceiver in game, fake in tests).
 */
package io.github.miguelsilvaporto.sccport.tools;

/** One energy receiver above the socket. Method names avoid Minecraft interface clashes. */
public interface SocketEnergyTarget {

    SocketEnergyTarget NONE = new SocketEnergyTarget() {

        @Override
        public boolean targetAvailable() {
            return false;
        }

        @Override
        public boolean targetReady() {
            return false;
        }

        @Override
        public int fillTarget(int amount, boolean simulate) {
            return 0;
        }
    };

    /** True when a receiver exists above the socket. */
    boolean targetAvailable();

    /** True when the receiver currently accepts at least 1 energy. */
    boolean targetReady();

    /** Simulates/accepts up to {@code amount} energy; never returns more than requested. */
    int fillTarget(int amount, boolean simulate);
}
