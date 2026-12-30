/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window validation adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeGateMenu.java and WormholeRemote.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;

/** Server side container validation of the gate and remote windows. */
public final class WormholeGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null || world.isRemote || !(player instanceof EntityPlayerMP)) {
            return null;
        }
        if (id == WormholeMod.GUI_GATE) {
            if (!world.blockExists(x, y, z) || !(world.getBlock(x, y, z) instanceof BlockWormholeGate)) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityWormholeGate)) {
                return null;
            }
            if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
                return null;
            }
            return new ContainerWormholeGate(world, x, y, z, false);
        }
        if (id == WormholeMod.GUI_REMOTE) {
            if (!(player.getCurrentEquippedItem() != null && player.getCurrentEquippedItem()
                .getItem() instanceof ItemWormholeRemote)) {
                return null;
            }
            return new ContainerWormholeGate(world, x, y, z, true);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return WormholeMod.proxy.getClientGuiElement(id, player, world, x, y, z);
    }
}
