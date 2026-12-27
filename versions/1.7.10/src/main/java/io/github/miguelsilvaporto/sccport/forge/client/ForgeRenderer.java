package io.github.miguelsilvaporto.sccport.forge.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/**
 * ISBRH of the Star Anvil and (from the Star Forge task on) the Star Forge blocks. It draws the
 * original multi-box shapes with the textures copied from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX); this port approximates the original meshes with boxes and full-face UVs.
 */
@SideOnly(Side.CLIENT)
public class ForgeRenderer implements ISimpleBlockRenderingHandler {

    private static final double[][] FACE_POINTS = {
        // down (Y-), up (Y+), north (Z-), south (Z+), west (X-), east (X+)
        { 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1 }, { 0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0 },
        { 1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0 }, { 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1 },
        { 0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1 }, { 1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0 } };
    private static final double[][] FACE_NORMALS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 },
        { -1, 0, 0 }, { 1, 0, 0 } };
    private static final float[] FACE_SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

    private final int renderId;

    public ForgeRenderer(int renderId) {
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
        if (block instanceof BlockStarAnvil) {
            boolean savedAO = renderer.enableAO;
            renderer.enableAO = false;
            try {
                Tessellator tessellator = Tessellator.instance;
                tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
                drawAnvil(tessellator, x, y, z, BlockStarAnvil.isXAxis(world.getBlockMetadata(x, y, z)));
            } finally {
                renderer.enableAO = savedAO;
            }
            return true;
        }
        return false;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockStarAnvil)) {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            drawAnvil(tessellator, 0.0D, 0.0D, 0.0D, BlockStarAnvil.isXAxis(metadata));
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    private static void drawAnvil(Tessellator tessellator, double ox, double oy, double oz, boolean xAxis) {
        IIcon base = ForgeBlockIcons.anvilBase;
        IIcon bottom = ForgeBlockIcons.anvilBottom;
        IIcon core = ForgeBlockIcons.anvilCoreLit;
        IIcon end = ForgeBlockIcons.anvilEnd;
        IIcon side = ForgeBlockIcons.anvilSide;
        IIcon top = ForgeBlockIcons.anvilTop;
        if (base == null) {
            return;
        }
        drawBox(tessellator, ox, oy, oz, 2, 0, 2, 14, 4, 14, top, bottom, base);
        if (xAxis) {
            drawBox(tessellator, ox, oy, oz, 3, 4, 4, 13, 5, 12, core, end, end);
            drawBox(tessellator, ox, oy, oz, 4, 5, 6, 12, 10, 10, end, end, side);
            drawBox(tessellator, ox, oy, oz, 0, 10, 3, 16, 16, 13, top, end, side);
        } else {
            drawBox(tessellator, ox, oy, oz, 4, 4, 3, 12, 5, 13, core, end, end);
            drawBox(tessellator, ox, oy, oz, 6, 5, 4, 10, 10, 12, end, end, side);
            drawBox(tessellator, ox, oy, oz, 3, 10, 0, 13, 16, 16, top, end, side);
        }
    }

    private static void drawBox(Tessellator tessellator, double ox, double oy, double oz, double x1, double y1, double z1,
        double x2, double y2, double z2, IIcon top, IIcon bottom, IIcon side) {
        double minX = ox + x1 / 16.0D;
        double minY = oy + y1 / 16.0D;
        double minZ = oz + z1 / 16.0D;
        double maxX = ox + x2 / 16.0D;
        double maxY = oy + y2 / 16.0D;
        double maxZ = oz + z2 / 16.0D;
        IIcon[] icons = { bottom, top, side, side, side, side };
        for (int face = 0; face < 6; face++) {
            IIcon icon = icons[face];
            if (icon == null) {
                continue;
            }
            double[] points = FACE_POINTS[face];
            double[] normal = FACE_NORMALS[face];
            tessellator.setNormal((float) normal[0], (float) normal[1], (float) normal[2]);
            float shade = FACE_SHADE[face];
            tessellator.setColorOpaque_F(shade, shade, shade);
            double minU = icon.getMinU();
            double maxU = icon.getMaxU();
            double minV = icon.getMinV();
            double maxV = icon.getMaxV();
            double[] u = { minU, minU, maxU, maxU };
            double[] v = { maxV, minV, minV, maxV };
            for (int corner = 0; corner < 4; corner++) {
                double px = minX + (maxX - minX) * points[corner * 3];
                double py = minY + (maxY - minY) * points[corner * 3 + 1];
                double pz = minZ + (maxZ - minZ) * points[corner * 3 + 2];
                tessellator.addVertexWithUV(px, py, pz, u[corner], v[corner]);
            }
        }
    }
}
