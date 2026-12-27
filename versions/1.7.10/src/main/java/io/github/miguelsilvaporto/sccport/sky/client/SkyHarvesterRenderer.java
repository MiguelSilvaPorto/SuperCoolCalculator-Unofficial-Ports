/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small Sky Harvester renderer and the Sky Object beam layer adapted from Super Cool
 * Calculator 1.7.3 by XxRonaldxX (MIT), client/star/SkyHarvesterRenderer.java and
 * client/star/HarvesterClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.assembly.HarvesterAssembly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarModel;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.client.star.StructureGhosts;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.SkyHarvesterCore;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Tile entity renderer of the Sky Harvester. Small harvesters draw their lens, gimbal, tower,
 * arms, shockwaves and sparkles here; Big and Huge harvesters delegate to
 * {@link GreatHarvesterRenderer}. All three share the original sky-object beam layer.
 */
@SideOnly(Side.CLIENT)
public final class SkyHarvesterRenderer extends TileEntitySpecialRenderer {

    private static final double LENGTH = 256.0D;
    private static final int SINGULAR_DARK = 0x140A1E;
    private static final int BUILD_GLOW = 9429247;
    private static final Map<Long, Long> LAST_HUM = new HashMap<Long, Long>();
    private static final double[] AIM = new double[3];
    private static final double[] FAN = new double[3];

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntitySkyHarvester)) {
            return;
        }
        TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) tile;
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        SkyHarvesterCore core = harvester.core();
        LensItem lens = core.lens();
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
            // Effects and beams shine by themselves: no block light, no fog over the added light.
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);

            double gameTime = world.getTotalWorldTime() + partialTicks;
            double fxTime = (world.getTotalWorldTime() % 24000L) + partialTicks;
            int size = core.size();
            int beams = core.beams();
            boolean anim = StarRender.anim();
            if (beams != 0) {
                HarvesterGlow.note(beams, world.getTotalWorldTime());
                if (harvester.beginClientFxTick(world.getTotalWorldTime())) {
                    spawnDust(harvester, lens, partialTicks, beams);
                }
            }

            if (size > 1) {
                if (core.formed()) {
                    GreatHarvesterRenderer.aim(harvester, partialTicks, AIM);
                } else {
                    AIM[0] = 0.0D;
                    AIM[1] = 1.0D;
                    AIM[2] = 0.0D;
                }
                GreatHarvesterRenderer.render(harvester, lens, partialTicks, AIM);
                if (lens != null && beams != 0 && !core.beamsHidden() && core.formed() && anim) {
                    HarvesterAssembly.fanPoint(size, core.lensHeight(), AIM[0], AIM[1], AIM[2], FAN);
                    renderSkyBeams(
                        harvester,
                        lens,
                        partialTicks,
                        FAN[0],
                        FAN[1],
                        FAN[2],
                        HarvesterAssembly.beamFactor(size));
                    playHum(world, tile, beams);
                } else if (lens != null && beams != 0 && core.formed()) {
                    playHum(world, tile, beams);
                }
            } else {
                if (lens != null) {
                    renderSmallLens(harvester, lens, fxTime);
                }
                if (lens != null && beams != 0 && !core.beamsHidden() && core.formed() && anim) {
                    renderSkyBeams(harvester, lens, partialTicks, 0.5D, core.lensHeight(), 0.5D, 1.0F);
                    playHum(world, tile, beams);
                } else if (lens != null && beams != 0 && core.formed()) {
                    playHum(world, tile, beams);
                }
                if (core.formed()) {
                    renderSmallTower(harvester, lens, gameTime);
                }
            }
            if (!core.formed()) {
                StructureGhosts.render(
                    world,
                    tile.xCoord,
                    tile.yCoord,
                    tile.zCoord,
                    StructureKind.SKY_HARVESTER,
                    size,
                    gameTime,
                    size >= 5 ? Sky.HUGE_SKY_HARVESTER : (size >= 3 ? Sky.BIG_SKY_HARVESTER : Sky.SKY_HARVESTER));
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    // ------------------------------------------------------------------ small harvester parts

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

    private static void model(String name, int tint, int light) {
        StarModel.bindAtlas();
        StarModel.draw(name, tint, light, 1.0F, false);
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

    private static void renderSmallLens(TileEntitySkyHarvester tile, LensItem lens, double fxTime) {
        SkyHarvesterCore core = tile.core();
        double lensY = HarvesterAssembly.smallLensY(fxTime);
        int lensTint = lens.tier() == SccTier.SINGULARITY ? 0x2A1A3A
            : lens.tier()
                .color() & 0xFFFFFF;
        beginModels();
        GL11.glPushMatrix();
        GL11.glTranslated(0.5D, lensY, 0.5D);
        GL11.glRotated(HarvesterAssembly.smallLensRotationY(fxTime, true), 0.0D, 1.0D, 0.0D);
        GL11.glRotated(HarvesterAssembly.smallLensRotationX(fxTime, true), 1.0D, 0.0D, 0.0D);
        GL11.glScaled(0.5D, 0.5D, 0.5D);
        GL11.glTranslated(-0.5D, -0.5D, -0.5D);
        model("harvester/lens", lensTint, 0xF000F0);
        GL11.glPopMatrix();

        boolean working = core.beams() != 0;
        int base = lens.tier() == SccTier.SINGULARITY ? 0xFFAE58
            : lens.tier()
                .color() & 0xFFFFFF;
        int rimTint = working ? base : AssemblyMath.mix(base, 0x202830, 0.45F);
        beginModels();
        for (int i = 0; i < 3; i++) {
            double scale = HarvesterAssembly.smallGimbalScale(i);
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, HarvesterAssembly.SMALL_LENS_Y, 0.5D);
            GL11.glScaled(scale, scale, scale);
            GL11.glRotated(HarvesterAssembly.smallGimbalAngle(fxTime, i, working, true), 0.0D, 1.0D, 0.0D);
            GL11.glRotated(HarvesterAssembly.smallGimbalTilt(i), 1.0D, 0.0D, 0.0D);
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            model("star_forge/ring", rimTint, 0xF000F0);
            GL11.glPopMatrix();
        }
        if (core.beams() == 0) {
            beginGlow(StarFx.GLOW);
            StarFx.billboard(
                0.5D,
                HarvesterAssembly.SMALL_LENS_Y,
                0.5D,
                0.35F,
                lens.tier()
                    .color() & 0xFFFFFF,
                0.25F,
                0.0F);
        }
    }

    private static void renderSmallTower(TileEntitySkyHarvester tile, LensItem lens, double gameTime) {
        World world = tile.getWorldObj();
        SkyHarvesterCore core = tile.core();
        boolean working = core.beams() != 0 && lens != null;
        int light = world.getLightBrightnessForSkyBlocks(tile.xCoord, tile.yCoord + 3, tile.zCoord, 0);
        Integer lensRgb = lens == null ? null
            : Integer.valueOf(
                lens.tier()
                    .color() & 0xFFFFFF);
        int tint = HarvesterAssembly.towerColour(lensRgb, working, gameTime);
        double spin = HarvesterAssembly.smallTowerSpin(gameTime, true);
        double since = gameTime - core.formedAt();

        beginModels();
        model("harvester/foot", tint, light);
        for (int i = 1; i <= 2; i++) {
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, i, 0.5D);
            GL11.glRotated(spin, 0.0D, 1.0D, 0.0D);
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            model("harvester/lattice", tint, light);
            GL11.glPopMatrix();
        }
        for (int arm = 0; arm < 4; arm++) {
            double armX = HarvesterAssembly.smallArmX(spin, arm);
            double armZ = HarvesterAssembly.smallArmZ(spin, arm);
            double yaw = Math.toDegrees(HarvesterAssembly.smallArmYaw(armX, armZ));
            double pitch = HarvesterAssembly.smallArmPitchDegrees(since, gameTime, arm, working, true);
            GL11.glPushMatrix();
            GL11.glTranslated(armX, 3.0D, armZ);
            GL11.glRotated(yaw, 0.0D, 1.0D, 0.0D);
            GL11.glRotated(-pitch, 1.0D, 0.0D, 0.0D);
            GL11.glScaled(0.34D, 0.34D, 0.34D);
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            model("star_forge/arm", tint, light);
            GL11.glPopMatrix();
        }

        for (int k = 0; k < 2; k++) {
            double t = HarvesterAssembly.smallShockwaveT(since, k);
            if (!Double.isNaN(t)) {
                beginGlow(StarFx.SHOCKWAVE);
                StarFx.flat(
                    0.5D,
                    0.3D,
                    0.5D,
                    (float) HarvesterAssembly.smallShockwaveRadius(t),
                    BUILD_GLOW,
                    (float) HarvesterAssembly.smallShockwaveAlpha(t),
                    0.0F,
                    0.0F);
            }
        }
        if (working) {
            beginGlow(StarFx.GLOW);
            for (int k = 0; k < 3; k++) {
                double frac = HarvesterAssembly.smallSparkleFrac(gameTime, k);
                double y = HarvesterAssembly.smallSparkleY(frac);
                float alpha = (float) HarvesterAssembly.smallSparkleAlpha(frac);
                StarFx.billboard(0.5D, y, 0.5D, 0.26F, tint, alpha, 0.0F);
                StarFx.billboard(0.5D, y, 0.5D, 0.1F, 0xFFFFFF, alpha, 0.0F);
            }
        }
    }

    // ------------------------------------------------------------------ sky-object beams

    private void renderSkyBeams(TileEntitySkyHarvester tile, LensItem lens, float partialTicks, double ox, double oy,
        double oz, float sizeFactor) {
        World world = tile.getWorldObj();
        SkyHarvesterCore core = tile.core();
        if (world == null) {
            return;
        }
        double fxTime = (world.getTotalWorldTime() % 24000L) + partialTicks;
        double turn = SkyObject.turn(world.getWorldTime(), partialTicks);
        float visibility = SkyObject
            .visibility(world.getCelestialAngle(partialTicks), world.getRainStrength(partialTicks));
        boolean singularity = lens.tier() == SccTier.SINGULARITY;
        float scroll = StarRender.anim() ? BeamShape.flow(world.getTotalWorldTime(), partialTicks) : 0.0F;
        beginGlow(StarFx.BEAM);

        for (SkyObject object : SkyObject.values()) {
            if ((core.beams() & 1 << object.ordinal()) == 0) {
                continue;
            }
            Vec3 direction = object.direction(turn);
            double heightFactor = object.heightFactor(turn);
            float width = HarvesterAssembly.beamWidth(heightFactor, sizeFactor);
            float alpha = HarvesterAssembly.beamAlpha(heightFactor, visibility);
            if (object == SkyObject.NEUTRON_STAR) {
                alpha *= HarvesterAssembly.neutronBeamAlpha(fxTime);
            }
            double dirX = direction.xCoord;
            double dirY = direction.yCoord;
            double dirZ = direction.zCoord;
            double startX = ox + dirX * 0.22D;
            double startY = oy + dirY * 0.22D;
            double startZ = oz + dirZ * 0.22D;
            double nearX = ox + dirX * 24.0D;
            double nearY = oy + dirY * 24.0D;
            double nearZ = oz + dirZ * 24.0D;
            if (singularity) {
                int darkColor = SINGULAR_DARK;
                beginDark(StarFx.BEAM);
                StarFx.ribbon(
                    startX,
                    startY,
                    startZ,
                    nearX,
                    nearY,
                    nearZ,
                    width * 1.6F,
                    width * 2.4F,
                    darkColor,
                    0.95F,
                    darkColor,
                    0.85F,
                    scroll,
                    scroll + 6.0F);
                far(
                    object,
                    ox,
                    oy,
                    oz,
                    dirX,
                    dirY,
                    dirZ,
                    fxTime,
                    width * 2.4F,
                    width * 6.0F,
                    darkColor,
                    0.85F,
                    darkColor,
                    0.0F,
                    scroll + 6.0F,
                    scroll + 64.0F);
                beginGlow(StarFx.BEAM);
                StarFx.ribbon(
                    startX,
                    startY,
                    startZ,
                    nearX,
                    nearY,
                    nearZ,
                    width * 0.35F,
                    width * 0.5F,
                    object.color,
                    0.9F * alpha,
                    object.color,
                    0.6F * alpha,
                    scroll * 2.0F,
                    scroll * 2.0F + 6.0F);
                far(
                    object,
                    ox,
                    oy,
                    oz,
                    dirX,
                    dirY,
                    dirZ,
                    fxTime,
                    width * 0.5F,
                    width * 1.2F,
                    object.color,
                    0.6F * alpha,
                    object.color,
                    0.0F,
                    scroll * 2.0F + 6.0F,
                    scroll * 2.0F + 64.0F);
            } else {
                beginGlow(StarFx.BEAM);
                int composite = AssemblyMath.mix(object.color, 0xFFFFFF, 0.15F);
                StarFx.ribbon(
                    startX,
                    startY,
                    startZ,
                    nearX,
                    nearY,
                    nearZ,
                    width,
                    width * 1.5F,
                    composite,
                    alpha,
                    composite,
                    alpha * 0.85F,
                    scroll,
                    scroll + 6.0F);
                far(
                    object,
                    ox,
                    oy,
                    oz,
                    dirX,
                    dirY,
                    dirZ,
                    fxTime,
                    width * 1.5F,
                    width * 5.0F,
                    composite,
                    alpha * 0.85F,
                    composite,
                    0.0F,
                    scroll + 6.0F,
                    scroll + 64.0F);
                StarFx.ribbon(
                    startX,
                    startY,
                    startZ,
                    nearX,
                    nearY,
                    nearZ,
                    width * 3.0F,
                    width * 4.0F,
                    object.color,
                    alpha * 0.25F,
                    object.color,
                    alpha * 0.15F,
                    scroll * 0.5F,
                    scroll * 0.5F + 3.0F);
            }
        }

        beginGlow(StarFx.GLOW);
        float pulse = 0.8F + 0.2F * (float) Math.sin(fxTime * 0.25D);
        int glowColor = singularity ? 0xFFAE58
            : lens.tier()
                .color() & 0xFFFFFF;
        StarFx.billboard(ox, oy, oz, 0.55F * pulse * sizeFactor, glowColor, 0.75F, 0.0F);
        StarFx.billboard(ox, oy, oz, 0.22F * sizeFactor, 0xFFFFFF, 0.9F, 0.0F);
    }

    private static void far(SkyObject object, double ox, double oy, double oz, double dirX, double dirY, double dirZ,
        double fxTime, float startWidth, float endWidth, int startColor, float startAlpha, int endColor, float endAlpha,
        float u1, float u2) {
        if (object != SkyObject.SINGULARITY) {
            StarFx.ribbon(
                ox + dirX * 24.0D,
                oy + dirY * 24.0D,
                oz + dirZ * 24.0D,
                ox + dirX * LENGTH,
                oy + dirY * LENGTH,
                oz + dirZ * LENGTH,
                startWidth,
                endWidth,
                startColor,
                startAlpha,
                endColor,
                endAlpha,
                u1,
                u2);
            return;
        }
        double[] side = BeamShape.side(
            new double[] { dirX, dirY, dirZ },
            Math.abs(dirY) > 0.95D ? new double[] { -1.0D, 0.0D, 0.0D } : new double[] { 0.0D, -1.0D, 0.0D });
        double sideX = side[0];
        double sideY = side[1];
        double sideZ = side[2];
        double amplitude = 7.0D * (0.75D + 0.25D * Math.sin(fxTime * 0.05D));
        int segments = 10;
        double prevX = ox + dirX * 24.0D;
        double prevY = oy + dirY * 24.0D;
        double prevZ = oz + dirZ * 24.0D;
        for (int i = 1; i <= segments; i++) {
            double t = (double) i / segments;
            double bend = Math.sin(t * Math.PI) * amplitude;
            double pointX = ox + dirX * (24.0D + t * (LENGTH - 24.0D)) + sideX * bend;
            double pointY = oy + dirY * (24.0D + t * (LENGTH - 24.0D)) + sideY * bend;
            double pointZ = oz + dirZ * (24.0D + t * (LENGTH - 24.0D)) + sideZ * bend;
            double prevT = (double) (i - 1) / segments;
            float fromWidth = (float) (startWidth + (endWidth - startWidth) * prevT);
            float toWidth = (float) (startWidth + (endWidth - startWidth) * t);
            float fromAlpha = (float) (startAlpha + (endAlpha - startAlpha) * prevT);
            float toAlpha = (float) (startAlpha + (endAlpha - startAlpha) * t);
            int fromColor = lerpRgb(startColor, endColor, prevT);
            int toColor = lerpRgb(startColor, endColor, t);
            double fromU = u1 + (u2 - u1) * prevT;
            double toU = u1 + (u2 - u1) * t;
            StarFx.ribbon(
                prevX,
                prevY,
                prevZ,
                pointX,
                pointY,
                pointZ,
                fromWidth,
                toWidth,
                fromColor,
                fromAlpha,
                toColor,
                toAlpha,
                fromU,
                toU);
            prevX = pointX;
            prevY = pointY;
            prevZ = pointZ;
        }
    }

    private static int lerpRgb(int from, int to, double f) {
        int result = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int a = from >>> shift & 0xFF;
            int b = to >>> shift & 0xFF;
            result |= (int) Math.round(a + (b - a) * f) << shift;
        }
        return result;
    }

    // ------------------------------------------------------------------ client particles and hum

    private static void spawnDust(TileEntitySkyHarvester tile, LensItem lens, float partialTicks, int beams) {
        World world = tile.getWorldObj();
        if (world == null || !world.isRemote || !StarRender.anim() || lens == null) {
            return;
        }
        if (!StarRender.playerNear(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D, 4096.0D)) {
            return;
        }
        if (world.rand.nextInt(3) != 0) {
            return;
        }
        double turn = SkyObject.turn(world.getWorldTime(), 0.0F);
        double lensX = tile.xCoord + 0.5D;
        double lensY = tile.yCoord + tile.core()
            .lensHeight();
        double lensZ = tile.zCoord + 0.5D;
        for (SkyObject object : SkyObject.values()) {
            if ((beams & 1 << object.ordinal()) == 0 || world.rand.nextInt(2) != 0) {
                continue;
            }
            Vec3 dir = object.direction(turn);
            double distance = 1.5D + world.rand.nextDouble() * 3.5D;
            double px = lensX + dir.xCoord * distance;
            double py = lensY + dir.yCoord * distance;
            double pz = lensZ + dir.zCoord * distance;
            int color = object.color;
            SparkClient.dust(
                world,
                px,
                py,
                pz,
                dir.xCoord * (-distance / 12.0D),
                dir.yCoord * (-distance / 12.0D),
                dir.zCoord * (-distance / 12.0D),
                color,
                0.7F);
        }
    }

    private void playHum(World world, TileEntity tile, int beams) {
        long now = world.getTotalWorldTime();
        long key = ((long) tile.xCoord * 73856093L) ^ ((long) tile.yCoord * 19349663L)
            ^ ((long) tile.zCoord * 83492791L);
        Long last = LAST_HUM.get(Long.valueOf(key));
        if (last != null && now - last.longValue() < 18L) {
            return;
        }
        LAST_HUM.put(Long.valueOf(key), Long.valueOf(now));
        float volume = 0.12F + 0.06F * Integer.bitCount(beams);
        world.playSound(
            tile.xCoord + 0.5D,
            tile.yCoord + ((TileEntitySkyHarvester) tile).core()
                .lensHeight(),
            tile.zCoord + 0.5D,
            "scc_sky:harvester_beam",
            volume,
            1.0F,
            false);
    }
}
