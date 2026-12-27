/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.iface;

import java.util.List;

import net.minecraft.item.ItemStack;

/** Resolves the 1.7.10 Ore Dictionary names of a stack; the default reads Forge's OreDictionary. */
interface OreLookup {

    List<String> namesOf(ItemStack stack);
}
