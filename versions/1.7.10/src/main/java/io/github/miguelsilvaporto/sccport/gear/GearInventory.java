package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;

/**
 * Inventory rules for Stellar Modules, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), ModuleActionPayload.java and ModuleSlots.java: one module item is consumed on
 * install, one is returned on remove, stacks merge up to the item's limit and anything that
 * does not fit is dropped instead of vanishing.
 */
public final class GearInventory {

    private GearInventory() {}

    /** First main-inventory slot containing {@code item}, or -1. */
    public static int find(ItemStack[] main, Item item) {
        if (main == null || item == null) {
            return -1;
        }
        for (int i = 0; i < main.length; i++) {
            ItemStack stack = main[i];
            if (stack != null && stack.stackSize > 0 && stack.getItem() == item) {
                return i;
            }
        }
        return -1;
    }

    public static int count(ItemStack[] main, Item item) {
        if (main == null || item == null) {
            return 0;
        }
        int total = 0;
        for (int i = 0; i < main.length; i++) {
            ItemStack stack = main[i];
            if (stack != null && stack.stackSize > 0 && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    /** Consumes one item from the first matching main-inventory slot. */
    public static boolean consumeOne(ItemStack[] main, Item item) {
        int slot = find(main, item);
        if (slot < 0) {
            return false;
        }
        ItemStack stack = main[slot];
        stack.stackSize--;
        if (stack.stackSize <= 0) {
            main[slot] = null;
        }
        return true;
    }

    /**
     * Adds {@code stack} to the main inventory, stacking up to the item's maximum first and then
     * filling empty slots. Returns the part that did not fit, or null when everything fit. The
     * passed stack is shrunk by what was moved; the returned leftover is a separate copy.
     */
    public static ItemStack giveToMain(ItemStack[] mainInventory, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || mainInventory == null) {
            return stack;
        }
        int max = Math.min(stack.getMaxStackSize(), 64);
        for (int i = 0; i < mainInventory.length && stack.stackSize > 0; i++) {
            ItemStack existing = mainInventory[i];
            if (existing != null && canStack(existing, stack) && existing.stackSize < max) {
                int add = Math.min(stack.stackSize, max - existing.stackSize);
                existing.stackSize += add;
                stack.stackSize -= add;
            }
        }
        for (int i = 0; i < mainInventory.length && stack.stackSize > 0; i++) {
            if (mainInventory[i] == null) {
                int add = Math.min(stack.stackSize, max);
                ItemStack copy = stack.copy();
                copy.stackSize = add;
                mainInventory[i] = copy;
                stack.stackSize -= add;
            }
        }
        if (stack.stackSize <= 0) {
            return null;
        }
        ItemStack leftover = stack.copy();
        return leftover.stackSize > 0 ? leftover : null;
    }

    /**
     * Gives {@code stack} to the player, dropping any remainder at the player's feet. Returns the
     * dropped remainder when the world is unavailable (tests), otherwise null when handled.
     */
    public static ItemStack giveOrDrop(EntityPlayer player, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        if (player == null || player.inventory == null) {
            return stack;
        }
        if (player.worldObj != null) {
            if (PlayerItems.give(player, stack)) {
                return null;
            }
        } else {
            PlayerItems.give(player, stack, false);
        }
        return stack.stackSize > 0 ? stack : null;
    }

    private static boolean canStack(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }
}
