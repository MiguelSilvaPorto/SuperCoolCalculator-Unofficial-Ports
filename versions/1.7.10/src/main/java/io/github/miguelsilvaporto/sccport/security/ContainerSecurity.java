/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Security Terminal container validation adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/SecurityTerminalBlock.java and network/SecurityViewPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/** Empty menu of the Security Terminal; holds the position, side and server-side validation. */
public class ContainerSecurity extends Container {

    private final EntityPlayer player;
    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final int side;
    private final boolean serverSide;

    public ContainerSecurity(EntityPlayer player, World world, int x, int y, int z, int side, boolean serverSide) {
        this.player = player;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.serverSide = serverSide;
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

    public World getWorld() {
        return world;
    }

    public boolean isServerSide() {
        return serverSide;
    }

    public boolean matches(int px, int py, int pz, int pside) {
        return x == px && y == py && z == pz && side == pside;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        if (p != player || world == null || p.worldObj != world || !world.blockExists(x, y, z)) {
            return false;
        }
        if (p.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > SccSecurity.REACH * SccSecurity.REACH) {
            return false;
        }
        return isTerminal(world, x, y, z, side);
    }

    public static boolean isTerminal(World world, int x, int y, int z, int side) {
        if (world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        if (side < 0) {
            return world.getBlock(x, y, z) instanceof BlockSecurityTerminal;
        }
        if (side > 5 || !(world.getBlock(x, y, z) instanceof BlockCable)) {
            return false;
        }
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null) {
            return false;
        }
        TerminalPanelState panel = cable.getPanel(side);
        return panel != null && panel.security();
    }

    @Override
    public void onContainerClosed(EntityPlayer p) {
        super.onContainerClosed(p);
    }

    /** Only a server player may use the actions of the Security Terminal. */
    public static boolean isServerPlayer(EntityPlayer player) {
        return player instanceof EntityPlayerMP;
    }
}
