/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Quarry renderer adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/client/star/StarQuarryRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.assembly.QuarryAssembly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarModel;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.client.star.VoxelHole;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.QuarryEngine;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Draws the Star Quarry's area frame, tier star (or voxel Singularity black hole), orbital
 * beam, mining laser and the blocks flying from the area into the star over 22 ticks.
 */
@SideOnly(Side.CLIENT)
public final class StarQuarryRenderer extends TileEntitySpecialRenderer {

    private static final RenderBlocks BLOCK_RENDERER = new RenderBlocks();

    private static final double[] STAR = new double[3];
    private static final double[] POS = new double[3];
    private static final double[] TARGET = new double[3];
    private static final double[] TOP = new double[6];
    private static final double[] BOTTOM = new double[6];

    private static int previewX;
    private static int previewY;
    private static int previewZ;
    private static boolean hasPreview;

    private long particleTick = Long.MIN_VALUE;

    public static void preview(int x, int y, int z) {
        previewX = x;
        previewY = y;
        previewZ = z;
        hasPreview = true;
    }

    public static void clearPreview() {
        hasPreview = false;
    }

    public static int colour(SccTier tier) {
        return QuarryAssembly.colourForOrdinal(tier == null ? 0 : tier.ordinal());
    }

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityStarQuarry)) {
            return;
        }
        TileEntityStarQuarry tile = (TileEntityStarQuarry) entity;
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        QuarryEngine core = tile.core();
        QuarryEngine.Area area = core.area();
        SccTier tier = core.tier();
        int color = colour(tier) & 0xFFFFFF;
        boolean orbital = core.orbital();
        StarFx.setRenderOrigin(tile.xCoord, tile.yCoord, tile.zCoord);
        double camWorldX = tile.xCoord + StarFx.cameraX();
        double camWorldY = tile.yCoord + StarFx.cameraY();
        double camWorldZ = tile.zCoord + StarFx.cameraZ();
        if (!QuarryAssembly.shouldRender(
            camWorldX,
            camWorldY,
            camWorldZ,
            tile.xCoord,
            tile.yCoord,
            tile.zCoord,
            area.minX(),
            area.maxX(),
            area.minY(),
            area.maxY(),
            area.minZ(),
            area.maxZ(),
            orbital)) {
            return;
        }
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        try {
            GL11.glTranslatef((float) x, (float) y, (float) z);
            StarFx.setRenderOrigin(tile.xCoord, tile.yCoord, tile.zCoord);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);

            double time = world.getTotalWorldTime() + partialTicks;
            boolean anim = StarRender.anim();
            boolean done = "done".equals(core.status());
            boolean preview = hasPreview && previewX == tile.xCoord
                && previewY == tile.yCoord
                && previewZ == tile.zCoord;
            boolean singularity = tier == SccTier.SINGULARITY;
            double life = QuarryAssembly.starLife(core.running(), done);
            QuarryAssembly.starPosition(
                area.minX(),
                area.maxX(),
                area.minZ(),
                area.maxZ(),
                area.maxY(),
                tile.xCoord,
                tile.yCoord,
                tile.zCoord,
                orbital,
                STAR);

            if (!orbital && (!done || preview)) {
                frame(area, tile, color, preview, time);
            }
            if (singularity) {
                VoxelHole.draw(
                    STAR[0],
                    STAR[1],
                    STAR[2],
                    QuarryAssembly.voxelHoleTime(time, anim),
                    (float) QuarryAssembly.voxelHoleScale(life),
                    1.0F);
            } else {
                drawStar(tier, color, time, life, anim);
            }
            if (orbital && core.running()) {
                orbitalBeam(color, time);
            }
            flights(core, tile, world, time, color, singularity);
            boolean miningActive = core.running() && !done
                && world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
                && BlockStarQuarry.isActive(world.getBlockMetadata(tile.xCoord, tile.yCoord, tile.zCoord));
            if (miningActive && core.flights()
                .isEmpty() && !orbital) {
                int[] target = area.at(core.cursor());
                if (target != null) {
                    TARGET[0] = target[0] + 0.5D - tile.xCoord;
                    TARGET[1] = target[1] + 0.5D - tile.yCoord;
                    TARGET[2] = target[2] + 0.5D - tile.zCoord;
                    beam(STAR[0], STAR[1], STAR[2], TARGET[0], TARGET[1], TARGET[2], color, 0.45F, time);
                }
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    // ------------------------------------------------------------------ GL helpers

    private static void glow(net.minecraft.util.ResourceLocation texture) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDepthMask(false);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        StarFx.beginGlow();
        StarFx.bind(texture);
    }

    private static void beginModels() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        StarModel.bindAtlas();
    }

    // ------------------------------------------------------------------ frame

    private static void frame(QuarryEngine.Area area, TileEntityStarQuarry tile, int color, boolean preview,
        double time) {
        QuarryAssembly.frameTop(
            area.minX(),
            area.maxX(),
            area.minZ(),
            area.maxZ(),
            area.maxY(),
            tile.xCoord,
            tile.yCoord,
            tile.zCoord,
            TOP);
        float alpha = QuarryAssembly.frameAlpha(preview, time);
        float width = (float) QuarryAssembly.frameWidth();
        float postStart = (float) QuarryAssembly.framePostWidthStart();
        float postEnd = (float) QuarryAssembly.framePostWidthEnd();
        float postHeight = (float) QuarryAssembly.framePostHeight();
        double x1 = TOP[0];
        double y = TOP[1];
        double z1 = TOP[2];
        double x2 = TOP[3];
        double z2 = TOP[5];
        glow(StarFx.LASER);
        StarFx.ribbon(x1, y, z1, x2, y, z1, width, width, color, alpha, color, alpha, 0.0D, 1.0D);
        StarFx.ribbon(x2, y, z1, x2, y, z2, width, width, color, alpha, color, alpha, 0.0D, 1.0D);
        StarFx.ribbon(x2, y, z2, x1, y, z2, width, width, color, alpha, color, alpha, 0.0D, 1.0D);
        StarFx.ribbon(x1, y, z2, x1, y, z1, width, width, color, alpha, color, alpha, 0.0D, 1.0D);
        StarFx.ribbon(x1, y, z1, x1, y + postHeight, z1, postStart, postEnd, color, alpha, color, 0.0F, 0.0D, 1.0D);
        StarFx.ribbon(x2, y, z1, x2, y + postHeight, z1, postStart, postEnd, color, alpha, color, 0.0F, 0.0D, 1.0D);
        StarFx.ribbon(x2, y, z2, x2, y + postHeight, z2, postStart, postEnd, color, alpha, color, 0.0F, 0.0D, 1.0D);
        StarFx.ribbon(x1, y, z2, x1, y + postHeight, z2, postStart, postEnd, color, alpha, color, 0.0F, 0.0D, 1.0D);
        if (preview) {
            QuarryAssembly.frameBottom(
                area.minX(),
                area.minZ(),
                area.maxX(),
                area.maxZ(),
                area.minY(),
                tile.xCoord,
                tile.yCoord,
                tile.zCoord,
                BOTTOM);
            float bottomAlpha = QuarryAssembly.frameBottomAlpha();
            double bx1 = BOTTOM[0];
            double by = BOTTOM[1];
            double bz1 = BOTTOM[2];
            double bx2 = BOTTOM[3];
            double bz2 = BOTTOM[5];
            glow(StarFx.LASER);
            StarFx.ribbon(bx1, by, bz1, bx2, by, bz1, width, width, color, bottomAlpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(bx2, by, bz1, bx2, by, bz2, width, width, color, bottomAlpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(bx2, by, bz2, bx1, by, bz2, width, width, color, bottomAlpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(bx1, by, bz2, bx1, by, bz1, width, width, color, bottomAlpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(x1, y, z1, bx1, by, bz1, width, width, color, alpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(x2, y, z1, bx2, by, bz1, width, width, color, alpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(x2, y, z2, bx2, by, bz2, width, width, color, alpha, color, bottomAlpha, 0.0D, 1.0D);
            StarFx.ribbon(x1, y, z2, bx1, by, bz2, width, width, color, alpha, color, bottomAlpha, 0.0D, 1.0D);
        }
    }

    // ------------------------------------------------------------------ star and beams

    private static void drawStar(SccTier tier, int color, double time, double life, boolean anim) {
        double base = QuarryAssembly.starBaseSize(tier.ordinal(), time, anim);
        double rotation = QuarryAssembly.starRotation(time, anim);
        glow(StarFx.GLOW);
        StarFx.billboard(STAR[0], STAR[1], STAR[2], (float) (base * 3.2D), color, (float) (0.4D * life), 0.0F);
        glow(StarFx.PLASMA);
        StarFx.billboard(
            STAR[0],
            STAR[1],
            STAR[2],
            (float) (base * 1.4D),
            color,
            (float) (0.95D * life),
            (float) rotation);
        StarFx.billboard(
            STAR[0],
            STAR[1],
            STAR[2],
            (float) (base * 1.15D),
            AssemblyMath.mix(color, 0xFFFFFF, 0.4F),
            (float) (0.8D * life),
            (float) (-rotation * 1.7D));
        glow(StarFx.GLOW);
        StarFx.billboard(STAR[0], STAR[1], STAR[2], (float) (base * 0.9D), 0xFFFFFF, (float) (0.9D * life), 0.0F);
    }

    private static void orbitalBeam(int color, double time) {
        double pulse = QuarryAssembly.orbitalBeamPulse(time);
        double u = QuarryAssembly.orbitalBeamU(time);
        glow(StarFx.BEAM);
        StarFx.ribbon(
            STAR[0],
            STAR[1],
            STAR[2],
            STAR[0],
            STAR[1] + 96.0D,
            STAR[2],
            0.35F,
            0.9F,
            color,
            (float) (0.8D * pulse),
            color,
            0.0F,
            u,
            u + 6.0D);
    }

    private static void beam(double fromX, double fromY, double fromZ, double toX, double toY, double toZ, int color,
        float strength, double time) {
        float u = (float) QuarryAssembly.miningBeamU(time);
        glow(StarFx.LASER);
        StarFx.ribbon(
            fromX,
            fromY,
            fromZ,
            toX,
            toY,
            toZ,
            0.16F,
            0.1F,
            0xFFFFFF,
            0.85F * strength,
            color,
            0.9F * strength,
            u,
            u + 2.0F);
        glow(StarFx.GLOW);
        StarFx.ribbon(
            fromX,
            fromY,
            fromZ,
            toX,
            toY,
            toZ,
            0.5F,
            0.35F,
            color,
            0.3F * strength,
            color,
            0.25F * strength,
            0.0D,
            1.0D);
        StarFx.billboard(
            toX,
            toY,
            toZ,
            0.45F,
            AssemblyMath.mix(color, 0xFFFFFF, 0.5F),
            0.8F * strength,
            (float) QuarryAssembly.miningBeamGlowRotation(time));
    }

    // ------------------------------------------------------------------ flights

    private void flights(QuarryEngine core, TileEntityStarQuarry tile, World world, double time, int color,
        boolean singularity) {
        boolean emitParticles = StarRender.anim() && singularity && world.getTotalWorldTime() != particleTick;
        if (emitParticles) {
            particleTick = world.getTotalWorldTime();
        }
        List<QuarryEngine.Flight> list = core.flights();
        for (int i = 0; i < list.size(); i++) {
            QuarryEngine.Flight flight = list.get(i);
            double elapsed = time - flight.start();
            if (elapsed > QuarryAssembly.FLIGHT_REMOVE_TICKS) {
                list.remove(i--);
                continue;
            }
            if (elapsed < 0.0D) {
                continue;
            }
            double blockX = flight.x() + 0.5D - tile.xCoord;
            double blockY = flight.y() + 0.5D - tile.yCoord;
            double blockZ = flight.z() + 0.5D - tile.zCoord;
            if (QuarryAssembly.flightBeam(elapsed)) {
                beam(
                    STAR[0],
                    STAR[1],
                    STAR[2],
                    blockX,
                    blockY,
                    blockZ,
                    color,
                    QuarryAssembly.miningBeamStrength(elapsed),
                    time);
            }
            if (!QuarryAssembly.flightBlockVisible(elapsed)) {
                continue;
            }
            Block block = Block.getBlockById(flight.blockId());
            if (block == null || block == Blocks.air) {
                continue;
            }
            QuarryAssembly.flightPosition(elapsed, blockX, blockY, blockZ, STAR[0], STAR[1], STAR[2], singularity, POS);
            if (emitParticles && QuarryAssembly.flightParticles(elapsed, true)) {
                SparkClient.spawn(
                    world,
                    SparkKind.REVERSE_PORTAL,
                    tile.xCoord + POS[0],
                    tile.yCoord + POS[1],
                    tile.zCoord + POS[2],
                    (STAR[0] - POS[0]) * 0.05D,
                    (STAR[1] - POS[1]) * 0.05D,
                    (STAR[2] - POS[2]) * 0.05D,
                    0xFFFFFF,
                    1.0F);
            }
            float scale = QuarryAssembly.flightScale(elapsed, singularity);
            float scaleY = QuarryAssembly.flightScaleY(elapsed, singularity);
            GL11.glPushMatrix();
            GL11.glTranslated(POS[0], POS[1], POS[2]);
            GL11.glRotated(Math.toDegrees(QuarryAssembly.flightRotationY(elapsed)), 0.0D, 1.0D, 0.0D);
            GL11.glRotated(Math.toDegrees(QuarryAssembly.flightRotationX(elapsed)), 1.0D, 0.0D, 0.0D);
            GL11.glScalef(scale, scaleY, scale);
            try {
                beginModels();
                Tessellator.instance.setBrightness(0xF000F0);
                BLOCK_RENDERER.renderBlockAsItem(block, flight.meta(), 1.0F);
            } catch (Throwable ignored) {
                // A broken block model must never crash the frame.
            } finally {
                GL11.glPopMatrix();
            }
        }
    }
}
