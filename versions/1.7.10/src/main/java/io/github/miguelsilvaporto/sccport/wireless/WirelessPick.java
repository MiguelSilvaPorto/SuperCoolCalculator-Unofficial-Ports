/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/WirelessAccess.java (pickFromNetwork, storeHeld).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S09PacketHeldItemChange;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSounds;
import io.github.miguelsilvaporto.sccport.wireless.network.OrderHintMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;

/** The middle mouse button with a wireless terminal: takes the block from the network, in the air stores the hand. */
public final class WirelessPick {

    private WirelessPick() {}

    /**
     * @param order     opens the order window when the network has none
     * @param locked    one bit for every hotbar slot that stays as it is
     * @param keepTools tools never leave the hotbar
     */
    public static void pick(EntityPlayerMP player, ItemStack wanted, boolean order, int locked, boolean keepTools) {
        ItemKey key = ItemKey.of(wanted);
        ItemStack terminal = WirelessAccess.findAny(player);
        if (key == null || terminal == null || player.capabilities.isCreativeMode) {
            return;
        }
        RestockAccess.Context network = RestockAccess.resolve(player, terminal, SccSecurity.Right.TAKE, false);
        if (network == null) {
            return;
        }
        ItemStack taken = network.view.extract(key, wanted.getMaxStackSize(), false);
        if (taken != null && taken.stackSize > 0) {
            if (intoHotbar(player, network.view, taken, locked & 511, keepTools)) {
                TerminalSounds.itemTaken(player);
            } else {
                giveOrDrop(player, network.view.insert(taken, false));
                ItemStack held = player.getCurrentEquippedItem();
                SccNotices.actionBar(
                    player,
                    EnumChatFormatting.GOLD,
                    "scc.msg.wireless.pickfull",
                    name(held == null ? taken : held));
            }
            player.inventoryContainer.detectAndSendChanges();
            return;
        }
        SccNotices.actionBar(player, "scc.msg.wireless.notinstock", name(wanted));
        if (order && terminal.getItem() instanceof WirelessTerminalItem
            && WirelessAccess.open(player, terminal, ((WirelessTerminalItem) terminal.getItem()).crafting())) {
            WirelessNetwork.sendToPlayer(player, new OrderHintMessage(wanted));
        }
    }

    /** Puts the held stack into the network, for a click into the air. */
    public static void storeHeld(EntityPlayerMP player) {
        final ItemStack held = player.getCurrentEquippedItem();
        if (held == null || player.capabilities.isCreativeMode && !player.isSneaking()) {
            return;
        }
        ItemStack terminal = WirelessAccess.find(player, new WirelessAccess.TerminalFilter() {

            @Override
            public boolean accept(ItemStack stack) {
                return stack != held;
            }
        });
        if (terminal == null) {
            boolean own = held.getItem() instanceof WirelessTerminalItem && WirelessLink.read(held) != null;
            SccNotices.actionBar(player, own ? "scc.msg.wireless.inuse" : "scc.msg.wireless.none");
            return;
        }
        RestockAccess.Context network = RestockAccess.resolve(player, terminal, SccSecurity.Right.PUT, false);
        if (network == null) {
            return;
        }
        int before = held.stackSize;
        IChatComponent name = name(held);
        ItemStack left = network.view.insert(held.copy(), false);
        int stored = before - (left == null ? 0 : left.stackSize);
        if (stored <= 0) {
            SccNotices.actionBar(player, EnumChatFormatting.GOLD, "scc.msg.wireless.storefull", name);
            return;
        }
        player.inventory.setInventorySlotContents(player.inventory.currentItem, stored == before ? null : left);
        stored(player, stored);
        SccNotices.actionBar(
            player,
            stored == before ? "scc.msg.wireless.stored" : "scc.msg.wireless.storedpart",
            Integer.valueOf(stored),
            name);
        player.inventoryContainer.detectAndSendChanges();
    }

    private static IChatComponent name(ItemStack stack) {
        return stack.func_151000_E();
    }

    private static void stored(EntityPlayerMP player, int amount) {
        TerminalSounds.itemStored(player);
        io.github.miguelsilvaporto.sccport.cosmos.StarStats.stored(player, amount);
    }

