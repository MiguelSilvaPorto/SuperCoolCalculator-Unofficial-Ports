/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Planetarium renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/PlanetariumRenderer.java and PlanetariumProjection.java. 1.7.10 draws the
 * orrery and the sky projection with Tessellator points and lines; see docs/research/sky-events.md §7.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityPlanetarium;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;

@SideOnly(Side.CLIENT)
final class CosmosPlanetariumRenderer extends TileEntitySpecialRenderer {

    private static final double DOME = 7.0D;

    @Override
    public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float partialTicks) {
        if (!(tileEntity instanceof TileEntityPlanetarium) || tileEntity.getWorldObj() == null) {
            return;
        }
        TileEntityPlanetarium tile = (TileEntityPlanetarium) tileEntity;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);
        drawOrrery(tile, x, y, z);
        if (tile.projecting()) {
            drawProjection(tile, x, y, z, partialTicks);
        }
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    private void drawOrrery(TileEntityPlanetarium tile, double x, double y, double z) {
        long time = tile.getWorldObj()
            .getTotalWorldTime();
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 0.59375D, z + 0.5D);
        // Golden sun.
        GL11.glColor4f(0.92F, 0.66F, 0.22F, 1.0F);
        cube(0.05625F);
        float[] radii = { 0.18F, 0.27F, 0.35F };
        int[] colours = { 0xFF6FD4FF, 0xFFFFB36E, 0xFFFFD45E };
        for (int orbit = 0; orbit < 3; orbit++) {
            GL11.glPushMatrix();
            GL11.glRotatef(orbit == 0 ? 8.0F : (orbit == 1 ? -6.0F : 4.0F), 1.0F, 0.0F, 0.0F);
            GL11.glColor4f(0.55F, 0.60F, 0.72F, 0.42F);
            GL11.glLineWidth(1.0F);
            GL11.glBegin(GL11.GL_LINE_LOOP);
            for (int i = 0; i < 40; i++) {
                double angle = Math.PI * 2.0D * i / 40.0D;
                GL11.glVertex3d(Math.cos(angle) * radii[orbit], 0.0D, Math.sin(angle) * radii[orbit]);
            }
            GL11.glEnd();
            double phase = (time * 0.012D * (orbit + 1) + orbit * 1.9D) % (Math.PI * 2.0D);
            int dot = 20;
            for (int i = 0; i < dot; i++) {
                double angle = phase + Math.PI * 2.0D * i / dot;
                GL11.glColor4f(0.85F, 0.88F, 0.95F, 0.45F);
                GL11.glPointSize(2.0F);
                GL11.glBegin(GL11.GL_POINTS);
                GL11.glVertex3d(Math.cos(angle) * radii[orbit], 0.0D, Math.sin(angle) * radii[orbit]);
                GL11.glEnd();
            }
            int c = colours[orbit];
            GL11.glColor4f(((c >> 16) & 0xFF) / 255.0F, ((c >> 8) & 0xFF) / 255.0F, (c & 0xFF) / 255.0F, 1.0F);
            GL11.glPushMatrix();
            GL11.glTranslated(Math.cos(phase) * radii[orbit], 0.0D, Math.sin(phase) * radii[orbit]);
            cube(0.035F);
            GL11.glPopMatrix();
            GL11.glPopMatrix();
        }
        GL11.glPopMatrix();
    }

    private void drawProjection(TileEntityPlanetarium tile, double x, double y, double z, float partialTicks) {
        int bx = tile.xCoord;
        int by = tile.yCoord + 1;
        int bz = tile.zCoord;
        int block = tile.getWorldObj()
            .getBlockLightValue(bx, by, bz);
        int sky = tile.getWorldObj()
            .getSavedLightValue(EnumSkyBlock.Sky, bx, by, bz);
        float sun = tile.getWorldObj()
            .getSunBrightness(partialTicks);
        int raw = Math.max(block, (int) (sky - (1.0F - sun) * 11.0F));
        float intensity = Math.max(0.0F, Math.min(1.0F, (12.0F - raw) / 6.0F));
        if (intensity <= 0.05F) {
            return;
        }
        double cx = x + 0.5D;
        double cy = y + 0.62D;
        double cz = z + 0.5D;
        long dayTime = tile.getWorldObj()
            .getWorldTime();
        double turn = SkyObject.turn(dayTime, 0.0F);
        float time = (tile.getWorldObj()
            .getTotalWorldTime() + (long) partialTicks) * 0.05F;
        // 40 fixed background stars on the upper dome.
        Random random = new Random(0x5CC0DE5L + tile.xCoord * 31L + tile.zCoord * 17L);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_POINTS);
        for (int i = 0; i < 40; i++) {
            double azimuth = random.nextDouble() * Math.PI * 2.0D;
            double elevation = 0.15D + random.nextDouble() * 1.35D;
            double dx = Math.cos(elevation) * Math.sin(azimuth) * DOME;
            double dy = Math.sin(elevation) * DOME;
            double dz = Math.cos(elevation) * Math.cos(azimuth) * DOME;
            float pulse = 0.75F + 0.25F * (float) Math.sin(time + i);
            tess.setColorRGBA_F(0.90F, 0.88F, 0.78F, 0.45F * intensity * pulse);
            tess.addVertex(cx + dx, cy + dy, cz + dz);
        }
        tess.draw();
        for (SkyObject object : SkyObject.values()) {
            Vec3 dir = object.direction(turn);
            if (dir == null || dir.yCoord < -0.05D) {
                continue;
            }
            Vec3 target = Vec3
                .createVectorHelper(cx + dir.xCoord * DOME, cy + dir.yCoord * DOME, cz + dir.zCoord * DOME);
            // Simple raycast; a wall or ceiling hit carries the projected spot.
            for (double step = 1.0D; step < DOME; step += 0.25D) {
                int px = (int) Math.floor(cx + dir.xCoord * step);
                int py = (int) Math.floor(cy + dir.yCoord * step);
                int pz = (int) Math.floor(cz + dir.zCoord * step);
                if (px == tile.xCoord && py == tile.yCoord && pz == tile.zCoord) {
                    continue;
                }
                Block hitBlock = tile.getWorldObj()
                    .getBlock(px, py, pz);
                if (hitBlock != null && hitBlock != Blocks.air
                    && hitBlock.getMaterial() != null
                    && hitBlock.getMaterial()
                        .isSolid()) {
                    target = Vec3
                        .createVectorHelper(cx + dir.xCoord * step, cy + dir.yCoord * step, cz + dir.zCoord * step);
                    break;
                }
            }
            float r = ((object.color >> 16) & 0xFF) / 255.0F;
            float g = ((object.color >> 8) & 0xFF) / 255.0F;
            float b = (object.color & 0xFF) / 255.0F;
            // Orbit of 48 dots around the direction.
            Vec3 u = dir.crossProduct(Vec3.createVectorHelper(0.0D, 1.0D, 0.0D));
            if (u.lengthVector() < 0.01D) {
                u = Vec3.createVectorHelper(1.0D, 0.0D, 0.0D);
            }
            u = u.normalize();
            Vec3 v = dir.crossProduct(u)
                .normalize();
            double spread = 0.18D + object.size * 0.12D;
            tess.startDrawing(GL11.GL_POINTS);
            for (int i = 0; i < 48; i++) {
                double angle = Math.PI * 2.0D * i / 48.0D;
                double pulse = 0.25D + 0.30D * Math.sin(time * 0.7D + i * 0.2D);
                double ox = (u.xCoord * Math.cos(angle) + v.xCoord * Math.sin(angle)) * spread;
                double oy = (u.yCoord * Math.cos(angle) + v.yCoord * Math.sin(angle)) * spread;
                double oz = (u.zCoord * Math.cos(angle) + v.zCoord * Math.sin(angle)) * spread;
                tess.setColorRGBA_F(r, g, b, (float) Math.max(0.0D, 0.55D * intensity * pulse));
                tess.addVertex(target.xCoord + ox, target.yCoord + oy, target.zCoord + oz);
                tess.addVertex(target.xCoord + ox, target.yCoord + oy, target.zCoord + oz);
            }
            tess.draw();
            GL11.glPointSize(Math.max(3.0F, object.size * 3.0F));
            tess.startDrawing(GL11.GL_POINTS);
            tess.setColorRGBA_F(r, g, b, 0.85F * intensity);
            tess.addVertex(target.xCoord, target.yCoord, target.zCoord);
            tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, 0.8F * intensity);
            tess.addVertex(target.xCoord, target.yCoord, target.zCoord);
            tess.draw();
            GL11.glPointSize(2.0F);
        }
    }

    private static void cube(float half) {
        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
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
