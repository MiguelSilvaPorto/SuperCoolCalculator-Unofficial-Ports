/*
 * Part of Super Cool Calculator (Unofficial Port).
 * CoFH-typed rod access; only loaded after SocketCompat confirmed CoFH is present.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cofh.api.energy.IEnergyContainerItem;

/** Direct CoFH IEnergyContainerItem reads, isolated from the common tile entity. */
final class SocketRodAccess {

    private SocketRodAccess() {}

    static boolean isRod(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        return stack.getItem() instanceof IEnergyContainerItem && capacity(stack) > 0L;
    }

    static long capacity(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof IEnergyContainerItem)) {
            return 0L;
        }
        try {
            return Math.max(0L, ((IEnergyContainerItem) stack.getItem()).getMaxEnergyStored(stack));
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    static int color(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return SocketRods.FALLBACK_COLOR;
        }
        Item item = stack.getItem();
        try {
            EnumRarity rarity = item.getRarity(stack);
            if (rarity == EnumRarity.uncommon) {
                return 0xFFFF55;
            }
            if (rarity == EnumRarity.rare) {
                return 0x55FFFF;
            }
            if (rarity == EnumRarity.epic) {
                return 0xFF55FF;
            }
        } catch (Throwable ignored) {
            // Fall back below.
        }
        return SocketRods.FALLBACK_COLOR;
    }
}
