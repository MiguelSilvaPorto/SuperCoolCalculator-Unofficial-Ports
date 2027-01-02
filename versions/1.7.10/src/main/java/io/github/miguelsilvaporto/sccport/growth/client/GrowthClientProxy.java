/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth.client;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.growth.GrowthMenu;
import io.github.miguelsilvaporto.sccport.growth.GrowthProxy;
import io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator;

@SideOnly(Side.CLIENT)
public class GrowthClientProxy extends GrowthProxy {

    @Override
    public void start() {
        PlantRenderer renderer = new PlantRenderer();
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityGrowthCalculator.class, renderer);
        MinecraftForge.EVENT_BUS.register(renderer);
    }

    @Override
    public Object window(EntityPlayer player, TileEntityGrowthCalculator tile) {
        return new GuiGrowthCalculator(new GrowthMenu(player, tile));
    }
}
