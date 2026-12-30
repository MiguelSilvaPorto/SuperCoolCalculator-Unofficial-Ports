/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle tile entity renderer, adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), files client/star/{StellarCradleRenderer,CradleShow}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.client.star.StructureGhosts;
import io.github.miguelsilvaporto.sccport.cradle.Cradle;
import io.github.miguelsilvaporto.sccport.cradle.CradleCore;
import io.github.miguelsilvaporto.sccport.cradle.CradleModel;
import io.github.miguelsilvaporto.sccport.cradle.Stage;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;

/**
 * Draws the small cradle base/coils/rings, the great core's show (rings, orbiting stars),
 * the star/ignition/supernova/pulsar/collapse/black hole effects, beams, afterglow and ghost
 * previews. Block models of the parts stay in {@link CradleBlockRenderer}.
 */
@SideOnly(Side.CLIENT)
public final class StellarCradleRenderer extends TileEntitySpecialRenderer {

    private static final float FOOT_TOP = 0.6875F;
    private static final int BUILD_GLOW = 9429247;
    private static final int BARRIER_LOW = 16738906;
    private static final int BARRIER_OK = 9429247;
    private static final int HOLE_DARK = 16756312;
    private static final int PULSAR_GOLD = 12576511;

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
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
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
            double focusY = 2.55D + (size - 3) * 0.35D;
            double scale = size >= 7 ? 2.3D : (size >= 5 ? 1.7D : 1.0D);
            boolean anim = StarRender.anim();
            int light = world.getLightBrightnessForSkyBlocks(tile.xCoord, tile.yCoord + 2, tile.zCoord, 0);
            boolean formed = core.isFormed();

            if (formed) {
                if (size <= 3) {
                    renderSmallFormed(core, world, tile, game, since, stage, anim, light);
                } else {
                    renderGreatShow(core, game, since, stage, focusY, scale, anim);
                }
            } else {
                net.minecraft.block.Block coreBlock = size >= 7 ? Cradle.HUGE_STELLAR_CRADLE
                    : (size >= 5 ? Cradle.BIG_STELLAR_CRADLE : Cradle.STELLAR_CRADLE);
                StructureGhosts
                    .render(world, tile.xCoord, tile.yCoord, tile.zCoord, StructureKind.CRADLE, size, game, coreBlock);
            }