    private static void giveOrDrop(EntityPlayerMP player, ItemStack stack) {
        if (stack != null && stack.stackSize > 0
            && !player.inventory.addItemStackToInventory(stack)
            && stack.stackSize > 0) {
            player.dropPlayerItemWithRandomChoice(stack, false);
        }
    }

    private static boolean intoHotbar(EntityPlayerMP player, NetworkView network, ItemStack stack, int locked,
        boolean keepTools) {
        InventoryPlayer inventory = player.inventory;
        int selected = inventory.currentItem;
        ItemStack held = inventory.getStackInSlot(selected);
        boolean slotLocked = (locked & 1 << selected) != 0;
        boolean keepsHeld = keepTools && keeps(held);
        boolean other = held != null && !same(held, stack);
        if (!(other && (slotLocked || keepsHeld) || slotLocked && held == null)) {
            return intoSelected(player, network, stack);
        }
        for (int slot = 0; slot < 9; slot++) {
            if (slot != selected && (locked & 1 << slot) == 0 && inventory.getStackInSlot(slot) == null) {
                inventory.setInventorySlotContents(slot, stack);
                select(player, slot);
                return true;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            if (slot == selected || (locked & 1 << slot) != 0
                || keepTools && keeps(inventory.getStackInSlot(slot))) {
                continue;
            }
            inventory.currentItem = slot;
            if (intoSelected(player, network, stack)) {
                select(player, slot);
                return true;
            }
            inventory.currentItem = selected;
        }
        for (int slot = 9; slot < 36; slot++) {
            if (inventory.getStackInSlot(slot) != null) {
                continue;
            }
            if (!slotLocked && held != null) {
                inventory.setInventorySlotContents(slot, held);
                inventory.setInventorySlotContents(selected, stack);
            } else {
                inventory.setInventorySlotContents(slot, stack);
                SccNotices.actionBar(player, "scc.msg.wireless.picklocked");
            }
            return true;
        }
        return false;
    }

    /** What was in the hand goes into the network, the rest into the inventory; false when neither has room. */
    private static boolean intoSelected(EntityPlayerMP player, NetworkView network, ItemStack stack) {
        InventoryPlayer inventory = player.inventory;
        int slot = inventory.currentItem;
        ItemStack held = inventory.getStackInSlot(slot);
        if (held == null) {
            inventory.setInventorySlotContents(slot, stack);
            return true;
        }
        if (same(held, stack)) {
            if (!inventory.addItemStackToInventory(stack) && stack.stackSize > 0) {
                giveOrDrop(player, network.insert(stack, false));
            }
            return true;
        }
        boolean mayStore = !(held.getItem() instanceof WirelessTerminalItem)
            && SccSecurity.may(player, network, SccSecurity.Right.PUT);
        ItemStack over = mayStore ? network.insert(held.copy(), true) : held;
        if (over != null && over.stackSize > roomFor(inventory, held, slot)) {
            return false;
        }
        ItemStack left = held.copy();
        inventory.setInventorySlotContents(slot, stack);
        if (mayStore) {
            int before = left.stackSize;
            left = network.insert(left, false);
            int stored = before - (left == null ? 0 : left.stackSize);
            if (stored > 0) {
                stored(player, stored);
            }
        }
        giveOrDrop(player, left);
        return true;
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first.isItemEqual(second) && ItemStack.areItemStackTagsEqual(first, second);
    }

    private static boolean keeps(ItemStack stack) {
        return stack != null && (stack.isItemStackDamageable() || stack.getMaxStackSize() == 1);
    }

    private static void select(EntityPlayerMP player, int slot) {
        player.inventory.currentItem = slot;
        player.playerNetServerHandler.sendPacket(new S09PacketHeldItemChange(slot));
    }

    private static int roomFor(InventoryPlayer inventory, ItemStack stack, int without) {
        int room = 0;
        int most = stack.getMaxStackSize();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack there = slot == without ? null : inventory.getStackInSlot(slot);
            if (slot != without) {
                room += there == null ? most : same(there, stack) ? Math.max(0, most - there.stackSize) : 0;
            }
        }
        return room;
    }
}
