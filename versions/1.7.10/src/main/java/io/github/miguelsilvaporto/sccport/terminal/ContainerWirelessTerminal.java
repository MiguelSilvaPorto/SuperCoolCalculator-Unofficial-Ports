/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless Terminal container validation adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WirelessTerminalMenu.java stillValid.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

/** Server container of a Wireless Terminal (the non-crafting one). */
public class ContainerWirelessTerminal extends ContainerTerminal {

    private final boolean crafting;
    private WirelessLink link;

    public ContainerWirelessTerminal(EntityPlayer player, World world, int x, int y, int z, boolean crafting,
        boolean serverSide) {
        super(player, world, x, y, z, serverSide);
        this.crafting = crafting;
        if (serverSide && player != null) {
            this.link = WirelessAccess.findValidLink(player, x, y, z, crafting);
        }
    }

    public static ContainerWirelessTerminal forWireless(EntityPlayer player, World world, int x, int y, int z,
        boolean crafting, boolean serverSide) {
        return new ContainerWirelessTerminal(player, world, x, y, z, crafting, serverSide);
    }

    public boolean matches(int px, int py, int pz) {
        return getX() == px && getY() == py && getZ() == pz;
    }

    public boolean crafting() {
        return crafting;
    }

    public WirelessLink link() {
        return link;
    }

    private boolean stillValid(EntityPlayer player) {
        if (player == null || player != terminalPlayer()) {
            return false;
        }
        ItemStack stack = WirelessAccess.findValidTerminalStack(player, getX(), getY(), getZ(), crafting);
        return stack != null && stack.getItem() instanceof WirelessTerminalItem;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        if (!isServerSide()) {
            return true;
        }
        if (terminalWorld() == null || terminalWorld().isRemote) {
            return false;
        }
        if (!stillValid(p)) {
            return false;
        }
        link = WirelessAccess.findValidLink(p, getX(), getY(), getZ(), crafting);
        return link != null;
    }
}
