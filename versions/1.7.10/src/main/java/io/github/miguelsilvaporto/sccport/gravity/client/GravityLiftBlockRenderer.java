/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The lift cube with its always bright top,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), models/block/gravity_lift.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class GravityLiftBlockRenderer implements ISimpleBlockRenderingHandler {

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float[][] NORMALS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    private final int renderId;

    GravityLiftBlockRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int model,
        RenderBlocks renderer) {
        boolean drawn = renderer.renderStandardBlock(block, x, y, z);
        if (!renderer.hasOverrideBlockTexture() && block.shouldSideBeRendered(world, x, y + 1, z, 1)) {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(FULL_BRIGHT);
            tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            boolean occlusion = renderer.enableAO;
            renderer.enableAO = false;
            // A hair above the shaded top, which it covers completely.
            renderer.renderFaceYPos(block, x, y + 0.0005D, z, block.getIcon(1, 0));
            renderer.enableAO = occlusion;
            drawn = true;
        }
        return drawn;
    }

    @Override
    public void renderInventoryBlock(Block block, int meta, int model, RenderBlocks renderer) {
        renderer.setRenderBoundsFromBlock(block);
        GL11.glPushMatrix();
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        Tessellator tessellator = Tessellator.instance;
        for (int side = 0; side < 6; side++) {
            tessellator.startDrawingQuads();
            tessellator.setNormal(NORMALS[side][0], NORMALS[side][1], NORMALS[side][2]);
            switch (side) {
                case 0:
                    renderer.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, block.getIcon(side, meta));
                    break;
                case 1:
                    renderer.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, block.getIcon(side, meta));
                    break;
                case 2:
                    renderer.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, block.getIcon(side, meta));
                    break;
                case 3:
                    renderer.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, block.getIcon(side, meta));
                    break;
                case 4:
                    renderer.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, block.getIcon(side, meta));
                    break;
                default:
                    renderer.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, block.getIcon(side, meta));
            }
            tessellator.draw();
        }
        GL11.glPopMatrix();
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
