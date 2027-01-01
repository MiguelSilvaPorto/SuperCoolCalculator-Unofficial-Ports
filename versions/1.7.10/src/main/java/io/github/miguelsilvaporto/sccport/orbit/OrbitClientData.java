/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Values the server sends to the player's own game for the orbit animation and ward display.
 */
package io.github.miguelsilvaporto.sccport.orbit;

/** Shared state filled by the orbit messages on the client thread. */
public final class OrbitClientData {

    /** Set by OrbitConfigMessage. */
    public static volatile boolean visualsEnabled = true;
    /** Own absorption ward shown as golden hearts; -1 entity means none. */
    public static volatile int wardEntity = -1;
    public static volatile float wardAmount;
    public static volatile float wardCap;

    private OrbitClientData() {}

    public static void reset() {
        visualsEnabled = true;
        wardEntity = -1;
        wardAmount = 0.0F;
        wardCap = 0.0F;
        OrbitSync.CLIENT.clear();
        OrbitHide.CLIENT.clear();
    }
}
