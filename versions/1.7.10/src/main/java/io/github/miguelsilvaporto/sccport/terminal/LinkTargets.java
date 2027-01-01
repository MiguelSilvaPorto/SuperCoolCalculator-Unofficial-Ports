/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item linking of the Network Antenna window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/LinkTargets.java. Only wireless terminals can link in 1.7.10; AE2 and
 * the original's gadget bridge do not belong to this scope.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

/** What the Network Antenna window can bind to its network. */
public final class LinkTargets {

    private LinkTargets() {}

    public static boolean canLink(ItemStack stack) {
        return stack != null && stack.getItem() instanceof WirelessTerminalItem;
    }

    public static boolean link(ItemStack stack, World world, int x, int y, int z) {
        if (!canLink(stack) || world == null || world.provider == null) {
            return false;
        }
        WirelessLink.write(stack, x, y, z, world.provider.dimensionId);
        return true;
    }

    public static boolean unlink(ItemStack stack) {
        if (!canLink(stack)) {
            return false;
        }
        WirelessLink.clear(stack);
        return true;
    }
}
