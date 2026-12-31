/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Upgrade insertion/removal messages and rules adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/NetworkAntennaBlock.java and WirelessTransmitterBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;

/** Shared upgrade item interactions of the Network Antenna and Wireless Transmitter. */
final class WirelessUpgradeUse {

    static final int RANGE = 0;
    static final int INFINITE = 1;
    static final int DIMENSIONAL = 2;

    private WirelessUpgradeUse() {}

    static int upgradeKind(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return -1;
        }
        if (stack.getItem() == TierItems.RANGE_UPGRADE) {
            return RANGE;
        }
        if (stack.getItem() == TierItems.INFINITE_RANGE_UPGRADE) {
            return INFINITE;
        }
        if (stack.getItem() == TierItems.DIMENSIONAL_UPGRADE) {
            return DIMENSIONAL;
        }
        return -1;
    }

    static boolean isUpgrade(ItemStack stack) {
        return upgradeKind(stack) >= 0;
    }

    static void applyUpgrade(EntityPlayer player, ItemStack held, int kind, WirelessRange range, Runnable changed) {
        boolean added;
        if (kind == RANGE) {
            added = range.addRangeUpgrade();
        } else if (kind == INFINITE) {
            added = range.addInfiniteUpgrade();
        } else if (kind == DIMENSIONAL) {
            added = range.addDimensionalUpgrade();
        } else {
            added = false;
        }
        if (!added) {
            SccNotices.actionBar(player, "scc.msg.antenna.full");
            return;
        }
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            PlayerItems.changed(player);
            if (player instanceof net.minecraft.entity.player.EntityPlayerMP
                && ((net.minecraft.entity.player.EntityPlayerMP) player).playerNetServerHandler != null) {
                ((net.minecraft.entity.player.EntityPlayerMP) player).updateHeldItem();
            }
        }
        changed.run();
    }

    static void takeAll(EntityPlayer player, WirelessRange range, Runnable changed) {
        int ranges = range.takeRangeUpgrades();
        boolean dimensional = range.takeDimensionalUpgrade();
        boolean infinite = range.takeInfiniteUpgrade();
        boolean changedSomething = ranges > 0 || dimensional || infinite;
        if (ranges > 0) {
            give(player, new ItemStack(TierItems.RANGE_UPGRADE, ranges));
        }
        if (infinite) {
            give(player, new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1));
        }
        if (dimensional) {
            give(player, new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1));
        }
        if (changedSomething) {
            changed.run();
        }
    }

    static void give(EntityPlayer player, ItemStack stack) {
        PlayerItems.give(player, stack);
    }

    static IChatComponent rangeText(WirelessRange range) {
        if (range.dimensional()) {
            return new ChatComponentTranslation("scc.msg.antenna.anywhere");
        }
        if (range.infinite()) {
            return new ChatComponentTranslation("scc.msg.antenna.dimension");
        }
        return io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(range.range());
    }

    static void tellAntennaStatus(EntityPlayer player, WirelessRange range) {
        SccNotices.actionBar(
            player,
            new ChatComponentTranslation(
                "scc.msg.antenna.info",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(range.rangeUpgrades()),
                rangeText(range)));
    }

    static void tellTransmitterStatus(EntityPlayer player, WirelessRange range, int receivers) {
        SccNotices.actionBar(
            player,
            new ChatComponentTranslation(
                "scc.msg.transmitter.info",
                rangeText(range),
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(receivers)));
    }
}
