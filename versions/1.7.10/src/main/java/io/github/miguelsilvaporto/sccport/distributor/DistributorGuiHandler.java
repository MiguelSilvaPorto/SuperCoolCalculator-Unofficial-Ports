package io.github.miguelsilvaporto.sccport.distributor;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.distributor.client.GuiStellarDistributor;

/** GUI handler of the Stellar Distributor windows (own mod namespace, id 0). */
public final class DistributorGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != DistributorMod.GUI_STELLAR_DISTRIBUTOR || player == null || world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityStellarDistributor)) {
            return null;
        }
        if (!((TileEntityStellarDistributor) tile).isUseableByPlayer(player)) {
            return null;
        }
        return new DistributorContainer(player, (TileEntityStellarDistributor) tile);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != DistributorMod.GUI_STELLAR_DISTRIBUTOR || player == null || world == null) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityStellarDistributor)) {
            return null;
        }
        return new GuiStellarDistributor(
            new DistributorContainer(player, (TileEntityStellarDistributor) tile),
            player.inventory);
    }
}
