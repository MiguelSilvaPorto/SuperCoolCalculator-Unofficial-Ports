/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The beam between two Gravity Lifts,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/cosmos/GravityLiftRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gravity.TileEntityGravityLift;

/** The beacon beam of the game with the numbers of the original: colour, radius 0.06 and 0.32, half texture. */
@SideOnly(Side.CLIENT)
final class GravityLiftRenderer extends TileEntitySpecialRenderer {

    private static final ResourceLocation BEAM = new ResourceLocation("textures/entity/beacon_beam.png");
    private static final int RGB = 0x6FDDF5;
    private static final float TEXTURE_SCALE = 0.5F;
    private static final float CORE = 0.06F;
    private static final float GLOW = 0.32F;

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partial) {
        int up = tile instanceof TileEntityGravityLift ? ((TileEntityGravityLift) tile).up() : 0;
        if (up <= 1 || tile.getWorldObj() == null) {
            return;
        }
        int height = up - 1;
        float time = tile.getWorldObj()
            .getTotalWorldTime() % 40L + partial;
        float scroll = -time * 0.2F - MathHelper.floor_float(-time * 0.1F);
        scroll -= MathHelper.floor_float(scroll);
        GlState state = GlState.bright();
        try {
            bindTexture(BEAM);
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            GL11.glTranslated(x + 0.5D, y + 1.0D, z + 0.5D);
            state.solid();
            GL11.glPushMatrix();
            GL11.glRotatef(time * 2.25F - 45.0F, 0.0F, 1.0F, 0.0F);
            float from = -1.0F + scroll;
            tube(
                height,
                255,
                from,
                height * TEXTURE_SCALE * (0.5F / CORE) + from,
                0.0F,
                CORE,
                CORE,
                0.0F,
                -CORE,
                0.0F,
                0.0F,
                -CORE);
            GL11.glPopMatrix();
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(770, 771, 1, 0);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
            GL11.glDepthMask(false);
            tube(height, 32, from, height * TEXTURE_SCALE + from, -GLOW, -GLOW, GLOW, -GLOW, -GLOW, GLOW, GLOW, GLOW);
        } finally {
            state.restore();
        }
    }

    private static void tube(int height, int alpha, float minV, float maxV, float x1, float z1, float x2, float z2,
        float x3, float z3, float x4, float z4) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_I(RGB, alpha);
        side(tessellator, height, x1, z1, x2, z2, minV, maxV);
        side(tessellator, height, x4, z4, x3, z3, minV, maxV);
        side(tessellator, height, x2, z2, x4, z4, minV, maxV);
        side(tessellator, height, x3, z3, x1, z1, minV, maxV);
        tessellator.draw();
    }

    private static void side(Tessellator tessellator, int height, float x1, float z1, float x2, float z2, float minV,
        float maxV) {
        tessellator.addVertexWithUV(x1, height, z1, 1.0D, maxV);
        tessellator.addVertexWithUV(x1, 0.0D, z1, 1.0D, minV);
        tessellator.addVertexWithUV(x2, 0.0D, z2, 0.0D, minV);
        tessellator.addVertexWithUV(x2, height, z2, 0.0D, maxV);
    }
}
