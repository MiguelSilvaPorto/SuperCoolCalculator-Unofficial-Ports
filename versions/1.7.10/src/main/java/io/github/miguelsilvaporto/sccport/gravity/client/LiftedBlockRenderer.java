/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Draws a carried or thrown block with the light of its place, as the game draws falling sand.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gravity.LiftedBlockEntity;

@SideOnly(Side.CLIENT)
final class LiftedBlockRenderer extends Render {

    private final RenderBlocks blocks = new RenderBlocks();

    LiftedBlockRenderer() {
        shadowSize = 0.5F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        LiftedBlockEntity lifted = (LiftedBlockEntity) entity;
        Block block = lifted.block();
        if (block == null || block == Blocks.air) {
            return;
        }
        bindEntityTexture(entity);
        int bx = MathHelper.floor_double(entity.posX);
        int by = MathHelper.floor_double(entity.posY + 0.5D);
        int bz = MathHelper.floor_double(entity.posZ);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glDisable(GL11.GL_LIGHTING);
            blocks.blockAccess = new SingleBlockView(entity.worldObj, bx, by, bz, block, lifted.meta());
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.setTranslation(-bx - 0.5D, -by, -bz - 0.5D);
            blocks.renderBlockAllFaces(block, bx, by, bz);
            tessellator.setTranslation(0.0D, 0.0D, 0.0D);
            tessellator.draw();
        } finally {
            blocks.blockAccess = null;
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationBlocksTexture;
    }
}
