/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GUI handler of the scc_tools package (own namespace: 0 paper-doll pocket, 1 energizing socket).
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;

/** Opens the pocket and socket containers and hands the client side to the proxy. */
public class ToolsGuiHandler implements IGuiHandler {

    public static final int GUI_POCKET = 0;
    public static final int GUI_SOCKET = 1;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null || world.isRemote) {
            return null;
        }
        if (id == GUI_POCKET) {
            if (!(player.inventory instanceof InventoryPlayer)) {
                return null;
            }
            ItemStack pocket = StellarPocket.pocketForContainer(player, x);
            if (pocket == null) {
                return null;
            }
            return new ContainerPocket(player.inventory, pocket, x);
        }
        if (id == GUI_SOCKET) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityEnergizingSocket)) {
                return null;
            }
            return new ContainerEnergizingSocket(
                player.inventory,
                (TileEntityEnergizingSocket) tile,
                world,
                x,
                y,
                z);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return ToolsMod.proxy == null ? null : ToolsMod.proxy.getClientGuiElement(id, player, world, x, y, z);
    }
}
