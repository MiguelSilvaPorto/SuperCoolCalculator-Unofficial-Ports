/*
 * Shape and texture mapping taken from the Super Cool Calculator 1.7.3 Processing Calculator
 * model assets/scc/models/block/processing_calculator*.json by XxRonaldxX (MIT).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;

/**
 * Draws the Processing Calculator with the real 1.7.3 model. The whole model turns with the block, so the gold edge of
 * every side lies towards the machine, also when it looks up or down. A plain cube cannot turn its textures.
 */
@SideOnly(Side.CLIENT)
public final class ProcessingCalculatorRenderer implements ISimpleBlockRenderingHandler {

    /** From, to, direction, texture and, for the inner walls of the two recesses, their piece of the texture. */
    static final int[][] FACES = {
        { 0, 0, 0, 16, 0, 16, 0, 5 },
        { 4, 12, 14, 12, 12, 16, 0, 1, 3, 7, 4, 8 },
        { 3, 13, 0, 13, 13, 2, 0, 0, 2, 7, 3, 8 },
        { 16, 0, 0, 16, 16, 16, 5, 3 },
        { 3, 3, 0, 3, 13, 2, 5, 0, 2, 7, 3, 8 },
        { 4, 4, 14, 4, 12, 16, 5, 1, 3, 7, 4, 8 },
        { 0, 0, 0, 16, 3, 0, 2, 0 },
        { 0, 3, 0, 3, 16, 0, 2, 0 },
        { 13, 3, 0, 16, 16, 0, 2, 0 },
        { 3, 13, 0, 13, 16, 0, 2, 0 },
        { 3, 3, 2, 13, 13, 2, 2, 0 },
        { 4, 4, 14, 12, 12, 14, 3, 1 },
        { 0, 0, 16, 16, 4, 16, 3, 1 },
        { 0, 4, 16, 4, 16, 16, 3, 1 },
        { 12, 4, 16, 16, 16, 16, 3, 1 },
        { 4, 12, 16, 12, 16, 16, 3, 1 },
        { 0, 16, 0, 16, 16, 16, 1, 4 },
        { 3, 3, 0, 13, 3, 2, 1, 0, 2, 7, 3, 8 },
        { 4, 4, 14, 12, 4, 16, 1, 1, 3, 7, 4, 8 },
        { 0, 0, 0, 0, 16, 16, 4, 2 },
        { 12, 4, 14, 12, 12, 16, 4, 1, 3, 7, 4, 8 },
        { 13, 3, 0, 13, 13, 2, 4, 0, 2, 7, 3, 8 },
    };

    private static final float[][] BOXES = new float[FACES.length][];
    private static final TransferCalculatorRenderer.Face[] DRAWN = new TransferCalculatorRenderer.Face[FACES.length];
    private static final int[][] NORMALS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };

    static {
        for (int i = 0; i < FACES.length; i++) {
            int[] face = FACES[i];
            BOXES[i] = new float[] { face[0], face[1], face[2], face[3], face[4], face[5] };
            float[] uv = face.length > 8 ? new float[] { face[8], face[9], face[10], face[11] }
                : TransferCalculatorRenderer.defaultUv(BOXES[i], face[6]);
            DRAWN[i] = new TransferCalculatorRenderer.Face(face[7], uv, false);
        }
    }

    private final int renderId;

    public ProcessingCalculatorRenderer(int renderId) {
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
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockProcessingCalculator)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        draw(tessellator, (BlockProcessingCalculator) block, metadata, 0, 0, 0, 0xF000F0, false);
        tessellator.draw();
        GL11.glPopMatrix();
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockProcessingCalculator)) {
            return false;
        }
        int metadata = world.getBlockMetadata(x, y, z);
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        Tessellator tessellator = Tessellator.instance;
        draw(tessellator, (BlockProcessingCalculator) block, metadata, x, y, z, brightness, true);
        CableWireRenderer.draw(world, x, y, z, block, metadata, tessellator, true, brightness);
        return true;
    }

    private static void draw(Tessellator tessellator, BlockProcessingCalculator block, int metadata, int x, int y,
        int z, int brightness, boolean shaded) {
        int facing = BlockProcessingCalculator.facingOf(metadata);
        boolean active = BlockProcessingCalculator.isActive(metadata);
        tessellator.setBrightness(brightness);
        for (int i = 0; i < FACES.length; i++) {
            IIcon icon = block.modelIcon(FACES[i][7], active);
            if (icon == null) {
                continue;
            }
            int[] out = NORMALS[FACES[i][6]];
            float[] normal = TransferCalculatorRenderer.rotateNormal(out[0], out[1], out[2], facing);
            tessellator.setNormal(normal[0], normal[1], normal[2]);
            float shade = !shaded || normal[1] > 0.5F ? 1.0F
                : normal[1] < -0.5F ? 0.5F : Math.abs(normal[2]) > 0.5F ? 0.8F : 0.6F;
            tessellator.setColorOpaque_F(shade, shade, shade);
            TransferCalculatorRenderer
                .addFace(tessellator, icon, DRAWN[i], BOXES[i], FACES[i][6], facing, x, y, z, 1.0D / 16.0D);
        }
    }
}
