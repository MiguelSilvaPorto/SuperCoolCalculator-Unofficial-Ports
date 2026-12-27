/*
 * Part of Super Cool Calculator (Unofficial Port).
 * ISBRH of the Star Anvil, unformed Star Forge blocks and the formed frame link ports;
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) blockstates and block models.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.forge.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarModel;
import io.github.miguelsilvaporto.sccport.forge.BlockFocusPylon;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForge;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/**
 * ISBRH of the Star Anvil and the Star Forge blocks. Formed forge cores and pylons emit no quads
 * (hidden blockstate; their geometry is drawn by the tile entity renderer); formed frames emit
 * the original frame port models toward linked neighbours.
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
            int meta = world.getBlockMetadata(x, y, z);
            if (block instanceof BlockStarAnvil) {
                Tessellator tessellator = Tessellator.instance;
                tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
                drawAnvil(tessellator, true, x, y, z, BlockStarAnvil.isXAxis(meta));
            } else if (block instanceof BlockStarForge) {
                if (BlockStarForge.isFormed(meta)) {
                    return true;
                }
                int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
                StarModel.bindAtlas();
                StarModel.emitWorld(Tessellator.instance, "star_forge", 0xFFFFFF, brightness, x, y, z, true);
            } else if (block instanceof BlockStarForgeFrame) {
                int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
                StarModel.bindAtlas();
                Tessellator tessellator = Tessellator.instance;
                if (!BlockStarForgeFrame.isFormed(meta)) {
                    StarModel.emitWorld(tessellator, "star_forge_frame", 0xFFFFFF, brightness, x, y, z, true);
                } else {
                    int[][] links = { { 0, -1, 0 }, { 1, 0, 3 }, { 0, 1, 2 }, { -1, 0, 1 } };
                    for (int[] link : links) {
                        if (linked(world, x + link[0], y, z + link[1])) {
                            StarModel.emitWorldRotated(
                                tessellator,
                                "star_forge/frame_port",
                                0xFFFFFF,
                                brightness,
                                x,
                                y,
                                z,
                                true,
                                link[2]);
                        }
                    }
                    if (exists(world, x, y + 1, z) && (world.getBlock(x, y + 1, z) instanceof BlockFocusPylon
                        || world.getBlock(x, y + 1, z) instanceof BlockStarForgeFrame)) {
                        StarModel
                            .emitWorld(tessellator, "star_forge/frame_port_up", 0xFFFFFF, brightness, x, y, z, true);
                    }
                }
            } else {
                if (BlockFocusPylon.isFormed(meta)) {
                    return true;
                }
                int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
                StarModel.bindAtlas();
                StarModel.emitWorld(Tessellator.instance, "focus_pylon", 0xFFFFFF, brightness, x, y, z, true);
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    private static boolean exists(IBlockAccess world, int x, int y, int z) {
        return !(world instanceof World) || ((World) world).blockExists(x, y, z);
    }

    private static boolean linked(IBlockAccess world, int x, int y, int z) {
        if (!exists(world, x, y, z)) {
            return false;
        }
        Block neighbor = world.getBlock(x, y, z);
        return neighbor instanceof BlockStarForgeFrame || neighbor instanceof BlockFocusPylon;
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
            if (block instanceof BlockStarAnvil) {
                tessellator.startDrawingQuads();
                drawAnvil(tessellator, false, 0.0D, 0.0D, 0.0D, BlockStarAnvil.isXAxis(metadata));
                tessellator.draw();
            } else {
                StarModel.bindAtlas();
                tessellator.startDrawingQuads();
                String part = block instanceof BlockStarForge ? "star_forge"
                    : (block instanceof BlockStarForgeFrame ? "star_forge_frame" : "focus_pylon");
                StarModel.emitWorld(tessellator, part, 0xFFFFFF, 0xF000F0, 0.0D, 0.0D, 0.0D, false);
                tessellator.draw();
            }
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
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
