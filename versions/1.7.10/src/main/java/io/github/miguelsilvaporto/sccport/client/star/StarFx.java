/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Effect drawing adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/star/StarFx.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Fixed-function replacement for the original StarFx render types: camera-facing billboards,
 * ground flats, world-space ribbons and the seven star effect textures. All helpers draw with
 * the current OpenGL matrix and bind their texture; the caller owns the surrounding GL state.
 */
@SideOnly(Side.CLIENT)
public final class StarFx {

    public static final ResourceLocation BEAM = tex("star_effect_beam");
    public static final ResourceLocation LASER = tex("star_effect_laser");
    public static final ResourceLocation GLOW = tex("star_effect_glow");
    public static final ResourceLocation PLASMA = tex("star_effect_plasma");
    public static final ResourceLocation SHOCKWAVE = tex("star_effect_shockwave");
    public static final ResourceLocation VOXEL = tex("star_effect_voxel");
    public static final ResourceLocation BLACK_HOLE = tex("star_black_hole");

    private static boolean cameraValid;
    private static double lastCamX;
    private static double lastCamY;
    private static double lastCamZ;
    private static float lastYaw;
    private static float lastPitch;
    private static double originX;
    private static double originY;
    private static double originZ;
    private static double camX;
    private static double camY;
    private static double camZ;
    private static double rightX;
    private static double rightZ;
    private static double upX;
    private static double upY;
    private static double upZ;

    private StarFx() {}

    private static ResourceLocation tex(String name) {
        return new ResourceLocation("scc_unofficial", "textures/environment/" + name + ".png");
    }

    public static void beginGlow() {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
    }

