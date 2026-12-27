package io.github.miguelsilvaporto.sccport.crafter.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter;

/** Approximation of the original energy ring and four corner beams of a formed Great Crafter. */
@SideOnly(Side.CLIENT)
public class GreatCrafterRenderer extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityGreatCrafter)) {
            return;
        }
        TileEntityGreatCrafter great = (TileEntityGreatCrafter) tile;
        if (!great.isComplete() || great.getWorldObj() == null) {
            return;
        }
        float time = (float) (great.getWorldObj()
            .getTotalWorldTime() % 1200L) + partialTicks;
        float pulse = 0.5F + 0.5F * (float) Math.sin(time * 0.12D);
        int rgb = great.tier() == null ? 0x5FC9F8
            : great.tier()
                .color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        float alpha = great.isActive() ? 0.35F + 0.45F * pulse : 0.12F + 0.18F * pulse;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef((float) x + 0.5F, (float) y + 0.5F, (float) z + 0.5F);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glLineWidth(2.0F);
            Tessellator tessellator = Tessellator.instance;

            // Two rotating rings around the core.
            for (int ring = 0; ring < 2; ring++) {
                float radius = ring == 0 ? 0.56F : 0.42F;
                float height = ring == 0 ? -0.32F : 0.22F;
                float rotation = (ring == 0 ? time : -time * 0.7F) * 0.025F;
                tessellator.startDrawing(GL11.GL_LINE_LOOP);
                tessellator.setColorRGBA_F(r, g, b, alpha);
                for (int i = 0; i < 28; i++) {
                    double angle = rotation + i * (Math.PI * 2.0D / 28.0D);
                    tessellator.addVertex(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
                }
                tessellator.draw();
            }

            // Four beams above the corner spires.
            float corner = 0.38F;
            float beamTop = 0.62F + 0.08F * pulse;
            float beamAlpha = great.isActive() ? 0.26F + 0.34F * pulse : 0.08F + 0.10F * pulse;
            tessellator.startDrawing(GL11.GL_LINES);
            tessellator.setColorRGBA_F(r, g, b, beamAlpha);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    tessellator.addVertex(sx * corner, -0.5D, sz * corner);
                    tessellator.addVertex(sx * corner, beamTop, sz * corner);
                }
            }
            tessellator.draw();
        } catch (RuntimeException ignored) {
            // Animation must never crash rendering.
        } finally {
            GL11.glLineWidth(1.0F);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
