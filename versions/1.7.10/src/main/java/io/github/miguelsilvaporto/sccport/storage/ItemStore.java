package io.github.miguelsilvaporto.sccport.storage;

import java.util.Map;

import net.minecraft.item.ItemStack;

/** Something that holds items: a whole network, or a plain list of inventories. */
public interface ItemStore {

    Map<ItemKey, Long> list();

    long count(ItemKey key);

    /** Returns what did not fit, or null. */
    ItemStack insert(ItemStack input, boolean simulate);

    /** Takes up to {@code amount}. Returns null when there is nothing. */
    ItemStack extract(ItemKey key, int amount, boolean simulate);
}
