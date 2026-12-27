/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Safe inventory slot sync helper for 1.7.10 player containers.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S2FPacketSetSlot;

/** Sends individual player-inventory slot updates when the player has the vanilla inventory open. */
public final class ToolsSync {

    private ToolsSync() {}

    /** Container slot id of a main inventory index (0..35), or -1 when out of range. */
    public static int mainContainerSlot(int invIndex) {
        if (invIndex < 0 || invIndex >= 36) {
            return -1;
        }
        return invIndex < 9 ? 32 + invIndex : 9 + (invIndex - 9);
    }

    /** Container slot id of an armor inventory index (0 boots..3 helmet). */
    public static int armorContainerSlot(int armorIndex) {
        return armorIndex < 0 || armorIndex >= 4 ? -1 : 1 + (3 - armorIndex);
    }

    public static void syncMain(EntityPlayer player, int invIndex) {
        if (!(player instanceof EntityPlayerMP) || player.inventory == null) {
            return;
        }
        int containerSlot = mainContainerSlot(invIndex);
        if (containerSlot < 0) {
            return;
        }
        send((EntityPlayerMP) player, containerSlot, player.inventory.mainInventory[invIndex]);
    }

    public static void syncArmor(EntityPlayer player, int armorIndex) {
        if (!(player instanceof EntityPlayerMP) || player.inventory == null) {
            return;
        }
        int containerSlot = armorContainerSlot(armorIndex);
        if (containerSlot < 0) {
            return;
        }
        send((EntityPlayerMP) player, containerSlot, player.inventory.armorInventory[armorIndex]);
    }

    public static void syncHand(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return;
        }
        syncMain(player, player.inventory.currentItem);
    }

    public static void send(EntityPlayerMP player, int containerSlot, ItemStack stack) {
        if (player == null || player.playerNetServerHandler == null || containerSlot < 0) {
            return;
        }
        if (player.openContainer != player.inventoryContainer) {
            return;
        }
        player.playerNetServerHandler.sendPacket(new S2FPacketSetSlot(0, containerSlot, stack));
    }
}