    public static void beginDark() {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    public static void bind(ResourceLocation texture) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture);
    }

    /** Tile origin used by the current TESR pass; effect coordinates stay block-local like the original. */
    public static void setRenderOrigin(double x, double y, double z) {
        originX = x;
        originY = y;
        originZ = z;
    }

    public static double cameraX() {
        ensureCamera();
        return camX;
    }

    public static double cameraY() {
        ensureCamera();
        return camY;
    }

    public static double cameraZ() {
        ensureCamera();
        return camZ;
    }

    private static void ensureCamera() {
        RenderManager manager = RenderManager.instance;
        if (manager == null) {
            return;
        }
        double localX = manager.viewerPosX - originX;
        double localY = manager.viewerPosY - originY;
        double localZ = manager.viewerPosZ - originZ;
        if (cameraValid && lastCamX == localX
            && lastCamY == localY
            && lastCamZ == localZ
            && lastYaw == manager.playerViewY
            && lastPitch == manager.playerViewX) {
            return;
        }
        cameraValid = true;
        camX = localX;
        camY = localY;
        camZ = localZ;
        lastCamX = localX;
        lastCamY = localY;
        lastCamZ = localZ;
        lastYaw = manager.playerViewY;
        lastPitch = manager.playerViewX;
        double yaw = Math.toRadians(lastYaw);
        double pitch = Math.toRadians(lastPitch);
        double sinYaw = Math.sin(yaw);
        double cosYaw = Math.cos(yaw);
        double sinPitch = Math.sin(pitch);
        double cosPitch = Math.cos(pitch);
        rightX = cosYaw;
        rightZ = sinYaw;
        upX = -sinYaw * sinPitch;
        upY = cosPitch;
        upZ = cosYaw * sinPitch;
    }

    /** Camera-facing square billboard with the original UV orientation. */
    public static void billboard(double x, double y, double z, float half, int rgb, float alpha, float rotation) {
        billboardRect(x, y, z, half, half, rgb, alpha, rotation, 0.0F, 1.0F);
    }

    public static void billboardRect(double x, double y, double z, float halfWidth, float halfHeight, int rgb,
        float alpha, float rotation, float v1, float v2) {
        ensureCamera();
        double cos = Math.cos(rotation);
        double sin = Math.sin(rotation);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        billboardVertex(tessellator, x, y, z, -halfWidth, -halfHeight, cos, sin, rgb, alpha, 0.0D, v2);
        billboardVertex(tessellator, x, y, z, -halfWidth, halfHeight, cos, sin, rgb, alpha, 0.0D, v1);
        billboardVertex(tessellator, x, y, z, halfWidth, halfHeight, cos, sin, rgb, alpha, 1.0D, v1);
        billboardVertex(tessellator, x, y, z, halfWidth, -halfHeight, cos, sin, rgb, alpha, 1.0D, v2);
        tessellator.draw();
    }

    private static void billboardVertex(Tessellator tessellator, double x, double y, double z, double localX,
        double localY, double cos, double sin, int rgb, float alpha, double u, double v) {
        double rx = localX * cos - localY * sin;
        double ry = localX * sin + localY * cos;
        tessellator
            .setColorRGBA_F((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
        tessellator.addVertexWithUV(x + rightX * rx + upX * ry, y + upY * ry, z + rightZ * rx + upZ * ry, u, v);
    }

    /** Horizontal textured disc lying on the local XZ plane; rotated around Y then X. */
    public static void flat(double x, double y, double z, float radius, int rgb, float alpha, float yawRadians,
        float tiltRadians) {
        ensureCamera();
        double cosY = Math.cos(yawRadians);
        double sinY = Math.sin(yawRadians);
        double cosX = Math.cos(tiltRadians);
        double sinX = Math.sin(tiltRadians);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        flatVertex(tessellator, x, y, z, -radius, -radius, cosY, sinY, cosX, sinX, rgb, alpha, 0.0D, 0.0D);
        flatVertex(tessellator, x, y, z, -radius, radius, cosY, sinY, cosX, sinX, rgb, alpha, 0.0D, 1.0D);
        flatVertex(tessellator, x, y, z, radius, radius, cosY, sinY, cosX, sinX, rgb, alpha, 1.0D, 1.0D);
        flatVertex(tessellator, x, y, z, radius, -radius, cosY, sinY, cosX, sinX, rgb, alpha, 1.0D, 0.0D);
        tessellator.draw();
    }

    private static void flatVertex(Tessellator tessellator, double x, double y, double z, double localX, double localZ,
        double cosY, double sinY, double cosX, double sinX, int rgb, float alpha, double u, double v) {
        double yawX = localX * cosY + localZ * sinY;
        double yawZ = -localX * sinY + localZ * cosY;
        double rotY = -sinX * yawZ;
        double rotZ = cosX * yawZ;
        tessellator
            .setColorRGBA_F((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
        tessellator.addVertexWithUV(x + yawX, y + rotY, z + rotZ, u, v);
    }

    /** World-space ribbon; widths are full widths (half on each side), exactly like StarFx.ribbon. */
    public static void ribbon(double x1, double y1, double z1, double x2, double y2, double z2, float startWidth,
        float endWidth, int startRgb, float startAlpha, int endRgb, float endAlpha, double u1, double u2) {
        ensureCamera();
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        if (dx * dx + dy * dy + dz * dz < 1.0E-6D) {
            return;
        }
        double[] startSide = side(dx, dy, dz, camX - x1, camY - y1, camZ - z1, startWidth * 0.5F);
        double startX = startSide[0];
        double startY = startSide[1];
        double startZ = startSide[2];
        double[] endSide = side(dx, dy, dz, camX - x2, camY - y2, camZ - z2, endWidth * 0.5F);
        double endX = endSide[0];
        double endY = endSide[1];
        double endZ = endSide[2];
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        tessellator.setColorRGBA_F(
            (startRgb >> 16 & 0xFF) / 255.0F,
            (startRgb >> 8 & 0xFF) / 255.0F,
            (startRgb & 0xFF) / 255.0F,
            startAlpha);
        tessellator.addVertexWithUV(x1 - startX, y1 - startY, z1 - startZ, 0.0D, u1);
        tessellator.addVertexWithUV(x1 + startX, y1 + startY, z1 + startZ, 1.0D, u1);
        tessellator.setColorRGBA_F(
            (endRgb >> 16 & 0xFF) / 255.0F,
            (endRgb >> 8 & 0xFF) / 255.0F,
            (endRgb & 0xFF) / 255.0F,
            endAlpha);
        tessellator.addVertexWithUV(x2 + endX, y2 + endY, z2 + endZ, 1.0D, u2);
        tessellator.addVertexWithUV(x2 - endX, y2 - endY, z2 - endZ, 0.0D, u2);
        tessellator.draw();
    }

    private static final double[] SIDE = new double[3];

    private static double[] side(double dx, double dy, double dz, double cx, double cy, double cz, float halfWidth) {
        double sx = dy * cz - dz * cy;
        double sy = dz * cx - dx * cz;
        double sz = dx * cy - dy * cx;
        double lengthSq = sx * sx + sy * sy + sz * sz;
        if (lengthSq < 1.0E-8D) {
            // Original fallback: direction x (0, 1, 0.001).
            sx = dy * 0.001D - dz;
            sy = -dx * 0.001D;
            sz = dx;
            lengthSq = sx * sx + sy * sy + sz * sz;
        }
        double length = lengthSq <= 1.0E-12D ? 1.0D : Math.sqrt(lengthSq);
        SIDE[0] = sx / length * halfWidth;
        SIDE[1] = sy / length * halfWidth;
        SIDE[2] = sz / length * halfWidth;
        return SIDE;
    }
}
