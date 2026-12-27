/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Big and Huge Sky Harvester animation adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), file de/scc/calculator/client/star/GreatHarvesterRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.assembly.HarvesterAssembly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarModel;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMast;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.SkyHarvesterCore;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Renderer body of the Big (3x3) and Huge (5x5) Sky Harvester. Positions, build curves, colour
 * and aim smoothing live in {@link HarvesterAssembly}; this class only issues GL transforms and
 * the effect draw calls, in the exact original order.
 */
@SideOnly(Side.CLIENT)
public final class GreatHarvesterRenderer {

    private static final int GOLD = 16763210;
    private static final int BUILD_GLOW = 9429247;
    private static final int PHOTON_BEAM = 16763210;
    private static final int DARK_RING = 656658;

    private static final double[] PIVOT = new double[3];
    private static final double[] LENS_POS = new double[3];
    private static final double[] CAM_POS = new double[3];
    private static final double[] S_A = new double[3];
    private static final double[] S_B = new double[3];
    private static final double[] S_C = new double[3];
    private static final double[] S_D = new double[3];
    private static final double[] S_E = new double[3];

    private GreatHarvesterRenderer() {}

    static void render(TileEntitySkyHarvester tile, LensItem lens, float partialTicks, double[] aim) {
        World world = tile.getWorldObj();
        SkyHarvesterCore core = tile.core();
        if (world == null) {
            return;
        }
        int size = core.size();
        double time = world.getTotalWorldTime() + partialTicks;
        if (!core.formed()) {
            renderPreview(tile, size, time);
            return;
        }
        double since = HarvesterAssembly.since(time, core.formedAt(), StarRender.anim());
        boolean anim = StarRender.anim();
        boolean working = lens != null && core.beams() != 0;
        boolean photon = core.photonMode();
        Integer lensRgb = lens == null ? null
            : Integer.valueOf(
                lens.tier() == SccTier.SINGULARITY ? 0xFFAE58
                    : lens.tier()
                        .color() & 0xFFFFFF);
        int tint = HarvesterAssembly.greatColour(lensRgb, working, photon, time);
        int light = world.getLightBrightnessForSkyBlocks(
            tile.xCoord,
            tile.yCoord + HarvesterAssembly.masts(size) + 1,
            tile.zCoord,
            0);
        double lensY = core.lensHeight();
        CAM_POS[0] = StarFx.cameraX();
        CAM_POS[1] = StarFx.cameraY();
        CAM_POS[2] = StarFx.cameraZ();
        double dx = CAM_POS[0] - 0.5D;
        double dy = CAM_POS[1];
        double dz = CAM_POS[2] - 0.5D;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int lod = distance > 128.0D ? 0 : (distance > 64.0D ? 1 : 2);

        if (lod >= 1) {
            deck(size, light, tint);
        }
        mast(size, light, tint, time, since, anim, lod);
        double[] aimOut = aim;
        HarvesterAssembly.lensPosition(size, lensY, aimOut[0], aimOut[1], aimOut[2], LENS_POS);

        HarvesterAssembly.pivot(size, PIVOT);
        double[] rot = S_E;
        boolean turned = HarvesterAssembly.dishAxisAngle(aimOut[0], aimOut[1], aimOut[2], rot);
        GL11.glPushMatrix();
        if (turned) {
            GL11.glTranslatef((float) PIVOT[0], (float) PIVOT[1], (float) PIVOT[2]);
            GL11.glRotatef((float) Math.toDegrees(rot[3]), (float) rot[0], (float) rot[1], (float) rot[2]);
            GL11.glTranslatef((float) -PIVOT[0], (float) -PIVOT[1], (float) -PIVOT[2]);
        }
        dish(size, light, tint, time, since, anim, working);
        if (size >= 5) {
            orbitRings(size, tint, time, anim, working, since, lod);
        }
        double lensProgress = anim ? HarvesterAssembly.lensProgress(size, since) : 1.0D;
        if (lens != null && lensProgress > 0.0D) {
            lens(tile, lens, size, light, tint, time, anim, working, photon, lensY, lensProgress);
            if (size >= 5 && lod >= 2 && working) {
                satellites(size, tint, time, lensY, anim);
            }
        }
        if (anim && working && HarvesterAssembly.done(since) && lod >= 2) {
            sparks(size, tint, time, lensY);
        }
        GL11.glPopMatrix();

        if (size >= 5 && lod >= 1) {
            spires(size, light, tint, time, anim, working, lensY, since, lod);
        }
        if (anim) {
            buildLight(size, time, since, lensY, light);
            if (working && HarvesterAssembly.done(since) && !core.beamsHidden()) {
                if (lod >= 2) {
                    pulses(size, tint, time, photon);
                    focusSparks(size, tint, time, lensY, LENS_POS);
                }
                mainBeam(size, tint, time, photon, lensY, aimOut, lod);
            }
        }
    }

