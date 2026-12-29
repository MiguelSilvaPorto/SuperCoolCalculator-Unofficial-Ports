/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mini Sun tile entity renderer adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/gear/MiniSunRenderer.java, client/gear/StarVoxels.java and
 * client/gear/VoxelMesh.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityMiniSun;

/** Draws the floating voxel sun and its tilted gold ring, with the warm glow while lit. */
@SideOnly(Side.CLIENT)
public final class MiniSunRenderer extends TileEntitySpecialRenderer {

    private static final float UNIT = 0.08F;
    private static final float RING_UNIT = 0.064F;
    private static final float[] SHADE = { 0.55F, 1.0F, 0.82F, 0.82F, 0.68F, 0.68F };
    private static final int[][] DIRS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    private static final int[][][] CORNERS = { { { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 }, { 0, 0, 1 } },
        { { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 }, { 0, 1, 0 } }, { { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 }, { 1, 1, 0 } },
        { { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 }, { 0, 1, 1 } }, { { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 }, { 0, 1, 0 } },
        { { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 }, { 1, 1, 1 } } };

    private static final List<int[]> SUN = new ArrayList<int[]>();
    private static final List<int[]> RING = new ArrayList<int[]>();

    static {
        int[][] sunColors = { { 0, 0xFFF6C8 }, { 1, 0xFFD24E }, { 2, 0xB87A2C } };
        Map<String, int[]> cubes = new HashMap<String, int[]>();
        for (int x = -3; x < 3; x++) {
            for (int y = -3; y < 3; y++) {
                for (int z = -3; z < 3; z++) {
                    double dx = x + 0.5D;
                    double dy = y + 0.5D;
                    double dz = z + 0.5D;
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d <= 2.75D) {
                        int band = d < 1.4D ? 0 : (d < 2.15D ? 1 : 2);
                        cubes.put(key(x, y, z), new int[] { x, y, z, sunColors[band][1] });
                    }
                }
            }
        }
        appendFaces(cubes, SUN);

        Map<String, int[]> ringCubes = new HashMap<String, int[]>();
        for (int x = -6; x < 6; x++) {
            for (int z = -6; z < 6; z++) {
                double dx = x + 0.5D;
                double dz = z + 0.5D;
                double d = Math.sqrt(dx * dx + dz * dz);
                if (Math.abs(d - 4.6D) < 0.72D) {
                    int color = (Math.abs(x + z) & 1) == 0 ? 0xFFD24E : 0x9A6A24;
                    ringCubes.put(key(x, 0, z), new int[] { x, 0, z, color });
                    if (d > 4.6D) {
                        ringCubes.put(key(x, 1, z), new int[] { x, 1, z, 0xFFB62E });
                    }
                }
            }
        }
        appendFaces(ringCubes, RING);
    }

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static void appendFaces(Map<String, int[]> cubes, List<int[]> out) {
        for (int[] cube : cubes.values()) {
            for (int side = 0; side < 6; side++) {
                int[] d = DIRS[side];
                if (!cubes.containsKey(key(cube[0] + d[0], cube[1] + d[1], cube[2] + d[2]))) {
                    out.add(new int[] { cube[0], cube[1], cube[2], side, cube[3] });
                }
            }
        }
    }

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
        double time = world.getTotalWorldTime() + partialTicks;
        double bob = Math.sin(time * 0.05D) * 0.03D;
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glTranslated(x + 0.5D, y + 0.5D + bob, z + 0.5D);
            if (lit) {
                float pulse = 0.5F + 0.5F * (float) Math.sin(time * 0.09D);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glDepthMask(false);
                StarFx.beginGlow();
                StarFx.bind(StarFx.GLOW);
                StarFx.billboard(
                    0.0D,
                    0.0D,
                    0.0D,
                    0.95F + 0.08F * pulse,
                    16742936,
                    0.55F + 0.15F * pulse,
                    (float) (time * 0.01D));
                StarFx.billboard(0.0D, 0.0D, 0.0D, 0.5F, 16770720, 0.9F, (float) (-time * 0.015D));
            }
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            GL11.glPushMatrix();
            GL11.glRotated(time * 0.8D, 0.0D, 1.0D, 0.0D);
            GL11.glRotated(12.0D, 1.0D, 0.0D, 0.0D);
            GL11.glScaled(UNIT, UNIT, UNIT);
            drawFaces(SUN, lit);
            GL11.glPopMatrix();

            GL11.glPushMatrix();
            GL11.glRotated(22.0D, 0.0D, 0.0D, 1.0D);
            GL11.glRotated(-time * 1.6D, 0.0D, 1.0D, 0.0D);
            GL11.glScaled(RING_UNIT, RING_UNIT, RING_UNIT);
            drawFaces(RING, lit);
            GL11.glPopMatrix();
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawFaces(List<int[]> faces, boolean lit) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        float dim = lit ? 1.0F : 0.3F;
        for (int[] face : faces) {
            int x = face[0];
            int y = face[1];
            int z = face[2];
            int side = face[3];
            int rgb = face[4];
            float shade = SHADE[side] * dim;
            float red = ((rgb >> 16 & 0xFF) / 255.0F) * shade;
            float green = ((rgb >> 8 & 0xFF) / 255.0F) * shade;
            float blue = ((rgb & 0xFF) / 255.0F) * shade;
            tessellator.setColorOpaque_F(red, green, blue);
            int[][] corners = CORNERS[side];
            for (int i = 0; i < 4; i++) {
                tessellator.addVertex(x + corners[i][0], y + corners[i][1], z + corners[i][2]);
            }
        }
        tessellator.draw();
    }
}
