/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteor flight and impact renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/cosmos/MeteorRenderer.java and client/cosmos/MeteorClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosContent;
import io.github.miguelsilvaporto.sccport.cosmos.MeteorEntity;

/** Bright falling block with a full cube, camera-facing glow and a 3D additive trail; pure Tessellator. */
@SideOnly(Side.CLIENT)
public class CosmosMeteorRenderer extends Render {

    private static final int FULL_BRIGHTNESS = 0xF000F0;
    private static final float TRAIL_LENGTH = 28.0F;
    private static final float INNER_TRAIL_LENGTH = 16.8F;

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
        float savedLightX = OpenGlHelper.lastBrightnessX;
        float savedLightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

            Vec3 origin = Vec3.createVectorHelper(x, y, z);
            Vec3 view = Vec3.createVectorHelper(-x, -y, -z);
            if (view.lengthVector() < 1.0E-4D) {
                view = Vec3.createVectorHelper(0.0D, 0.0D, 1.0D);
            } else {
                view = view.normalize();
            }
            double distance = Math.sqrt(x * x + y * y + z * z);
            float scale = (float) Math.max(1.0D, distance / 25.0D);
            Vec3 heading = meteor.heading();
            Vec3 target = null;
            if (meteor.mode() == MeteorEntity.CATCH && progress > 0.5F) {
                Vec3 end = meteor.end();
                Vec3 now = meteor.at(progress);
                target = Vec3.createVectorHelper(
                    end.xCoord - now.xCoord,
                    end.yCoord - now.yCoord,
                    end.zCoord - now.zCoord);
            }

            Tessellator tess = Tessellator.instance;
            halo(tess, origin, view, 4.0F * scale, 255, 150, 50, 110);
            halo(tess, origin, view, 2.0F * scale, 255, 240, 200, 210);
            drawTrail(tess, origin, heading, view, scale, target, progress, alpha);

            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthMask(true);
            bindTexture(TextureMap.locationBlocksTexture);
            IIcon icon = CosmosContent.METEORITE.getIcon(0, 1);
            if (icon != null) {
                float angle = ((float) entity.ticksExisted + partialTicks) * 9.0F;
                GL11.glPushMatrix();
                try {
                    GL11.glTranslated(x, y, z);
                    GL11.glRotatef(angle, 0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(angle * 0.7F, 1.0F, 0.0F, 0.0F);
                    GL11.glScaled(1.8D, 1.8D, 1.8D);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    cube(tess, icon);
                } finally {
                    GL11.glPopMatrix();
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, savedLightX, savedLightY);
        }
    }

    /** Both additive ribbons, following the real 3D flight direction. */
    static void drawTrail(Tessellator tess, Vec3 origin, Vec3 heading, Vec3 view, float scale, Vec3 target,
        float progress, float alpha) {
        Vec3 back = scaleVec(heading, -1.0D);
        ribbon(
            tess,
            origin,
            origin.addVector(back.xCoord * TRAIL_LENGTH * scale, back.yCoord * TRAIL_LENGTH * scale,
                back.zCoord * TRAIL_LENGTH * scale),
            view,
            2.6F * scale,
            255,
            120,
            30,
            (int) (150.0F * alpha));
        ribbon(
            tess,
            origin,
            origin.addVector(
                back.xCoord * INNER_TRAIL_LENGTH * scale,
                back.yCoord * INNER_TRAIL_LENGTH * scale,
                back.zCoord * INNER_TRAIL_LENGTH * scale),
            view,
            1.1F * scale,
            255,
            235,
            160,
            (int) (220.0F * alpha));
        if (target != null) {
            float beam = Math.min(1.0F, (progress - 0.5F) * 4.0F);
            int a = (int) (beam * 200.0F * alpha);
            if (a > 0) {
                ribbon(
                    tess,
                    origin,
                    origin.addVector(target.xCoord, target.yCoord, target.zCoord),
                    view,
                    0.25F,
                    150,
                    230,
                    255,
                    a);
            }
        }
    }

