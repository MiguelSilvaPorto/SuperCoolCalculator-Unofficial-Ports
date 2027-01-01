package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.renderer.RenderHelper;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The light for item pictures in windows. Blocks are drawn ten times enlarged; without the second line their faces
 * get a tenth of the light only and look switched off. The game's own windows leave it on as well.
 */
@SideOnly(Side.CLIENT)
public final class ItemLight {

    private ItemLight() {}

    public static void gui() {
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
    }
}
