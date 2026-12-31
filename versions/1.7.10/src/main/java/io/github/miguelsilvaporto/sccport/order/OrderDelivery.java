/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Homeless order output delivery adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/CraftOrders.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Hands items returned by a failed or partially rolled back execution to the player: as much as
 * fits into the main inventory, everything else is dropped at the player. Nothing is discarded.
 */
public final class OrderDelivery {

    public interface DropSink {

        void drop(ItemStack stack);
    }

    private OrderDelivery() {}

    /** Delivers every item either into the inventory or to the drop sink. */
    public static void deliver(IInventory inventory, Map<ItemKey, Long> items, DropSink drop) {
        if (items == null || items.isEmpty()) {
            return;
        }
        java.util.List<IInventory> inventories = inventory == null ? Collections.<IInventory>emptyList()
            : Collections.singletonList(inventory);
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long amountValue = entry.getValue();
            if (key == null || amountValue == null || amountValue.longValue() <= 0L) {
                continue;
            }
            long remaining = amountValue.longValue();
            ItemStack prototype = key.toStack(1);
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                maxStack = 64;
            }
            while (remaining > 0L) {
                int size = (int) Math.min(maxStack, remaining);
                remaining -= size;
                ItemStack stack = key.toStack(size);
                ItemStack left = inventories.isEmpty() ? stack : StorageLogic.insert(inventories, stack, false);
                if (left != null && left.stackSize > 0) {
                    if (drop != null) {
                        drop.drop(left.copy());
                    }
                }
            }
        }
        if (inventory != null) {
            inventory.markDirty();
        }
    }

    /** Drop sink spawning leftovers at the player's position in the world. */
    public static DropSink atPlayer(final EntityPlayer player) {
        return new PlayerDropSink(player);
    }

    /** Named sink so a successful direct order can find the player and the terminal position. */
    public static final class PlayerDropSink implements DropSink {

        private final EntityPlayer player;

        public PlayerDropSink(EntityPlayer player) {
            this.player = player;
        }

        public EntityPlayer player() {
            return player;
        }

        @Override
        public void drop(ItemStack stack) {
            if (player == null || stack == null || stack.stackSize <= 0) {
                return;
            }
            if (player.worldObj == null) {
                return;
            }
            PlayerItems.give(player, stack);
        }
    }

    /** Production path: main inventory of the player and drops at the player's position. */
    public static void deliverToPlayer(EntityPlayer player, Map<ItemKey, Long> items) {
        if (player == null || items == null || items.isEmpty()) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long amountValue = entry.getValue();
            if (key == null || amountValue == null || amountValue.longValue() <= 0L) {
                continue;
            }
            long remaining = amountValue.longValue();
            ItemStack prototype = key.toStack(1);
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                maxStack = 64;
            }
            while (remaining > 0L) {
                int size = (int) Math.min(maxStack, remaining);
                remaining -= size;
                PlayerItems.give(player, key.toStack(size));
            }
        }
    }
}
