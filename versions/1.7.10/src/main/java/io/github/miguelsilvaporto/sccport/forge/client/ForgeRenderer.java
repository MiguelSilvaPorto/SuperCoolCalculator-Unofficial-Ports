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
import io.github.miguelsilvaporto.sccport.forge.BlockFocusPylon;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForge;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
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
    private static final double[][] FACE_NORMALS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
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
        boolean known = block instanceof BlockStarAnvil || block instanceof BlockStarForge
            || block instanceof BlockStarForgeFrame
            || block instanceof BlockFocusPylon;
        if (!known) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            int meta = world.getBlockMetadata(x, y, z);
            if (block instanceof BlockStarAnvil) {
                drawAnvil(tessellator, true, x, y, z, BlockStarAnvil.isXAxis(meta));
            } else if (block instanceof BlockStarForge) {
                drawStarForge(tessellator, true, x, y, z, BlockStarForge.isFormed(meta), BlockStarForge.isLit(meta));
            } else if (block instanceof BlockStarForgeFrame) {
                drawFrame(tessellator, true, x, y, z, BlockStarForgeFrame.isFormed(meta));
            } else {
                drawPylon(tessellator, true, x, y, z, BlockFocusPylon.isFormed(meta));
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockStarAnvil) && !(block instanceof BlockStarForge)
            && !(block instanceof BlockStarForgeFrame)
            && !(block instanceof BlockFocusPylon)) {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            if (block instanceof BlockStarAnvil) {
                drawAnvil(tessellator, false, 0.0D, 0.0D, 0.0D, BlockStarAnvil.isXAxis(metadata));
            } else if (block instanceof BlockStarForge) {
                drawStarForge(tessellator, false, 0.0D, 0.0D, 0.0D, false, false);
            } else if (block instanceof BlockStarForgeFrame) {
                drawFrame(tessellator, false, 0.0D, 0.0D, 0.0D, false);
            } else {
                drawPylon(tessellator, false, 0.0D, 0.0D, 0.0D, false);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    private static void drawStarForge(Tessellator tessellator, boolean shaded, double ox, double oy, double oz,
        boolean formed, boolean lit) {
        IIcon steel = ForgeBlockIcons.forgeSteel;
        IIcon plate = ForgeBlockIcons.forgePlate;
        IIcon trim = ForgeBlockIcons.forgeTrim;
        IIcon vent = lit ? ForgeBlockIcons.forgeVentLit : ForgeBlockIcons.forgeVent;
        IIcon core = lit ? ForgeBlockIcons.forgeCoreLit : ForgeBlockIcons.forgeCore;
        if (!formed) {
            drawBox(tessellator, shaded, ox, oy, oz, 0, 0, 0, 16, 4, 16, plate, steel, steel);
            drawBox(tessellator, shaded, ox, oy, oz, 1, 4, 1, 15, 11, 15, vent, steel, core);
            drawBox(tessellator, shaded, ox, oy, oz, 5, 11, 5, 11, 12, 11, core, steel, core);
        } else {
            drawBox(tessellator, shaded, ox, oy, oz, 0, 0, 0, 16, 9, 16, plate, steel, steel);
            IIcon crystal = lit ? ForgeBlockIcons.forgeCrystalLit : ForgeBlockIcons.forgeCrystal;
            drawBox(tessellator, shaded, ox, oy, oz, 6, 9, 6, 10, 12.5, 10, crystal, steel, core);
            IIcon corner = lit ? ForgeBlockIcons.forgeCrystalLit : ForgeBlockIcons.forgeConduit;
            drawBox(tessellator, shaded, ox, oy, oz, 2, 9, 2, 4, 10.5, 4, corner, steel, trim);
            drawBox(tessellator, shaded, ox, oy, oz, 12, 9, 2, 14, 10.5, 4, corner, steel, trim);
            drawBox(tessellator, shaded, ox, oy, oz, 12, 9, 12, 14, 10.5, 14, corner, steel, trim);
            drawBox(tessellator, shaded, ox, oy, oz, 2, 9, 12, 4, 10.5, 14, corner, steel, trim);
        }
    }

    private static void drawFrame(Tessellator tessellator, boolean shaded, double ox, double oy, double oz,
        boolean formed) {
        if (formed) {
            drawBox(
                tessellator,
                shaded,
                ox,
                oy,
                oz,
                0,
                0,
                0,
                16,
                5,
                16,
                ForgeBlockIcons.forgePlate,
                ForgeBlockIcons.forgeSteel,
                ForgeBlockIcons.forgeTrim);
        } else {
            drawBox(
                tessellator,
                shaded,
                ox,
                oy,
                oz,
                0,
                0,
                0,
                16,
                16,
                16,
                ForgeBlockIcons.forgePlate,
                ForgeBlockIcons.forgeTread,
                ForgeBlockIcons.forgeSteel);
        }
    }

    private static void drawPylon(Tessellator tessellator, boolean shaded, double ox, double oy, double oz,
        boolean formed) {
        IIcon crystal = formed ? ForgeBlockIcons.forgeCrystalLit : ForgeBlockIcons.forgeCrystal;
        if (crystal == null) {
            crystal = ForgeBlockIcons.forgeCrystal;
        }
        drawBox(
            tessellator,
            shaded,
            ox,
            oy,
            oz,
            2,
            0,
            2,
            14,
            3,
            14,
            ForgeBlockIcons.forgeTrim,
            ForgeBlockIcons.forgeSteel,
            ForgeBlockIcons.forgeSteel);
        drawBox(
            tessellator,
            shaded,
            ox,
            oy,
            oz,
            4,
            3,
            4,
            12,
            5,
            12,
            ForgeBlockIcons.forgeJoint,
            ForgeBlockIcons.forgeJoint,
            ForgeBlockIcons.forgeJoint);
        drawBox(tessellator, shaded, ox, oy, oz, 5, 5, 5, 11, 13.5, 11, crystal, crystal, crystal);
        drawBox(
            tessellator,
            shaded,
            ox,
            oy,
            oz,
            6,
            13.5,
            6,
            10,
            16,
            10,
            ForgeBlockIcons.forgeRing,
            ForgeBlockIcons.forgeTrim,
            ForgeBlockIcons.forgeTrim);
    }

    private static void drawAnvil(Tessellator tessellator, boolean shaded, double ox, double oy, double oz,
        boolean xAxis) {
        IIcon base = ForgeBlockIcons.anvilBase;
        IIcon bottom = ForgeBlockIcons.anvilBottom;
        IIcon core = ForgeBlockIcons.anvilCoreLit;
        IIcon end = ForgeBlockIcons.anvilEnd;
        IIcon side = ForgeBlockIcons.anvilSide;
        IIcon top = ForgeBlockIcons.anvilTop;
        if (base == null) {
            return;
        }
        drawBox(tessellator, shaded, ox, oy, oz, 2, 0, 2, 14, 4, 14, top, bottom, base);
        if (xAxis) {
            drawBox(tessellator, shaded, ox, oy, oz, 3, 4, 4, 13, 5, 12, core, end, end);
            drawBox(tessellator, shaded, ox, oy, oz, 4, 5, 6, 12, 10, 10, end, end, side);
            drawBox(tessellator, shaded, ox, oy, oz, 0, 10, 3, 16, 16, 13, top, end, side);
        } else {
            drawBox(tessellator, shaded, ox, oy, oz, 4, 4, 3, 12, 5, 13, core, end, end);
            drawBox(tessellator, shaded, ox, oy, oz, 6, 5, 4, 10, 10, 12, end, end, side);
            drawBox(tessellator, shaded, ox, oy, oz, 3, 10, 0, 13, 16, 16, top, end, side);
        }
    }

    private static void drawBox(Tessellator tessellator, boolean shaded, double ox, double oy, double oz, double x1,
        double y1, double z1, double x2, double y2, double z2, IIcon top, IIcon bottom, IIcon side) {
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
            // In a slot the game's own item light already darkens the sides.
            float shade = shaded ? FACE_SHADE[face] : 1.0F;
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
