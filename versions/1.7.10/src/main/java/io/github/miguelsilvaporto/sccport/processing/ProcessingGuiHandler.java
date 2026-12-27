/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server and client windows of the Processing Calculator own-recipe editor. The client method is
 * annotated @SideOnly so a dedicated server never loads a client screen class.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.CustomRecipeScreen;

/** GUI handler of the Processing Calculator own-recipe editor. */
public final class ProcessingGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != ProcessingMod.GUI_CUSTOM_RECIPE || player == null || world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityProcessingCalculator)) {
            return null;
        }
        TileEntityProcessingCalculator tile = (TileEntityProcessingCalculator) world.getTileEntity(x, y, z);
        if (!tile.patternModule()) {
            return null;
        }
        if (!CustomRecipeValidator.inReach(player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D))) {
            return null;
        }
        return new CustomRecipeMenu(player, world, x, y, z);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id != ProcessingMod.GUI_CUSTOM_RECIPE || player == null || world == null) {
            return null;
        }
        return new CustomRecipeScreen(new CustomRecipeMenu(player, world, x, y, z), player.inventory);
    }
}
