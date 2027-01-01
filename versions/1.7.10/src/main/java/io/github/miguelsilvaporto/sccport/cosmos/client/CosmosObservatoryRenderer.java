/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Observatory hologram adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/ObservatoryRenderer.java. 1.7.10 draws the floating panel with Tessellator quads and
 * the vanilla font renderer; no shader pack is required.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosText;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityObservatory;

@SideOnly(Side.CLIENT)
final class CosmosObservatoryRenderer extends TileEntitySpecialRenderer {

    private static final float SCALE = 0.0105F;

    @Override
    public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float partialTicks) {
        if (!(tileEntity instanceof TileEntityObservatory) || tileEntity.getWorldObj() == null) {
            return;
        }
        TileEntityObservatory tile = (TileEntityObservatory) tileEntity;
        FontRenderer font = func_147498_b();
        if (font == null || field_147501_a == null) {
            return;
        }
        double vx = field_147501_a.field_147560_j - (tile.xCoord + 0.5D);
        double vy = field_147501_a.field_147561_k - (tile.yCoord + 1.62D);
        double vz = field_147501_a.field_147558_l - (tile.zCoord + 0.5D);
        double distance = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (distance > 36.0D) {
            return;
        }
        float fade = distance <= 28.0D ? 1.0F : (float) ((36.0D - distance) / 8.0D);
        NBTTagCompound summary = tile.summary();
        int on = summary.hasKey("on") ? summary.getInteger("on") : -1;
        long time = tile.getWorldObj()
            .getTotalWorldTime();
        float bob = (float) (Math.sin((time + partialTicks) * 0.05D) * 0.03D);
        float yaw = (float) Math.toDegrees(Math.atan2(vx, vz));
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 1.62D + bob, z + 0.5D);
        GL11.glRotatef(-yaw, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(-SCALE, -SCALE, SCALE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);

        int frame = on < 0 ? 0xFF8D97AB
            : (on == 0 ? 0xFFF07178 : (summary.getInteger("w") > 0 ? 0xFFF2C14E : 0xFF5FD97F));
        float fr = ((frame >> 16) & 0xFF) / 255.0F;
        float fg = ((frame >> 8) & 0xFF) / 255.0F;
        float fb = (frame & 0xFF) / 255.0F;
        // Backing quad (150 x 64 texels) and 1 texel frame.
        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        tess.setColorRGBA_F(0.012F, 0.024F, 0.27F, 0.72F * fade);
        tess.addVertex(-75.0D, 0.0D, 0.0D);
        tess.addVertex(75.0D, 0.0D, 0.0D);
        tess.addVertex(75.0D, 64.0D, 0.0D);
        tess.addVertex(-75.0D, 64.0D, 0.0D);
        tess.setColorRGBA_F(fr, fg, fb, 0.85F * fade);
        quad(tess, -75.0D, 0.0D, 75.0D, 1.0D);
        quad(tess, -75.0D, 63.0D, 75.0D, 64.0D);
        quad(tess, -75.0D, 0.0D, -74.0D, 64.0D);
        quad(tess, 74.0D, 0.0D, 75.0D, 64.0D);
        tess.draw();

        String header = CosmosText.tr("scc.obs.holo.title", "FACTORY - LAST HOUR");
        font.drawString(header, -71, 5, 0xFF000000 | frame);
        int lineY = 17;
        if (on < 0) {
            font.drawString(CosmosText.tr("scc.obs.holo.nonet", "No network"), -71, lineY, 0xFFF2C14E);
        } else if (on == 0) {
            font.drawString(CosmosText.tr("scc.obs.holo.offline", "Network offline"), -71, lineY, 0xFFF07178);
        } else if (!summary.hasKey("m") || summary.getInteger("m") <= 0 && summary.getIntArray("h").length == 0) {
            font.drawString(CosmosText.tr("scc.obs.holo.waiting", "Recording - no data yet"), -71, lineY, 0xFFF2C14E);
        } else {
            int util = summary.getInteger("u");
            String load = CosmosText.tr("scc.obs.holo.util", "load") + " " + ((util + 5) / 10) + "%";
            font.drawString(load, -71, lineY, 0xFFE8EDF5);
            font.drawString(
                CosmosText.trf("scc.obs.holo.machines", "%s machines", Integer.valueOf(summary.getInteger("m"))),
                -71,
                lineY + 11,
                0xFF8D97AB);
            font.drawString(
                CosmosText.trf("scc.obs.holo.jobs", "%s orders/h", Integer.valueOf(summary.getInteger("j"))),
                -71,
                lineY + 22,
                0xFF8D97AB);
            int blocked = summary.getInteger("w");
            int hints = summary.getInteger("s");
            String status = blocked > 0
                ? CosmosText.trf("scc.obs.holo.blocked", "%s machine(s) blocked", Integer.valueOf(blocked))
                : (hints > 0
                    ? CosmosText.trf("scc.obs.holo.tips", "%s hint(s) - open the window", Integer.valueOf(hints))
                    : CosmosText.tr("scc.obs.holo.fine", "All running smoothly"));
            font.drawString(status, -71, lineY + 33, blocked > 0 ? 0xFFF07178 : (hints > 0 ? 0xFFF2C14E : 0xFF5FD97F));
            // Mini history bars at the bottom of the panel.
            int[] history = summary.getIntArray("h");
            int max = 1;
            for (int value : history) {
                max = Math.max(max, value);
            }
            int barX = -71;
            int barY = 60;
            int barH = 20;
            for (int i = 0; i < history.length && i < 12; i++) {
                int h = barH * Math.max(0, history[i]) / max;
                tess.startDrawingQuads();
                tess.setColorRGBA_F(fr, fg, fb, 0.8F * fade);
                quad(tess, barX + i * 12, barY - h, barX + i * 12 + 8, barY);
                tess.draw();
            }
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    private static void quad(Tessellator tess, double x0, double y0, double x1, double y1) {
        tess.addVertex(x0, y0, 0.0D);
        tess.addVertex(x1, y0, 0.0D);
        tess.addVertex(x1, y1, 0.0D);
        tess.addVertex(x0, y1, 0.0D);
    }
}
