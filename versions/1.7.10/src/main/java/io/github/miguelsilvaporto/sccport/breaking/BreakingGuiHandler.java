package io.github.miguelsilvaporto.sccport.breaking;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.breaking.client.BreakingCalculatorScreen;

/** GUI handler of the Breaking Calculator window (own mod namespace, id 0). */
public final class BreakingGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != BreakingMod.GUI_BREAKING_CALCULATOR || player == null || world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityBreakingCalculator)) {
            return null;
        }
        if (!((TileEntityBreakingCalculator) tile).isUseableByPlayer(player)) {
            return null;
        }
        return new BreakingCalculatorMenu(player, world, x, y, z);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != BreakingMod.GUI_BREAKING_CALCULATOR || player == null || world == null) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        // The client screen gets its state from BreakingSyncMessage; a client tile is optional.
        if (!(world.getBlock(x, y, z) instanceof BlockBreakingCalculator)) {
            return null;
        }
        return new BreakingCalculatorScreen(new BreakingCalculatorMenu(player, world, x, y, z), player.inventory);
    }
}
