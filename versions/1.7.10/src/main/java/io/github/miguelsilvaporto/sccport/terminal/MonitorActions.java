/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage monitor drawer interaction and crafting monitor report adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/StorageMonitorBlock.java,
 * StorageMonitorBlockEntity.java (handOut, takeIn, watched key) and CraftingMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Server side actions of the Storage Monitor and Crafting Monitor panels. */
public final class MonitorActions {

    private MonitorActions() {}

    public static boolean useStorage(World world, EntityPlayer player, StorageMonitorState state, int x, int y, int z,
        Runnable changed) {
        if (world == null || player == null || state == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null) {
            if (player.isSneaking()) {
                if (state.hasWatched()) {
                    state.clear();
                    tell(player, "scc.msg.monitor.cleared");
                    mark(changed);
                } else {
                    tell(player, "scc.msg.monitor.no_watch");
                }
                return true;
            }
            ItemStack watched = state.watched();
            if (watched == null) {
                tell(player, "scc.msg.monitor.no_watch");
                return true;
            }
            ItemKey key = ItemKey.of(watched);
            ItemStack taken = view == null || key == null ? null : view.extract(key, 1, false);
            if (taken == null || taken.getItem() == null || taken.stackSize <= 0) {
                tell(player, "scc.msg.monitor.empty", displayName(watched));
                return true;
            }
            if (taken.stackSize > 1) {
                taken.stackSize = 1;
            }
            give(player, taken);
            tell(player, "scc.msg.monitor.taken", displayName(taken));
            return true;
        }
        if (held.getItem() == null) {
            return true;
        }
        ItemStack prototype = held.copy();
        prototype.stackSize = 1;
        String name = displayName(held);
        if (player.isSneaking()) {
            ItemKey heldKey = ItemKey.of(held);
            int stored = 0;
            for (int slot = 0; slot < player.inventory.mainInventory.length; slot++) {
                ItemStack stack = player.inventory.mainInventory[slot];
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                if (!heldKey.equals(ItemKey.of(stack))) {
                    continue;
                }
                ItemStack remainder = view == null ? stack.copy() : view.insert(stack.copy(), false);
                int accepted = stack.stackSize - (remainder == null ? 0 : remainder.stackSize);
                if (accepted <= 0) {
                    continue;
                }
                stored += accepted;
                if (remainder == null || remainder.stackSize <= 0 || remainder.getItem() == null) {
                    player.inventory.setInventorySlotContents(slot, null);
                } else {
                    remainder.stackSize = Math.max(0, stack.stackSize - accepted);
                    player.inventory.setInventorySlotContents(slot, remainder.stackSize <= 0 ? null : remainder);
                }
            }
            if (stored > 0) {
                if (!state.hasWatched()) {
                    state.setWatched(prototype);
                    mark(changed);
                }
                player.inventory.markDirty();
                updateHeld(player);
                tell(player, "scc.msg.monitor.stored", Integer.valueOf(stored), name);
            } else {
                tell(player, "scc.msg.monitor.full", name);
            }
            return true;
        }
        ItemStack inserted = view == null ? held.copy() : view.insert(held.copy(), false);
        int accepted = held.stackSize - (inserted == null ? 0 : inserted.stackSize);
        if (accepted > 0) {
            if (inserted == null || inserted.stackSize <= 0 || inserted.getItem() == null) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            } else {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, inserted);
            }
            if (!state.hasWatched()) {
                state.setWatched(prototype);
                mark(changed);
            }
            player.inventory.markDirty();
            updateHeld(player);
            if (inserted == null || inserted.stackSize <= 0) {
                tell(player, "scc.msg.monitor.stored", Integer.valueOf(accepted), name);
            } else {
                tell(player, "scc.msg.monitor.stored_part", Integer.valueOf(accepted), name);
            }
        } else {
            tell(player, "scc.msg.monitor.full", name);
        }
        return true;
    }

    /** Crafting Monitor report: live network stock plus the running crafter jobs. */
    public static boolean report(World world, EntityPlayer player, int x, int y, int z) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null) {
            tell(player, "scc.msg.monitor.no_network");
            return true;
        }
        player.addChatMessage(new net.minecraft.util.ChatComponentTranslation("scc.gui.craftmon.title"));
        long kinds = 0L;
        long total = 0L;
        Map<ItemKey, Long> list = view.list();
        for (Long amount : list.values()) {
            if (amount != null && amount.longValue() > 0L) {
                kinds++;
                total += amount.longValue();
            }
        }
        tell(
            player,
            "scc.msg.monitor.report",
            Long.valueOf(kinds),
            Long.valueOf(total),
            Integer.valueOf(
                view.storages()
                    .size()));
        java.util.List<CrafterJobView> jobs = CrafterNetwork.runningJobs(world, view);
        if (world.blockExists(x, y, z)) {
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityMonitor) {
                ((TileEntityMonitor) tile).setJobLines(MonitorLines.lines(jobs, MonitorLines.MAX_LINES));
            }
        }
        if (jobs.isEmpty()) {
            tell(player, "scc.craftmon.none");
        } else {
            for (CrafterJobView job : jobs) {
                player.addChatMessage(new net.minecraft.util.ChatComponentText(MonitorLines.line(job)));
            }
        }
        return true;
    }

    private static void mark(Runnable changed) {
        if (changed != null) {
            changed.run();
        }
    }

    private static void updateHeld(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).updateHeldItem();
        }
    }

    private static void tell(EntityPlayer player, String key, Object... args) {
        player.addChatMessage(new ChatComponentTranslation(key, args));
    }

    private static String displayName(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "";
        }
        return stack.getDisplayName();
    }

    private static void give(EntityPlayer player, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        if (!player.inventory.addItemStackToInventory(stack)) {
            player.dropPlayerItemWithRandomChoice(stack, false);
        }
        player.inventory.markDirty();
        updateHeld(player);
    }
}
