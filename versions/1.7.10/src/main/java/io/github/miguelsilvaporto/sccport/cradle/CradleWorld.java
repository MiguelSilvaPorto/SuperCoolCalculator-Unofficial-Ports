/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Narrow seam over the world for the Stellar Cradle logic, like the Sky Harvester seam.
 * The game uses {@link CradleWorldImpl}; tests use an in-memory world.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Everything {@link CradleCore} needs from the world. No method may load a chunk: the real
 * implementation checks {@code World.blockExists} before every block or tile lookup.
 */
public interface CradleWorld {

    /** Result of one structure survey; {@code known == false} when a required chunk is unloaded. */
    final class Formation {

        private final boolean known;
        private final boolean formed;
        private final boolean clear;
        private final boolean blocked;
        private final int missingDecks;
        private final int missingPillars;

        private Formation(boolean known, boolean formed, boolean clear, boolean blocked, int missingDecks,
            int missingPillars) {
            this.known = known;
            this.formed = formed;
            this.clear = clear;
            this.blocked = blocked;
            this.missingDecks = Math.max(0, missingDecks);
            this.missingPillars = Math.max(0, missingPillars);
        }

        public static Formation unknown() {
            return new Formation(false, false, false, false, 0, 0);
        }

        public static Formation of(boolean formed, boolean clear, int missingDecks, int missingPillars,
            boolean blocked) {
            return new Formation(true, formed, clear, blocked, missingDecks, missingPillars);
        }

        public boolean known() {
            return known;
        }

        public boolean formed() {
            return formed;
        }

        public boolean clear() {
            return clear;
        }

        public boolean blocked() {
            return blocked;
        }

        public int missingDecks() {
            return missingDecks;
        }

        public int missingPillars() {
            return missingPillars;
        }
    }

    boolean blockLoaded(int x, int y, int z);

    long gameTime();

    long dayTime();

    int moonPhase();

    boolean powerEnabled();

    /** Surveys the multiblock without loading chunks. */
    Formation survey();

    /** Sets or clears the formed metadata of the core and its parts. */
    void applyFormed(boolean formed);

    void invalidateNetwork();

    void sync();

    /** Updates the redstone metadata and notifies neighbours when the dying state changed. */
    void updateRedstone(boolean dying);

    void playSound(String key, double x, double y, double z, float volume, float pitch);

    void burstAt(double x, double y, double z, int kind);

    void dropItem(double x, double y, double z, ItemStack stack);

    /** Destroys the coil/obelisk part at the offset, dropping it. Checks the block type. */
    void destroyPart(int dx, int dy, int dz);

    /** Creates the failed-supernova explosion (only called when cradleBlast is on). */
    void explode();

    void log(String area, String message);

    /** Awards the named Star Log milestone to players near this cradle (no-op if unknown). */
    default void awardStarLog(String id) {
        // Default: no world access (tests). Real implementation delegates to StarLog.
    }

    // ------------------------------------------------------------------ network

    boolean hasNetwork();

    boolean networkOnline();

    boolean hasPowerSource();

    long drawPower(long wanted, boolean simulate);

    long givePower(long amount);

    /** Sends power to adjacent non-SCC energy receivers; returns the accepted FE. */
    long pushOut(long amount);

    long powerStored();

    /** First controller position hashed with the dimension, or 0 when there is no controller. */
    long networkKey();

    /** Loaded cradle cores of the same world, for interference and black hole merging. */
    List<CradleCore> loadedCradles();

    boolean isFluidItem(Item item);

    long drainFluid(Item containerItem, long amountMb, boolean simulate);

    /** Extracts up to {@code max} of the item (any damage/NBT variant); null when none. */
    ItemStack extractNetwork(Item item, int max);

    long countNetworkItem(Item item);

    /** Inserts a stack; returns the remainder or null when everything fit. */
    ItemStack insertNetwork(ItemStack stack);

    boolean orderBusy(Item item);

    boolean orderItem(Item item, int amount);
}
