/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth.client;

import net.minecraft.entity.player.EntityPlayer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.growth.GrowthMenu;
import io.github.miguelsilvaporto.sccport.growth.GrowthProxy;
import io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator;

@SideOnly(Side.CLIENT)
public class GrowthClientProxy extends GrowthProxy {

    @Override
    public Object window(EntityPlayer player, TileEntityGrowthCalculator tile) {
        return new GuiGrowthCalculator(new GrowthMenu(player, tile));
    }
}
