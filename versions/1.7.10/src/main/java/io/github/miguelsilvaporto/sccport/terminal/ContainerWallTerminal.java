/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wall terminal panel validation adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/TerminalMenu.java stillValid and WallTerminalBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/** Server container of a Storage Terminal panel (standalone wall block or part of a cable). */
public class ContainerWallTerminal extends ContainerTerminal {

    private final int panelSide;

    /**
     * @param panelSide {@code -1} for a standalone wall panel, or the cable side 0..5 when the
     *                  panel is hosted inside a Network Cable block.
     */
    public ContainerWallTerminal(EntityPlayer player, World world, int x, int y, int z, int panelSide,
        boolean serverSide) {
        super(player, world, x, y, z, serverSide);
        this.panelSide = panelSide;
    }

    public boolean matches(int px, int py, int pz) {
        return getX() == px && getY() == py && getZ() == pz;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        if (!isServerSide()) {
            return true;
        }
        if (p == null || p != terminalPlayer() || terminalWorld() == null || terminalWorld().isRemote) {
            return false;
        }
        World world = terminalWorld();
        if (!world.blockExists(getX(), getY(), getZ())) {
            return false;
        }
        if (p.getDistanceSq(getX() + 0.5D, getY() + 0.5D, getZ() + 0.5D) > 64.0D) {
            return false;
        }
        Block block = world.getBlock(getX(), getY(), getZ());
        if (panelSide >= 0) {
            if (!(block instanceof BlockCable)) {
                return false;
            }
            TileEntity tile = world.getTileEntity(getX(), getY(), getZ());
            if (!(tile instanceof TileEntityCable)) {
                return false;
            }
            TerminalPanelState panel = ((TileEntityCable) tile).getPanel(panelSide);
            return panel != null && !panel.crafting();
        }
        if (!(block instanceof BlockTerminalPanel) || ((BlockTerminalPanel) block).crafting()) {
            return false;
        }
        TileEntity tile = world.getTileEntity(getX(), getY(), getZ());
        return tile instanceof TileEntityTerminalPanel && !((TileEntityTerminalPanel) tile).crafting();
    }
}
