/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle tile entity renderer, adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), files client/star/{StellarCradleRenderer,CradleShow}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.assembly.ForgeAssembly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.client.star.StructureGhosts;
import io.github.miguelsilvaporto.sccport.cradle.Cradle;
import io.github.miguelsilvaporto.sccport.cradle.CradleCore;
import io.github.miguelsilvaporto.sccport.cradle.CradleFx;
import io.github.miguelsilvaporto.sccport.cradle.CradleModel;
import io.github.miguelsilvaporto.sccport.cradle.Stage;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;

/**
 * Draws the small cradle base/coils/rings, the great core's show (shockwave rings, plasma,
 * crystals, dust, constellations, laser rays, crystal beams, sky beam and pulsar jets), the
 * star/ignition/supernova/pulsar/collapse/black hole effects, beams, afterglow and ghost
 * previews. Block models of the parts stay in {@link CradleBlockRenderer}.
 */
@SideOnly(Side.CLIENT)
public final class StellarCradleRenderer extends TileEntitySpecialRenderer {

    private static final int COLLAPSE_DARK = 656658;
    private static final float[][] OCTA_UNIT = { { 0.0F, 1.6F, 0.0F }, { 0.0F, -1.6F, 0.0F }, { 1.0F, 0.0F, 0.0F },
        { 0.0F, 0.0F, 1.0F }, { -1.0F, 0.0F, 0.0F }, { 0.0F, 0.0F, -1.0F } };
    private static final int[][] OCTA_EDGES = { { 2, 3 }, { 3, 4 }, { 4, 5 }, { 5, 2 } };
    private static final double[] AXIS_SCRATCH = new double[3];

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityStellarCradle)) {
            return;
        }
        TileEntityStellarCradle tile = (TileEntityStellarCradle) entity;
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        CradleCore core = tile.core();
        int size = core.buildSize();
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int shadeModel = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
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
            StarFx.setRenderOrigin(tile.xCoord, tile.yCoord, tile.zCoord);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            double game = world.getTotalWorldTime() + partialTicks;
            Stage stage = core.stage();
            double since = game - core.stageStart();
            double formedSince = CradleFx.formationSince(game, core.formedAt());
            double focusY = CradleFx.focusY(size);
            double scale = CradleFx.scaleOf(size);
            double radius = CradleFx.radius(stage, core.igniteTarget(), since, core.ignitePermille());
            double radiusScaled = radius * scale;
            int colour = CradleFx.colour(stage, core.igniteTarget(), since);
            boolean anim = StarRender.anim();
            boolean formed = core.isFormed();

            if (formed) {
                if (size > 3) {
                    renderGreatFormed(
                        core,
                        world,
                        tile,
                        game,
                        since,
                        formedSince,
                        stage,
                        focusY,
                        scale,
                        radiusScaled,
                        colour,
                        anim);
                } else {
                    renderSmallFormed(
                        core,
                        world,
                        tile,
                        game,
                        since,
                        formedSince,
                        stage,
                        focusY,
                        scale,
                        radiusScaled,
                        colour,
                        anim);
                }
            } else {
                Block coreBlock = size >= 7 ? Cradle.HUGE_STELLAR_CRADLE
                    : (size >= 5 ? Cradle.BIG_STELLAR_CRADLE : Cradle.STELLAR_CRADLE);
                StructureGhosts
                    .render(world, tile.xCoord, tile.yCoord, tile.zCoord, StructureKind.CRADLE, size, game, coreBlock);
            }

            float opacity = CradleFx.stageOpacity(formed);
            switch (stage) {
                case EMPTY:
                    break;
                case COLLAPSE:
                    renderCollapse(game, since, focusY, anim);
                    break;
                case BLACK_HOLE:
                    renderHole(core, game, focusY, scale, anim, opacity);
                    break;
                case PULSAR:
                    renderPulsar(game, focusY, scale, anim, opacity);
                    break;
                default:
                    renderStar(core, game, since, focusY, radiusScaled, colour, anim, opacity, stage);
                    break;
            }
            if (formed && size > 3) {
                renderCompanions(core, focusY, since, stage, game, opacity, colour);
            }
            renderAfterglow(core, game, focusY, anim);
        } finally {
            StarFx.cancelBatch();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glShadeModel(shadeModel);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    // ------------------------------------------------------------------ small cradle

    private static void renderSmallFormed(CradleCore core, World world, TileEntityStellarCradle tile, double game,
        double since, double formedSince, Stage stage, double focusY, double scale, double radiusScaled, int colour,
        boolean anim) {
        boolean live = stage.live();
        int light = world.getLightBrightnessForSkyBlocks(tile.xCoord, tile.yCoord + 1, tile.zCoord, 0);
        int tint = CradleFx.smallBaseTint(stage, core.igniteTarget(), since, live, game, anim);
        double ease = CradleFx.formationEase(formedSince, anim);

        beginModels();
        drawModel("star_forge/base", tint, light);
        for (int corner = 0; corner < 4; corner++) {
            double fx = CradleFx.coilFootX(corner);
            double fz = CradleFx.coilFootZ(corner);
            GL11.glPushMatrix();
            GL11.glTranslated(fx, CradleFx.coilFootY(), fz);
            GL11.glScaled(1.0D, (float) ease, 1.0D);
            if (anim) {
                GL11.glRotated(CradleFx.coilSpinDegrees(game, corner, live, true), 0.0D, 1.0D, 0.0D);
            }
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            drawModel("stellar_cradle/coil", tint, light);
            GL11.glPopMatrix();
        }

        if (CradleFx.smallShockwaveActive(formedSince, anim)) {
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.beginBatch();
            for (int k = 0; k < 2; k++) {
                double t = CradleFx.smallShockwaveT(formedSince, k);
                if (t >= 0.0D && t <= 1.0D) {
                    StarFx.flat(
                        0.5D,
                        0.25D,
                        0.5D,
                        (float) CradleFx.smallShockwaveRadius(t),
                        CradleFx.BUILD_GLOW,
                        CradleFx.smallShockwaveAlpha(t),
                        0.0F,
                        0.0F);
                }
            }
            StarFx.endBatch();
        }

        if (ease >= 0.99D) {
            renderBeams(core, game, since, stage, radiusScaled, anim, live);
            renderRings(core, game, stage, focusY, radiusScaled, scale, anim);
        }
    }

    // ------------------------------------------------------------------ great cradle

    private static void renderGreatFormed(CradleCore core, World world, TileEntityStellarCradle tile, double game,
        double since, double formedSince, Stage stage, double focusY, double scale, double radiusScaled, int colour,
        boolean anim) {
        int size = core.buildSize();
        int reach = core.reach();
        boolean live = stage.live();
        boolean big = size >= 7;
        int tint = CradleFx.greatBaseTint(stage, core.igniteTarget(), since, live);
        double ease = CradleFx.formationEase(formedSince, anim);

        if (CradleFx.greatShockwaveActive(formedSince, anim)) {
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.beginBatch();
            for (int k = 0; k < 2; k++) {
                double t = CradleFx.greatShockwaveT(formedSince, k);
                if (t >= 0.0D && t <= 1.0D) {
                    StarFx.flat(
                        0.5D,
                        0.45D,
                        0.5D,
                        (float) CradleFx.greatShockwaveRadius(t, reach),
                        CradleFx.BUILD_GLOW,
                        CradleFx.greatShockwaveAlpha(t),
                        0.0F,
                        0.0F);
                }
            }
            StarFx.endBatch();
        }

        beginGlow(StarFx.SHOCKWAVE);
        StarFx.beginBatch();
        for (int i = 0; i < reach; i++) {
            double ringRadius = 1.0D + (reach - 0.2D) * (i + 1) / (double) reach * 0.92D;
            float alpha = (live ? 0.5F : 0.3F) * (float) ease;
            int rgb = i % 2 == 0 ? 16762414 : tint;
            double speed = deckRingSpeed(stage);
            double yaw = anim ? game * speed * (i % 2 == 0 ? 1.0D : -1.3D) + i * 40.0D : i * 40.0D;
            StarFx.flat(0.5D, 0.415D + 0.012D * i, 0.5D, (float) ringRadius, rgb, alpha, (float) yaw, 0.0F);
        }
        StarFx.endBatch();

        renderShow(core, game, stage, focusY, reach, big, live, radiusScaled, colour, ease, anim);

        if (ease >= 0.99D) {
            renderBeams(core, game, since, stage, radiusScaled, anim, live);
            renderRings(core, game, stage, focusY, radiusScaled, scale, anim);
        }
    }

    private static double deckRingSpeed(Stage stage) {
        switch (stage) {
            case EMPTY:
                return 0.25D;
            case COLLAPSE:
            case BLACK_HOLE:
                return 1.5D;
            case PULSAR:
            case SUPERNOVA:
            case IGNITING:
                return 2.4D;
            default:
                return 0.7D;
        }
    }

    // ------------------------------------------------------------------ CradleShow

    private static void renderShow(CradleCore core, double game, Stage stage, double focusY, int reach, boolean big,
        boolean live, double radiusScaled, int colour, double ease, boolean anim) {
        int size = big ? 7 : 5;
        double showRadius = Math.max(0.3D, radiusScaled);
        double camX = StarFx.cameraX();
        double camY = StarFx.cameraY();
        double camZ = StarFx.cameraZ();
        double cameraDistance = CradleFx.cameraDistanceToCenter(camX, camY, camZ);
        boolean near = CradleFx.showLodNear(cameraDistance);
        double formationAlpha = ease;
        int showColour = CradleFx.showColour(stage, colour, live);
        int glowColour = CradleFx.showGlowColour(stage, showColour);
        double liveFactor = CradleFx.showOpacity(live);
        double constellationAlpha = liveFactor * formationAlpha;

        // Flat shockwave rings on the deck.
        int shockCount = CradleFx.showShockCount(size);
        double shockBase = CradleFx.showShockBaseRadius(reach, size);
        beginGlow(StarFx.SHOCKWAVE);
        for (int k = 0; k < shockCount; k++) {
            double ringRadius = CradleFx.showShockRadius(shockBase, k);
            double yawRad = CradleFx.showShockYawRadians(game, anim, stage, live, k);
            double yawDeg = CradleFx.showShockYawDegrees(k, shockCount) + CradleFx.showShockSpinDegrees(game, anim, k);
            double tiltDeg = CradleFx.showShockTiltDegrees(k, game, anim, live);
            int ringRgb = k % 2 == 0 ? 16762414 : glowColour;
            float ringAlpha = (float) (0.55D * liveFactor * formationAlpha);
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, focusY, 0.5D);
            GL11.glRotated(yawDeg, 0.0D, 1.0D, 0.0D);
            GL11.glRotated(tiltDeg, 1.0D, 0.0D, 0.0D);
            GL11.glPushMatrix();
            GL11.glRotated(Math.toDegrees(yawRad), 0.0D, 1.0D, 0.0D);
            StarFx.flat(0.0D, 0.0D, 0.0D, (float) ringRadius, ringRgb, ringAlpha, 0.0F, 0.0F);
            GL11.glPopMatrix();
            if (near) {
                GL11.glPushMatrix();
                GL11.glTranslated(0.0D, 0.03D, 0.0D);
                GL11.glRotated(Math.toDegrees(-yawRad * 1.6D), 0.0D, 1.0D, 0.0D);
                StarFx.flat(
                    0.0D,
                    0.0D,
                    0.0D,
                    (float) (ringRadius * 0.93D),
                    glowColour,
                    (float) (0.3D * liveFactor * formationAlpha),
                    0.0F,
                    0.0F);
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
        }

        boolean hole = stage == Stage.BLACK_HOLE || stage == Stage.COLLAPSE;
        if (live && (big || stage == Stage.BLACK_HOLE)) {
            beginGlow(StarFx.PLASMA);
            double plasmaRadius = CradleFx.showPlasmaRadius(big, hole);
            int plasmaRgb = CradleFx.showPlasmaColour(hole, glowColour);
            float plasmaAlpha = (float) (CradleFx.showPlasmaAlpha(hole) * formationAlpha);
            for (int layer = 0; layer < 2; layer++) {
                double yawRad = CradleFx.showPlasmaYawRadians(game, anim, layer);
                GL11.glPushMatrix();
                GL11.glTranslated(0.5D, focusY, 0.5D);
                GL11.glRotated(CradleFx.showPlasmaTiltXDegrees(hole, layer), 1.0D, 0.0D, 0.0D);
                GL11.glRotated(CradleFx.showPlasmaTiltZDegrees(hole), 0.0D, 0.0D, 1.0D);
                StarFx.flat(
                    0.0D,
                    layer * 0.04D,
                    0.0D,
                    (float) (plasmaRadius * (1.0D - layer * 0.25D)),
                    plasmaRgb,
                    plasmaAlpha,
                    (float) yawRad,
                    0.0F);
                GL11.glPopMatrix();
            }
        }

        // Crystal discs share the shockwave texture.
        beginGlow(StarFx.SHOCKWAVE);
        StarFx.beginBatch();
        for (int corner = 0; corner < 4; corner++) {
            double cx = CradleFx.crystalX(size, corner);
            double cy = CradleFx.crystalY(size, corner);
            double cz = CradleFx.crystalZ(size, corner);
            for (int layer = 0; layer < 2; layer++) {
                StarFx.flat(
                    cx,
                    cy,
                    cz,
                    (float) CradleFx.showCrystalRadius(big, layer),
                    16762414,
                    (float) (0.55D * liveFactor * formationAlpha),
                    (float) CradleFx.showCrystalYawRadians(game, anim, corner, layer),
                    (float) Math.toRadians(CradleFx.showCrystalTiltDegrees(layer)));
            }
        }
        StarFx.endBatch();

        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        double pulse = CradleFx.showCrystalPulse(game, anim);
        if (live && stage != Stage.BLACK_HOLE) {
            StarFx.billboard(
                0.5D,
                focusY,
                0.5D,
                (float) (showRadius * 3.6D * pulse),
                showColour,
                (float) (0.22D * formationAlpha),
                0.0F);
            StarFx.billboard(
                0.5D,
                focusY,
                0.5D,
                (float) (showRadius * 5.8D * pulse),
                showColour,
                (float) (0.1D * formationAlpha),
                0.0F);
        } else if (!live) {
            StarFx.billboard(
                0.5D,
                focusY,
                0.5D,
                big ? 1.4F : 1.0F,
                CradleFx.EMPTY_GLOW,
                (float) (0.18D * formationAlpha * (0.7D + 0.3D * pulse)),
                0.0F);
        }

        for (int corner = 0; corner < 4; corner++) {
            double cx = CradleFx.crystalX(size, corner);
            double cy = CradleFx.crystalY(size, corner) + CradleFx.showCrystalBob(game, anim, corner);
            double cz = CradleFx.crystalZ(size, corner);
            StarFx.billboard(
                cx,
                cy,
                cz,
                (float) CradleFx.showCrystalGlowRadius(big),
                glowColour,
                (float) ((live ? 0.45D : 0.2D) * formationAlpha),
                0.0F);
            octahedron(
                cx,
                cy,
                cz,
                (float) CradleFx.showOctaSize(big),
                (float) CradleFx.showOctaRotation(game, anim, corner),
                live ? glowColour : CradleFx.BUILD_GLOW,
                (float) ((live ? 0.95D : 0.6D) * formationAlpha));
        }

        if (live && CradleFx.showLodDust(cameraDistance)) {
            int dustCount = CradleFx.showDustCount(near, big);
            for (int i = 0; i < dustCount; i++) {
                double frac = CradleFx.showDustFrac(game, anim, i, dustCount, stage);
                double orbit = CradleFx.showDustOrbitRadius(reach, showRadius, i, frac);
                double angle = CradleFx.showDustAngle(i, frac);
                double y = CradleFx.showDustY(focusY, frac, i);
                float alpha = (float) (CradleFx.showDustAlpha(frac, stage) * formationAlpha);
                StarFx.billboard(
                    0.5D + Math.cos(angle) * orbit,
                    y,
                    0.5D + Math.sin(angle) * orbit,
                    (float) CradleFx.showDustHalf(i),
                    CradleFx.showDustColour(i, glowColour),
                    alpha,
                    0.0F);
            }
        }

        if (CradleFx.showLodConstellation(cameraDistance)) {
            constellation(size, game, anim, showColour, (float) constellationAlpha);
        }
        StarFx.endBatch();

        // Laser rays, crystal beams, bolts and the sky beam.
        if (live && stage != Stage.BLACK_HOLE) {
            beginGlow(StarFx.LASER);
            StarFx.beginBatch();
            int rayCount = CradleFx.showRayCount(big);
            double rayFactor = CradleFx.showRayFactor(stage);
            for (int i = 0; i < rayCount; i++) {
                double tilt = CradleFx.showRayTilt(i, rayCount);
                double ring = CradleFx.showRayRing(i, rayCount);
                double angle = CradleFx.showRayAngle(game, anim, i);
                double dx = Math.cos(angle) * ring;
                double dy = tilt;
                double dz = Math.sin(angle) * ring;
                double flicker = CradleFx.showRayFlicker(game, anim, i);
                double length = CradleFx.showRayLength(showRadius, rayFactor, flicker, i);
                double startRadius = CradleFx.showRayStartRadius(showRadius);
                double endRadius = showRadius + length;
                StarFx.ribbon(
                    0.5D + dx * startRadius,
                    focusY + dy * startRadius,
                    0.5D + dz * startRadius,
                    0.5D + dx * endRadius,
                    focusY + dy * endRadius,
                    0.5D + dz * endRadius,
                    (float) CradleFx.showRayWidthStart(showRadius),
                    0.02F,
                    showColour,
                    (float) (0.9D * formationAlpha),
                    glowColour,
                    0.0F,
                    0.0D,
                    1.0D);
            }
        }

        beginGlow(StarFx.LASER);
        StarFx.beginBatch();
        long seedBase = CradleFx.showBoltSeedBase(game, anim);
        for (int corner = 0; corner < 4; corner++) {
            double tx = CradleFx.tipX(size, corner);
            double ty = CradleFx.tipY(size, corner);
            double tz = CradleFx.tipZ(size, corner);
            double cx = CradleFx.crystalX(size, corner);
            double cy = CradleFx.crystalY(size, corner);
            double cz = CradleFx.crystalZ(size, corner);
            StarFx.ribbon(
                tx,
                ty,
                tz,
                cx,
                cy,
                cz,
                0.2F,
                0.1F,
                glowColour,
                (float) ((live ? 0.75D : 0.35D) * formationAlpha),
                glowColour,
                (float) ((live ? 0.9D : 0.5D) * formationAlpha),
                anim ? -AssemblyMath.wrap(game) * 0.05D : 0.0D,
                3.0D);
            if (live) {
                double top = big ? 5.0D : 3.0D;
                StarFx.ribbon(
                    cx,
                    cy,
                    cz,
                    cx,
                    cy + top + 2.0D,
                    cz,
                    0.14F,
                    0.02F,
                    glowColour,
                    (float) (0.55D * formationAlpha),
                    glowColour,
                    0.0F,
                    anim ? -AssemblyMath.wrap(game) * 0.06D : 0.0D,
                    2.0D);
                int bolts = big ? 2 : 1;
                for (int sub = 0; sub < bolts; sub++) {
                    bolt(
                        cx,
                        cy,
                        cz,
                        0.5D,
                        focusY,
                        0.5D,
                        showRadius * 0.8D,
                        CradleFx.showBoltSeed(seedBase, corner, sub),
                        0.09F,
                        glowColour,
                        (float) (0.9D * formationAlpha),
                        anim ? game : 0.0D,
                        stage);
                }
                if (CradleFx.showNeighbourBolt(seedBase, corner, big, near)) {
                    int next = (corner + 1) % 4;
                    boltTo(
                        cx,
                        cy,
                        cz,
                        CradleFx.crystalX(size, next),
                        CradleFx.crystalY(size, next),
                        CradleFx.crystalZ(size, next),
                        CradleFx.showNeighbourBoltSeed(seedBase, corner),
                        0.06F,
                        16767088,
                        (float) (0.6D * formationAlpha));
                }
            }
        }
        if (live && stage != Stage.COLLAPSE) {
            skyBeam(game, focusY, showRadius, big, stage, showColour, glowColour, formationAlpha, anim);
        }
        StarFx.endBatch();

        if (live && stage != Stage.COLLAPSE) {
            beginGlow(StarFx.GLOW);
            StarFx.beginBatch();
            double startY = CradleFx.showSkyBeamStartY(focusY, showRadius);
            double width = CradleFx.showSkyBeamWidth(size, stage);
            StarFx.ribbon(
                0.5D,
                startY,
                0.5D,
                0.5D,
                CradleFx.showSkyBeamGlowEndY(focusY),
                0.5D,
                (float) width * 3.2F,
                (float) width * 2.0F,
                showColour,
                (float) (0.12D * formationAlpha),
                showColour,
                0.0F,
                0.0D,
                1.0D);
            StarFx.endBatch();
        }

        if (stage == Stage.PULSAR && anim) {
            beginGlow(StarFx.LASER);
            StarFx.beginBatch();
            CradleFx.showPulsarJetAxis(game, AXIS_SCRATCH);
            int jetLength = CradleFx.showPulsarJetLength(size);
            float scroll = CradleFx.showPulsarJetScroll(game);
            for (int sign = -1; sign <= 1; sign += 2) {
                double length = sign * jetLength;
                StarFx.ribbon(
                    0.5D,
                    focusY,
                    0.5D,
                    0.5D + AXIS_SCRATCH[0] * length,
                    focusY + AXIS_SCRATCH[1] * length,
                    0.5D + AXIS_SCRATCH[2] * length,
                    0.5F,
                    0.06F,
                    CradleFx.WHITE,
                    (float) (0.5D * formationAlpha),
                    glowColour,
                    0.0F,
                    scroll,
                    scroll + 3.0D);
            }
            StarFx.endBatch();
        }
    }

    private static void skyBeam(double game, double focusY, double radiusScaled, boolean big, Stage stage,
        int showColour, int glowColour, double formationAlpha, boolean anim) {
        double startY = CradleFx.showSkyBeamStartY(focusY, radiusScaled);
        double topY = CradleFx.showSkyBeamTop(focusY);
        double width = CradleFx.showSkyBeamWidth(big ? 7 : 5, stage);
        float scroll = CradleFx.showSkyBeamScroll(game, anim);
        StarFx.ribbon(
            0.5D,
            startY,
            0.5D,
            0.5D,
            topY,
            0.5D,
            (float) width,
            (float) (width * 0.55D),
            showColour,
            (float) (0.5D * formationAlpha),
            showColour,
            0.05F,
            scroll,
            scroll + 40.0D);
        StarFx.ribbon(
            0.5D,
            startY,
            0.5D,
            0.5D,
            topY,
            0.5D,
            (float) (width * 0.35D),
            (float) (width * 0.2D),
            CradleFx.WHITE,
            (float) (0.7D * formationAlpha),
            glowColour,
            0.0F,
            scroll * 2.0F,
            scroll * 2.0F + 40.0D);
    }

    private static void octahedron(double x, double y, double z, float size, double rotationRadians, int rgb,
        float alpha) {
        double cos = Math.cos(rotationRadians);
        double sin = Math.sin(rotationRadians);
        for (int[] edge : OCTA_EDGES) {
            for (int side = 0; side < 2; side++) {
                vertexAt(x, y, z, side, size, cos, sin, rgb, alpha);
                vertexAt(x, y, z, edge[0], size, cos, sin, rgb, alpha);
                vertexAt(x, y, z, edge[1], size, cos, sin, rgb, alpha);
                vertexAt(x, y, z, edge[1], size, cos, sin, rgb, alpha);
            }
        }
    }

    private static void vertexAt(double x, double y, double z, int point, float size, double cos, double sin, int rgb,
        float alpha) {
        double vx = OCTA_UNIT[point][0] * size;
        double vy = OCTA_UNIT[point][1] * size;
        double vz = OCTA_UNIT[point][2] * size;
        StarFx.vertex(x + cos * vx + sin * vz, y + vy, z - sin * vx + cos * vz, rgb, alpha, 0.5D, 0.5D);
    }

    private static void constellation(int size, double game, boolean anim, int colour, float alpha) {
        double[][] nodes = CradleFx.showConstellationNodes(size);
        int count = nodes.length;
        for (int i = 0; i < count - 1; i++) {
            double x1 = 0.5D + nodes[i][0];
            double z1 = 0.5D + nodes[i][1];
            double x2 = 0.5D + nodes[i + 1][0];
            double z2 = 0.5D + nodes[i + 1][1];
            double dx = x2 - x1;
            double dz = z2 - z1;
            double length = Math.hypot(dx, dz);
            if (length < 0.01D) {
                continue;
            }
            double tx = -dz / length * 0.03D;
            double tz = dx / length * 0.03D;
            float lineAlpha = CradleFx.showConstellationLineAlpha(game, anim, i, alpha);
            StarFx.vertex(x1 - tx, 0.45D, z1 - tz, colour, lineAlpha, 0.5D, 0.5D);
            StarFx.vertex(x1 + tx, 0.45D, z1 + tz, colour, lineAlpha, 0.5D, 0.5D);
            StarFx.vertex(x2 + tx, 0.45D, z2 + tz, colour, lineAlpha, 0.5D, 0.5D);
            StarFx.vertex(x2 - tx, 0.45D, z2 - tz, colour, lineAlpha, 0.5D, 0.5D);
        }
        for (int i = 0; i < count; i++) {
            double starPulse = CradleFx.showConstellationStarPulse(game, anim, i);
            double half = CradleFx.showConstellationStarHalf(i, starPulse);
            double x = 0.5D + nodes[i][0];
            double z = 0.5D + nodes[i][1];
            float starAlpha = CradleFx.showConstellationStarAlpha(starPulse) * alpha;
            int starColour = CradleFx.showConstellationStarColour(i, colour);
            StarFx.vertex(x - half, 0.46D, z - half, starColour, starAlpha, 0.0D, 0.0D);
            StarFx.vertex(x - half, 0.46D, z + half, starColour, starAlpha, 0.0D, 1.0D);
            StarFx.vertex(x + half, 0.46D, z + half, starColour, starAlpha, 1.0D, 1.0D);
            StarFx.vertex(x + half, 0.46D, z - half, starColour, starAlpha, 1.0D, 0.0D);
        }
    }

    private static void boltTo(double x1, double y1, double z1, double x2, double y2, double z2, long seed, float width,
        int rgb, float alpha) {
        Random random = new Random(seed * 1103515245L + 12345L);
        int steps = 7;
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-6D) {
            return;
        }
        double sideX = dy * 0.01D - dz * 1.0D;
        double sideY = dz * 0.0D - dx * 0.01D;
        double sideZ = dx * 1.0D - dy * 0.0D;
        double sideLen = Math.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
        if (sideLen < 1.0E-8D) {
            sideX = 1.0D;
            sideY = 0.0D;
            sideZ = 0.0D;
            sideLen = 1.0D;
        }
        sideX /= sideLen;
        sideY /= sideLen;
        sideZ /= sideLen;
        double upX = dy * sideZ - dz * sideY;
        double upY = dz * sideX - dx * sideZ;
        double upZ = dx * sideY - dy * sideX;
        double upLen = Math.sqrt(upX * upX + upY * upY + upZ * upZ);
        if (upLen < 1.0E-8D) {
            upX = 1.0D;
            upY = 0.0D;
            upZ = 0.0D;
            upLen = 1.0D;
        }
        upX /= upLen;
        upY /= upLen;
        upZ /= upLen;
        double prevX = x1;
        double prevY = y1;
        double prevZ = z1;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            double px = x1 + dx * t;
            double py = y1 + dy * t;
            double pz = z1 + dz * t;
            if (i < steps) {
                double wobble = length * 0.07D * Math.sin(Math.PI * i / steps) * 2.0D;
                double r1 = (random.nextDouble() - 0.5D) * wobble;
                double r2 = (random.nextDouble() - 0.5D) * wobble;
                px += sideX * r1 + upX * r2;
                py += sideY * r1 + upY * r2;
                pz += sideZ * r1 + upZ * r2;
            }
            StarFx.ribbon(prevX, prevY, prevZ, px, py, pz, width, width, rgb, alpha, CradleFx.WHITE, alpha, 0.3D, 0.7D);
            prevX = px;
            prevY = py;
            prevZ = pz;
        }
    }

    private static void bolt(double x1, double y1, double z1, double x2, double y2, double z2, double reach, long seed,
        float width, int rgb, float alpha, double timeValue, Stage stage) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        double dz = z1 - z2;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-6D) {
            return;
        }
        double endX = x2 + dx / length * reach;
        double endY = y2 + dy / length * reach;
        double endZ = z2 + dz / length * reach;
        if (CradleFx.showBoltVisible(timeValue, seed, stage)) {
            boltTo(x1, y1, z1, endX, endY, endZ, seed, width, rgb, alpha);
        }
    }

    // ------------------------------------------------------------------ stage effects

    private static void renderStar(CradleCore core, double game, double since, double focusY, double radiusScaled,
        int colour, boolean anim, float opacity, Stage stage) {
        float alpha = CradleFx.starAlpha(opacity, stage, core.dying(), game, anim);
        float rotation = CradleFx.starRotation(game, anim);
        float pulse = CradleFx.starPulse(game, anim);
        double r = radiusScaled * pulse;

        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 3.0D), colour, 0.35F * alpha, 0.0F);
        StarFx.endBatch();

        beginGlow(StarFx.PLASMA);
        StarFx.beginBatch();
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 1.4D), colour, 0.95F * alpha, rotation);
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (r * 1.15D),
            CradleFx.starMixColour(colour),
            0.8F * alpha,
            -rotation * 1.7F);
        StarFx.endBatch();

        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 0.9D), CradleFx.WHITE, 0.9F * alpha, 0.0F);
        StarFx.endBatch();

        if (stage == Stage.SUPERNOVA) {
            boolean low = CradleFx.supernovaBarrierLow(since, core.barrierPermille());
            int ringRgb = CradleFx.supernovaRingColour(low);
            float ringPulse = CradleFx.supernovaRingPulse(game, anim);
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.beginBatch();
            StarFx.billboard(
                0.5D,
                focusY,
                0.5D,
                2.1F,
                ringRgb,
                CradleFx.supernovaRingAlpha(core.barrierPermille(), ringPulse),
                anim ? (float) AssemblyMath.wrap(game) * 0.05F : 0.0F);
            StarFx.flat(
                0.5D,
                focusY,
                0.5D,
                2.0F,
                ringRgb,
                CradleFx.supernovaFlatAlpha(core.barrierPermille(), ringPulse),
                anim ? (float) AssemblyMath.wrap(game) * 0.08F : 0.0F,
                0.35F);
            StarFx.endBatch();
        }
    }

    private static void renderPulsar(double game, double focusY, double scale, boolean anim, float opacity) {
        float wave = CradleFx.pulsarWave(game, anim);
        int colour = Stage.PULSAR.colour();
        double r = CradleFx.pulsarCoreRadius(scale);

        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) CradleFx.pulsarGlowRadius(scale, wave),
            colour,
            CradleFx.pulsarGlowAlpha(wave, opacity),
            0.0F);
        StarFx.endBatch();

        beginGlow(StarFx.PLASMA);
        StarFx.beginBatch();
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) CradleFx.pulsarPlasmaRadius(scale),
            15135999,
            0.95F * opacity,
            anim ? (float) AssemblyMath.wrap(game) * 0.2F : 0.0F);
        StarFx.endBatch();

        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        StarFx.billboard(0.5D, focusY, 0.5D, (float) r, CradleFx.WHITE, opacity, 0.0F);
        StarFx.endBatch();

        CradleFx.pulsarAxis(game, anim, AXIS_SCRATCH);
        float scroll = anim ? (float) -AssemblyMath.wrap(game) * 0.1F : 0.0F;
        beginGlow(StarFx.LASER);
        StarFx.beginBatch();
        for (int sign = -1; sign <= 1; sign += 2) {
            double endX = 0.5D + AXIS_SCRATCH[0] * 2.6D * scale * sign;
            double endY = focusY + AXIS_SCRATCH[1] * 2.6D * scale * sign;
            double endZ = 0.5D + AXIS_SCRATCH[2] * 2.6D * scale * sign;
            StarFx.ribbon(
                0.5D,
                focusY,
                0.5D,
                endX,
                endY,
                endZ,
                0.22F,
                0.05F,
                CradleFx.WHITE,
                (0.8F + 0.2F * wave) * opacity,
                colour,
                0.0F,
                scroll,
                scroll + 1.0D);
        }
        StarFx.endBatch();
        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        for (int sign = -1; sign <= 1; sign += 2) {
            double endX = 0.5D + AXIS_SCRATCH[0] * 2.6D * scale * sign;
            double endY = focusY + AXIS_SCRATCH[1] * 2.6D * scale * sign;
            double endZ = 0.5D + AXIS_SCRATCH[2] * 2.6D * scale * sign;
            StarFx.ribbon(
                0.5D,
                focusY,
                0.5D,
                endX,
                endY,
                endZ,
                0.6F,
                0.2F,
                colour,
                0.35F * opacity,
                colour,
                0.0F,
                0.0D,
                1.0D);
        }
        StarFx.endBatch();
    }

    private static void renderHole(CradleCore core, double game, double focusY, double scale, boolean anim,
        float opacity) {
        double radius = CradleFx.holeRadius(core.lifePermille(), core.merged(), scale);
        float spriteAlpha = CradleFx.holeSpriteAlpha(opacity, core.dying(), game, anim);

        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (radius * 1.9D),
            CradleFx.HOLE_DARK,
            CradleFx.holeAlpha(core.feedRate(), opacity, core.dying(), game, anim),
            0.0F);
        StarFx.endBatch();

        double rotation = CradleFx.holeRotation(game, anim);
        int frame = CradleFx.holeFrame(rotation);
        float blend = CradleFx.holeFrameBlend(rotation);
        beginDark(StarFx.BLACK_HOLE);
        drawHoleSprite(focusY, radius, frame, spriteAlpha);
        if (blend > 0.01F) {
            drawHoleSprite(focusY, radius, (frame + 1) % 32, spriteAlpha * blend);
        }
    }

    private static void drawHoleSprite(double focusY, double radius, int frame, float alpha) {
        float minV = frame / 32.0F;
        float maxV = (frame + 1) / 32.0F;
        StarFx.billboardRect(
            0.5D,
            focusY,
            0.5D,
            (float) radius,
            (float) (radius / 2.0D),
            CradleFx.WHITE,
            alpha,
            0.14F,
            minV,
            maxV);
    }

    private static void renderCollapse(double game, double since, double focusY, boolean anim) {
        double remaining = CradleFx.collapseRemaining(since);
        double played = 1.0D - remaining;
        float flash = (float) Math.max(0.0D, 1.0D - played * 1.4D);
        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (0.9D * flash + 0.1D), Stage.PULSAR.colour(), 0.6F * flash, 0.0F);
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (0.9D + 0.5D * played),
            CradleFx.HOLE_DARK,
            (float) (0.35D * played),
            0.0F);
        StarFx.endBatch();
        double radius = ForgeAssembly.collapseHoleRadius(remaining);
        if (radius < 0.02D) {
            return;
        }
        double animTime = ForgeAssembly.collapseAnimTime(remaining, anim);
        int frame = ForgeAssembly.collapseFrame(animTime);
        float blend = ForgeAssembly.collapseFrameBlend(animTime);
        float alpha = (float) ForgeAssembly.collapseHoleAlpha(remaining);
        beginDark(StarFx.BLACK_HOLE);
        drawHoleSprite(focusY, radius, frame, alpha);
        if (blend > 0.01F) {
            drawHoleSprite(focusY, radius, (frame + 1) % 32, alpha * blend);
        }
    }

    private static void renderCompanions(CradleCore core, double focusY, double since, Stage stage, double game,
        float opacity, int colour) {
        int count = CradleFx.companionCount(core.mult());
        if (count <= 0) {
            return;
        }
        boolean anim = StarRender.anim();
        boolean live = stage.live();
        double orbit = CradleFx.companionOrbitRadius(core.reach(), stage, since);
        int companionColour = CradleFx.companionColour(stage, core.igniteTarget(), since, colour);
        if (!live) {
            beginGlow(StarFx.GLOW);
            StarFx.beginBatch();
            for (int i = 0; i < count; i++) {
                double angle = CradleFx.companionAngle(game, stage, anim, i, count);
                StarFx.billboard(
                    CradleFx.companionX(0.5D, angle, orbit),
                    CradleFx.companionY(focusY, angle, i),
                    CradleFx.companionZ(0.5D, angle, orbit),
                    0.14F,
                    CradleFx.BUILD_GLOW,
                    0.45F,
                    0.0F);
            }
            StarFx.endBatch();
            return;
        }
        if (stage == Stage.BLACK_HOLE) {
            double r = CradleFx.companionBaseRadius(stage);
            beginGlow(StarFx.GLOW);
            StarFx.beginBatch();
            for (int i = 0; i < count; i++) {
                double angle = CradleFx.companionAngle(game, stage, anim, i, count);
                StarFx.billboard(
                    CradleFx.companionX(0.5D, angle, orbit),
                    CradleFx.companionY(focusY, angle, i),
                    CradleFx.companionZ(0.5D, angle, orbit),
                    (float) (r * 3.2D),
                    CradleFx.HOLE_DARK,
                    0.5F * opacity,
                    0.0F);
            }
            StarFx.endBatch();
            beginDark(StarFx.GLOW);
            StarFx.beginBatch();
            for (int i = 0; i < count; i++) {
                double angle = CradleFx.companionAngle(game, stage, anim, i, count);
                StarFx.billboard(
                    CradleFx.companionX(0.5D, angle, orbit),
                    CradleFx.companionY(focusY, angle, i),
                    CradleFx.companionZ(0.5D, angle, orbit),
                    (float) (r * 1.5D),
                    328458,
                    0.95F * opacity,
                    0.0F);
            }
            StarFx.endBatch();
            return;
        }
        double r = CradleFx.companionBaseRadius(stage);
        beginGlow(StarFx.GLOW);
        StarFx.beginBatch();
        for (int i = 0; i < count; i++) {
            double angle = CradleFx.companionAngle(game, stage, anim, i, count);
            double y = CradleFx.companionY(focusY, angle, i);
            double px = CradleFx.companionX(0.5D, angle, orbit);
            double pz = CradleFx.companionZ(0.5D, angle, orbit);
            StarFx.billboard(px, y, pz, (float) (r * 3.0D), companionColour, 0.35F * opacity, 0.0F);
            StarFx.billboard(px, y, pz, (float) (r * 0.8D), CradleFx.WHITE, 0.9F * opacity, 0.0F);
        }
        StarFx.endBatch();
        beginGlow(StarFx.PLASMA);
        StarFx.beginBatch();
        for (int i = 0; i < count; i++) {
            double angle = CradleFx.companionAngle(game, stage, anim, i, count);
            StarFx.billboard(
                CradleFx.companionX(0.5D, angle, orbit),
                CradleFx.companionY(focusY, angle, i),
                CradleFx.companionZ(0.5D, angle, orbit),
                (float) (r * 1.5D),
                companionColour,
                0.95F * opacity,
                CradleFx.companionRotation(game, i, anim));
        }
        StarFx.endBatch();
    }

    private static void renderAfterglow(CradleCore core, double game, double focusY, boolean anim) {
        double elapsed = game - core.eventTick();
        if (!CradleFx.afterglowActive(elapsed, anim)) {
            return;
        }
        int kind = core.eventKind();
        int colour = CradleFx.afterglowColour(
            kind,
            core.stage()
                .colour());
        boolean big = CradleFx.afterglowBig(kind);
        if (elapsed < 12.0D) {
            float alpha = CradleFx.afterglowFlashAlpha(elapsed);
            double radius = CradleFx.afterglowFlashRadius(elapsed, kind);
            beginGlow(StarFx.GLOW);
            StarFx.beginBatch();
            StarFx.billboard(0.5D, focusY, 0.5D, (float) radius, colour, alpha, 0.0F);
            StarFx.endBatch();
        }
        double radius = CradleFx.afterglowShockRadius(elapsed, kind);
        float alpha = CradleFx.afterglowShockAlpha(elapsed);
        if (big) {
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.beginBatch();
            StarFx.flat(0.5D, focusY - 0.5D, 0.5D, (float) radius, colour, alpha, 0.0F, 0.0F);
            StarFx.billboard(0.5D, focusY, 0.5D, (float) radius * 0.6F, CradleFx.WHITE, alpha * 0.5F, 0.0F);
            StarFx.endBatch();
        } else if (kind == 5 || kind == 6 || kind == 7) {
            beginDark(StarFx.SHOCKWAVE);
            StarFx.beginBatch();
            StarFx.flat(0.5D, focusY - 0.5D, 0.5D, (float) radius, COLLAPSE_DARK, alpha * 0.8F, 0.0F, 0.0F);
            StarFx.endBatch();
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.beginBatch();
            StarFx
                .flat(0.5D, focusY - 0.48D, 0.5D, (float) radius * 1.02F, CradleFx.HOLE_DARK, alpha * 0.5F, 0.0F, 0.0F);
            StarFx.endBatch();
        }
    }

    // ------------------------------------------------------------------ beams and rings

    private static void renderBeams(CradleCore core, double game, double since, Stage stage, double radiusScaled,
        boolean anim, boolean live) {
        int size = core.buildSize();
        int beamColour = CradleFx.beamColour(stage, core.igniteTarget(), since);
        float scroll = CradleFx.beamScroll(game, anim, stage);
        float width = CradleFx.beamWidth(stage);
        boolean laserActive = anim && live;
        if (laserActive) {
            beginGlow(StarFx.LASER);
            StarFx.beginBatch();
            for (int corner = 0; corner < 4; corner++) {
                double tx = CradleFx.tipX(size, corner);
                double ty = CradleFx.tipY(size, corner);
                double tz = CradleFx.tipZ(size, corner);
                double dx = 0.5D - tx;
                double dy = CradleFx.focusY(size) - ty;
                double dz = 0.5D - tz;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 1.0E-4D) {
                    continue;
                }
                double stop = CradleFx.beamStopDistance(len, radiusScaled);
                double ex = tx + dx / len * stop;
                double ey = ty + dy / len * stop;
                double ez = tz + dz / len * stop;
                float pulse = CradleFx.beamPulse(game, corner, true);
                StarFx.ribbon(
                    tx,
                    ty,
                    tz,
                    ex,
                    ey,
                    ez,
                    width,
                    width * 0.7F,
                    beamColour,
                    0.85F * pulse,
                    CradleFx.WHITE,
                    0.7F * pulse,
                    scroll,
                    scroll + 2.0D);
            }
            StarFx.endBatch();
        }
        beginGlow(StarFx.GLOW);
        if (anim && live) {
            StarFx.beginBatch();
            for (int corner = 0; corner < 4; corner++) {
                double tx = CradleFx.tipX(size, corner);
                double ty = CradleFx.tipY(size, corner);
                double tz = CradleFx.tipZ(size, corner);
                double dx = 0.5D - tx;
                double dy = CradleFx.focusY(size) - ty;
                double dz = 0.5D - tz;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 1.0E-4D) {
                    continue;
                }
                double stop = CradleFx.beamStopDistance(len, radiusScaled);
                double ex = tx + dx / len * stop;
                double ey = ty + dy / len * stop;
                double ez = tz + dz / len * stop;
                float pulse = CradleFx.beamPulse(game, corner, true);
                StarFx.ribbon(
                    tx,
                    ty,
                    tz,
                    ex,
                    ey,
                    ez,
                    width * 5.0F,
                    width * 4.0F,
                    beamColour,
                    0.18F * pulse,
                    beamColour,
                    0.25F * pulse,
                    0.0D,
                    1.0D);
                StarFx.billboard(tx, ty, tz, CradleFx.beamBillboardRadius(stage), beamColour, 0.8F * pulse, 0.0F);
            }
            StarFx.endBatch();
        } else if (!live) {
            StarFx.beginBatch();
            for (int corner = 0; corner < 4; corner++) {
                float pulse = CradleFx.beamPulse(game, corner, anim);
                StarFx.billboard(
                    CradleFx.tipX(size, corner),
                    CradleFx.tipY(size, corner),
                    CradleFx.tipZ(size, corner),
                    0.16F,
                    CradleFx.BUILD_GLOW,
                    0.4F * pulse,
                    0.0F);
            }
            StarFx.endBatch();
        } else {
            StarFx.beginBatch();
            for (int corner = 0; corner < 4; corner++) {
                StarFx.billboard(
                    CradleFx.tipX(size, corner),
                    CradleFx.tipY(size, corner),
                    CradleFx.tipZ(size, corner),
                    CradleFx.beamBillboardRadius(stage),
                    beamColour,
                    0.8F,
                    0.0F);
            }
            StarFx.endBatch();
        }
    }

    private static void renderRings(CradleCore core, double game, Stage stage, double focusY, double radiusScaled,
        double scale, boolean anim) {
        double ringRadius = CradleFx.ringRadius(stage, radiusScaled, scale);
        double ringScale = ringRadius / 0.75D;
        beginModels();
        for (int i = 0; i < 3; i++) {
            double factor = ringScale * CradleFx.ringScaleFactor(i);
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, focusY, 0.5D);
            GL11.glScaled(factor, factor, factor);
            if (i == 2) {
                GL11.glRotated(45.0D, 0.0D, 0.0D, 1.0D);
            }
            GL11.glRotated(CradleFx.ringYawDegrees(i, game, stage, anim), 0.0D, 1.0D, 0.0D);
            if (i != 2) {
                GL11.glRotated(CradleFx.ringTiltDegrees(i, game, anim), 1.0D, 0.0D, 0.0D);
            }
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            drawModel("stellar_cradle/ring", 0xFFFFFF, 0xF000F0);
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ GL helpers and model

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
    }

    private static void beginGlow(ResourceLocation texture) {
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

    private static void beginDark(ResourceLocation texture) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDepthMask(false);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        StarFx.beginDark();
        StarFx.bind(texture);
    }

    private static void drawModel(String name, int tint, int light) {
        CradleModel.drawLit(name, tint, light);
    }
}
