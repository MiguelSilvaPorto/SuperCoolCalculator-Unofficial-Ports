package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;

/** Delegates to the side proxy; no client class is loaded on a dedicated server. */
public class CrafterGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return CrafterMod.proxy.getServerGuiElement(id, player, world, x, y, z);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return CrafterMod.proxy.getClientGuiElement(id, player, world, x, y, z);
    }
}
