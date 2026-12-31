/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gate tunnel renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/WormholeRiftRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeColors;

@SideOnly(Side.CLIENT)
public final class WormholeRiftRenderer extends TileEntitySpecialRenderer {

    static final double RIFT_Y = 3.25D;
    private static final float RADIUS = 1.0F;
    private static final int CYAN = 5234943;
    private static final int PALE = 13825791;
    private static final int BLUE = 4156415;
    private static final int PALE_BLUE = 12101887;
    private static final int LAYERS = 7;
    private static final int MOTES = 14;

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityWormholeGate)) {
            return;
        }
        TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
        World world = gate.getWorldObj();
        if (world == null || !world.blockExists(gate.xCoord, gate.yCoord, gate.zCoord)) {
            return;
        }
        int meta = world.getBlockMetadata(gate.xCoord, gate.yCoord, gate.zCoord);
        if (!BlockWormholeGate.active(meta)) {
            return;
        }
        double time = (double) world.getTotalWorldTime() + partialTicks;
        time += (WirelessLink.packPosition(gate.xCoord, gate.yCoord, gate.zCoord) & 255L);
        int color = gate.portalColor();
        int blue = WormholeColors.shift(BLUE, WormholeColors.TUNNEL_REF, color);
        int pale = WormholeColors.shift(PALE, WormholeColors.TUNNEL_REF, color);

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
            StarFx.setRenderOrigin(gate.xCoord, gate.yCoord, gate.zCoord);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glDepthMask(false);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            float alpha = 0.18F + 0.06F * (float) Math.sin(time * 0.31D);
            StarFx.beginGlow();
            StarFx.bind(StarFx.BEAM);
            StarFx
                .ribbon(0.5D, 1.0D, 0.5D, 0.5D, 3.1D, 0.5D, 0.75F, 0.25F, blue, alpha, pale, alpha * 1.6F, 0.0D, 1.0D);
            drawTunnel(gate, time, color);
        } finally {
            StarFx.setRenderOrigin(0.0D, 0.0D, 0.0D);
            GL11.glDepthMask(true);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawTunnel(TileEntityWormholeGate gate, double time, int color) {
        int blue = WormholeColors.shift(BLUE, WormholeColors.TUNNEL_REF, color);
        int cyan = WormholeColors.shift(CYAN, WormholeColors.TUNNEL_REF, color);
        int pale = WormholeColors.shift(PALE, WormholeColors.TUNNEL_REF, color);
        int whiteBlue = WormholeColors.shift(PALE_BLUE, WormholeColors.TUNNEL_REF, color);
        double camX = StarFx.cameraX() - 0.5D;
        double camY = StarFx.cameraY() - RIFT_Y;
        double camZ = StarFx.cameraZ() - 0.5D;
        float yaw = (float) Math.atan2(camX, camZ);
        float pitch = (float) Math.atan2(camY, Math.sqrt(camX * camX + camZ * camZ));
        float pulse = 0.94F + 0.06F * (float) Math.sin(time * 0.08D);
        float reach = RADIUS * 1.5F;
        boolean preview = gate.previewEnabled();

        GL11.glPushMatrix();
        GL11.glTranslated(0.5D, RIFT_Y, 0.5D);
        GL11.glRotated(Math.toDegrees(yaw), 0.0D, 1.0D, 0.0D);
        GL11.glRotated(Math.toDegrees(-pitch * 0.55F), 1.0D, 0.0D, 0.0D);

        // Outer additive glow behind everything.
        StarFx.bind(StarFx.GLOW);
        StarFx.beginGlow();
        quad(0.0F, RADIUS * 1.9F * pulse, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, blue, 0.35F);

        // Tunnel layers, back to front; with the preview the innermost layer is the window.
        StarFx.bind(WormholeFx.tunnel(color));
        StarFx.beginDark();
        int firstLayer = preview ? 1 : 0;
        for (int layer = LAYERS - 1; layer >= firstLayer; layer--) {
            float ratio = layer / 6.0F;
            float half = RADIUS * (float) Math.pow(0.8D, layer);
            float zOffset = -reach * ratio;
            float rotation = (float) (wrap(time) * 0.025D * (1.0D + layer * 0.45D)) + layer * 0.55F;
            int frame = layer == 0 ? 0 : 1 + (layer - 1) % 3;
            int rgb = mix(16777215, whiteBlue, ratio * 0.6F);
            float rot = layer == 0 ? -rotation * 0.3F : rotation;
            quad(zOffset, half, rot, frame / 5.0F, (frame + 1) / 5.0F, 0.0F, 1.0F, rgb, 1.0F);
        }

        float glowPulse = 0.85F + 0.15F * (float) Math.sin(time * 0.15D);
        StarFx.bind(StarFx.GLOW);
        StarFx.beginGlow();
        quad(-reach, RADIUS * 0.75F * glowPulse, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, cyan, 0.7F);

        StarFx.bind(WormholeFx.tunnel(color));
        StarFx.beginGlow();
        quad(
            -reach + 0.01F,
            RADIUS * 0.42F * glowPulse,
            (float) (wrap(time) * 0.01D),
            0.8F,
            1.0F,
            0.0F,
            1.0F,
            16777215,
            0.95F);

        if (preview) {
            // 1.7.10 replacement for the live chunk snapshot: animated destination window.
            StarFx.bind(WormholeFx.crack(color));
            StarFx.beginDark();
            int frame = (int) Math.floor(time / 2.5D) % 8;
            float u1 = frame / 8.0F;
            float u2 = (frame + 1) / 8.0F;
            float rot = (float) (-wrap(time) * 0.01D);
            quad(0.01F, RADIUS * 0.97F, rot, u1, u2, 0.0F, 0.5F, 16777215, 0.92F);
            StarFx.bind(WormholeFx.tunnel(color));
            StarFx.beginDark();
            quad(0.02F, RADIUS * 0.99F, rot * 0.3F, 0.0F, 0.2F, 0.0F, 1.0F, 16777215, 0.22F);
        }

        // 14 voxel motes spiralling through the tunnel.
        StarFx.bind(StarFx.VOXEL);
        StarFx.beginGlow();
        for (int i = 0; i < MOTES; i++) {
            double cycle = time * 0.012D + i / 14.0D + (i * 0.37D) % 0.1D;
            float frac = (float) (cycle - Math.floor(cycle));
            float radius = RADIUS * 0.88F * (float) Math.pow(0.8D, frac * 6.0D);
            float angle = i * 2.4F + frac * 5.5F + (float) (wrap(time) * 0.03D);
            float mx = (float) Math.cos(angle) * radius;
            float my = (float) Math.sin(angle) * radius;
            float mz = -reach * frac + 0.02F;
            float half = 0.045F * (1.0F - frac * 0.6F);
            int rgb = i % 3 == 0 ? pale : cyan;
            float a = 0.9F * (1.0F - frac);
            voxel(mx, my, mz, half, rgb, a);
        }
        GL11.glPopMatrix();
    }

    private static float wrap(double time) {
        return (float) (time - Math.floor(time));
    }

    private static int mix(int from, int to, float amount) {
        float t = Math.max(0.0F, Math.min(1.0F, amount));
        int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * t);
        int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * t);
        int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return r << 16 | g << 8 | b;
    }

    private static void quad(float zOffset, float half, float rotation, float u1, float u2, float v1, float v2, int rgb,
        float alpha) {
        quadAt(0.0F, 0.0F, zOffset, half, half, rotation, u1, u2, v1, v2, rgb, alpha);
    }

    private static void voxel(float cx, float cy, float cz, float half, int rgb, float alpha) {
        quadAt(cx, cy, cz, half, half, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, rgb, alpha);
    }

    private static void quadAt(float cx, float cy, float zOffset, float halfW, float halfH, float rotation, float u1,
        float u2, float v1, float v2, int rgb, float alpha) {
        float cos = (float) Math.cos(rotation);
        float sin = (float) Math.sin(rotation);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setBrightness(0xF000F0);
        float r = (rgb >> 16 & 0xFF) / 255.0F;
        float g = (rgb >> 8 & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        float a = Math.max(0.0F, Math.min(1.0F, alpha));
        vertex(tessellator, cx, cy, zOffset, -halfW, -halfH, cos, sin, r, g, b, a, u1, v2);
        vertex(tessellator, cx, cy, zOffset, -halfW, halfH, cos, sin, r, g, b, a, u1, v1);
        vertex(tessellator, cx, cy, zOffset, halfW, halfH, cos, sin, r, g, b, a, u2, v1);
        vertex(tessellator, cx, cy, zOffset, halfW, -halfH, cos, sin, r, g, b, a, u2, v2);
        tessellator.draw();
    }

    private static void vertex(Tessellator tessellator, float cx, float cy, float z, float lx, float ly, float cos,
        float sin, float r, float g, float b, float a, float u, float v) {
        float x = cx + lx * cos - ly * sin;
        float y = cy + lx * sin + ly * cos;
        tessellator.setColorRGBA_F(r, g, b, a);
        tessellator.addVertexWithUV(x, y, z, u, v);
    }
}
