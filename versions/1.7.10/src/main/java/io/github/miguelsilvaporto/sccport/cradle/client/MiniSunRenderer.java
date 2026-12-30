/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mini Sun tile entity renderer adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/gear/MiniSunRenderer.java, client/gear/StarVoxels.java and
 * client/gear/VoxelMesh.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.cradle.MiniSunFx;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityMiniSun;

/** Draws the floating voxel sun and its tilted gold ring, with the warm glow while lit. */
@SideOnly(Side.CLIENT)
public final class MiniSunRenderer extends TileEntitySpecialRenderer {

    private static final ResourceLocation VOXEL = new ResourceLocation(
        "scc_gravity",
        "textures/entity/voxel.png");
    private static final int[][][] CORNERS = { { { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 }, { 0, 0, 1 } },
        { { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 }, { 0, 1, 0 } }, { { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 }, { 1, 1, 0 } },
        { { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 }, { 0, 1, 1 } }, { { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 }, { 0, 1, 0 } },
        { { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 }, { 1, 1, 1 } } };
    private static final double[] U = { 0.0D, 1.0D, 1.0D, 0.0D };
    private static final double[] V = { 1.0D, 1.0D, 0.0D, 0.0D };

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityMiniSun)) {
            return;
        }
        TileEntityMiniSun sun = (TileEntityMiniSun) entity;
        World world = sun.getWorldObj();
        if (world == null) {
            return;
        }
        boolean lit = sun.lit();
        float time = MiniSunFx.timeOfDay(world.getTotalWorldTime(), partialTicks);
        float bob = MiniSunFx.bob(time);
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int shade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glTranslated(x + 0.5D, y + 0.5D + bob, z + 0.5D);

            if (lit) {
                float pulse = MiniSunFx.glowPulse(time);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glDepthMask(false);
                GL11.glShadeModel(GL11.GL_SMOOTH);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                StarFx.beginGlow();
                StarFx.bind(StarFx.GLOW);
                StarFx.beginBatch();
                StarFx.billboard(
                    0.0D,
                    0.0D,
                    0.0D,
                    MiniSunFx.glowRadius(pulse),
                    16742936,
                    MiniSunFx.glowAlpha(pulse),
                    MiniSunFx.glowYawRadians(time));
                StarFx.billboard(
                    0.0D,
                    0.0D,
                    0.0D,
                    MiniSunFx.glowCoreRadius(),
                    16770720,
                    MiniSunFx.glowCoreAlpha(),
                    MiniSunFx.glowCoreYawRadians(time));
                StarFx.endBatch();
            }

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            StarFx.bind(VOXEL);

            GL11.glPushMatrix();
            GL11.glRotated(MiniSunFx.sunYawDegrees(time), 0.0D, 1.0D, 0.0D);
            GL11.glRotated(MiniSunFx.sunTiltXDegrees(), 1.0D, 0.0D, 0.0D);
            drawFaces(MiniSunFx.sunFaces(lit), MiniSunFx.sunUnit());
            GL11.glPopMatrix();

            GL11.glPushMatrix();
            GL11.glRotated(MiniSunFx.ringTiltZDegrees(), 0.0D, 0.0D, 1.0D);
            GL11.glRotated(MiniSunFx.ringYawDegrees(time), 0.0D, 1.0D, 0.0D);
            GL11.glTranslated(
                MiniSunFx.ringOffset(),
                MiniSunFx.ringOffset(),
                MiniSunFx.ringOffset());
            drawFaces(MiniSunFx.ringFaces(), MiniSunFx.ringUnit());
            GL11.glPopMatrix();
        } finally {
            StarFx.cancelBatch();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glShadeModel(shade);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawFaces(int[][] faces, float unit) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(MiniSunFx.fullBright());
        for (int[] face : faces) {
            int dir = face[3];
            float shade = MiniSunFx.shade(dir);
            int rgb = face[4];
            int red = (int) ((rgb >> 16 & 0xFF) * shade);
            int green = (int) ((rgb >> 8 & 0xFF) * shade);
            int blue = (int) ((rgb & 0xFF) * shade);
            tessellator.setColorOpaque(red, green, blue);
            int[][] corners = CORNERS[dir];
            for (int i = 0; i < 4; i++) {
                tessellator.addVertexWithUV(
                    (face[0] + corners[i][0]) * unit,
                    (face[1] + corners[i][1]) * unit,
                    (face[2] + corners[i][2]) * unit,
                    U[i],
                    V[i]);
            }
        }
        tessellator.draw();
    }
}
