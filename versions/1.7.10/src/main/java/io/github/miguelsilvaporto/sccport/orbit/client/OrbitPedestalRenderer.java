/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal model: three cuboids with the exact UVs of the original
 * assets/scc/models/block/constellation_pedestal.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class OrbitPedestalRenderer implements ISimpleBlockRenderingHandler {

    private static final double U = 1.0D / 16.0D;
    /**
     * x0,y0,z0,x1,y1,z1 in sixteenths, then side UV (u0,v0,u1,v1), then top/bottom UV
     * (u0,v0,u1,v1), all in texture pixels of the 16x16 texture.
     */
    private static final double[][] BOXES = { { 1, 0, 1, 15, 3, 15, 1, 13, 15, 16, 1, 1, 15, 15 },
        { 4, 3, 4, 12, 11, 12, 4, 5, 12, 13, 4, 4, 12, 12 }, { 0, 11, 0, 16, 14, 16, 0, 2, 16, 5, 0, 0, 16, 16 } };

    private final int renderId;

    OrbitPedestalRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int model,
        RenderBlocks renderer) {
        IIcon side = block.getIcon(2, 0);
        IIcon top = block.getIcon(1, 0);
        IIcon bottom = block.getIcon(0, 0);
        Tessellator tessellator = Tessellator.instance;
        tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
        draw(tessellator, side, top, bottom, x, y, z, 1.0D, 1.0D);
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int model, RenderBlocks renderer) {
        IIcon side = block.getIcon(2, metadata);
        IIcon top = block.getIcon(1, metadata);
        IIcon bottom = block.getIcon(0, metadata);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            Minecraft.getMinecraft().renderEngine.bindTexture(TextureMap.locationBlocksTexture);
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_BLEND);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            draw(tessellator, side, top, bottom, 0.0D, 0.0D, 0.0D, 1.0D, 1.0D);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** The chunk has begun to draw already when a block in the world is asked: this must not begin again. */
    private static void draw(Tessellator tessellator, IIcon side, IIcon top, IIcon bottom, double ox, double oy,
        double oz, double scale, double shade) {
        for (double[] box : BOXES) {
            double x0 = ox + box[0] * U * scale;
            double y0 = oy + box[1] * U * scale;
            double z0 = oz + box[2] * U * scale;
            double x1 = ox + box[3] * U * scale;
            double y1 = oy + box[4] * U * scale;
            double z1 = oz + box[5] * U * scale;
            double su0 = box[6];
            double sv0 = box[7];
            double su1 = box[8];
            double sv1 = box[9];
            double cu0 = box[10];
            double cv0 = box[11];
            double cu1 = box[12];
            double cv1 = box[13];
            vertical(
                tessellator,
                side,
                x1,
                y0,
                z0,
                x0,
                y0,
                z0,
                x0,
                y1,
                z0,
                x1,
                y1,
                z0,
                0.0F,
                0.0F,
                -1.0F,
                su0,
                sv0,
                su1,
                sv1,
                0.8D * shade);
            vertical(
                tessellator,
                side,
                x0,
                y0,
                z1,
                x1,
                y0,
                z1,
                x1,
                y1,
                z1,
                x0,
                y1,
                z1,
                0.0F,
                0.0F,
                1.0F,
                su0,
                sv0,
                su1,
                sv1,
                0.8D * shade);
            vertical(
                tessellator,
                side,
                x0,
                y0,
                z0,
                x0,
                y0,
                z1,
                x0,
                y1,
                z1,
                x0,
                y1,
                z0,
                -1.0F,
                0.0F,
                0.0F,
                su0,
                sv0,
                su1,
                sv1,
                0.6D * shade);
            vertical(
                tessellator,
                side,
                x1,
                y0,
                z1,
                x1,
                y0,
                z0,
                x1,
                y1,
                z0,
                x1,
                y1,
                z1,
                1.0F,
                0.0F,
                0.0F,
                su0,
                sv0,
                su1,
                sv1,
                0.6D * shade);
            horizontal(
                tessellator,
                top,
                x0,
                y1,
                z1,
                x1,
                y1,
                z1,
                x1,
                y1,
                z0,
                x0,
                y1,
                z0,
                0.0F,
                1.0F,
                0.0F,
                cu0,
                cv0,
                cu1,
                cv1,
                shade);
            horizontal(
                tessellator,
                bottom,
                x0,
                y0,
                z0,
                x1,
                y0,
                z0,
                x1,
                y0,
                z1,
                x0,
                y0,
                z1,
                0.0F,
                -1.0F,
                0.0F,
                cu0,
                cv0,
                cu1,
                cv1,
                0.5D * shade);
        }
    }

    private static void vertical(Tessellator tessellator, IIcon icon, double x0, double y0, double z0, double x1,
        double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3, float nx, float ny,
        float nz, double u0, double v0, double u1, double v1, double shade) {
        tessellator.setNormal(nx, ny, nz);
        tessellator.setColorOpaque_F((float) shade, (float) shade, (float) shade);
        tessellator.addVertexWithUV(x0, y0, z0, icon.getInterpolatedU(u0), icon.getInterpolatedV(v1));
        tessellator.addVertexWithUV(x1, y1, z1, icon.getInterpolatedU(u1), icon.getInterpolatedV(v1));
        tessellator.addVertexWithUV(x2, y2, z2, icon.getInterpolatedU(u1), icon.getInterpolatedV(v0));
        tessellator.addVertexWithUV(x3, y3, z3, icon.getInterpolatedU(u0), icon.getInterpolatedV(v0));
    }

    private static void horizontal(Tessellator tessellator, IIcon icon, double x0, double y0, double z0, double x1,
        double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3, float nx, float ny,
        float nz, double u0, double v0, double u1, double v1, double shade) {
        tessellator.setNormal(nx, ny, nz);
        tessellator.setColorOpaque_F((float) shade, (float) shade, (float) shade);
        tessellator.addVertexWithUV(x0, y0, z0, icon.getInterpolatedU(u0), icon.getInterpolatedV(v1));
        tessellator.addVertexWithUV(x1, y1, z1, icon.getInterpolatedU(u1), icon.getInterpolatedV(v1));
        tessellator.addVertexWithUV(x2, y2, z2, icon.getInterpolatedU(u1), icon.getInterpolatedV(v0));
        tessellator.addVertexWithUV(x3, y3, z3, icon.getInterpolatedU(u0), icon.getInterpolatedV(v0));
    }

    @Override
    public boolean shouldRender3DInInventory(int model) {
        return true;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }
}
