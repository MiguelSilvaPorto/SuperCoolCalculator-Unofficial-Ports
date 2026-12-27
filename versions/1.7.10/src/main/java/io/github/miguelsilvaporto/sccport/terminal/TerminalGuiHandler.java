package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;

/** Common GUI handler; the client screen is created through the sided proxy. */
public final class TerminalGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != SccPort.GUI_TERMINAL || !(player instanceof EntityPlayerMP)) {
            return null;
        }
        if (world == null || world.isRemote) {
            return null;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityStorageTerminal)) {
            return null;
        }
        return new ContainerTerminal(player, world, x, y, z, true);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != SccPort.GUI_TERMINAL) {
            return null;
        }
        return SccPort.proxy.getClientGuiElement(id, player, world, x, y, z);
    }
}
