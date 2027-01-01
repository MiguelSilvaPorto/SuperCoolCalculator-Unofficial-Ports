/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GUI ids of the terminal additions (FML scopes ids per mod id, so these do not collide with
 * SccPort's own ids in scc_unofficial).
 */
package io.github.miguelsilvaporto.sccport.terminal;

import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Server side container validation for all terminal addition GUI ids. */
public final class TerminalGuiHandler implements IGuiHandler {

    public static final int GUI_CRAFTING_TERMINAL = 0;
    public static final int GUI_WALL_TERMINAL_BASE = 1;
    public static final int GUI_WALL_CRAFTING_TERMINAL_BASE = 7;
    public static final int GUI_WALL_TERMINAL = 13;
    public static final int GUI_WALL_CRAFTING_TERMINAL = 14;
    public static final int GUI_WIRELESS_TERMINAL = 15;
    public static final int GUI_WIRELESS_CRAFTING_TERMINAL = 16;
    // High ids keep clear of the terminal/crafting-monitor ids owned by the other monitor task.
    public static final int GUI_RESTOCK = 17;
    public static final int GUI_NETWORK_ANTENNA = 18;
    public static final int GUI_CALCULATOR_MONITOR = 30;
    public static final int GUI_CALCULATOR_MONITOR_BASE = 31;

    private static boolean registered;

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        NetworkRegistry.INSTANCE.registerGuiHandler(TerminalMod.instance, new TerminalGuiHandler());
    }

    @Override
    public Object getServerGuiElement(int id, net.minecraft.entity.player.EntityPlayer player,
        net.minecraft.world.World world, int x, int y, int z) {
        if (player == null || world == null
            || world.isRemote
            || !(player instanceof net.minecraft.entity.player.EntityPlayerMP)) {
            return null;
        }
        if (id == GUI_CRAFTING_TERMINAL) {
            if (!validBlock(world, x, y, z) || !(world.getBlock(x, y, z) instanceof BlockCraftingTerminal)) {
                return null;
            }
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityCraftingTerminal)) {
                return null;
            }
            if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
                return null;
            }
            return ContainerCraftingTerminal.forBlock(player, world, x, y, z, true);
        }
        if (id == GUI_WALL_TERMINAL || id == GUI_WALL_CRAFTING_TERMINAL) {
            boolean crafting = id == GUI_WALL_CRAFTING_TERMINAL;
            if (!validBlock(world, x, y, z)) {
                return null;
            }
            if (!(world.getBlock(x, y, z) instanceof BlockTerminalPanel)
                || ((BlockTerminalPanel) world.getBlock(x, y, z)).crafting() != crafting) {
                return null;
            }
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityTerminalPanel)) {
                return null;
            }
            if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
                return null;
            }
            return crafting ? ContainerCraftingTerminal.forPanel(player, world, x, y, z, -1, true)
                : new ContainerWallTerminal(player, world, x, y, z, -1, true);
        }
        int cableSide = id >= GUI_WALL_TERMINAL_BASE && id < GUI_WALL_TERMINAL_BASE + 6 ? id - GUI_WALL_TERMINAL_BASE
            : id >= GUI_WALL_CRAFTING_TERMINAL_BASE && id < GUI_WALL_CRAFTING_TERMINAL_BASE + 6
                ? id - GUI_WALL_CRAFTING_TERMINAL_BASE
                : -1;
        if (cableSide >= 0) {
            boolean crafting = id >= GUI_WALL_CRAFTING_TERMINAL_BASE;
            if (!validBlock(world, x, y, z) || !(world.getBlock(x, y, z) instanceof BlockCable)) {
                return null;
            }
            if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            if (cable == null) {
                return null;
            }
            TerminalPanelState panel = cable.getPanel(cableSide);
            if (panel == null || panel.crafting() != crafting) {
                return null;
            }
            if (crafting && panel.gridState() == null) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
                return null;
            }
            return crafting ? ContainerCraftingTerminal.forPanel(player, world, x, y, z, cableSide, true)
                : new ContainerWallTerminal(player, world, x, y, z, cableSide, true);
        }
        if (id == GUI_WIRELESS_TERMINAL || id == GUI_WIRELESS_CRAFTING_TERMINAL) {
            boolean crafting = id == GUI_WIRELESS_CRAFTING_TERMINAL;
            if (io.github.miguelsilvaporto.sccport.wireless.WirelessAccess
                .findValidTerminalStack(player, x, y, z, crafting) == null) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
                return null;
            }
            return crafting ? ContainerCraftingTerminal.forWireless(player, world, x, y, z, true)
                : ContainerWirelessTerminal.forWireless(player, world, x, y, z, false, true);
        }
        if (id == GUI_RESTOCK) {
            if (io.github.miguelsilvaporto.sccport.wireless.WirelessAccess.findAny(player) == null) {
                return null;
            }
            return new ContainerRestock(player.inventory);
        }
        if (id == GUI_NETWORK_ANTENNA) {
            if (!validBlock(world, x, y, z) || !(world.getTileEntity(x, y, z) instanceof TileEntityNetworkAntenna)) {
                return null;
            }
            if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                return null;
            }
            return new ContainerNetworkAntenna(player.inventory, world, x, y, z);
        }
        if (id == GUI_CALCULATOR_MONITOR) {
            if (!validBlock(world, x, y, z) || player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            if (MonitorAccess.cellAt(world, x, y, z, -1, MonitorKind.CALCULATOR) == null) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
                return null;
            }
            return new ContainerCalculatorMonitor(player, world, x, y, z, -1);
        }
        if (id >= GUI_CALCULATOR_MONITOR_BASE && id < GUI_CALCULATOR_MONITOR_BASE + 6) {
            int side = id - GUI_CALCULATOR_MONITOR_BASE;
            if (!validBlock(world, x, y, z) || player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            if (MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.CALCULATOR) == null) {
                return null;
            }
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
                return null;
            }
            return new ContainerCalculatorMonitor(player, world, x, y, z, side);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, net.minecraft.entity.player.EntityPlayer player,
        net.minecraft.world.World world, int x, int y, int z) {
        return TerminalMod.proxy.getClientGuiElement(id, player, world, x, y, z);
    }

    private static boolean validBlock(net.minecraft.world.World world, int x, int y, int z) {
        return world.blockExists(x, y, z);
    }
}