    /** Updates the client aim state once per game tick and returns the unit aim vector. */
    static void aim(TileEntitySkyHarvester tile, float partialTicks, double[] out3) {
        World world = tile.getWorldObj();
        double targetX = 0.0D;
        double targetY = 1.0D;
        double targetZ = 0.0D;
        if (world != null && tile.core()
            .beams() != 0) {
            double turn = SkyObject.turn(world.getWorldTime(), partialTicks);
            double x = 0.0D;
            double y = 0.0D;
            double z = 0.0D;
            for (SkyObject object : SkyObject.values()) {
                if ((tile.core()
                    .beams() & 1 << object.ordinal()) == 0) {
                    continue;
                }
                Vec3 direction = object.direction(turn);
                double height = object.heightFactor(turn);
                x += direction.xCoord * height;
                y += direction.yCoord * height;
                z += direction.zCoord * height;
            }
            double lengthSq = x * x + y * y + z * z;
            if (lengthSq > 1.0E-6D) {
                double inv = 1.0D / Math.sqrt(lengthSq);
                targetX = x * inv;
                targetY = y * inv;
                targetZ = z * inv;
            }
        }
        long gameTime = world == null ? 0L : world.getTotalWorldTime();
        HarvesterAssembly.updateAim(tile.clientAim(), targetX, targetY, targetZ, gameTime, out3);
    }

    // ------------------------------------------------------------------ matrices and states

