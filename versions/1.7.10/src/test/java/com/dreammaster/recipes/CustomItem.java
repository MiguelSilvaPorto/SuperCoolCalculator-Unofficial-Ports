package com.dreammaster.recipes;

import net.minecraft.item.ItemStack;

/** Test double of DreamMaster's CustomItem interface; only getStack is used by the adapter. */
public interface CustomItem {

    ItemStack getStack();

    boolean matches(ItemStack stack);
}
