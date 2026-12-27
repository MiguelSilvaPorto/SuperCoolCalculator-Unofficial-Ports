package io.github.miguelsilvaporto.sccport.tier;

import net.minecraft.block.Block;

/**
 * A placed block that an upgrade stone may replace with a higher tier of the same family.
 * In Super Cool Calculator 1.7.3 the families live in {@code SccRegistry.sameFamily} and the
 * tier in {@code SccRegistry.sharedTierOf}; in the 1.7.10 port a block declares both directly.
 * The Network Cable and Storage Connector deliberately do not implement this: the original has no
 * tier for either of them and refuses their stones with {@code scc.msg.upgrade.wrongblock}.
 */
public interface Upgradable {

    /** Current tier of this placed block. */
    SccTier tier();

    /**
     * The block of the same family at {@code target}, or {@code null} when the family has no such
     * tier. Mirrors {@code SccRegistry.sameFamily(block, tier)}.
     */
    Block upgradedBlock(SccTier target);

    /**
     * Number of stones needed for one placed block. Ordinary blocks use one; a multiblock core
     * can return {@code Multiblock.units(size)}, as the original does for the Big and Huge
     * Calculation Crafters (9 and 25).
     */
    default int upgradeCost() {
        return 1;
    }
}