    private static void beginModels() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_FOG);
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

    private static void glow(ResourceLocation texture) {
        beginEffects();
        StarFx.beginGlow();
        StarFx.bind(texture);
    }

    private static void dark(ResourceLocation texture) {
        beginEffects();
        StarFx.beginDark();
        StarFx.bind(texture);
    }

    private static void beginEffects() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDepthMask(false);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void rotatedModel(double x, double y, double z, double yawDeg, double pitchDeg, double scaleX,
        double scaleY, double scaleZ, double tx, double ty, double tz, String part, int tint, int light) {
        beginModels();
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        if (yawDeg != 0.0D) {
            GL11.glRotated(yawDeg, 0.0D, 1.0D, 0.0D);
        }
        if (pitchDeg != 0.0D) {
            GL11.glRotated(pitchDeg, 1.0D, 0.0D, 0.0D);
        }
        GL11.glScaled(scaleX, scaleY, scaleZ);
        GL11.glTranslated(tx, ty, tz);
        model(part, tint, light);
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ deck

    private static void deck(int size, int light, int tint) {
        int reach = HarvesterAssembly.reach(size);
        beginModels();
        for (int i = -reach; i <= reach; i++) {
            edge(i, -reach, 0.0D, light, tint);
            edge(i, reach, 180.0D, light, tint);
            edge(-reach, i, 90.0D, light, tint);
            edge(reach, i, 270.0D, light, tint);
        }
        double edge = reach + 1.0D - 0.4375D;
        double[][] corners = { { -reach, -reach }, { edge, -reach }, { edge, edge }, { -reach, edge } };
        for (double[] corner : corners) {
            GL11.glPushMatrix();
            GL11.glTranslated(corner[0], 0.0D, corner[1]);
            model("harvester/corner", tint, light);
            GL11.glPopMatrix();
        }
    }

    private static void edge(int x, int z, double yaw, int light, int tint) {
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, 0.0D, z + 0.5D);
        if (yaw != 0.0D) {
            GL11.glRotated(yaw, 0.0D, 1.0D, 0.0D);
        }
        GL11.glTranslated(-0.5D, 0.0D, -0.5D);
        model("harvester/rim", tint, light);
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ tower of masts

    private static void mast(int size, int light, int tint, double time, double since, boolean anim, int lod) {
        int masts = HarvesterAssembly.masts(size);
        if (lod >= 1) {
            beginModels();
            model("harvester/foot", tint, light);
        }
        double spin = anim ? time * 0.35D % 360.0D : 0.0D;
        if (lod >= 1) {
            beginModels();
            float scaleX = HarvesterAssembly.mastScaleX(size);
            for (int i = 1; i <= masts; i++) {
                double p = anim ? HarvesterAssembly.mastProgress(size, since, i) : 1.0D;
                if (p <= 0.0D) {
                    continue;
                }
                GL11.glPushMatrix();
                GL11.glTranslated(0.5D, HarvesterAssembly.mastY(i, p), 0.5D);
                GL11.glRotated(HarvesterAssembly.mastRotationY(i, p, spin), 0.0D, 1.0D, 0.0D);
                GL11.glScaled(scaleX, HarvesterAssembly.mastScaleY(p), scaleX);
                GL11.glTranslated(-0.5D, 0.0D, -0.5D);
                model("harvester/lattice", tint, light);
                GL11.glPopMatrix();
            }
        }
        double crown = anim ? HarvesterAssembly.crownProgress(size, since) : 1.0D;
        if (crown > 0.0D) {
            float scale = HarvesterAssembly.crownScale(size, crown);
            rotatedModel(
                0.5D,
                HarvesterAssembly.crownY(size, crown),
                0.5D,
                HarvesterAssembly.crownRotationY(spin),
                0.0D,
                scale,
                scale,
                scale,
                -0.5D,
                0.0D,
                -0.5D,
                "harvester/crown",
                tint,
                light);
        }
        if (lod >= 2) {
            double struts = anim ? HarvesterAssembly.strutsProgress(since) : 1.0D;
            if (struts > 0.0D) {
                int reach = HarvesterAssembly.reach(size);
                double top = masts + 0.95D;
                double outer = reach + 0.18D;
                double inner = size >= 5 ? 0.7D : 0.38D;
                double baseY = size >= 5 ? 1.15D : 0.55D;
                float width = size >= 5 ? 1.5F : 1.1F;
                for (int corner = 0; corner < 4; corner++) {
                    double sx = corner == 0 || corner == 3 ? -1.0D : 1.0D;
                    double sz = corner < 2 ? -1.0D : 1.0D;
                    double x1 = 0.5D + sx * outer;
                    double z1 = 0.5D + sz * outer;
                    double x2 = 0.5D + sx * inner;
                    double z2 = 0.5D + sz * inner;
                    strut(
                        x1,
                        baseY,
                        z1,
                        x1 + (x2 - x1) * struts,
                        baseY + (top - baseY) * struts,
                        z1 + (z2 - z1) * struts,
                        width,
                        light,
                        tint);
                }
                if (size >= 5) {
                    for (int i = 0; i < 4; i++) {
                        double angle = Math.PI / 2.0D * i;
                        double sin = Math.sin(angle);
                        double cos = Math.cos(angle);
                        double x1 = 0.5D + sin * (reach + 0.2D);
                        double z1 = 0.5D + cos * (reach + 0.2D);
                        double x2 = 0.5D + sin * 0.55D;
                        double y2 = masts * 0.55D;
                        double z2 = 0.5D + cos * 0.55D;
                        strut(
                            x1,
                            0.3D,
                            z1,
                            x1 + (x2 - x1) * struts,
                            0.3D + (y2 - 0.3D) * struts,
                            z1 + (z2 - z1) * struts,
                            1.25F,
                            light,
                            tint);
                    }
                }
            }
        }
    }

    private static void strut(double x1, double y1, double z1, double x2, double y2, double z2, float width, int light,
        int tint) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 0.02D) {
            return;
        }
        double ux = dx / length;
        double uy = dy / length;
        double uz = dz / length;
        double angle = Math.toDegrees(Math.acos(Math.max(-1.0D, Math.min(1.0D, uy))));
        double ax = uz;
        double az = -ux;
        double axisLength = Math.sqrt(ax * ax + az * az);
        beginModels();
        GL11.glPushMatrix();
        GL11.glTranslated(x1, y1, z1);
        if (axisLength > 1.0E-5D) {
            GL11.glRotated(angle, ax / axisLength, 0.0D, az / axisLength);
        } else if (uy < 0.0D) {
            GL11.glRotated(180.0D, 1.0D, 0.0D, 0.0D);
        }
        GL11.glScaled(width, length, width);
        GL11.glTranslated(-0.5D, 0.0D, -0.5D);
        model("harvester/strut", tint, light);
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ dish

    private static void dish(int size, int light, int tint, double time, double since, boolean anim, boolean working) {
        double dishBase = HarvesterAssembly.dishBase(size);
        if (working && anim && HarvesterAssembly.done(since)) {
            glow(StarFx.GLOW);
            StarFx.flat(
                0.5D,
                HarvesterAssembly.dishGlowY(size),
                0.5D,
                (float) HarvesterAssembly.dishGlowRadius(size),
                tint,
                (float) HarvesterAssembly.dishGlowAlpha(time),
                0.0F,
                0.0F);
        }
        beginModels();
        int rings = HarvesterAssembly.ringCount(size);
        double dishStart = HarvesterAssembly.dishStart(size);
        for (int ring = 0; ring < rings; ring++) {
            int count = HarvesterAssembly.ringPetals(size, ring);
            for (int petal = 0; petal < count; petal++) {
                double progress = anim ? HarvesterAssembly.petalProgress(size, since, ring, petal) : 1.0D;
                if (progress <= 0.0D && since < dishStart) {
                    continue;
                }
                double tilt = HarvesterAssembly.petalTiltDegrees(size, since, ring, petal, time, working, anim);
                double yaw = HarvesterAssembly.petalYawDegrees(size, ring, petal, time, working, anim);
                float mix = HarvesterAssembly.petalColourMix(size, ring, petal, time, working, anim);
                int petalTint = AssemblyMath.mix(tint, 0xFFFFFF, mix);
                GL11.glPushMatrix();
                GL11.glTranslated(0.5D, HarvesterAssembly.petalY(size, ring), 0.5D);
                GL11.glRotated(yaw, 0.0D, 1.0D, 0.0D);
                GL11.glTranslated(0.0D, 0.0D, -HarvesterAssembly.ringInner(size, ring));
                GL11.glRotated(tilt, 1.0D, 0.0D, 0.0D);
                double length = HarvesterAssembly.ringLength(size, ring);
                GL11.glScaled(length, length, length);
                GL11.glTranslated(-0.5D, 0.0D, -1.0D);
                model("harvester/petal", petalTint, light);
                GL11.glPopMatrix();
            }
        }
    }

    // ------------------------------------------------------------------ orbit rings

    private static void orbitRings(int size, int tint, double time, boolean anim, boolean working, double since,
        int lod) {
        double lensProgress = anim ? HarvesterAssembly.lensProgress(size, since) : 1.0D;
        if (lensProgress <= 0.0D) {
            return;
        }
        float alpha = working ? 0.85F : 0.35F;
        for (int ring = 0; ring < 2; ring++) {
            glow(StarFx.LASER);
            double previousX = 0.0D;
            double previousY = 0.0D;
            double previousZ = 0.0D;
            boolean hasPrevious = false;
            for (int i = 0; i <= 32; i++) {
                double theta = Math.PI * 2.0D * i / 32.0D;
                HarvesterAssembly.orbitRingPoint(size, ring, lensProgress, time, working, anim, theta, S_A);
                if (hasPrevious) {
                    StarFx.ribbon(
                        previousX,
                        previousY,
                        previousZ,
                        S_A[0],
                        S_A[1],
                        S_A[2],
                        0.22F,
                        0.22F,
                        tint,
                        alpha,
                        tint,
                        alpha,
                        0.0D,
                        1.0D);
                }
                previousX = S_A[0];
                previousY = S_A[1];
                previousZ = S_A[2];
                hasPrevious = true;
            }
            if (working) {
                glow(StarFx.GLOW);
                for (int i = 0; i < 4; i++) {
                    double theta = HarvesterAssembly.orbitRingGlowAngle(ring, time, anim, i);
                    HarvesterAssembly.orbitRingPoint(size, ring, lensProgress, time, working, anim, theta, S_A);
                    StarFx.billboard(S_A[0], S_A[1], S_A[2], 0.45F, tint, 0.85F, 0.0F);
                    StarFx.billboard(S_A[0], S_A[1], S_A[2], 0.15F, 0xFFFFFF, 1.0F, 0.0F);
                }
            }
        }
    }

    // ------------------------------------------------------------------ lens and gimbal

    private static void lens(TileEntitySkyHarvester tile, LensItem lens, int size, int light, int tint, double time,
        boolean anim, boolean working, boolean photon, double lensY, double lensProgress) {
        double wrapped = AssemblyMath.wrap(time);
        double scale = HarvesterAssembly.lensScale(size, lensProgress);
        int lensTint = lens.tier() == SccTier.SINGULARITY ? 0x2A1A3A
            : (photon && working ? GOLD
                : lens.tier()
                    .color() & 0xFFFFFF);
        double bob = HarvesterAssembly.lensBob(wrapped, working, anim);
        rotatedModel(
            0.5D,
            lensY + bob,
            0.5D,
            HarvesterAssembly.lensRotationY(wrapped, anim),
            HarvesterAssembly.lensRotationX(wrapped, anim),
            scale,
            scale,
            scale,
            -0.5D,
            -0.5D,
            -0.5D,
            "harvester/lens",
            lensTint,
            0xF000F0);
        beginModels();
        int rings = HarvesterAssembly.gimbalRingCount(size);
        for (int i = 0; i < rings; i++) {
            double ringScale = HarvesterAssembly.gimbalScale(size, i) * lensProgress;
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, lensY, 0.5D);
            GL11.glScaled(ringScale, ringScale, ringScale);
            GL11.glRotated(HarvesterAssembly.gimbalAngle(size, wrapped, i, working, anim), 0.0D, 1.0D, 0.0D);
            GL11.glRotated(HarvesterAssembly.gimbalTilt(size, i), 1.0D, 0.0D, 0.0D);
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            model("star_forge/ring", tint, 0xF000F0);
            GL11.glPopMatrix();
        }
        float stretch = size >= 5 ? 1.9F : 1.0F;
        glow(StarFx.GLOW);
        if (working) {
            float pulse = (float) HarvesterAssembly.lensGlowPulse(time);
            StarFx.billboard(0.5D, lensY, 0.5D, 1.15F * stretch * pulse, tint, 0.7F, 0.0F);
            StarFx.billboard(0.5D, lensY, 0.5D, 0.42F * stretch, 0xFFFFFF, 0.95F, 0.0F);
        } else {
            StarFx.billboard(0.5D, lensY, 0.5D, 0.6F * stretch, tint, 0.3F, 0.0F);
        }
    }

    // ------------------------------------------------------------------ satellites

    private static void satellites(int size, int tint, double time, double lensY, boolean anim) {
        double spin = anim ? time * 0.9D % 360.0D : 0.0D;
        for (int i = 0; i < 3; i++) {
            HarvesterAssembly.satellitePosition(size, lensY, time, i, anim, S_A);
            glow(StarFx.LASER);
            StarFx.ribbon(
                S_A[0],
                S_A[1],
                S_A[2],
                0.5D,
                lensY,
                0.5D,
                0.12F,
                0.06F,
                tint,
                0.8F,
                0xFFFFFF,
                0.95F,
                0.0D,
                1.0D);
            glow(StarFx.GLOW);
            StarFx.billboard(S_A[0], S_A[1], S_A[2], 0.55F, tint, 0.6F, 0.0F);
            beginModels();
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, lensY, 0.5D);
            GL11.glRotated(18.0D, 0.0D, 0.0D, 1.0D);
            GL11.glRotated(spin + 120.0D * i, 0.0D, 1.0D, 0.0D);
            GL11.glTranslated(0.0D, 0.0D, -2.75D);
            GL11.glRotated(-90.0D, 1.0D, 0.0D, 0.0D);
            GL11.glScaled(0.7D, 0.7D, 0.7D);
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            model("harvester/petal", tint, 0xF000F0);
            GL11.glPopMatrix();
        }
    }

    // ------------------------------------------------------------------ spires

    private static void spires(int size, int light, int tint, double time, boolean anim, boolean working, double lensY,
        double since, int lod) {
        int reach = HarvesterAssembly.reach(5);
        double progress = anim ? HarvesterAssembly.spiresProgress(since) : 1.0D;
        if (progress <= 0.0D) {
            return;
        }
        boolean done = HarvesterAssembly.done(since);
        double lensX = LENS_POS[0];
        double lensYPos = LENS_POS[1];
        double lensZ = LENS_POS[2];
        for (int i = 0; i < 4; i++) {
            int cx = i != 0 && i != 3 ? reach : -reach;
            int cz = i < 2 ? -reach : reach;
            double y = 0.19D - (1.0D - progress) * 3.1D;
            beginModels();
            GL11.glPushMatrix();
            GL11.glTranslated(cx + 0.5D, y, cz + 0.5D);
            GL11.glScaled(1.15D, 1.55D, 1.15D);
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            model("harvester/spire", tint, light);
            GL11.glPopMatrix();
            if (done) {
                double tipX = cx + 0.5D;
                double tipY = 0.19D + 1.85D * 1.55D;
                double tipZ = cz + 0.5D;
                glow(StarFx.GLOW);
                float radius = working ? 0.7F : 0.35F;
                StarFx.billboard(tipX, tipY, tipZ, radius, tint, working ? 0.9F : 0.4F, 0.0F);
                if (working && anim && lod >= 2) {
                    double wave = Math.sin(time * 0.7D + i * 2.1D) * 0.5D + 0.5D;
                    float alpha = (float) (0.45D + 0.5D * wave);
                    double midX = (tipX + lensX) * 0.5D + 0.25D * Math.sin(time * 0.9D + i);
                    double midY = (tipY + lensYPos) * 0.5D + 0.9D + 0.4D * Math.sin(time * 0.4D + i);
                    double midZ = (tipZ + lensZ) * 0.5D;
                    glow(StarFx.LASER);
                    StarFx.ribbon(
                        tipX,
                        tipY,
                        tipZ,
                        midX,
                        midY,
                        midZ,
                        0.3F,
                        0.2F,
                        tint,
                        alpha,
                        0xFFFFFF,
                        alpha,
                        0.0D,
                        1.0D);
                    StarFx.ribbon(
                        midX,
                        midY,
                        midZ,
                        lensX,
                        lensYPos,
                        lensZ,
                        0.2F,
                        0.32F,
                        0xFFFFFF,
                        alpha,
                        tint,
                        alpha,
                        0.0D,
                        1.0D);
                    glow(StarFx.GLOW);
                    StarFx.billboard(midX, midY, midZ, 0.3F, 0xFFFFFF, alpha * 0.6F, 0.0F);
                }
            }
        }
    }

    // ------------------------------------------------------------------ build light

    private static void buildLight(int size, double time, double since, double lensY, int light) {
        if (since < 0.0D || since > 90.0D) {
            return;
        }
        float outer = HarvesterAssembly.reach(size) + 2.5F;
        glow(StarFx.SHOCKWAVE);
        for (int i = 0; i < 2; i++) {
            double t = HarvesterAssembly.buildShockT(since, i);
            if (t >= 0.0D && t <= 1.0D) {
                StarFx.flat(
                    0.5D,
                    0.35D,
                    0.5D,
                    (float) HarvesterAssembly.buildShockRadius(size, t),
                    BUILD_GLOW,
                    (float) HarvesterAssembly.buildShockAlpha(t),
                    0.0F,
                    0.0F);
            }
        }
        double drop = HarvesterAssembly.buildLightDropT(size, since);
        if (drop >= 0.0D && drop <= 1.0D) {
            double y = HarvesterAssembly.buildLightDropY(size, drop);
            glow(StarFx.GLOW);
            StarFx.billboard(0.5D, y, 0.5D, HarvesterAssembly.buildLightDropRadius(size), BUILD_GLOW, 0.9F, 0.0F);
            StarFx.billboard(0.5D, y, 0.5D, 0.25F, 0xFFFFFF, 1.0F, 0.0F);
        }
        double shock = HarvesterAssembly.buildLensShockT(size, since);
        if (shock >= 0.0D && shock <= 1.0D) {
            glow(StarFx.SHOCKWAVE);
            StarFx.billboard(
                0.5D,
                lensY,
                0.5D,
                (float) HarvesterAssembly.buildLensShockRadius(size, shock),
                0xFFFFFF,
                (float) HarvesterAssembly.buildLensShockAlpha(shock),
                0.0F);
        }
    }

    // ------------------------------------------------------------------ pulses and sparks

    private static void pulses(int size, int tint, double time, boolean photon) {
        double height = HarvesterAssembly.masts(size) + 0.6D;
        float radius = size >= 5 ? 0.45F : 0.32F;
        glow(StarFx.GLOW);
        for (int i = 0; i < 4; i++) {
            double frac = AssemblyMath.frac(time * 0.02D + i / 4.0D);
            if (photon) {
                frac = 1.0D - frac;
            }
            double y = 0.9D + frac * height;
            float alpha = (float) (Math.sin(frac * Math.PI) * 0.85D);
            StarFx.billboard(0.5D, y, 0.5D, radius, tint, alpha, 0.0F);
            StarFx.billboard(0.5D, y, 0.5D, 0.13F, 0xFFFFFF, alpha, 0.0F);
        }
    }

    private static void sparks(int size, int tint, double time, double lensY) {
        glow(StarFx.GLOW);
        float radius = size >= 5 ? 0.22F : 0.16F;
        int rings = HarvesterAssembly.ringCount(size);
        for (int ring = 0; ring < rings; ring++) {
            int count = HarvesterAssembly.ringPetals(size, ring);
            int step = ring == 0 ? 2 : 3;
            for (int petal = 0; petal < count; petal += step) {
                HarvesterAssembly.sparklePoint(size, ring, petal, time, lensY, S_A);
                float alpha = (float) (Math.sin(HarvesterAssembly.sparkleFraction(time, petal, ring) * Math.PI) * 0.9D);
                StarFx.billboard(S_A[0], S_A[1], S_A[2], radius, tint, alpha, 0.0F);
                StarFx.billboard(S_A[0], S_A[1], S_A[2], 0.07F, 0xFFFFFF, alpha, 0.0F);
            }
        }
    }

    private static void focusSparks(int size, int tint, double time, double lensY, double[] lensPos) {
        float reach = size >= 5 ? 1.6F : 0.9F;
        glow(StarFx.GLOW);
        for (int i = 0; i < 10; i++) {
            double a = time * (0.11D + i * 0.013D) + i * 2.4D;
            double b = time * (0.07D + i * 0.011D) + i * 1.3D;
            double frac = AssemblyMath.frac(time * 0.05D + i * 0.1D);
            double x = lensPos[0] + Math.cos(a) * Math.cos(b) * reach * frac;
            double y = lensPos[1] + Math.sin(b) * reach * frac;
            double z = lensPos[2] + Math.sin(a) * Math.cos(b) * reach * frac;
            float alpha = (float) (1.0D - frac);
            StarFx.billboard(x, y, z, 0.09F, 0xFFFFFF, alpha, 0.0F);
            StarFx.billboard(x, y, z, 0.2F, tint, alpha * 0.7F, 0.0F);
        }
    }

    // ------------------------------------------------------------------ main beam

    private static void mainBeam(int size, int tint, double time, boolean photon, double lensY, double[] aim, int lod) {
        boolean huge = size >= 5;
        float stretch = huge ? 2.0F : 1.0F;
        double distance = huge ? 24.0D : 14.0D;
        double wrapped = AssemblyMath.wrap(time);
        float u = (float) (-wrapped * 0.05D);
        int beamColor = photon ? AssemblyMath.mix(PHOTON_BEAM, 0xFFFFFF, 0.3F)
            : AssemblyMath.mix(tint, 0xFFFFFF, 0.25F);
        float width = 0.42F * stretch;
        double lensX = LENS_POS[0];
        double lensYPos = LENS_POS[1];
        double lensZ = LENS_POS[2];
        double startX = lensX + aim[0] * 0.4D * stretch;
        double startY = lensYPos + aim[1] * 0.4D * stretch;
        double startZ = lensZ + aim[2] * 0.4D * stretch;
        double endX = lensX + aim[0] * distance;
        double endY = lensYPos + aim[1] * distance;
        double endZ = lensZ + aim[2] * distance;
        HarvesterAssembly.pivot(size, PIVOT);
        double pivotX = PIVOT[0] + aim[0] * 0.4D;
        double pivotY = PIVOT[1] + aim[1] * 0.4D;
        double pivotZ = PIVOT[2] + aim[2] * 0.4D;

        glow(StarFx.BEAM);
        StarFx.ribbon(
            pivotX,
            pivotY,
            pivotZ,
            lensX,
            lensYPos,
            lensZ,
            0.5F * stretch,
            0.2F * stretch,
            tint,
            0.15F,
            0xFFFFFF,
            0.85F,
            -u,
            -u + 2.0F);
        StarFx.ribbon(
            startX,
            startY,
            startZ,
            endX,
            endY,
            endZ,
            width,
            width * 1.6F,
            beamColor,
            0.95F,
            beamColor,
            0.8F,
            u,
            u + 6.0F);
        StarFx.ribbon(
            startX,
            startY,
            startZ,
            endX,
            endY,
            endZ,
            width * 3.2F,
            width * 4.5F,
            tint,
            0.3F,
            tint,
            0.18F,
            u * 0.6F,
            u * 0.6F + 3.0F);
        if (photon) {
            StarFx.ribbon(
                endX,
                endY,
                endZ,
                endX + aim[0] * 200.0D,
                endY + aim[1] * 200.0D,
                endZ + aim[2] * 200.0D,
                width * 1.2F,
                width * 3.0F,
                beamColor,
                0.6F,
                beamColor,
                0.0F,
                u + 6.0F,
                u + 50.0F);
        }
        glow(StarFx.GLOW);
        StarFx.billboard(endX, endY, endZ, 1.4F * stretch, tint, 0.6F, 0.0F);
        StarFx.billboard(endX, endY, endZ, 0.5F * stretch, 0xFFFFFF, 0.85F, 0.0F);

        if (lod >= 1) {
            int orbs = huge ? 6 : 4;
            glow(StarFx.GLOW);
            for (int i = 0; i < orbs; i++) {
                double frac = AssemblyMath.frac(time * 0.025D + (double) i / orbs);
                double x = endX + (startX - endX) * frac;
                double y = endY + (startY - endY) * frac;
                double z = endZ + (startZ - endZ) * frac;
                float alpha = (float) Math.sin(frac * Math.PI);
                StarFx.billboard(x, y, z, 0.55F * stretch, tint, alpha * 0.8F, 0.0F);
                StarFx.billboard(x, y, z, 0.2F * stretch, 0xFFFFFF, alpha, 0.0F);
            }

            // Orthogonal frame around the aim vector for helix particles and photon shockwaves.
            double sideX = aim[1] * 1.0D - aim[2] * 0.0D;
            double sideY = aim[2] * 0.0D - aim[0] * 1.0D;
            double sideZ = aim[0] * 0.0D - aim[1] * 0.0D;
            double sideLenSq = sideX * sideX + sideY * sideY + sideZ * sideZ;
            if (sideLenSq < 1.0E-4D) {
                sideX = aim[1] * 0.0D - aim[2] * 0.0D;
                sideY = aim[2] * 1.0D - aim[0] * 0.0D;
                sideZ = aim[0] * 0.0D - aim[1] * 1.0D;
                sideLenSq = sideX * sideX + sideY * sideY + sideZ * sideZ;
            }
            double sideInv = 1.0D / Math.sqrt(sideLenSq);
            sideX *= sideInv;
            sideY *= sideInv;
            sideZ *= sideInv;
            double upX = aim[1] * sideZ - aim[2] * sideY;
            double upY = aim[2] * sideX - aim[0] * sideZ;
            double upZ = aim[0] * sideY - aim[1] * sideX;
            double upInv = 1.0D / Math.sqrt(upX * upX + upY * upY + upZ * upZ);
            upX *= upInv;
            upY *= upInv;
            upZ *= upInv;
            int helixCount = huge ? 36 : 22;
            int strands = huge ? 2 : 1;
            glow(StarFx.GLOW);
            for (int strand = 0; strand < strands; strand++) {
                double sign = strand == 0 ? 1.0D : -1.0D;
                for (int i = 0; i < helixCount; i++) {
                    double t = (double) i / helixCount;
                    double along = 0.6D + t * (distance - 0.6D);
                    double radius = (0.55D + 0.6D * t) * stretch;
                    double angle = sign * time * 0.12D + i * 0.55D + strand * Math.PI;
                    double cx = lensX + aim[0] * along
                        + sideX * Math.cos(angle) * radius
                        + upX * Math.sin(angle) * radius;
                    double cy = lensYPos + aim[1] * along
                        + sideY * Math.cos(angle) * radius
                        + upY * Math.sin(angle) * radius;
                    double cz = lensZ + aim[2] * along
                        + sideZ * Math.cos(angle) * radius
                        + upZ * Math.sin(angle) * radius;
                    float alpha = (float) (Math.sin(t * Math.PI) * (0.55D + 0.45D * Math.sin(time * 0.3D - i * 0.4D)));
                    if (alpha > 0.0F) {
                        StarFx.billboard(cx, cy, cz, 0.16F * stretch, tint, alpha, 0.0F);
                    }
                }
            }
            if (photon) {
                double axisY = 0.0D;
                double axisXUsed = aim[2];
                double axisZUsed = -aim[0];
                double axisLenUsed = Math.sqrt(axisXUsed * axisXUsed + axisZUsed * axisZUsed);
                double angleDeg = Math.toDegrees(Math.acos(Math.max(-1.0D, Math.min(1.0D, aim[1]))));
                glow(StarFx.SHOCKWAVE);
                for (int ring = 0; ring < 3; ring++) {
                    double frac = AssemblyMath.frac(time * 0.011D + ring / 3.0D);
                    double x = lensX + aim[0] * (1.2D + frac * distance);
                    double y = lensYPos + aim[1] * (1.2D + frac * distance);
                    double z = lensZ + aim[2] * (1.2D + frac * distance);
                    GL11.glPushMatrix();
                    GL11.glTranslated(x, y, z);
                    if (axisLenUsed > 1.0E-5D) {
                        GL11.glRotated(angleDeg, axisXUsed / axisLenUsed, axisY, axisZUsed / axisLenUsed);
                    } else if (aim[1] < 0.0D) {
                        GL11.glRotated(180.0D, 1.0D, 0.0D, 0.0D);
                    }
                    StarFx.flat(
                        0.0D,
                        0.0D,
                        0.0D,
                        (float) ((0.8D + frac * 1.8D) * stretch),
                        PHOTON_BEAM,
                        (float) (0.8D * (1.0D - frac)),
                        (float) (wrapped * 0.02D + ring),
                        0.0F);
                    GL11.glPopMatrix();
                }
            }
        }
    }

    // ------------------------------------------------------------------ preview

    private static void renderPreview(TileEntitySkyHarvester tile, int size, double time) {
        World world = tile.getWorldObj();
        if (world == null
            || !StarRender.playerNear(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D, 576.0D)) {
            return;
        }
        Block coreBlock = world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
            ? world.getBlock(tile.xCoord, tile.yCoord, tile.zCoord)
            : null;
        Item mirrorItem = Sky.blockItem(Sky.HARVESTER_MIRROR);
        Item mastItem = Sky.blockItem(Sky.HARVESTER_MAST);
        Item coreItem = coreBlock == null ? null : Item.getItemFromBlock(coreBlock);
        if (!StarRender.playerHolds(mirrorItem, mastItem, coreItem)) {
            return;
        }
        float alpha = (float) (0.32D + 0.14D * Math.sin(time * 0.15D));
        double[] mirrorBox = { 0.0D, 0.0D, 0.0D, 1.0D, 12.0D / 16.0D, 1.0D };
        double[] mastBox = { 3.0D / 16.0D, 0.0D, 3.0D / 16.0D, 13.0D / 16.0D, 1.0D, 13.0D / 16.0D };
        int reach = HarvesterAssembly.reach(size);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int bx = tile.xCoord + dx;
                int bz = tile.zCoord + dz;
                if (!world.blockExists(bx, tile.yCoord, bz)) {
                    continue;
                }
                Block block = world.getBlock(bx, tile.yCoord, bz);
                if (block instanceof BlockHarvesterMirror) {
                    continue;
                }
                if (block != null && (block == Blocks.air || block.isReplaceable(world, bx, tile.yCoord, bz))) {
                    StarRender.ghost("harvester_mirror", dx, 0.0D, dz, alpha, mirrorBox);
                }
            }
        }
        int masts = HarvesterAssembly.masts(size);
        for (int i = 1; i <= masts; i++) {
            int by = tile.yCoord + i;
            if (!world.blockExists(tile.xCoord, by, tile.zCoord)) {
                continue;
            }
            Block block = world.getBlock(tile.xCoord, by, tile.zCoord);
            if (block instanceof BlockHarvesterMast) {
                continue;
            }
            if (block != null && (block == Blocks.air || block.isReplaceable(world, tile.xCoord, by, tile.zCoord))) {
                StarRender.ghost("harvester_mast", 0.0D, i, 0.0D, alpha * 0.85F, mastBox);
            }
        }
    }
}
