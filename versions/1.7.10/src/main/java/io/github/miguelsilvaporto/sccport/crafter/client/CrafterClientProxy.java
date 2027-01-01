package io.github.miguelsilvaporto.sccport.crafter.client;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.crafter.ContainerGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterMod;
import io.github.miguelsilvaporto.sccport.crafter.CrafterProxy;
import io.github.miguelsilvaporto.sccport.crafter.CrafterRendererIds;

@SideOnly(Side.CLIENT)
public class CrafterClientProxy extends CrafterProxy {

    @Override
    public void registerClientOnly() {
        int id = RenderingRegistry.getNextAvailableRenderId();
        CrafterRendererIds.RENDER = id;
        SolidIcon.register(id, new CrafterRenderer(id));
        ClientRegistry.bindTileEntitySpecialRenderer(
            io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter.class,
            new GreatCrafterRenderer());
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != CrafterMod.GUI_GREAT_CRAFTER || player == null || world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter)) {
            return null;
        }
        return new GuiGreatCrafter(
            new ContainerGreatCrafter(
                player,
                (io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter) tile,
                world,
                x,
                y,
                z));
    }
}
