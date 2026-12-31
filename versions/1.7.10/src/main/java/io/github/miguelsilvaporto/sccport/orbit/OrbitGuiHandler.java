/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GUI handler of the Constellation Pedestal window (own mod namespace, id 0).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.orbit.client.GuiConstellationPedestal;

public final class OrbitGuiHandler implements IGuiHandler {

    public static final int GUI_PEDESTAL = 0;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != GUI_PEDESTAL || player == null || world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityConstellationPedestal)) {
            return null;
        }
        if (!((TileEntityConstellationPedestal) tile).isUseableByPlayer(player)) {
            return null;
        }
        return new ContainerConstellationPedestal(player, world, x, y, z);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != GUI_PEDESTAL || player == null || world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        if (!(world.getBlock(x, y, z) instanceof ConstellationPedestalBlock)) {
            return null;
        }
        return new GuiConstellationPedestal(new ContainerConstellationPedestal(player, world, x, y, z));
    }
}
