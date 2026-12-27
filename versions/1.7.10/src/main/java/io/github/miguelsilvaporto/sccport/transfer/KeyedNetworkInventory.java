/*
 * Part of Super Cool Calculator (Unofficial Port).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.item.ItemStack;

/**
 * A network inventory whose slots may move or hold more than one stack can show, such as a vault: emptying one kind
 * moves all later kinds one slot forward. A planned change is therefore given as the difference between what the plan
 * saw and what it wants, and applied to the kind of item, never to a slot number alone.
 */
public interface KeyedNetworkInventory {

    /**
     * Applies the difference between {@code seen} and {@code wanted}. Either everything of it happens, or nothing
     * and an IllegalStateException is thrown.
     */
    void applyDifference(int slot, ItemStack seen, ItemStack wanted);

    /** Takes back an {@link #applyDifference} that worked; directions and filters are not asked again. */
    void undoDifference(int slot, ItemStack seen, ItemStack wanted);
}
