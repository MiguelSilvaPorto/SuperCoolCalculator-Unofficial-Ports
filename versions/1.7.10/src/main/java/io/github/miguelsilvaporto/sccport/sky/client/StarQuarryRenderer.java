/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Quarry renderer adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/star/StarQuarryRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Draws the Star Quarry's area frame, its tier star or Singularity black hole, the mining laser
 * and the blocks flying from the area into the star over 22 ticks.
 */
@SideOnly(Side.CLIENT)
public final class StarQuarryRenderer extends TileEntitySpecialRenderer {

    private static final ResourceLocation GLOW = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/sky_glow.png");
    private static final ResourceLocation NEBULA = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/sky_nebula.png");
    private static final ResourceLocation REMNANT = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/sky_remnant.png");
    private static final ResourceLocation BLACK_HOLE = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/sky_black_hole_icon.png");
    private static final int FLIGHT_TICKS = 22;

    public static int colour(SccTier tier) {
        switch (tier == null ? SccTier.BASIC : tier) {
            case RED_DWARF:
                return 0xFF6A4A;
            case YELLOW_STAR:
                return 0xF0BE2C;
            case BLUE_GIANT:
                return 0x5F9BFF;
            case NEUTRON_STAR:
                return 0xD8EAF6;
            case SINGULARITY:
                return 0xB06CFF;
            default:
                return 0xFFD27A;
        }
    }

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry)) {
            return;
        }
        io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry quarry = (io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry) tile;
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        try {
            render(quarry, world, partialTicks);
        } catch (Throwable ignored) {
            // A broken texture or a stale flight must never crash the client frame.
        }
    }

    private void render(io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry quarry, World world,
        float partialTicks) {
        io.github.miguelsilvaporto.sccport.sky.QuarryEngine core = quarry.core();
        io.github.miguelsilvaporto.sccport.sky.QuarryEngine.Area area = core.area();
        SccTier tier = core.tier();
        int colour = colour(tier) & 0xFFFFFF;
        double time = world.getTotalWorldTime() + partialTicks;
        double pulse = 1.0D + 0.06D * Math.sin(time * 0.09D);
        double framePulse = 0.75D + 0.25D * Math.sin(time * 0.12D);

        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glShadeModel(GL11.GL_SMOOTH);

            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(GLOW);

            // Frame along the top of the area and four short corner posts.
            double minX = area.minX();
            double maxX = area.maxX() + 1.0D;
            double minZ = area.minZ();
            double maxZ = area.maxZ() + 1.0D;
            double top = area.maxY() + 1.0D;
            float frameAlpha = (float) (0.55D * framePulse);
            ribbon(minX, top, minZ, maxX, top, minZ, 0.06F, colour, frameAlpha);
            ribbon(maxX, top, minZ, maxX, top, maxZ, 0.06F, colour, frameAlpha);
            ribbon(maxX, top, maxZ, minX, top, maxZ, 0.06F, colour, frameAlpha);
            ribbon(minX, top, maxZ, minX, top, minZ, 0.06F, colour, frameAlpha);
            double[][] corners = { { minX, minZ }, { maxX, minZ }, { maxX, maxZ }, { minX, maxZ } };
            for (double[] corner : corners) {
                ribbon(corner[0], top, corner[1], corner[0], top + 1.2D, corner[1], 0.035F, colour, frameAlpha);
            }

            double starX = (area.minX() + area.maxX() + 1.0D) / 2.0D;
            double starZ = (area.minZ() + area.maxZ() + 1.0D) / 2.0D;
            double height = core.orbital() ? 3.5D : 4.5D + Math.min(6.0D, Math.max(area.sizeX(), area.sizeZ()) / 10.0D);
            double starY = area.maxY() + 1.0D + height;
            Vec3 star = Vec3.createVectorHelper(starX, starY, starZ);
            Vec3 right = cameraRight();
            Vec3 up = cameraUp();

            // Star / black hole layers.
            double base = 0.5D + 0.06D * Math.max(0, tier.ordinal());
            billboard(star, right, up, base * pulse * 3.2D, colour, 0.4F, 0.0D);
            if (tier == SccTier.SINGULARITY) {
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(BLACK_HOLE);
                billboard(star, right, up, base * pulse * 2.3D, 0xFFFFFF, 0.95F, time * 0.04D);
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(NEBULA);
                billboard(star, right, up, base * pulse * 1.4D, colour, 0.5F, -time * 0.04D);
            } else {
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(NEBULA);
                billboard(star, right, up, base * pulse * 1.4D * 1.4D, colour, 0.95F, time * 0.04D);
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(REMNANT);
                billboard(
                    star,
                    right,
                    up,
                    base * pulse * 1.15D * 1.15D,
                    mix(colour, 0xFFFFFF, 0.4F),
                    0.8F,
                    -time * 0.04D * 1.7D);
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(GLOW);
                billboard(star, right, up, base * pulse * 0.9D * 0.9D, 0xFFFFFF, 0.9F, time * 0.02D);
            }

            List<io.github.miguelsilvaporto.sccport.sky.QuarryEngine.Flight> flights = core.flights();
            boolean activeFlight = false;
            long now = world.getTotalWorldTime();
            for (io.github.miguelsilvaporto.sccport.sky.QuarryEngine.Flight flight : flights) {
                long elapsed = now - flight.start();
                if (elapsed < 0L || elapsed > FLIGHT_TICKS + 4L) {
                    continue;
                }
                activeFlight = true;
                double progress = Math.max(0.0D, Math.min(1.0D, (elapsed - 2.0D) / 20.0D));
                double eased = progress * progress;
                Vec3 from = Vec3.createVectorHelper(flight.x() + 0.5D, flight.y() + 0.5D, flight.z() + 0.5D);
                Vec3 pos = from.addVector(
                    (star.xCoord - from.xCoord) * eased,
                    (star.yCoord - from.yCoord) * eased,
                    (star.zCoord - from.zCoord) * eased);
                double spiral = 0.9D * (1.0D - progress * progress);
                double angle = progress * Math.PI * 3.0D;
                pos = pos.addVector(
                    right.xCoord * Math.cos(angle) * spiral + up.xCoord * Math.sin(angle) * spiral,
                    right.yCoord * Math.cos(angle) * spiral + up.yCoord * Math.sin(angle) * spiral,
                    right.zCoord * Math.cos(angle) * spiral + up.zCoord * Math.sin(angle) * spiral);
                if (elapsed < 8L) {
                    Minecraft.getMinecraft()
                        .getTextureManager()
                        .bindTexture(GLOW);
                    ribbon(
                        star.xCoord,
                        star.yCoord,
                        star.zCoord,
                        pos.xCoord,
                        pos.yCoord,
                        pos.zCoord,
                        0.05F,
                        colour,
                        0.6F);
                }
                drawBlockIcon(
                    flight,
                    pos,
                    right,
                    up,
                    (float) (0.45D * (1.0D - progress * progress) + 0.05D),
                    progress,
                    time);
            }
            if (!activeFlight && !core.orbital()) {
                int[] target = area.at(core.cursor());
                if (target != null) {
                    Minecraft.getMinecraft()
                        .getTextureManager()
                        .bindTexture(GLOW);
                    ribbon(
                        star.xCoord,
                        star.yCoord,
                        star.zCoord,
                        target[0] + 0.5D,
                        target[1] + 0.5D,
                        target[2] + 0.5D,
                        0.035F,
                        colour,
                        0.35F);
                }
            }
        } finally {
            GL11.glDepthMask(true);
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawBlockIcon(io.github.miguelsilvaporto.sccport.sky.QuarryEngine.Flight flight, Vec3 pos,
        Vec3 right, Vec3 up, float size, double progress, double time) {
        Block block = Block.getBlockById(flight.blockId());
        IIcon icon = null;
        if (block != null && block != Blocks.air) {
            icon = block.getIcon(1, flight.meta());
            if (icon == null) {
                icon = block.getIcon(0, flight.meta());
            }
        }
        if (icon == null) {
            return;
        }
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        double cos = Math.cos(time * 0.25D + progress * 0.25D);
        double sin = Math.sin(time * 0.17D + progress * 0.17D);
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
        vertex(tessellator, pos, right, up, size, -1, -1, icon, cos, sin);
        vertex(tessellator, pos, right, up, size, 1, -1, icon, cos, sin);
        vertex(tessellator, pos, right, up, size, 1, 1, icon, cos, sin);
        vertex(tessellator, pos, right, up, size, -1, 1, icon, cos, sin);
        tessellator.draw();
    }

    private static void vertex(net.minecraft.client.renderer.Tessellator tessellator, Vec3 pos, Vec3 right, Vec3 up,
        float size, int sx, int sy, IIcon icon, double cos, double sin) {
        // Compute the already rotated corner using the rotated axes directly.
        double vx = (right.xCoord * cos - up.xCoord * sin) * size * sx
            + (right.xCoord * sin + up.xCoord * cos) * size * sy;
        double vy = (right.yCoord * cos - up.yCoord * sin) * size * sx
            + (right.yCoord * sin + up.yCoord * cos) * size * sy;
        double vz = (right.zCoord * cos - up.zCoord * sin) * size * sx
            + (right.zCoord * sin + up.zCoord * cos) * size * sy;
        tessellator.addVertexWithUV(
            pos.xCoord + vx,
            pos.yCoord + vy,
            pos.zCoord + vz,
            sx < 0 ? icon.getMinU() : icon.getMaxU(),
            sy < 0 ? icon.getMinV() : icon.getMaxV());
    }

    private static void billboard(Vec3 pos, Vec3 right, Vec3 up, double radius, int colour, float alpha,
        double rotation) {
        double cos = Math.cos(rotation);
        double sin = Math.sin(rotation);
        double rx = right.xCoord * cos - up.xCoord * sin;
        double ry = right.yCoord * cos - up.yCoord * sin;
        double rz = right.zCoord * cos - up.zCoord * sin;
        double ux = right.xCoord * sin + up.xCoord * cos;
        double uy = right.yCoord * sin + up.yCoord * cos;
        double uz = right.zCoord * sin + up.zCoord * cos;
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(
            (colour >> 16 & 0xFF) / 255.0F,
            (colour >> 8 & 0xFF) / 255.0F,
            (colour & 0xFF) / 255.0F,
            Math.max(0.0F, Math.min(1.0F, alpha)));
        tessellator.addVertexWithUV(
            pos.xCoord - rx * radius - ux * radius,
            pos.yCoord - ry * radius - uy * radius,
            pos.zCoord - rz * radius - uz * radius,
            0.0D,
            1.0D);
        tessellator.addVertexWithUV(
            pos.xCoord + rx * radius - ux * radius,
            pos.yCoord + ry * radius - uy * radius,
            pos.zCoord + rz * radius - uz * radius,
            1.0D,
            1.0D);
        tessellator.addVertexWithUV(
            pos.xCoord + rx * radius + ux * radius,
            pos.yCoord + ry * radius + uy * radius,
            pos.zCoord + rz * radius + uz * radius,
            1.0D,
            0.0D);
        tessellator.addVertexWithUV(
            pos.xCoord - rx * radius + ux * radius,
            pos.yCoord - ry * radius + uy * radius,
            pos.zCoord - rz * radius + uz * radius,
            0.0D,
            0.0D);
        tessellator.draw();
    }

    private static void ribbon(double x1, double y1, double z1, double x2, double y2, double z2, float width,
        int colour, float alpha) {
        Vec3 from = Vec3.createVectorHelper(x1, y1, z1);
        Vec3 to = Vec3.createVectorHelper(x2, y2, z2);
        Vec3 direction = to.subtract(from);
        if (direction.lengthVector() < 1.0E-6D) {
            return;
        }
        Vec3 side = direction.crossProduct(cameraRight());
        if (side.lengthVector() < 1.0E-6D) {
            side = direction.crossProduct(Vec3.createVectorHelper(0.0D, 1.0D, 0.0D));
        }
        side = side.normalize();
        Vec3 a = from.addVector(-side.xCoord * width, -side.yCoord * width, -side.zCoord * width);
        Vec3 b = from.addVector(side.xCoord * width, side.yCoord * width, side.zCoord * width);
        Vec3 c = to.addVector(side.xCoord * width, side.yCoord * width, side.zCoord * width);
        Vec3 d = to.addVector(-side.xCoord * width, -side.yCoord * width, -side.zCoord * width);
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(
            (colour >> 16 & 0xFF) / 255.0F,
            (colour >> 8 & 0xFF) / 255.0F,
            (colour & 0xFF) / 255.0F,
            Math.max(0.0F, Math.min(1.0F, alpha)));
        tessellator.addVertexWithUV(a.xCoord, a.yCoord, a.zCoord, 0.0D, 0.0D);
        tessellator.addVertexWithUV(b.xCoord, b.yCoord, b.zCoord, 1.0D, 0.0D);
        tessellator.addVertexWithUV(c.xCoord, c.yCoord, c.zCoord, 1.0D, 1.0D);
        tessellator.addVertexWithUV(d.xCoord, d.yCoord, d.zCoord, 0.0D, 1.0D);
        tessellator.draw();
    }

    private static Vec3 cameraRight() {
        double yaw = Math.toRadians(RenderManager.instance.playerViewY + 90.0F);
        return Vec3.createVectorHelper(Math.cos(yaw), 0.0D, Math.sin(yaw));
    }

    private static Vec3 cameraUp() {
        double yaw = Math.toRadians(RenderManager.instance.playerViewY);
        double pitch = Math.toRadians(RenderManager.instance.playerViewX);
        return Vec3
            .createVectorHelper(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
    }

    private static int mix(int from, int to, float amount) {
        int result = 0;
        for (byte shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 0xFF;
            int b = to >>> shift & 0xFF;
            result |= Math.round(a + (b - a) * amount) << shift;
        }
        return result;
    }
}
