/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client orbit satellite animation adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/OrbitLook.java and gear/OrbitTicker.java (render part).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.OrbitRole;

/** Draws one small coloured satellite cube per attached role around each player. */
@SideOnly(Side.CLIENT)
final class OrbitRenderer {

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || mc.thePlayer == null || mc.theWorld.playerEntities == null) {
            return;
        }
        double partial = event != null ? event.partialTicks : 0.0F;
        long time = mc.theWorld.getTotalWorldTime();
        for (Object object : mc.theWorld.playerEntities) {
            if (!(object instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) object;
            int[] ring = OrbitClient.ring(player.getEntityId());
            if (ring == null || ring.length == 0) {
                continue;
            }
            int active = 0;
            for (int value : ring) {
                if (value >= 0) {
                    active++;
                }
            }
            if (active == 0) {
                continue;
            }
            double px = player.lastTickPosX + (player.posX - player.lastTickPosX) * partial;
            double py = player.lastTickPosY + (player.posY - player.lastTickPosY) * partial;
            double pz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partial;
            GL11.glPushMatrix();
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glTranslated(px, py, pz);
            int width = 6;
            int slot = 0;
            for (int i = 0; i < ring.length; i++) {
                OrbitRole role = OrbitRole.byOrdinal(ring[i]);
                if (role == null) {
                    continue;
                }
                double phase = ((time + partial) * 0.035D) + (2.0D * Math.PI * slot / Math.max(1, active));
                slot++;
                double radius = 1.15D + 0.18D * Math.sin(phase * 0.7D);
                double sx = Math.cos(phase) * radius;
                double sz = Math.sin(phase) * radius;
                double sy = 1.05D + 0.25D * Math.sin(phase * 1.3D);
                float r = ((role.color >> 16) & 0xFF) / 255.0F;
                float g = ((role.color >> 8) & 0xFF) / 255.0F;
                float b = (role.color & 0xFF) / 255.0F;
                GL11.glPushMatrix();
                GL11.glTranslated(sx, sy, sz);
                GL11.glRotatef((float) (time + partial) * 6.0F, 0.0F, 1.0F, 0.0F);
                cube(0.11F, r, g, b, 0.9F);
                cube(0.06F, 1.0F, 1.0F, 1.0F, 0.85F);
                GL11.glPopMatrix();
            }
            // Faint orbit ring around the owner, drawn only when a satellite is active.
            Tessellator tess = Tessellator.instance;
            tess.startDrawing(GL11.GL_LINE_LOOP);
            tess.setColorRGBA_F(0.55F, 0.75F, 1.0F, 0.35F);
            for (int i = 0; i < 36; i++) {
                double angle = Math.PI * 2.0D * i / 36.0D;
                tess.addVertex(Math.cos(angle) * 1.2D, 1.05D, Math.sin(angle) * 1.2D);
            }
            tess.draw();
            GL11.glDepthMask(true);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glPopMatrix();
        }
    }

    private static void cube(float half, float r, float g, float b, float alpha) {
        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        tess.setColorRGBA_F(r, g, b, alpha);
        face(tess, -half, -half, half, half, -half, half, half, half, half, -half, half, half);
        face(tess, half, -half, -half, -half, -half, -half, -half, half, -half, half, half, -half);
        face(tess, -half, half, half, half, half, half, half, half, -half, -half, half, -half);
        face(tess, -half, -half, -half, half, -half, -half, half, -half, half, -half, -half, half);
        face(tess, half, -half, half, half, -half, -half, half, half, -half, half, half, half);
        face(tess, -half, -half, -half, -half, -half, half, -half, half, half, -half, half, -half);
        tess.draw();
    }

    private static void face(Tessellator tess, float x0, float y0, float z0, float x1, float y1, float z1, float x2,
        float y2, float z2, float x3, float y3, float z3) {
        tess.addVertex(x0, y0, z0);
        tess.addVertex(x1, y1, z1);
        tess.addVertex(x2, y2, z2);
        tess.addVertex(x3, y3, z3);
    }
}
