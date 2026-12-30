/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteor flight and impact renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/cosmos/MeteorRenderer.java and client/cosmos/MeteorClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosContent;
import io.github.miguelsilvaporto.sccport.cosmos.MeteorEntity;

/** Bright falling block with a tapering additive trail; no shaders, pure Tessellator. */
@SideOnly(Side.CLIENT)
public class CosmosMeteorRenderer extends Render {

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof MeteorEntity)) {
            return;
        }
        MeteorEntity meteor = (MeteorEntity) entity;
        float progress = meteor.progress(partialTicks);
        float alpha = Math.min(1.0F, progress * 8.0F);
        if (alpha <= 0.0F) {
            return;
        }
        int mode = meteor.mode();
        float r = 1.0F;
        float g = mode == MeteorEntity.CATCH ? 0.82F : (mode == MeteorEntity.BURN ? 0.62F : 0.76F);
        float b = mode == MeteorEntity.CATCH ? 1.0F : (mode == MeteorEntity.BURN ? 0.52F : 0.38F);
        double px = x;
        double py = y + 1.5D;
        double pz = z;
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_TEXTURE_2D);

        // Halo: three crossed additive quads around the head.
        Tessellator halo = Tessellator.instance;
        halo.startDrawingQuads();
        for (int ring = 0; ring < 3; ring++) {
            double angle = ring * Math.PI / 3.0D;
            double dx = Math.cos(angle) * 1.4D;
            double dz = Math.sin(angle) * 1.4D;
            halo.setColorRGBA_F(r, g, b, 0.38F * alpha);
            halo.addVertex(px - dx, py - 0.8D, pz - dz);
            halo.addVertex(px + dx, py - 0.8D, pz + dz);
            halo.setColorRGBA_F(r * 0.6F, g * 0.5F, b * 0.4F, 0.0F);
            halo.addVertex(px + dx * 0.7D, py + 2.6D, pz + dz * 0.7D);
            halo.addVertex(px - dx * 0.7D, py + 2.6D, pz - dz * 0.7D);
        }
        halo.draw();

        // Trail: stretches opposite the flight direction with shrinking brightness.
        net.minecraft.util.Vec3 heading = meteor.heading();
        double dx = heading.xCoord;
        double dz = heading.zCoord;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0E-4D) {
            dx = 0.0D;
            dz = 1.0D;
        } else {
            dx /= flat;
            dz /= flat;
        }
        double length = 18.0D;
        Tessellator trail = Tessellator.instance;
        trail.startDrawingQuads();
        for (int segment = 0; segment < 12; segment++) {
            double t0 = segment / 12.0D;
            double t1 = (segment + 1) / 12.0D;
            double w0 = 0.62D * (1.0D - t0 * 0.75D);
            double w1 = 0.62D * (1.0D - t1 * 0.75D);
            float a0 = (1.0F - (float) t0) * 0.55F * alpha;
            float a1 = (1.0F - (float) t1) * 0.55F * alpha;
            double x0 = px - dx * length * t0;
            double z0 = pz - dz * length * t0;
            double x1 = px - dx * length * t1;
            double z1 = pz - dz * length * t1;
            double nx = -dz;
            double nz = dx;
            trail.setColorRGBA_F(r, g, b, a0);
            trail.addVertex(x0 + nx * w0, py - 0.2D * t0, z0 + nz * w0);
            trail.addVertex(x0 - nx * w0, py - 0.2D * t0, z0 - nz * w0);
            trail.setColorRGBA_F(r * 0.7F, g * 0.6F, b * 0.5F, a1);
            trail.addVertex(x1 - nx * w1, py, z1 - nz * w1);
            trail.addVertex(x1 + nx * w1, py, z1 + nz * w1);
        }
        trail.draw();

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        bindTexture(TextureMap.locationBlocksTexture);
        IIcon icon = CosmosContent.METEORITE.getIcon(0, 1);
        if (icon != null) {
            GL11.glPushMatrix();
            GL11.glTranslated(px, py - 0.8D, pz);
            GL11.glRotatef(-entity.rotationYaw, 0.0F, 1.0F, 0.0F);
            GL11.glScaled(1.5D, 1.5D, 1.5D);
            float minU = icon.getMinU();
            float maxU = icon.getMaxU();
            float minV = icon.getMinV();
            float maxV = icon.getMaxV();
            Tessellator block = Tessellator.instance;
            block.startDrawingQuads();
            block.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha);
            face(block, -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, 0.5F, 0.5F, 0.5F, minU, maxU, minV, maxV);
            block.draw();
            GL11.glPopMatrix();
        }
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    private static void face(Tessellator tess, float x0, float y0, float z0, float x1, float y1, float z1, float x2,
        float y2, float z2, float u0, float u1, float v0, float v1) {
        tess.addVertexWithUV(x0, y0, z0, u0, v1);
        tess.addVertexWithUV(x1, y1, z1, u1, v1);
        tess.addVertexWithUV(x2, y2, z2, u1, v0);
        tess.addVertexWithUV(x0, y0, z0, u0, v0);
        tess.addVertexWithUV(x2, y2, z2, u1, v0);
        tess.addVertexWithUV(x1, y1, z1, u1, v1);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationBlocksTexture;
    }
}
