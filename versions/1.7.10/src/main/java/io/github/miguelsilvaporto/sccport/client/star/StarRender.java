/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Ghost previews, held-item checks and floating item helpers adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), client/star/{StarForgeRenderer,GreatHarvesterRenderer,
 * GreatCrafterRenderer,StarQuarryRenderer}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import java.nio.FloatBuffer;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cradle.CradleModel;
import io.github.miguelsilvaporto.sccport.structure.StructureStyle;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** Fixed-function helpers shared by the star renderers. */
@SideOnly(Side.CLIENT)
public final class StarRender {

    private static final RenderBlocks BLOCK_RENDERER = new RenderBlocks();
    /** LWJGL demands room for 16 values, however few the state has. */
    private static final FloatBuffer COLOR_SCRATCH = BufferUtils.createFloatBuffer(16);

    private StarRender() {}

    public static boolean anim() {
        return TerminalClientConfig.get()
            .isStarAnimations();
    }

    /**
     * Squared distance from the player's feet to a world point. On the client posY is at the
     * eyes in 1.7.10, so the bounding box bottom is used like the server's feet position.
     */
    public static boolean playerNear(double x, double y, double z, double maxDistanceSquared) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return false;
        }
        EntityPlayer player = minecraft.thePlayer;
        double dx = player.posX - x;
        double dy = player.boundingBox.minY - y;
        double dz = player.posZ - z;
        return dx * dx + dy * dy + dz * dz <= maxDistanceSquared;
    }

    /**
     * Translucent preview of a block model at a block-local offset, plus its cyan line box.
     * The caller has already translated the OpenGL matrix to the core block.
     */
    public static void ghost(String model, double lx, double ly, double lz, float alpha, double[] box) {
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int previousShade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
        float previousLineWidth = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
        boolean previousDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        COLOR_SCRATCH.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR_SCRATCH);
        COLOR_SCRATCH.rewind();
        float previousRed = COLOR_SCRATCH.get();
        float previousGreen = COLOR_SCRATCH.get();
        float previousBlue = COLOR_SCRATCH.get();
        float previousAlpha = COLOR_SCRATCH.get();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_LINE_BIT
                | GL11.GL_POLYGON_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.01F);
            GL11.glDepthMask(false);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            StarModel.bindAtlas();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glTranslated(lx + 0.5D, ly + 0.5D, lz + 0.5D);
            GL11.glScalef(StructureStyle.GHOST_SCALE, StructureStyle.GHOST_SCALE, StructureStyle.GHOST_SCALE);
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            if (cradleModel(model)) {
                CradleModel.draw(model, StructureStyle.GHOST_RGB, StructureStyle.FULL_BRIGHT, alpha, true);
            } else {
                StarModel.draw(model, StructureStyle.GHOST_RGB, StructureStyle.FULL_BRIGHT, alpha, true);
            }
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            if (box != null) {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false);
                GL11.glLineWidth(1.0F);
                float lineAlpha = (float) Math.min(1.0D, (double) alpha * StructureStyle.LINE_ALPHA_FACTOR);
                double x1 = lx + box[0] - StructureStyle.LINE_INFLATE;
                double y1 = ly + box[1] - StructureStyle.LINE_INFLATE;
                double z1 = lz + box[2] - StructureStyle.LINE_INFLATE;
                double x2 = lx + box[3] + StructureStyle.LINE_INFLATE;
                double y2 = ly + box[4] + StructureStyle.LINE_INFLATE;
                double z2 = lz + box[5] + StructureStyle.LINE_INFLATE;
                Tessellator tessellator = Tessellator.instance;
                tessellator.startDrawing(GL11.GL_LINES);
                tessellator.setBrightness(StructureStyle.FULL_BRIGHT);
                tessellator.setColorRGBA_F(
                    StructureStyle.LINE_RED,
                    StructureStyle.LINE_GREEN,
                    StructureStyle.LINE_BLUE,
                    lineAlpha);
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
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glDepthMask(previousDepthMask);
            GL11.glShadeModel(previousShade);
            GL11.glLineWidth(previousLineWidth);
            GL11.glColor4f(previousRed, previousGreen, previousBlue, previousAlpha);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
        }
    }

    private static boolean cradleModel(String model) {
        return "confinement_coil".equals(model) || "cradle_deck".equals(model) || "cradle_obelisk".equals(model);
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
