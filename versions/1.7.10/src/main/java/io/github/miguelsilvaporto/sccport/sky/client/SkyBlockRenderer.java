/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Multi-box shapes adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) rock/iron
 * harvester models; this port approximates the meshes with boxes and full-face UVs.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMast;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;

@SideOnly(Side.CLIENT)
public class SkyBlockRenderer implements ISimpleBlockRenderingHandler {

    private static final double[][] FACE_POINTS = { { 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1 },
        { 0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0 }, { 1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0 },
        { 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1 }, { 0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1 },
        { 1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0 } };
    private static final int[][] FACE_NORMAL = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    private static final float[] FACE_SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

    private final int renderId;

    public SkyBlockRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockSkyHarvester) && !(block instanceof BlockHarvesterMast)) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            int meta = world.getBlockMetadata(x, y, z);
            if (block instanceof BlockSkyHarvester) {
                drawHarvester(tessellator, true, x, y, z, BlockSkyHarvester.isFormed(meta));
            } else {
                drawMast(tessellator, true, x, y, z, BlockHarvesterMast.isFormed(meta), BlockHarvesterMast.isLit(meta));
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockSkyHarvester) && !(block instanceof BlockHarvesterMast)) {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            if (block instanceof BlockSkyHarvester) {
                drawHarvester(tessellator, false, 0.0D, 0.0D, 0.0D, false);
            } else {
                drawMast(tessellator, false, 0.0D, 0.0D, 0.0D, false, false);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    private static void drawHarvester(Tessellator tessellator, boolean shaded, double ox, double oy, double oz,
        boolean formed) {
        IIcon plate = ForgeBlockIcons.forgePlate;
        IIcon steel = ForgeBlockIcons.forgeSteel;
        IIcon trim = ForgeBlockIcons.forgeTrim;
        IIcon hazard = ForgeBlockIcons.forgeHazard;
        IIcon vent = formed ? ForgeBlockIcons.forgeVentLit : ForgeBlockIcons.forgeVent;
        IIcon tread = ForgeBlockIcons.forgeTread;
        IIcon joint = ForgeBlockIcons.forgeJoint;
        IIcon core = formed ? ForgeBlockIcons.forgeCoreLit : ForgeBlockIcons.forgeCore;
        if (plate == null) {
            return;
        }
        drawBox(tessellator, shaded, ox, oy, oz, 0.0D, 0.0D, 0.0D, 16.0D, 4.0D, 16.0D, tread, plate, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 0.0D, 4.0D, 0.0D, 3.0D, 6.5D, 3.0D, hazard, steel, hazard);
        drawBox(tessellator, shaded, ox, oy, oz, 13.0D, 4.0D, 0.0D, 16.0D, 6.5D, 3.0D, hazard, steel, hazard);
        drawBox(tessellator, shaded, ox, oy, oz, 0.0D, 4.0D, 13.0D, 3.0D, 6.5D, 16.0D, hazard, steel, hazard);
        drawBox(tessellator, shaded, ox, oy, oz, 13.0D, 4.0D, 13.0D, 16.0D, 6.5D, 16.0D, hazard, steel, hazard);
        drawBox(tessellator, shaded, ox, oy, oz, 2.5D, 4.0D, 2.5D, 13.5D, 10.5D, 13.5D, vent, steel, core);
        drawBox(tessellator, shaded, ox, oy, oz, 1.5D, 10.5D, 1.5D, 14.5D, 12.5D, 14.5D, trim, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 3.0D, 12.5D, 3.0D, 13.0D, 15.5D, 13.0D, joint, steel, core);
        drawBox(tessellator, shaded, ox, oy, oz, 7.0D, 15.5D, 7.0D, 9.0D, 16.0D, 9.0D, core, steel, core);
    }

    private static void drawMast(Tessellator tessellator, boolean shaded, double ox, double oy, double oz,
        boolean formed, boolean lit) {
        IIcon steel = ForgeBlockIcons.forgeSteel;
        IIcon trim = ForgeBlockIcons.forgeTrim;
        IIcon pipe = lit ? ForgeBlockIcons.forgeVentLit : ForgeBlockIcons.forgeVent;
        IIcon core = lit ? ForgeBlockIcons.forgeCoreLit : ForgeBlockIcons.forgeCore;
        if (steel == null) {
            return;
        }
        drawBox(tessellator, shaded, ox, oy, oz, 3.0D, 0.0D, 3.0D, 5.0D, 16.0D, 5.0D, steel, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 11.0D, 0.0D, 3.0D, 13.0D, 16.0D, 5.0D, steel, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 3.0D, 0.0D, 11.0D, 5.0D, 16.0D, 13.0D, steel, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 11.0D, 0.0D, 11.0D, 13.0D, 16.0D, 13.0D, steel, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 1.5D, 0.5D, 1.5D, 14.5D, 2.0D, 14.5D, trim, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 2.0D, 7.0D, 2.0D, 14.0D, 7.8D, 14.0D, trim, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 3.0D, 14.0D, 3.0D, 13.0D, 15.5D, 13.0D, trim, trim, steel);
        drawBox(tessellator, shaded, ox, oy, oz, 6.5D, 2.0D, 6.5D, 9.5D, 14.0D, 9.5D, pipe, steel, core);
        if (formed) {
            drawBox(tessellator, shaded, ox, oy, oz, 7.0D, 2.5D, 5.5D, 9.0D, 13.5D, 6.5D, core, steel, core);
            drawBox(tessellator, shaded, ox, oy, oz, 7.0D, 2.5D, 9.5D, 9.0D, 13.5D, 10.5D, core, steel, core);
        }
    }

    private static void drawBox(Tessellator tessellator, boolean shaded, double ox, double oy, double oz, double x1,
        double y1, double z1, double x2, double y2, double z2, IIcon top, IIcon bottom, IIcon side) {
        double[] min = { x1 / 16.0D, y1 / 16.0D, z1 / 16.0D };
        double[] max = { x2 / 16.0D, y2 / 16.0D, z2 / 16.0D };
        for (int face = 0; face < 6; face++) {
            IIcon icon = face == 1 ? top : face == 0 ? bottom : side;
            if (icon == null) {
                continue;
            }
            double[] p = FACE_POINTS[face];
            tessellator.setNormal(FACE_NORMAL[face][0], FACE_NORMAL[face][1], FACE_NORMAL[face][2]);
            // In a slot the game's own item light already darkens the sides.
            float shade = shaded ? FACE_SHADE[face] : 1.0F;
            tessellator.setColorOpaque_F(shade, shade, shade);
            for (int vertex = 0; vertex < 4; vertex++) {
                double px = ox + (p[vertex * 3] != 0.0D ? max[0] : min[0]);
                double py = oy + (p[vertex * 3 + 1] != 0.0D ? max[1] : min[1]);
                double pz = oz + (p[vertex * 3 + 2] != 0.0D ? max[2] : min[2]);
                double u = (vertex == 0 || vertex == 3) ? icon.getMinU() : icon.getMaxU();
                double v = (vertex == 0 || vertex == 1) ? icon.getMaxV() : icon.getMinV();
                tessellator.addVertexWithUV(px, py, pz, u, v);
            }
        }
    }
}
