package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.item.ItemStack;

/**
 * Narrow seam over the world for the Sky Harvester logic. The game uses
 * {@link SkyHarvesterWorldImpl}; tests can supply an in-memory world. Every method that reads a
 * block must first be allowed to answer unloaded chunks without loading them.
 */
public interface SkyHarvesterWorld {

    boolean blockLoaded(int x, int y, int z);

    boolean isFormed(int x, int y, int z);

    void setFormed(int x, int y, int z, boolean formed);

    void setMastLit(int x, int y, int z, boolean lit);

    boolean isSkyWorld();

    boolean canSeeSky(int x, int y, int z);

    boolean isRainingAt(int x, int y, int z);

    long dayTime();

    long gameTime();

    boolean powerEnabled();

    long drawPower(long wanted, boolean simulate);

    /** True while the controller keeps the harvesters switched off because power is short. */
    default boolean shed() {
        return false;
    }

    boolean hasPowerSource();

    long givePower(long amount);

    boolean hasPowerTarget();

    ItemStack insertNetwork(ItemStack stack);

    ItemStack insertAdjacent(ItemStack stack);

    void playSound(String key, double x, double y, double z, float volume, float pitch);

    void burst(int x, int y, int z, int kind);

    void sync();

    boolean watched();

    /** Awards the named Star Log milestone to players near this harvester (no-op if unknown). */
    default void awardStarLog(String id) {
        // Default: no world access (tests). Real implementation delegates to StarLog.
    }
}
