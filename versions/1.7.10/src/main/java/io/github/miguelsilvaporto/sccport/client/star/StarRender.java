/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Ghost previews, held-item checks and floating item helpers adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), client/star/{StarForgeRenderer,GreatHarvesterRenderer,
 * GreatCrafterRenderer,StarQuarryRenderer}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Fixed-function helpers shared by the star renderers. */
@SideOnly(Side.CLIENT)
public final class StarRender {

    private static final int GHOST_RGB = 0x9BF2FF;
    private static final RenderBlocks BLOCK_RENDERER = new RenderBlocks();

    private StarRender() {}

    public static boolean anim() {
        return true;
    }

    public static boolean playerHolds(Item... items) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return false;
        }
        EntityPlayer player = minecraft.thePlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() == null) {
            return false;
        }
        for (Item item : items) {
            if (item != null && held.getItem() == item) {
                return true;
            }
        }
        return false;
    }

    public static boolean playerNear(double x, double y, double z, double maxDistanceSquared) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return false;
        }
        return minecraft.thePlayer.getDistanceSq(x, y, z) <= maxDistanceSquared;
    }

    /**
     * Translucent preview of a block model at a block-local offset, plus its cyan line box.
     * The caller has already translated the OpenGL matrix to the core block.
     */
    public static void ghost(String model, double lx, double ly, double lz, float alpha, double[] box) {
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.01F);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(false);
        StarModel.bindAtlas();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glTranslated(lx + 0.5D, ly + 0.5D, lz + 0.5D);
        GL11.glScalef(0.96F, 0.96F, 0.96F);
        GL11.glTranslated(-0.5D, -0.5D, -0.5D);
        StarModel.draw(model, GHOST_RGB, 0xF000F0, alpha, true);
        GL11.glPopMatrix();
        if (box != null) {
            int previousTexture2 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glPushMatrix();
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glLineWidth(1.0F);
            float lineAlpha = Math.min(1.0F, alpha * 2.2F);
            double x1 = lx + box[0] - 0.002D;
            double y1 = ly + box[1] - 0.002D;
            double z1 = lz + box[2] - 0.002D;
            double x2 = lx + box[3] + 0.002D;
            double y2 = ly + box[4] + 0.002D;
            double z2 = lz + box[5] + 0.002D;
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawing(GL11.GL_LINES);
            tessellator.setColorRGBA_F(0.45F, 0.9F, 1.0F, lineAlpha);
            line(tessellator, x1, y1, z1, x2, y1, z1);
            line(tessellator, x2, y1, z1, x2, y1, z2);
            line(tessellator, x2, y1, z2, x1, y1, z2);
            line(tessellator, x1, y1, z2, x1, y1, z1);
            line(tessellator, x1, y2, z1, x2, y2, z1);
            line(tessellator, x2, y2, z1, x2, y2, z2);
            line(tessellator, x2, y2, z2, x1, y2, z2);
            line(tessellator, x1, y2, z2, x1, y2, z1);
            line(tessellator, x1, y1, z1, x1, y2, z1);
            line(tessellator, x2, y1, z1, x2, y2, z1);
            line(tessellator, x2, y1, z2, x2, y2, z2);
            line(tessellator, x1, y1, z2, x1, y2, z2);
            tessellator.draw();
            GL11.glLineWidth(1.0F);
            GL11.glPopMatrix();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture2);
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
        GL11.glPopAttrib();
    }

    private static void line(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2,
        double z2) {
        tessellator.addVertex(x1, y1, z1);
        tessellator.addVertex(x2, y2, z2);
    }

    /** Floating item sprite, upright and rotating around Y, like the original FIXED item display. */
    public static void drawItem(ItemStack stack, double x, double y, double z, float yawDegrees, float scale) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Block block = Block.getBlockFromItem(stack.getItem());
        IIcon icon = block == null || block == Blocks.air ? stack.getIconIndex() : null;
        if ((block == null || block == Blocks.air) && icon == null) {
            return;
        }
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDepthMask(true);
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(yawDegrees, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(scale, scale, scale);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (block != null && block != Blocks.air) {
                StarModel.bindAtlas();
                Tessellator.instance.setBrightness(0xF000F0);
                BLOCK_RENDERER.renderBlockAsItem(block, stack.getItemDamage(), 1.0F);
                return;
            }
            ResourceLocation texture = stack.getItemSpriteNumber() == 0 ? TextureMap.locationBlocksTexture
                : TextureMap.locationItemsTexture;
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(texture);
            GL11.glTranslatef(-0.5F, -0.5F, 0.0F);
            Tessellator tessellator = Tessellator.instance;
            float minU = icon.getMinU();
            float maxU = icon.getMaxU();
            float minV = icon.getMinV();
            float maxV = icon.getMaxV();
            tessellator.startDrawingQuads();
            tessellator.setBrightness(0xF000F0);
            tessellator.setNormal(0.0F, 0.0F, 1.0F);
            tessellator.addVertexWithUV(0.0D, 0.0D, 0.0D, maxU, maxV);
            tessellator.addVertexWithUV(1.0D, 0.0D, 0.0D, minU, maxV);
            tessellator.addVertexWithUV(1.0D, 1.0D, 0.0D, minU, minV);
            tessellator.addVertexWithUV(0.0D, 1.0D, 0.0D, maxU, minV);
            tessellator.draw();
            tessellator.startDrawingQuads();
            tessellator.setBrightness(0xF000F0);
            tessellator.setNormal(0.0F, 0.0F, -1.0F);
            tessellator.addVertexWithUV(0.0D, 1.0D, -0.0625D, maxU, minV);
            tessellator.addVertexWithUV(1.0D, 1.0D, -0.0625D, minU, minV);
            tessellator.addVertexWithUV(1.0D, 0.0D, -0.0625D, minU, maxV);
            tessellator.addVertexWithUV(0.0D, 0.0D, -0.0625D, maxU, maxV);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
            GL11.glPopAttrib();
        }
    }
}
