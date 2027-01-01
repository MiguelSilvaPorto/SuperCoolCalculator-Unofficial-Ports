/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Store-my-inventory rule adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/TerminalMenu.java storeInventory.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Locale;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

/**
 * Moves the player's main inventory (hotbar stays) into the network, keeping whatever does not
 * fit. Wireless terminals stay with the player so a wireless window is never closed by storing.
 */
public final class TerminalInventoryStore {

    /** Main inventory slots of a 1.7.10 player: 0..8 are the hotbar, 9..35 the main inventory. */
    public static final int FIRST_MAIN = 9;
    public static final int LAST_MAIN = 35;

    public static final class Result {

        public final long stored;
        public final long left;

        Result(long stored, long left) {
            this.stored = stored;
            this.left = left;
        }
    }

    private TerminalInventoryStore() {}

    /** Inserts the main inventory into the network; every item either moves or stays in its slot. */
    public static Result store(InventoryPlayer inventory, ItemStore network) {
        if (inventory == null || inventory.mainInventory == null || network == null) {
            return new Result(0L, 0L);
        }
        long stored = 0L;
        long left = 0L;
        int last = Math.min(LAST_MAIN, inventory.mainInventory.length - 1);
        for (int slot = FIRST_MAIN; slot <= last; slot++) {
            ItemStack stack = inventory.mainInventory[slot];
            if (stack == null || stack.getItem() == null
                || stack.stackSize <= 0
                || stack.getItem() instanceof WirelessTerminalItem) {
                continue;
            }
            ItemStack offered = stack.copy();
            int before = offered.stackSize;
            ItemStack rest = network.insert(offered, false);
            int remaining = validCount(rest) ? rest.stackSize : 0;
            int moved = before - remaining;
            if (moved > 0) {
                stored += moved;
            }
            if (remaining > 0) {
                left += remaining;
                inventory.mainInventory[slot] = rest;
            } else {
                inventory.mainInventory[slot] = null;
            }
        }
        if (stored > 0L) {
            inventory.markDirty();
        }
        return new Result(stored, left);
    }

    private static boolean validCount(ItemStack stack) {
        return stack != null && stack.getItem() != null && stack.stackSize > 0;
    }

    /** Runs the store and tells the player how many items moved, as the original button does. */
    public static Result storeAndTell(EntityPlayerMP player, ItemStore network) {
        if (player == null || player.inventory == null) {
            return new Result(0L, 0L);
        }
        Result result = store(player.inventory, network);
        if (result.stored == 0L && result.left == 0L) {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.storeinv.empty"));
            return result;
        }
        if (result.stored > 0L) {
            TerminalSounds.itemStored(player);
            io.github.miguelsilvaporto.sccport.cosmos.StarStats.stored(player, result.stored);
        }
        if (result.left > 0L) {
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.msg.storeinv.full",
                    Long.toString(result.stored),
                    Long.toString(result.left)));
        } else {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.storeinv.done", Long.toString(result.stored)));
        }
        itemUpdate(player);
        return result;
    }

    private static void itemUpdate(EntityPlayerMP player) {
        if (player.inventoryContainer != null) {
            player.inventoryContainer.detectAndSendChanges();
        }
        player.updateHeldItem();
    }

    /** Full number text with thousands separators, as shown in chat messages. */
    public static String grouped(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