            float opacity = formed ? 1.0F : 0.45F;
            renderStage(core, game, since, stage, focusY, scale, anim, opacity);
            if (formed && size > 3) {
                renderCompanions(core, focusY, stage, scale, game, opacity);
            }
            renderAfterglow(core, game, stage, focusY, anim, opacity);
            if (formed) {
                renderBeams(core, game, stage, focusY, scale, anim);
                renderRings(core, game, stage, focusY, scale, anim);
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    // ------------------------------------------------------------------ formed base

    /** The coils stand a quarter block outside the middle of their corner, on the feet of the base. */
    private static double coilFoot(int corner) {
        return corner < 0 ? -0.75D : 1.75D;
    }

    private static void renderSmallFormed(CradleCore core, World world, TileEntityStellarCradle tile, double game,
        double since, Stage stage, boolean anim, int light) {
        boolean live = stage.live();
        int rgb;
        if (live && stage != Stage.BLACK_HOLE && stage != Stage.COLLAPSE) {
            Stage shown = stage == Stage.IGNITING ? core.igniteTarget() : stage;
            rgb = shown.colour();
        } else if (live) {
            rgb = HOLE_DARK;
        } else {
            rgb = 6539504;
        }
        float pulse = anim ? (float) Math.sin(game * 0.2D) : 0.0F;
        float emptyPulse = anim ? (float) Math.sin(game * 0.05D) : 0.0F;
        int tint = live ? scale(rgb, 0.85F + 0.15F * pulse) : scale(6539504, 0.6F + 0.15F * emptyPulse);
        double ease = anim ? ease(clamp(since / 24.0D)) : 1.0D;

        beginModels();
        drawModel("star_forge/base", tint, light, false);
        int[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
        for (int i = 0; i < corners.length; i++) {
            double dx = coilFoot(corners[i][0]);
            double dz = coilFoot(corners[i][1]);
            GL11.glPushMatrix();
            GL11.glTranslated(dx, FOOT_TOP, dz);
            GL11.glScaled(1.0D, Math.max(0.02D, ease), 1.0D);
            if (anim) {
                GL11.glRotated((game * (live ? 2.5D : 0.4D) + i * 90.0D) % 360.0D, 0.0D, 1.0D, 0.0D);
            }
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            drawModel("stellar_cradle/coil", tint, light, false);
            GL11.glPopMatrix();
        }

        if (anim && since >= 0.0D && since < 18.0D) {
            beginGlow(StarFx.SHOCKWAVE);
            for (int k = 0; k < 2; k++) {
                double t = (since - k * 5.0D) / 13.0D;
                if (t >= 0.0D && t <= 1.0D) {
                    StarFx.flat(
                        0.5D,
                        0.25D,
                        0.5D,
                        (float) (0.4D + 2.4D * ease(t)),
                        BUILD_GLOW,
                        (float) (0.9D * (1.0D - t)),
                        0.0F,
                        0.0F);
                }
            }
        }
    }

    private static void renderGreatShow(CradleCore core, double game, double since, Stage stage, double focusY,
        double scale, boolean anim) {
        int reach = core.reach();
        boolean live = stage.live();
        int color = live
            ? (stage == Stage.BLACK_HOLE
                || stage == Stage.COLLAPSE
                    ? HOLE_DARK
                    : (stage == Stage.PULSAR ? PULSAR_GOLD
                        : (stage == Stage.IGNITING ? core.igniteTarget()
                            .colour() : stage.colour())))
            : 6539504;
        double ease = anim ? ease(clamp(since / 24.0D)) : 1.0D;
        if (anim && since >= 0.0D && since < 30.0D) {
            beginGlow(StarFx.SHOCKWAVE);
            for (int k = 0; k < 2; k++) {
                double t = (since - k * 7.0D) / 18.0D;
                if (t >= 0.0D && t <= 1.0D) {
                    StarFx.flat(
                        0.5D,
                        0.45D,
                        0.5D,
                        (float) (0.4D + (reach + 0.9D) * ease(t)),
                        BUILD_GLOW,
                        (float) (0.9D * (1.0D - t)),
                        0.0F,
                        0.0F);
                }
            }
        }
        double speed;
        switch (stage) {
            case EMPTY:
                speed = 0.25D;
                break;
            case COLLAPSE:
            case BLACK_HOLE:
                speed = 1.5D;
                break;
            case PULSAR:
            case SUPERNOVA:
            case IGNITING:
                speed = 2.4D;
                break;
            default:
                speed = 0.7D;
                break;
        }
        beginGlow(StarFx.SHOCKWAVE);
        int rings = reach;
        for (int i = 0; i < rings; i++) {
            float radius = (float) (1.0D + (reach - 0.2D) * (i + 1) / rings * 0.92D);
            float alpha = (live ? 0.5F : 0.3F) * (float) ease;
            int ringColor = i % 2 == 0 ? 16762414 : color;
            StarFx.flat(
                0.5D,
                0.415D + 0.012D * i,
                0.5D,
                radius,
                ringColor,
                alpha,
                anim ? (float) (game * speed * (i % 2 == 0 ? 1.0D : -1.3D) + i * 40.0D) : i * 40.0F,
                0.0F);
        }
        beginGlow(StarFx.GLOW);
        // Orbiting sparks of CradleShow: a ring of small glows on the deck.
        int count = Math.max(6, reach * 4);
        for (int i = 0; i < count; i++) {
            double angle = (anim ? game * 0.014D : 0.0D) + i * Math.PI * 2.0D / count;
            double radius = reach + (i % 2 == 0 ? 0.35D : 0.75D);
            double y = 0.45D + 0.02D * ((i * 7) % 3);
            double px = 0.5D + Math.cos(angle) * radius;
            double pz = 0.5D + Math.sin(angle) * radius;
            float alpha = (anim ? 0.55F + 0.35F * (float) Math.sin(game * 0.06D - i * 0.7D) : 0.6F)
                * (live ? 0.8F : 0.35F);
            StarFx.billboard(px, y, pz, 0.14F, i % 4 == 0 ? 0xFFFFFF : color, alpha, 0.0F);
        }
        beginGlow(StarFx.PLASMA);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (0.5D * scale), color, live ? 0.55F * (float) ease : 0.25F, 0.0F);
    }

    // ------------------------------------------------------------------ stage effects

    private static void renderStage(CradleCore core, double game, double since, Stage stage, double focusY,
        double scale, boolean anim, float opacity) {
        if (stage == Stage.EMPTY) {
            return;
        }
        if (stage == Stage.COLLAPSE) {
            renderCollapse(core, game, since, focusY, scale, anim, opacity);
            return;
        }
        if (stage == Stage.BLACK_HOLE) {
            renderHole(core, game, focusY, scale, anim, opacity);
            return;
        }
        if (stage == Stage.PULSAR) {
            renderPulsar(game, focusY, scale, anim, opacity);
            return;
        }
        double radius;
        int color;
        boolean supernova = stage == Stage.SUPERNOVA;
        if (stage == Stage.IGNITING) {
            double progress = Math.min(since / 60.0D, core.ignitePermille() / 1000.0D + 0.05D);
            radius = 0.04D + classRadius(core.igniteTarget()) * 0.8D * ease(clamp(progress));
            color = core.igniteTarget()
                .colour();
        } else if (supernova) {
            double t = Math.min(1.0D, since / 200.0D);
            radius = classRadius(Stage.SUPERNOVA) * (1.0D + 0.35D * t);
            double left = 200.0D - since;
            if (left < 14.0D) {
                double f = 1.0D - Math.max(0.0D, left) / 14.0D;
                radius *= 1.0D + 1.2D * f * f;
            }
            color = AssemblyMath.mix(Stage.BLUE_GIANT.colour(), 0xFFFFFF, (float) (t * t));
        } else {
            radius = classRadius(stage);
            color = stage.colour();
        }
        renderStar(core, game, since, focusY, radius * scale, color, scale, anim, opacity, stage);
    }

    private static double classRadius(Stage stage) {
        switch (stage) {
            case COLLAPSE:
            case BLACK_HOLE:
                return 0.7D;
            case PULSAR:
                return 0.22D;
            case RED_DWARF:
                return 0.36D;
            case YELLOW_STAR:
                return 0.55D;
            case BLUE_GIANT:
            case SUPERNOVA:
                return 0.85D;
            default:
                return 0.3D;
        }
    }

    private static void renderStar(CradleCore core, double game, double since, double focusY, double radius, int color,
        double scale, boolean anim, float opacity, Stage stage) {
        float alpha = opacity;
        float rotation = anim ? (float) (AssemblyMath.wrap(game) * 0.03D) : 0.0F;
        float pulse = anim ? 1.0F + 0.04F * (float) Math.sin(game * 0.07D) : 1.0F;
        if (core.dying() && stage != Stage.SUPERNOVA && anim) {
            alpha *= 0.75F + 0.25F * (float) Math.abs(Math.sin(game * 0.9D) * Math.sin(game * 0.37D));
        }
        double r = radius * pulse;
        int mix = AssemblyMath.mix(color, 0xFFFFFF, 0.4F);
        beginGlow(StarFx.GLOW);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 3.0D), color, 0.35F * alpha, 0.0F);
        beginGlow(StarFx.PLASMA);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 1.4D), color, 0.95F * alpha, rotation);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 1.15D), mix, 0.8F * alpha, -rotation * 1.7F);
        beginGlow(StarFx.GLOW);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 0.9D), 0xFFFFFF, 0.9F * alpha, 0.0F);
        if (stage == Stage.SUPERNOVA) {
            float barrier = core.barrierPermille() / 1000.0F;
            boolean low = barrier < Math.min(1.0F, (float) since / 160.0F);
            int ringColor = low ? BARRIER_LOW : BARRIER_OK;
            float pulse2 = anim ? 0.8F + 0.2F * (float) Math.sin(game * 1.3D) : 1.0F;
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.billboard(
                0.5D,
                focusY,
                0.5D,
                2.1F,
                ringColor,
                (0.15F + 0.5F * barrier) * pulse2,
                anim ? (float) (AssemblyMath.wrap(game) * 0.05D) : 0.0F);
            StarFx.flat(
                0.5D,
                focusY,
                0.5D,
                2.0F,
                ringColor,
                0.3F * barrier * pulse2,
                anim ? (float) (AssemblyMath.wrap(game) * 0.08D) : 0.0F,
                0.35F);
        }
    }

    private static void renderPulsar(double game, double focusY, double scale, boolean anim, float opacity) {
        double phase = game % 40.0D / 40.0D;
        float wave = !anim ? 0.5F : (phase < 0.5D ? (float) Math.pow(1.0D - phase * 2.0D, 1.5D) : 0.0F);
        int color = Stage.PULSAR.colour();
        double r = classRadius(Stage.PULSAR) * scale;
        beginGlow(StarFx.GLOW);
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (r * 3.0D + wave * 1.6D * scale),
            color,
            (0.3F + 0.5F * wave) * opacity,
            0.0F);
        beginGlow(StarFx.PLASMA);
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (r * 1.3D),
            Stage.SUPERNOVA.colour(),
            0.95F * opacity,
            anim ? (float) (AssemblyMath.wrap(game) * 0.2D) : 0.0F);
        beginGlow(StarFx.GLOW);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) r, 0xFFFFFF, opacity, 0.0F);
        double angle = anim ? game * 0.25D : 0.8D;
        double tilt = Math.toRadians(35.0D);
        double ax = Math.cos(angle) * Math.sin(tilt) + 0.15D;
        double ay = Math.cos(tilt);
        double az = Math.sin(angle) * Math.sin(tilt);
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        if (len > 1.0E-6D) {
            ax /= len;
            ay /= len;
            az /= len;
        }
        float scroll = anim ? (float) (-AssemblyMath.wrap(game) * 0.1D) : 0.0F;
        beginGlow(StarFx.LASER);
        for (int sign = -1; sign <= 1; sign += 2) {
            double ex = 0.5D + ax * 2.6D * scale * sign;
            double ey = focusY + ay * 2.6D * scale * sign;
            double ez = 0.5D + az * 2.6D * scale * sign;
            StarFx.ribbon(
                0.5D,
                focusY,
                0.5D,
                ex,
                ey,
                ez,
                0.22F,
                0.05F,
                0xFFFFFF,
                (0.8F + 0.2F * wave) * opacity,
                color,
                0.0F,
                scroll,
                scroll + 1.0F);
        }
        beginGlow(StarFx.GLOW);
        for (int sign = -1; sign <= 1; sign += 2) {
            double ex = 0.5D + ax * 2.6D * scale * sign;
            double ey = focusY + ay * 2.6D * scale * sign;
            double ez = 0.5D + az * 2.6D * scale * sign;
            StarFx.ribbon(0.5D, focusY, 0.5D, ex, ey, ez, 0.6F, 0.2F, color, 0.35F * opacity, color, 0.0F, 0.0F, 1.0F);
        }
    }

    private static void renderHole(CradleCore core, double game, double focusY, double scale, boolean anim,
        float opacity) {
        double life = core.lifePermille() / 1000.0D;
        double r = (1.55D + 0.45D * life) * (core.merged() ? 1.2D : 1.0D) * (1.0D + (scale - 1.0D) * 0.75D);
        float alpha = opacity;
        if (core.dying() && anim) {
            alpha *= 0.7F + 0.3F * (float) Math.abs(Math.sin(game * 0.6D));
        }
        beginGlow(StarFx.GLOW);
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (r * 1.9D),
            HOLE_DARK,
            (core.feedRate() > 0 ? 0.45F : 0.2F) * alpha,
            0.0F);
        double rotation = anim ? game * 0.35D : 0.0D;
        beginDark(StarFx.BLACK_HOLE);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) r, 0xFFFFFF, alpha, (float) rotation);
        beginGlow(StarFx.SHOCKWAVE);
        StarFx.flat(
            0.5D,
            focusY - 0.1D,
            0.5D,
            (float) (r * 1.3D),
            HOLE_DARK,
            0.28F * alpha,
            (float) rotation * 0.6F,
            0.15F);
        beginGlow(StarFx.GLOW);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 0.42D), 0x050202, 0.95F * alpha, 0.0F);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 0.28D), 0x000000, 0.98F * alpha, 0.0F);
    }

    private static void renderCollapse(CradleCore core, double game, double since, double focusY, double scale,
        boolean anim, float opacity) {
        double t = clamp(since / 72.0D);
        double r = classRadius(Stage.BLACK_HOLE) * scale * (1.0D - 0.35D * t);
        int color = Stage.PULSAR.colour();
        beginGlow(StarFx.GLOW);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 3.5D), HOLE_DARK, 0.45F * opacity, 0.0F);
        StarFx.billboard(
            0.5D,
            focusY,
            0.5D,
            (float) (r * 2.4D),
            color,
            0.75F * (float) (1.0D - 0.4D * t) * opacity,
            0.0F);
        beginDark(StarFx.BLACK_HOLE);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 1.8D), 0xFFFFFF, opacity, (float) (game * 0.8D));
        beginGlow(StarFx.SHOCKWAVE);
        StarFx.flat(
            0.5D,
            focusY - 0.2D,
            0.5D,
            (float) (2.5D * scale * (1.0D - 0.65D * t)),
            HOLE_DARK,
            0.35F * (float) (1.0D - t) * opacity,
            (float) (game * 0.4D),
            0.2F);
        beginGlow(StarFx.GLOW);
        StarFx.billboard(0.5D, focusY, 0.5D, (float) (r * 0.8D), 0xFFFFFF, 0.6F * opacity, 0.0F);
    }

    private static void renderCompanions(CradleCore core, double focusY, Stage stage, double scale, double game,
        float opacity) {
        int count = core.mult() - 1;
        if (count <= 0) {
            return;
        }
        boolean anim = StarRender.anim();
        boolean live = stage.live();
        double radius = core.reach() + 0.9D;
        if (stage == Stage.COLLAPSE) {
            double since = game - core.stageStart();
            radius *= 0.35D + 0.65D * Math.max(0.0D, 1.0D - since / 72.0D);
        }
        double angleSpeed = anim ? (stage == Stage.PULSAR ? 0.05D : 0.022D) : 0.5D;
        int color = stage == Stage.PULSAR ? PULSAR_GOLD
            : (stage == Stage.COLLAPSE ? HOLE_DARK
                : (stage == Stage.IGNITING ? core.igniteTarget()
                    .colour() : stage.colour()));
        for (int i = 0; i < count; i++) {
            double angle = anim ? game * angleSpeed : 0.5D + i * (Math.PI * 2.0D / count);
            angle += i * (Math.PI * 2.0D / count);
            double y = focusY + Math.sin(angle + i) * 0.35D;
            double px = 0.5D + Math.cos(angle) * radius;
            double pz = 0.5D + Math.sin(angle) * radius;
            if (!live) {
                beginGlow(StarFx.GLOW);
                StarFx.billboard(px, y, pz, 0.14F, BUILD_GLOW, 0.3F * opacity, 0.0F);
            } else if (stage == Stage.BLACK_HOLE) {
                beginGlow(StarFx.GLOW);
                StarFx.billboard(px, y, pz, 0.32F * 3.2F, HOLE_DARK, 0.5F * opacity, 0.0F);
                beginDark(StarFx.GLOW);
                StarFx.billboard(px, y, pz, 0.32F * 1.5F, 328458, 0.95F * opacity, 0.0F);
            } else {
                float r = (float) Math.max(0.2D, classRadius(stage) * 0.5D * scale);
                beginGlow(StarFx.GLOW);
                StarFx.billboard(px, y, pz, r * 3.0F, color, 0.35F * opacity, 0.0F);
                beginGlow(StarFx.PLASMA);
                StarFx.billboard(
                    px,
                    y,
                    pz,
                    r * 1.5F,
                    color,
                    0.95F * opacity,
                    anim ? (float) (AssemblyMath.wrap(game) * 0.04D + i) : 0.0F);
                beginGlow(StarFx.GLOW);
                StarFx.billboard(px, y, pz, r * 0.8F, 0xFFFFFF, 0.9F * opacity, 0.0F);
            }
        }
    }

    private static void renderAfterglow(CradleCore core, double game, Stage stage, double focusY, boolean anim,
        float opacity) {
        double elapsed = game - core.eventTick();
        if (elapsed < 0.0D || elapsed > 40.0D || !anim) {
            return;
        }
        int kind = core.eventKind();
        int color;
        switch (kind) {
            case 1:
                color = AssemblyMath.mix(stage.colour(), 0xFFFFFF, 0.5F);
                break;
            case 4:
                color = 16742986;
                break;
            case 5:
            case 6:
            case 7:
                color = HOLE_DARK;
                break;
            default:
                color = Stage.SUPERNOVA.colour();
                break;
        }
        boolean big = kind == 3 || kind == 4;
        if (elapsed < 12.0D) {
            float a = (float) (1.0D - elapsed / 12.0D);
            beginGlow(StarFx.GLOW);
            StarFx.billboard(0.5D, focusY, 0.5D, (big ? 5.0F : 1.8F) * (0.6F + 0.4F * a), color, a * opacity, 0.0F);
        }
        double frac = elapsed / 40.0D;
        float radius = (float) (0.5D + (big ? 9.0D : 5.0D) * Math.sqrt(frac));
        float alpha = (float) Math.pow(1.0D - frac, 1.5D) * opacity;
        if (big) {
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.flat(0.5D, focusY - 0.5D, 0.5D, radius, color, alpha, 0.0F, 0.0F);
            StarFx.billboard(0.5D, focusY, 0.5D, radius * 0.6F, 0xFFFFFF, alpha * 0.5F, 0.0F);
        } else if (kind == 5 || kind == 6 || kind == 7) {
            beginDark(StarFx.SHOCKWAVE);
            StarFx.flat(0.5D, focusY - 0.5D, 0.5D, radius, 656658, alpha * 0.8F, 0.0F, 0.0F);
            beginGlow(StarFx.SHOCKWAVE);
            StarFx.flat(0.5D, focusY - 0.48D, 0.5D, radius * 1.02F, HOLE_DARK, alpha * 0.5F, 0.0F, 0.0F);
        }
    }

    // ------------------------------------------------------------------ beams and rings

    private static void renderBeams(CradleCore core, double game, Stage stage, double focusY, double scale,
        boolean anim) {
        int size = core.buildSize();
        boolean live = stage.live();
        boolean animOn = anim && live;
        double[][] tips = new double[4][3];
        if (size <= 3) {
            int[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
            for (int i = 0; i < 4; i++) {
                tips[i][0] = coilFoot(corners[i][0]);
                tips[i][1] = FOOT_TOP + 1.84375D;
                tips[i][2] = coilFoot(corners[i][1]);
            }
        } else {
            int reach = core.reach();
            int height = core.buildSize() >= 5 ? 2 : 1;
            int[][] corners = { { -reach, -reach }, { reach, -reach }, { reach, reach }, { -reach, reach } };
            for (int i = 0; i < 4; i++) {
                tips[i][0] = corners[i][0] + 0.5D;
                tips[i][1] = height + 1.02D;
                tips[i][2] = corners[i][1] + 0.5D;
            }
        }
        boolean active = stage == Stage.IGNITING || stage == Stage.SUPERNOVA || stage == Stage.COLLAPSE;
        float scroll = anim ? (float) (-AssemblyMath.wrap(game) * (active ? 0.3D : 0.08D)) : 0.0F;
        int color = stage == Stage.BLACK_HOLE ? 11563263
            : AssemblyMath.mix(
                stage == Stage.IGNITING ? core.igniteTarget()
                    .colour() : stage.colour(),
                0xFFFFFF,
                0.35F);
        double starRadius = classRadius(stage) * scale;
        for (int i = 0; i < 4; i++) {
            double tx = tips[i][0];
            double ty = tips[i][1];
            double tz = tips[i][2];
            float pulse = anim ? 0.8F + 0.2F * (float) Math.sin(game * 1.7D + i * 2.1D) : 1.0F;
            if (!live) {
                beginGlow(StarFx.GLOW);
                StarFx.billboard(tx, ty, tz, 0.16F, BUILD_GLOW, 0.4F * pulse, 0.0F);
                continue;
            }
            double dx = 0.5D - tx;
            double dy = focusY - ty;
            double dz = 0.5D - tz;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1.0E-4D) {
                continue;
            }
            double stop = Math.max(0.1D, len - starRadius * 0.8D);
            double ex = tx + dx / len * stop;
            double ey = ty + dy / len * stop;
            double ez = tz + dz / len * stop;
            float width = active ? 0.12F : 0.05F;
            if (anim) {
                beginGlow(StarFx.LASER);
                StarFx.ribbon(
                    tx,
                    ty,
                    tz,
                    ex,
                    ey,
                    ez,
                    width,
                    width * 0.7F,
                    color,
                    0.85F * pulse,
                    0xFFFFFF,
                    0.7F * pulse,
                    scroll,
                    scroll + 2.0F);
                beginGlow(StarFx.GLOW);
                StarFx.ribbon(
                    tx,
                    ty,
                    tz,
                    ex,
                    ey,
                    ez,
                    width * 5.0F,
                    width * 4.0F,
                    color,
                    0.18F * pulse,
                    color,
                    0.25F * pulse,
                    0.0F,
                    1.0F);
            }
            beginGlow(StarFx.GLOW);
            StarFx.billboard(tx, ty, tz, active ? 0.34F : 0.2F, color, 0.8F * pulse, 0.0F);
        }
    }

    private static void renderRings(CradleCore core, double game, Stage stage, double focusY, double scale,
        boolean anim) {
        double since = game - core.formedAt();
        double ease = anim ? ease(clamp(since / 24.0D)) : 1.0D;
        if (ease < 0.99D) {
            return;
        }
        boolean live = stage.live();
        double radius = live ? Math.max(0.55D * scale, Math.min(1.1D * scale, classRadius(stage) * scale + 0.3D))
            : 0.4D;
        if (stage == Stage.PULSAR) {
            radius = 0.7D * scale;
        }
        if (stage == Stage.BLACK_HOLE || stage == Stage.COLLAPSE) {
            radius = 1.8D * (1.0D + (scale - 1.0D) * 0.3D);
        }
        double speed;
        switch (stage) {
            case EMPTY:
                speed = 0.3D;
                break;
            case COLLAPSE:
            case BLACK_HOLE:
                speed = 2.5D;
                break;
            case PULSAR:
            case SUPERNOVA:
            case IGNITING:
                speed = 4.0D;
                break;
            default:
                speed = 1.2D;
                break;
        }
        float turn = anim ? (float) (game * speed % 360.0D) : 20.0F;
        float ringScale = (float) (radius / 0.75D);
        float[][] rings = { { 1.0F, 18.0F, 1.0F }, { 0.92F, 72.0F, -1.35F }, { 0.84F, 45.0F, 0.8F } };
        beginModels();
        for (int i = 0; i < rings.length; i++) {
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, focusY, 0.5D);
            GL11.glScaled(ringScale * rings[i][0], ringScale * rings[i][0], ringScale * rings[i][0]);
            if (i == 2) {
                GL11.glRotated(rings[i][1], 0.0D, 0.0D, 1.0D);
            }
            GL11.glRotated(turn * rings[i][2] + i * 60.0F, 0.0D, 1.0D, 0.0D);
            if (i != 2) {
                GL11.glRotated(
                    rings[i][1] + (anim ? 5.0F * (float) Math.sin(game * 0.03D + i) : 0.0F),
                    1.0D,
                    0.0D,
                    0.0D);
            }
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            drawModel("stellar_cradle/ring", 0xFFFFFF, 0xF000F0, true);
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ helpers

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

    private static void drawModel(String name, int tint, int light, boolean tintAll) {
        CradleModel.bindAtlas();
        CradleModel.draw(name, tint, light, 1.0F, tintAll);
    }

    private static int scale(int rgb, float factor) {
        int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * factor));
        int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * factor));
        int b = Math.min(255, Math.round((rgb & 0xFF) * factor));
        return r << 16 | g << 8 | b;
    }

    private static double clamp(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }

    private static double ease(double value) {
        double x = clamp(value);
        return x * x * (3.0D - 2.0D * x);
    }
}
