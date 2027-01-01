/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless terminal access and validation adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WirelessAccess.java and NetworkAntennaBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;

/** Server-only rules binding wireless terminal items to loaded Network Antennas. */
public final class WirelessAccess {

    /** Filter used when looking for a terminal item on the player. */
    public interface TerminalFilter {

        boolean accept(ItemStack stack);
    }

    private WirelessAccess() {}

    public static boolean open(EntityPlayer player, ItemStack stack, boolean crafting) {
        if (!(player instanceof EntityPlayerMP) || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        WirelessLink link = WirelessLink.read(stack);
        if (link == null) {
            SccNotices.actionBar(player, "scc.msg.wireless.unlinked");
            return false;
        }
        TileEntityNetworkAntenna antenna = findAntenna(player.worldObj, link);
        if (antenna == null) {
            SccNotices.actionBar(player, "scc.msg.wireless.noantenna");
            return false;
        }
        int dim = player.worldObj.provider.dimensionId;
        if (!antenna.reaches(dim, player.posX, player.posY + 0.5D, player.posZ)) {
            SccNotices.actionBar(player, "scc.msg.wireless.outofrange", Integer.valueOf(antenna.range()));
            return false;
        }
        World antennaWorld = antenna.getWorldObj();
        if (!SccSecurity
            .check(player, antennaWorld, antenna.xCoord, antenna.yCoord, antenna.zCoord, SccSecurity.Right.TAKE)) {
            return false;
        }
        player.openGui(
            TerminalMod.instance,
            crafting ? TerminalMod.GUI_WIRELESS_CRAFTING_TERMINAL : TerminalMod.GUI_WIRELESS_TERMINAL,
            antennaWorld,
            link.x(),
            link.y(),
            link.z());
        try {
            io.github.miguelsilvaporto.sccport.achievement.SccAchievements.awardWireless(player);
            io.github.miguelsilvaporto.sccport.cosmos.StarLog.award(player, "wireless");
        } catch (Throwable ignored) {}
        return true;
    }

    /** Resolves a linked Network Antenna without loading chunks or unloaded dimensions. */
    public static TileEntityNetworkAntenna findAntenna(World currentWorld, WirelessLink link) {
        if (link == null || currentWorld == null || currentWorld.isRemote) {
            return null;
        }
        World world = currentWorld.provider.dimensionId == link.dimension() ? currentWorld
            : DimensionManager.getWorld(link.dimension());
        if (world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(link.x(), link.y(), link.z())) {
            return null;
        }
        Block block = world.getBlock(link.x(), link.y(), link.z());
        if (!(block instanceof BlockNetworkAntenna)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(link.x(), link.y(), link.z());
        return tile instanceof TileEntityNetworkAntenna ? (TileEntityNetworkAntenna) tile : null;
    }

    /** Finds a terminal item in the player's main inventory with a live antenna in range. */
    public static ItemStack findValidTerminalStack(EntityPlayer player, int x, int y, int z, boolean crafting) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote || player.inventory == null) {
            return null;
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (validTerminal(player, stack, x, y, z, crafting)) {
                return stack;
            }
        }
        return null;
    }

    /**
     * True when storing {@code stack} would close the wireless window because no other linked
     * terminal stays in the inventory to keep it open.
     */
    public static boolean keepsWindowOpen(EntityPlayer player, ItemStack stack, int x, int y, int z, boolean crafting) {
        if (player == null || player.inventory == null || !validTerminal(player, stack, x, y, z, crafting)) {
            return false;
        }
        for (ItemStack other : player.inventory.mainInventory) {
            if (other != stack && validTerminal(player, other, x, y, z, crafting)) {
                return false;
            }
        }
        return true;
    }

    private static boolean validTerminal(EntityPlayer player, ItemStack stack, int x, int y, int z, boolean crafting) {
        if (player == null || player.worldObj == null
            || player.worldObj.isRemote
            || stack == null
            || !(stack.getItem() instanceof WirelessTerminalItem)) {
            return false;
        }
        if (((WirelessTerminalItem) stack.getItem()).crafting() != crafting) {
            return false;
        }
        WirelessLink link = WirelessLink.read(stack);
        if (link == null || link.x() != x || link.y() != y || link.z() != z) {
            return false;
        }
        TileEntityNetworkAntenna antenna = findAntenna(player.worldObj, link);
        if (antenna == null) {
            return false;
        }
        return antenna.reaches(player.worldObj.provider.dimensionId, player.posX, player.posY + 0.5D, player.posZ);
    }

    public static WirelessLink findValidLink(EntityPlayer player, int x, int y, int z, boolean crafting) {
        ItemStack stack = findValidTerminalStack(player, x, y, z, crafting);
        return stack == null ? null : WirelessLink.read(stack);
    }

    public static boolean validFor(EntityPlayer player, int x, int y, int z, boolean crafting) {
        return findValidTerminalStack(player, x, y, z, crafting) != null;
    }

    /**
     * Finds a linked wireless terminal in the player's inventory. Works on both sides because it
     * only reads item tags and never looks at the world. A crafting terminal is preferred, as in
     * the original findAny.
     */
    public static ItemStack findAny(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return null;
        }
        ItemStack fallback = null;
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack stack = player.inventory.getStackInSlot(i);
            if (stack == null || !(stack.getItem() instanceof WirelessTerminalItem)
                || WirelessLink.read(stack) == null) {
                continue;
            }
            if (((WirelessTerminalItem) stack.getItem()).crafting()) {
                return stack;
            }
            if (fallback == null) {
                fallback = stack;
            }
        }
        return fallback;
    }

    /** Finds the first linked terminal accepted by {@code filter}, crafting terminal first. */
    public static ItemStack find(EntityPlayer player, TerminalFilter filter) {
        if (player == null || player.inventory == null || filter == null) {
            return null;
        }
        ItemStack fallback = null;
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack stack = player.inventory.getStackInSlot(i);
            if (stack == null || !(stack.getItem() instanceof WirelessTerminalItem)
                || WirelessLink.read(stack) == null
                || !filter.accept(stack)) {
                continue;
            }
            if (((WirelessTerminalItem) stack.getItem()).crafting()) {
                return stack;
            }
            if (fallback == null) {
                fallback = stack;
            }
        }
        return fallback;
    }

    /** The antenna a terminal is linked to, or null when unlinked, gone or unloaded. */
    public static TileEntityNetworkAntenna antenna(EntityPlayer player, ItemStack stack) {
        if (player == null || player.worldObj == null || stack == null) {
            return null;
        }
        return findAntenna(player.worldObj, WirelessLink.read(stack));
    }

    /** Range check from the linked antenna to the player. */
    public static boolean inRange(EntityPlayer player, TileEntityNetworkAntenna antenna) {
        if (player == null || player.worldObj == null || player.worldObj.provider == null || antenna == null) {
            return false;
        }
        return antenna.reaches(player.worldObj.provider.dimensionId, player.posX, player.posY + 0.5D, player.posZ);
    }
}
