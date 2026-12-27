package io.github.miguelsilvaporto.sccport.forge;

/**
 * Server balance settings used by the Star Anvil and Star Forge. Defaults follow Super Cool
 * Calculator 1.7.3 {@code SccServerConfig}: {@code chrononResonanceMax = 50} (0 disables,
 * negative is unlimited) and {@code forgeEnergy = 100} percent.
 */
public final class ForgeConfig {

    public static final int DEFAULT_RESONANCE_CAP = 50;
    public static final int DEFAULT_FORGE_ENERGY = 100;

    private static int resonanceCap = DEFAULT_RESONANCE_CAP;
    private static int forgeEnergy = DEFAULT_FORGE_ENERGY;

    private ForgeConfig() {}

    public static int resonanceCap() {
        return resonanceCap;
    }

    public static void setResonanceCap(int value) {
        resonanceCap = value;
    }

    public static int forgeEnergy() {
        return forgeEnergy;
    }

    public static void setForgeEnergy(int value) {
        forgeEnergy = Math.max(0, value);
    }

    public static void reset() {
        resonanceCap = DEFAULT_RESONANCE_CAP;
        forgeEnergy = DEFAULT_FORGE_ENERGY;
    }
}
