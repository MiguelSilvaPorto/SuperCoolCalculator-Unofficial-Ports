/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Highlight of a machine picked in the job details, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX) LocateOverlay. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Draws a short-lived glowing box and beam around the machine chosen in the job detail. */
@SideOnly(Side.CLIENT)
public final class JobLocate {

    private static final long DURATION_MS = 20000L;
    private static int dim;
    private static int x;
    private static int y;
    private static int z;
    private static String block = "";
    private static long until;

    public JobLocate() {}

    public static void mark(String dimension, int blockX, int blockY, int blockZ, String blockName) {
        dim = parseDim(dimension);
        x = blockX;
        y = blockY;
        z = blockZ;
        block = blockName == null ? "" : blockName;
        until = System.currentTimeMillis() + DURATION_MS;
    }

    public static void clear() {
        until = 0L;
    }

    private static int parseDim(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return value.charAt(0);
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        long now = System.currentTimeMillis();
        if (now >= until) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.theWorld == null || mc.renderViewEntity == null) {
                return;
            }
            World world = mc.theWorld;
            if ((world.provider == null ? 0 : world.provider.dimensionId) != dim) {
                return;
            }
            EntityLivingBase view = mc.renderViewEntity;
            double partial = event.partialTicks;
            double camX = view.prevPosX + (view.posX - view.prevPosX) * partial;
            double camY = view.prevPosY + (view.posY - view.prevPosY) * partial;
            double camZ = view.prevPosZ + (view.posZ - view.prevPosZ) * partial;
            double left = x - camX;
            double bottom = y - camY;
            double back = z - camZ;
            float remaining = (until - now) / (float) DURATION_MS;
            float pulse = 0.55F + 0.45F * (float) Math.sin(now / 180.0);
            GL11.glPushMatrix();
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth(2.0F);
            GL11.glColor4f(0.37F, 0.79F, 0.97F, Math.min(1.0F, 0.35F + 0.65F * pulse));
            double e = 0.05D;
            double x0 = left - e;
            double y0 = bottom - e;
            double z0 = back - e;
            double x1 = left + 1.0D + e;
            double y1 = bottom + 1.0D + e;
            double z1 = back + 1.0D + e;
            Tessellator t = Tessellator.instance;
            t.startDrawing(GL11.GL_LINES);
            t.addVertex(x0, y0, z0);
            t.addVertex(x1, y0, z0);
            t.addVertex(x1, y0, z0);
            t.addVertex(x1, y0, z1);
            t.addVertex(x1, y0, z1);
            t.addVertex(x0, y0, z1);
            t.addVertex(x0, y0, z1);
            t.addVertex(x0, y0, z0);
            t.addVertex(x0, y1, z0);
            t.addVertex(x1, y1, z0);
            t.addVertex(x1, y1, z0);
            t.addVertex(x1, y1, z1);
            t.addVertex(x1, y1, z1);
            t.addVertex(x0, y1, z1);
            t.addVertex(x0, y1, z1);
            t.addVertex(x0, y1, z0);
            t.addVertex(x0, y0, z0);
            t.addVertex(x0, y1, z0);
            t.addVertex(x1, y0, z0);
            t.addVertex(x1, y1, z0);
            t.addVertex(x1, y0, z1);
            t.addVertex(x1, y1, z1);
            t.addVertex(x0, y0, z1);
            t.addVertex(x0, y1, z1);
            t.draw();
            t.startDrawing(GL11.GL_LINES);
            t.addVertex(left + 0.5D, y1, back + 0.5D);
            t.addVertex(left + 0.5D, y1 + 24.0D, back + 0.5D);
            t.draw();
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glPopMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } catch (Throwable ignored) {
            // A highlight must never break world rendering.
        }
    }
}
