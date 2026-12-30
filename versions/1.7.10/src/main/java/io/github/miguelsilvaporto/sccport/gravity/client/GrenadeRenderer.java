/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The Gravity Grenade, always bright,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), the ThrownItemRenderer use of
 * client/gear/GadgetClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderSnowball;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class GrenadeRenderer extends RenderSnowball {

    GrenadeRenderer(Item item) {
        super(item);
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        super.doRender(entity, x, y, z, yaw, partial);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
    }
}
