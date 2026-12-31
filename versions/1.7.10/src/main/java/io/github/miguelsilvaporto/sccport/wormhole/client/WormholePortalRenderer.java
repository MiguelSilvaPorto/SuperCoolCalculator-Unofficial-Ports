/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pocket rift renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/WormholePortalRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

import java.util.Random;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeColors;
import io.github.miguelsilvaporto.sccport.wormhole.WormholePortalEntity;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeText;

@SideOnly(Side.CLIENT)
public final class WormholePortalRenderer extends Render {

    private static final int VIOLET = 10112255;
    private static final int PALE = 14725375;
    private static final float HALF_H = 1.15F;
    private static final float HALF_W = 0.66F;
    private static final int FRAMES = 8;

    public WormholePortalRenderer() {
        shadowSize = 0.0F;
        shadowOpaque = 0.0F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof WormholePortalEntity)) {
            return;
        }
        WormholePortalEntity portal = (WormholePortalEntity) entity;
        float age = portal.ticksExisted + partialTicks;
        float scale = Math.min(1.0F, age / 12.0F);
        if (scale < 1.0F) {
            scale = (float) Math.sin(scale * Math.PI * 0.62F) * 1.1F;
        }
        if (portal.clientClosingSince >= 0) {
            float close = (portal.ticksExisted - portal.clientClosingSince + partialTicks) / 12.0F;
            scale *= Math.max(0.0F, 1.0F - close * close);
        }
        if (scale > 0.01F) {
            GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                    | GL11.GL_DEPTH_BUFFER_BIT
                    | GL11.GL_LIGHTING_BIT
                    | GL11.GL_FOG_BIT
                    | GL11.GL_TEXTURE_BIT
                    | GL11.GL_CURRENT_BIT);
            GL11.glPushMatrix();
            try {
                GL11.glTranslated(x, y, z);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_FOG);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glDepthMask(false);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                drawRift(age, scale, x, z, portal.getEntityId(), portal.portalColor());
            } finally {
                GL11.glDepthMask(true);
                GL11.glPopMatrix();
                GL11.glPopAttrib();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
        func_147906_a(portal, WormholeText.gateName(portal.label()), x, y, z, 64);
    }

    private static void drawRift(double time, float scale, double x, double z, int id, int color) {
        int violet = WormholeColors.shift(VIOLET, WormholeColors.CRACK_REF, color);
        int pale = WormholeColors.shift(PALE, WormholeColors.CRACK_REF, color);
        ResourceLocation crack = WormholeFx.crack(color);
        float cap = Math.min(1.0F, scale * 1.6F);
        float width = HALF_W * scale * scale;
        float height = HALF_H * cap;
        float yaw = (float) Math.atan2(-x, -z);

        GL11.glTranslatef(0.0F, 1.15F, 0.0F);
        GL11.glRotatef((float) Math.toDegrees(yaw), 0.0F, 1.0F, 0.0F);

        long frameCycle = (long) Math.floor(time / 2.5D);
        float flicker = hash(frameCycle + id * 7L) % 7L == 0L ? 0.55F : 0.85F + 0.15F * (float) Math.sin(time * 0.9D);
        int frame = (int) (hash(frameCycle + id * 13L) % FRAMES);
        float xOffset = (hash(frameCycle * 3L + id) % 5L - 2L) * 0.008F;

        // Back glow.
        StarFx.bind(StarFx.GLOW);
        StarFx.beginGlow();
        quad(
            0.0F,
            0.0F,
            -0.02F,
            1.0F * scale * scale + 0.35F,
            1.5F * cap,
            0.0F,
            1.0F,
            0.0F,
            1.0F,
            violet,
            0.42F * flicker);

        // The crack texture.
        StarFx.bind(crack);
        StarFx.beginDark();
        float u1 = frame / 8.0F;
        float u2 = (frame + 1) / 8.0F;
        quad(xOffset, 0.0F, 0.0F, width, height, u1, u2, 0.0F, 0.5F, 16777215, 1.0F);

        // Bright edge.
        StarFx.bind(crack);
        StarFx.beginGlow();
        quad(xOffset, 0.0F, 0.01F, width * 1.05F, height * 1.02F, u1, u2, 0.5F, 1.0F, 16777215, 0.8F * flicker);

        // Voxel sparks swirling around the opening.
        StarFx.bind(StarFx.VOXEL);
        StarFx.beginGlow();
        for (int i = 0; i < 9; i++) {
            double phase = time * 0.045D + i / 9.0D;
            long step = (long) Math.floor(phase);
            float frac = (float) (phase - step);
            long seed = hash(step * 31L + i * 977L + id);
            float side = (seed & 1L) == 0L ? -1.0F : 1.0F;
            float sy = ((float) ((seed >> 3) % 100L) / 100.0F - 0.5F) * 1.5F * HALF_H * cap;
            float sx = side * (0.231F * scale * scale + frac * 0.45F);
            float py = sy - frac * frac * 0.55F;
            float half = 0.04F * (1.0F - frac * 0.5F);
            int rgb = (seed >> 9) % 3L == 0L ? 16777215 : pale;
            voxel(sx, py, 0.03F, half, rgb, 0.95F * (1.0F - frac));
        }

        if (scale > 0.4F) {
            long cycle = (long) Math.floor(time / 3.0D);
            float rem = 1.0F - (float) (time / 3.0D - cycle);
            Random random = new Random(cycle * 7919L + id);
            int arcs = 2 + random.nextInt(2);
            float thickness = 0.022F;
            for (int arc = 0; arc < arcs; arc++) {
                float side = random.nextBoolean() ? -1.0F : 1.0F;
                float sx = side * HALF_W * 0.3F * scale * scale;
                float sy = (random.nextFloat() - 0.5F) * 1.4F * HALF_H * cap;
                int rgb = random.nextInt(3) == 0 ? 16777215 : pale;
                float alpha = 0.95F * rem;
                for (int segment = 0; segment < 4; segment++) {
                    float ex = sx + side * (0.1F + random.nextFloat() * 0.12F);
                    float ey = sy + (random.nextFloat() - 0.5F) * 0.3F;
                    int steps = (int) Math.ceil(Math.hypot(ex - sx, ey - sy) / (thickness * 1.6F));
                    for (int step = 0; step < steps; step++) {
                        float px = sx + (ex - sx) * step / Math.max(1, steps);
                        float py = sy + (ey - sy) * step / Math.max(1, steps);
                        voxel(px, py, 0.04F, thickness, rgb, alpha);
                    }
                    sx = ex;
                    sy = ey;
                }
            }
        }

        // Flat ground glow around the rift.
        StarFx.bind(StarFx.GLOW);
        StarFx.beginGlow();
        float radius = 0.8F * scale;
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        float r = (violet >> 16 & 0xFF) / 255.0F;
        float g = (violet >> 8 & 0xFF) / 255.0F;
        float b = (violet & 0xFF) / 255.0F;
        tessellator.setColorRGBA_F(r, g, b, 0.35F * flicker);
        float groundY = -1.12F;
        tessellator.addVertexWithUV(-radius, groundY, -radius, 0.0D, 0.0D);
        tessellator.addVertexWithUV(-radius, groundY, radius, 0.0D, 1.0D);
        tessellator.addVertexWithUV(radius, groundY, radius, 1.0D, 1.0D);
        tessellator.addVertexWithUV(radius, groundY, -radius, 1.0D, 0.0D);
        tessellator.draw();
    }

    private static void quad(float cx, float cy, float z, float halfW, float halfH, float u1, float u2, float v1,
        float v2, int rgb, float alpha) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        float r = (rgb >> 16 & 0xFF) / 255.0F;
        float g = (rgb >> 8 & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        float a = Math.max(0.0F, Math.min(1.0F, alpha));
        tessellator.setColorRGBA_F(r, g, b, a);
        tessellator.addVertexWithUV(cx - halfW, cy - halfH, z, u1, v2);
        tessellator.addVertexWithUV(cx - halfW, cy + halfH, z, u1, v1);
        tessellator.addVertexWithUV(cx + halfW, cy + halfH, z, u2, v1);
        tessellator.addVertexWithUV(cx + halfW, cy - halfH, z, u2, v2);
        tessellator.draw();
    }

    private static void voxel(float cx, float cy, float z, float half, int rgb, float alpha) {
        quad(cx, cy, z, half, half, 0.0F, 1.0F, 0.0F, 1.0F, rgb, alpha);
    }

    private static long hash(long value) {
        long v = value;
        v ^= v >>> 33;
        v *= -49064778989728563L;
        v ^= v >>> 33;
        v *= -4265267296055464877L;
        v ^= v >>> 33;
        return v & Long.MAX_VALUE;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return StarFx.GLOW;
    }
}
