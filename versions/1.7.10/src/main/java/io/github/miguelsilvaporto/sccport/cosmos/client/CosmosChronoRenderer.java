/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chrono Dial armillary renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/ChronoDialRenderer.java. 1.7.10 has no shaders; rings and lights use GL primitives.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityChronoDial;

@SideOnly(Side.CLIENT)
final class CosmosChronoRenderer extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityChronoDial) || tile.getWorldObj() == null) {
            return;
        }
        TileEntityChronoDial dial = (TileEntityChronoDial) tile;
        long total = tile.getWorldObj()
            .getTotalWorldTime();
        float spin = ((total + partialTicks) * (dial.skipping() ? 9.0F : 1.0F)) % 3600.0F;
        float savedLightX = OpenGlHelper.lastBrightnessX;
        float savedLightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x + 0.5D, y + 1.0D, z + 0.5D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glShadeModel(GL11.GL_SMOOTH);

            // Three rings: brass, dark and gold, the inner rings spinning faster.
            GL11.glPushMatrix();
            GL11.glRotatef(spin, 0.0F, 1.0F, 0.0F);
            ring(0.46D, 1.0F, 0.95F, 0.45F, 0.8F);
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glRotatef(22.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(-spin * 1.4F, 0.0F, 1.0F, 0.0F);
            ring(0.36D, 1.0F, 1.0F, 1.0F, 0.7F);
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glRotatef(-28.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(spin * 2.0F, 0.0F, 1.0F, 0.0F);
            ring(0.27D, 1.0F, 0.86F, 0.50F, 0.85F);
            GL11.glPopMatrix();

            // Earth globe at the centre.
            GL11.glColor4f(0.16F, 0.36F, 0.50F, 1.0F);
            solidCube(0.16F);
            GL11.glColor4f(0.35F, 0.65F, 0.80F, 1.0F);
            solidCube(0.10F);

            // Sun and moon on the outer ring, from the day time.
            long dayTime = tile.getWorldObj()
                .getWorldTime();
            double orbit = (Math.floorMod(dayTime, 24000L) - 6000.0D) / 24000.0D * Math.PI * 2.0D;
            double sunX = Math.sin(orbit) * 0.46D;
            double sunY = -Math.cos(orbit) * 0.46D;
            GL11.glPushMatrix();
            GL11.glTranslated(sunX, sunY, 0.0D);
            GL11.glColor4f(1.0F, 0.84F, 0.30F, 1.0F);
            solidCube(0.12F);
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glTranslated(-sunX, -sunY, 0.0D);
            GL11.glColor4f(0.78F, 0.82F, 0.92F, 1.0F);
            solidCube(0.09F);
            GL11.glPopMatrix();

            // Weather cloud above the sphere.
            if (dial.weatherMode() != TileEntityChronoDial.WEATHER_OFF) {
                GL11.glPushMatrix();
                GL11.glTranslated(0.0D, 0.68D, 0.0D);
                boolean rain = dial.weatherMode() != TileEntityChronoDial.WEATHER_CLEAR;
                boolean thunder = dial.weatherMode() == TileEntityChronoDial.WEATHER_THUNDER;
                GL11.glColor4f(rain ? 0.34F : 0.74F, rain ? 0.38F : 0.78F, rain ? 0.46F : 0.82F, 0.82F);
                solidCube(0.26F);
                if (rain) {
                    GL11.glColor4f(0.45F, 0.65F, 0.9F, 0.8F);
                    GL11.glBegin(GL11.GL_LINES);
                    long phase = total % 20L;
                    for (int i = -2; i <= 2; i++) {
                        double drop = (phase % 10) * 0.03D;
                        GL11.glVertex3d(i * 0.07D, -0.10D - drop, 0.0D);
                        GL11.glVertex3d(i * 0.07D, -0.24D - drop, 0.0D);
                    }
                    GL11.glEnd();
                }
                if (thunder && total % 37L < 4L) {
                    GL11.glColor4f(1.0F, 0.95F, 0.55F, 1.0F);
                    GL11.glLineWidth(2.0F);
                    GL11.glBegin(GL11.GL_LINE_STRIP);
                    GL11.glVertex3d(0.02D, -0.12D, 0.08D);
                    GL11.glVertex3d(-0.06D, -0.32D, 0.08D);
                    GL11.glVertex3d(0.03D, -0.32D, 0.08D);
                    GL11.glVertex3d(-0.03D, -0.50D, 0.08D);
                    GL11.glEnd();
                }
                GL11.glPopMatrix();
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, savedLightX, savedLightY);
        }
    }

    private static void ring(double radius, float red, float green, float blue, float alpha) {
        GL11.glColor4f(red, green, blue, alpha);
        GL11.glLineWidth(2.0F);
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2.0D * i / 48.0D;
            GL11.glVertex3d(Math.cos(angle) * radius, 0.0D, Math.sin(angle) * radius);
        }
        GL11.glEnd();
        GL11.glLineWidth(1.0F);
    }

    private static void solidCube(float half) {
        GL11.glBegin(GL11.GL_QUADS);
        float s = half;
        // Six axis-aligned faces of a cube around the origin.
        face(-s, -s, s, s, -s, s, s, s, s, -s, s, s);
        face(s, -s, -s, -s, -s, -s, -s, s, -s, s, s, -s);
        face(-s, s, s, s, s, s, s, s, -s, -s, s, -s);
        face(-s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s);
        face(s, -s, s, s, -s, -s, s, s, -s, s, s, s);
        face(-s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s);
        GL11.glEnd();
    }

    private static void face(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
        float x3, float y3, float z3) {
        GL11.glVertex3f(x0, y0, z0);
        GL11.glVertex3f(x1, y1, z1);
        GL11.glVertex3f(x2, y2, z2);
        GL11.glVertex3f(x3, y3, z3);
    }
}
