package io.github.miguelsilvaporto.sccport.controller;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Maps an upgrade step tier to the single-step upgrade stone item of SCC 1.7.3
 * ({@code TierUpgrades.stepStone}): BASIC → Basic-to-Red-Dwarf, RED_DWARF → Red-Dwarf-to-Yellow-Star,
 * and so on. The controller always upgrades one tier per step, never with the shortcut items.
 */
public interface TierStones {

    /** Stone that raises a block from {@code stepTier} to the next tier, or null if absent. */
    ItemKey stoneFor(ControllerTier stepTier);
}
