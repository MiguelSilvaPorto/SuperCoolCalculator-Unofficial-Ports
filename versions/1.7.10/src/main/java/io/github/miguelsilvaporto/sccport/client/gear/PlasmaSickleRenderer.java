/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Three additive glow layers aligned to the sickle's velocity, adapted from Super Cool
 * Calculator 1.7.3 by XxRonaldxX (MIT), client/gear/PlasmaSickleRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Renders the Plasma Sickle as the original three glowing layers: sized by the tick age,
 * aligned to the velocity, full bright, additive blend and no depth write. Every GL state
 * touched here is restored.
 */
@SideOnly(Side.CLIENT)
public class PlasmaSickleRenderer extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        "scc_unofficial",
        "textures/entity/plasma_sickle.png");
    /** Original colour array: white, blue-grey, dark blue-grey. */
    private static final int[] COLORS = { -1, -8614744, -13090726 };
    private static final int PUSH_BITS = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_CURRENT_BIT
        | GL11.GL_TEXTURE_BIT
        | GL11.GL_LIGHTING_BIT
        | GL11.GL_TRANSFORM_BIT
        | GL11.GL_LINE_BIT
        | GL11.GL_DEPTH_BUFFER_BIT
        | GL11.GL_POLYGON_BIT;

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        double vx = entity.motionX;
        double vy = entity.motionY;
        double vz = entity.motionZ;
        double lengthSq = vx * vx + vy * vy + vz * vz;
        if (lengthSq < 1.0E-6D) {
            return;
        }
        double length = Math.sqrt(lengthSq);
        double dirX = vx / length;
        double dirY = vy / length;
        double dirZ = vz / length;
        float yawRad = (float) Math.atan2(dirX, dirZ);
        float pitchRad = (float) -Math.asin(Math.max(-1.0D, Math.min(1.0D, dirY)));
        float scale = 1.0F + Math.min(0.35F, (entity.ticksExisted + partialTicks) * 0.05F);

        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return;
        }
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        float oldLightX = OpenGlHelper.lastBrightnessX;
        float oldLightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(PUSH_BITS);
        GL11.glPushMatrix();
        try {
            minecraft.getTextureManager()
                .bindTexture(TEXTURE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, 1, 0);
            GL11.glDepthMask(false);
            GL11.glTranslatef((float) x, (float) y + 0.25F, (float) z);
            GL11.glRotatef((float) Math.toDegrees(yawRad), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(pitchRad), 1.0F, 0.0F, 0.0F);
            Tessellator tessellator = Tessellator.instance;
            for (int layer = 0; layer < 3; layer++) {
                float layerScale = scale * (1.0F - layer * 0.1F);
                float offset = layer * 0.45F;
                int color = COLORS[layer];
                float alpha = ((color >>> 24) & 255) / 255.0F;
                float red = ((color >>> 16) & 255) / 255.0F;
                float green = ((color >>> 8) & 255) / 255.0F;
                float blue = (color & 255) / 255.0F;
                float near = layerScale - offset;
                float far = -layerScale - offset;
                tessellator.startDrawingQuads();
                tessellator.setBrightness(0xF000F0);
                tessellator.setColorRGBA_F(red, green, blue, alpha);
                tessellator.addVertexWithUV(-layerScale, 0.0D, near, 0.0D, 0.0D);
                tessellator.addVertexWithUV(layerScale, 0.0D, near, 1.0D, 0.0D);
                tessellator.addVertexWithUV(layerScale, 0.0D, far, 1.0D, 1.0D);
                tessellator.addVertexWithUV(-layerScale, 0.0D, far, 0.0D, 1.0D);
                tessellator.addVertexWithUV(-layerScale, 0.0D, far, 0.0D, 1.0D);
                tessellator.addVertexWithUV(layerScale, 0.0D, far, 1.0D, 1.0D);
                tessellator.addVertexWithUV(layerScale, 0.0D, near, 1.0D, 0.0D);
                tessellator.addVertexWithUV(-layerScale, 0.0D, near, 0.0D, 0.0D);
                tessellator.draw();
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
