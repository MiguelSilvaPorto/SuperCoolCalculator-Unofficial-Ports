package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Draws the item picture of our blocks with the depth test on. The achievement notice switches it off, which is fine
 * for a plain cube, but the parts of a frame then show through each other.
 */
@SideOnly(Side.CLIENT)
public final class SolidIcon implements ISimpleBlockRenderingHandler {

    private final ISimpleBlockRenderingHandler shape;

    private SolidIcon(ISimpleBlockRenderingHandler shape) {
        this.shape = shape;
    }

    public static void register(ISimpleBlockRenderingHandler shape) {
        RenderingRegistry.registerBlockHandler(new SolidIcon(shape));
    }

    public static void register(int renderId, ISimpleBlockRenderingHandler shape) {
        RenderingRegistry.registerBlockHandler(renderId, new SolidIcon(shape));
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (GL11.glIsEnabled(GL11.GL_DEPTH_TEST)) {
            shape.renderInventoryBlock(block, metadata, modelId, renderer);
            return;
        }
        boolean writes = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        try {
            shape.renderInventoryBlock(block, metadata, modelId, renderer);
        } finally {
            GL11.glDepthMask(writes);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        return shape.renderWorldBlock(world, x, y, z, block, modelId, renderer);
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return shape.shouldRender3DInInventory(modelId);
    }

    @Override
    public int getRenderId() {
        return shape.getRenderId();
    }
}
