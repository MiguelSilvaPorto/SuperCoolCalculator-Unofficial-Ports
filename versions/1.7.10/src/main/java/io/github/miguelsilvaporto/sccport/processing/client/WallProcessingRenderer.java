/*
 * Part of Super Cool Calculator (Unofficial Port).
 * World and inventory renderer of the wall_processing_calculator panel; plate and textures
 * follow the original wall models, the cable wires come from CableWireRenderer.
 */
package io.github.miguelsilvaporto.sccport.processing.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.CableWireRenderer;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

/** ISBRH of the wall Processing Calculator: a 12x12x1.8 plate turned by its facing. */
@SideOnly(Side.CLIENT)
public final class WallProcessingRenderer implements ISimpleBlockRenderingHandler {

    private static final double[] PLATE = BlockModelRenderer.box(2, 2, 0.2D, 14, 14, 2);
    private static final double[][] PLATE_UV = BlockModelRenderer.uvs(
        new double[] { 2, 14, 14, 16 },
        new double[] { 2, 0, 14, 2 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 2, 2, 14 },
        new double[] { 14, 2, 16, 14 });

    private final int renderId;

    public WallProcessingRenderer(int renderId) {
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
        if (!(block instanceof BlockWallProcessingCalculator)) {
            return false;
        }
        int metadata = world.getBlockMetadata(x, y, z);
        BlockProcessingCalculator calculator = (BlockProcessingCalculator) block;
        boolean active = BlockProcessingCalculator.isActive(metadata);
        IIcon[] icons = { calculator.modelIcon(5, active), calculator.modelIcon(4, active),
            calculator.modelIcon(0, active), calculator.modelIcon(1, active), calculator.modelIcon(2, active),
            calculator.modelIcon(3, active) };
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        Tessellator tessellator = Tessellator.instance;
        BlockModelRenderer.drawBox(
            tessellator,
            x,
            y,
            z,
            PLATE,
            PLATE_UV,
            icons,
            BlockProcessingCalculator.facingOf(metadata),
            true,
            brightness);
        CableWireRenderer.draw(world, x, y, z, block, metadata, tessellator, true, brightness);
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockWallProcessingCalculator)) {
            return;
        }
        // Same bounds, turn and face icons as RenderBlocks.renderBlockAsItem used for this block
        // before it had a custom render type, so the item keeps its old form.
        double[] box = BlockWallProcessingCalculator.panelBox(ForgeDirection.NORTH.ordinal());
        renderer.setRenderBounds(
            (float) box[0],
            (float) box[1],
            (float) box[2],
            (float) box[3],
            (float) box[4],
            (float) box[5]);
        GL11.glPushMatrix();
        try {
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            Tessellator tessellator = Tessellator.instance;
            IIcon icon = block.getIcon(0, metadata);
            if (icon != null) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(0.0F, -1.0F, 0.0F);
                renderer.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, icon);
                tessellator.draw();
            }
            icon = block.getIcon(1, metadata);
            if (icon != null) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(0.0F, 1.0F, 0.0F);
                renderer.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, icon);
                tessellator.draw();
            }
            icon = block.getIcon(2, metadata);
            if (icon != null) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(0.0F, 0.0F, -1.0F);
                renderer.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, icon);
                tessellator.draw();
            }
            icon = block.getIcon(3, metadata);
            if (icon != null) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(0.0F, 0.0F, 1.0F);
                renderer.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, icon);
                tessellator.draw();
            }
            icon = block.getIcon(4, metadata);
            if (icon != null) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(-1.0F, 0.0F, 0.0F);
                renderer.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, icon);
                tessellator.draw();
            }
            icon = block.getIcon(5, metadata);
            if (icon != null) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(1.0F, 0.0F, 0.0F);
                renderer.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, icon);
                tessellator.draw();
            }
        } finally {
            GL11.glPopMatrix();
        }
    }
}