    /** Camera-facing glow made of ten fan segments around the head. */
    static void halo(Tessellator tess, Vec3 center, Vec3 view, float radius, int red, int green, int blue,
        int alpha) {
        Vec3 up = Math.abs(view.yCoord) > 0.95D ? Vec3.createVectorHelper(1.0D, 0.0D, 0.0D)
            : Vec3.createVectorHelper(0.0D, 1.0D, 0.0D);
        Vec3 u = up.crossProduct(view);
        if (u.lengthVector() < 1.0E-4D) {
            u = Vec3.createVectorHelper(1.0D, 0.0D, 0.0D);
        } else {
            u = u.normalize();
        }
        Vec3 v = view.crossProduct(u);
        if (v.lengthVector() < 1.0E-4D) {
            v = Vec3.createVectorHelper(0.0D, 1.0D, 0.0D);
        } else {
            v = v.normalize();
        }
        float rf = red / 255.0F;
        float gf = green / 255.0F;
        float bf = blue / 255.0F;
        float af = alpha / 255.0F;
        tess.startDrawingQuads();
        tess.setBrightness(FULL_BRIGHTNESS);
        for (int segment = 0; segment < 10; segment++) {
            double a1 = Math.PI * 2.0D * segment / 10.0D;
            double a2 = Math.PI * 2.0D * (segment + 1) / 10.0D;
            double x1 = Math.cos(a1) * radius;
            double y1 = Math.sin(a1) * radius;
            double x2 = Math.cos(a2) * radius;
            double y2 = Math.sin(a2) * radius;
            double p1x = center.xCoord + u.xCoord * x1 + v.xCoord * y1;
            double p1y = center.yCoord + u.yCoord * x1 + v.yCoord * y1;
            double p1z = center.zCoord + u.zCoord * x1 + v.zCoord * y1;
            double p2x = center.xCoord + u.xCoord * x2 + v.xCoord * y2;
            double p2y = center.yCoord + u.yCoord * x2 + v.yCoord * y2;
            double p2z = center.zCoord + u.zCoord * x2 + v.zCoord * y2;
            tess.setColorRGBA_F(rf, gf, bf, af);
            tess.addVertex(center.xCoord, center.yCoord, center.zCoord);
            tess.setColorRGBA_F(rf, gf, bf, 0.0F);
            tess.addVertex(p1x, p1y, p1z);
            tess.addVertex(p2x, p2y, p2z);
            tess.setColorRGBA_F(rf, gf, bf, af);
            tess.addVertex(center.xCoord, center.yCoord, center.zCoord);
        }
        tess.draw();
    }

    /** One additive ribbon quad in corner order round its edge; alpha fades to zero at the far end. */
    static void ribbon(Tessellator tess, Vec3 start, Vec3 end, Vec3 view, float width, int red, int green, int blue,
        int alpha) {
        Vec3 along = end.subtract(start);
        Vec3 side = along.crossProduct(view);
        if (side.squareDistanceTo(0.0D, 0.0D, 0.0D) < 1.0E-6D) {
            side = Vec3.createVectorHelper(1.0D, 0.0D, 0.0D);
        } else {
            side = side.normalize();
        }
        double half = width * 0.5D;
        double sx = side.xCoord * half;
        double sy = side.yCoord * half;
        double sz = side.zCoord * half;
        float rf = red / 255.0F;
        float gf = green / 255.0F;
        float bf = blue / 255.0F;
        float af = alpha / 255.0F;
        tess.startDrawingQuads();
        tess.setBrightness(FULL_BRIGHTNESS);
        tess.setColorRGBA_F(rf, gf, bf, af);
        tess.addVertex(start.xCoord - sx, start.yCoord - sy, start.zCoord - sz);
        tess.addVertex(start.xCoord + sx, start.yCoord + sy, start.zCoord + sz);
        tess.setColorRGBA_F(rf, gf, bf, 0.0F);
        tess.addVertex(end.xCoord + sx, end.yCoord + sy, end.zCoord + sz);
        tess.addVertex(end.xCoord - sx, end.yCoord - sy, end.zCoord - sz);
        tess.draw();
    }

    /** Whole meteorite block, six outward faces with four distinct corners each. */
    static void cube(Tessellator tess, IIcon icon) {
        float u0 = icon.getMinU();
        float u1 = icon.getMaxU();
        float v0 = icon.getMinV();
        float v1 = icon.getMaxV();
        tess.startDrawingQuads();
        tess.setBrightness(FULL_BRIGHTNESS);
        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
        face(tess, -0.5F, -0.5F, 0.5F, 0.5F, -0.5F, 0.5F, 0.5F, 0.5F, 0.5F, -0.5F, 0.5F, 0.5F, u0, u1, v0, v1);
        face(tess, 0.5F, -0.5F, -0.5F, -0.5F, -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, 0.5F, -0.5F, u0, u1, v0, v1);
        face(tess, -0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, -0.5F, -0.5F, 0.5F, -0.5F, u0, u1, v0, v1);
        face(tess, -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, -0.5F, -0.5F, 0.5F, u0, u1, v0, v1);
        face(tess, 0.5F, -0.5F, 0.5F, 0.5F, -0.5F, -0.5F, 0.5F, 0.5F, -0.5F, 0.5F, 0.5F, 0.5F, u0, u1, v0, v1);
        face(tess, -0.5F, -0.5F, -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, 0.5F, -0.5F, 0.5F, -0.5F, u0, u1, v0, v1);
        tess.draw();
    }

    private static void face(Tessellator tess, float x0, float y0, float z0, float x1, float y1, float z1, float x2,
        float y2, float z2, float x3, float y3, float z3, float u0, float u1, float v0, float v1) {
        tess.addVertexWithUV(x0, y0, z0, u0, v1);
        tess.addVertexWithUV(x1, y1, z1, u1, v1);
        tess.addVertexWithUV(x2, y2, z2, u1, v0);
        tess.addVertexWithUV(x3, y3, z3, u0, v0);
    }

    private static Vec3 scaleVec(Vec3 vector, double factor) {
        return Vec3.createVectorHelper(vector.xCoord * factor, vector.yCoord * factor, vector.zCoord * factor);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationBlocksTexture;
    }
}
