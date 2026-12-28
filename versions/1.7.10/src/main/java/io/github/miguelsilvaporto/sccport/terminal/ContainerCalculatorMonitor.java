/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server validation container of the Calculator Monitor window adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/CalculatorMonitorMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/** Empty container (no slots, as the original window) that validates the clicked monitor. */
public class ContainerCalculatorMonitor extends SccContainer {

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final int side;

    public ContainerCalculatorMonitor(EntityPlayer player, World world, int x, int y, int z, int side) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
    }

    public World getWorld() {
        return world;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public int getSide() {
        return side;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        MonitorCell cell = MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.CALCULATOR);
        if (cell == null) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    /** The master state whose report the window shows (the clicked cell acts on the whole wall). */
    public CalculatorMonitorState monitorState() {
        if (world == null) {
            return null;
        }
        MonitorCell master = MonitorAccess.masterCell(world, x, y, z, side);
        if (master == null) {
            return null;
        }
        return MonitorAccess.calculatorState(world, master);
    }
}
