/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Marks the gadgets that carry a charge like Stellar Gear (StarGadgets.isPowered of Super Cool Calculator 1.7.3,
 * MIT, XxRonaldxX), but have no tiers, effects or modules.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.item.ItemStack;

public interface PoweredGadget {

    static boolean is(ItemStack stack) {
        return stack != null && stack.getItem() instanceof PoweredGadget;
    }
}
