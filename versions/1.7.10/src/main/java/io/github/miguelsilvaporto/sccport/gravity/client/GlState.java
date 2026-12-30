/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Leaves the drawing state exactly as it was, whatever happens in between.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class GlState {

    private final int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    private final float lightX = OpenGlHelper.lastBrightnessX;
    private final float lightY = OpenGlHelper.lastBrightnessY;

    private GlState() {}

    /** Light, depth, blend, alpha test, culling and colour are remembered; the light map goes to full. */
    static GlState bright() {
        GlState state = new GlState();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        return state;
    }

    /** 1.7.10 throws away everything below 0.1 alpha; soft light needs all of it. */
    void glow() {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDepthMask(false);
    }

    void solid() {
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDepthMask(true);
    }

    void restore() {
        GL11.glPopMatrix();
        GL11.glPopAttrib();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }
}
