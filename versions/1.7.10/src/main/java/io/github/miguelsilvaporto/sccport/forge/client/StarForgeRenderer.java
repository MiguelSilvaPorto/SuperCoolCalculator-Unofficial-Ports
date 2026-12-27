/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Forge renderer adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files de/scc/calculator/client/star/StarForgeRenderer.java and ForgeClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.forge.client;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.assembly.ForgeAssembly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarModel;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.forge.BlockFocusPylon;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.StarForgeRules;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Tile entity renderer of the Star Forge. Unformed structure blocks, frame ports and the anvil
 * stay in {@link ForgeRenderer}; this renderer draws the assembled forge, arms, rings, work
 * item, idle glows, charge beams/arcs/plasma, collapse black hole, afterglow and previews.
 */
@SideOnly(Side.CLIENT)
public final class StarForgeRenderer extends TileEntitySpecialRenderer {

    private static final int BUILD_GLOW = 9429247;
    private static final int COLLAPSE_GLOW = 0xFFAE58;
    private static final int SUPERNOVA_RING = 14544639;
    private static final int COLLAPSE_DARK = 656658;
    private static final int ORB_OVERCLOCK = 16752680;
    private static final int ORB_REGULATOR = 5298416;
    private static final Random ARC_RANDOM = new Random(0L);

    private static final double[] TIP = new double[3];

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityStarForge)) {
            return;
        }
        TileEntityStarForge tile = (TileEntityStarForge) entity;
        World world = tile.getWorldObj();
        if (world == null) {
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
        try {
            GL11.glTranslatef((float) x, (float) y, (float) z);
            StarFx.setRenderOrigin(tile.xCoord, tile.yCoord, tile.zCoord);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);

            double time = world.getTotalWorldTime() + partialTicks;
            boolean charging = tile.phase() == TileEntityStarForge.Phase.CHARGE;
            double chargingTime = charging ? Math.max(0.0D, time - tile.startTick()) : 0.0D;
            double progress = charging ? ForgeAssembly.chargeProgress(time, tile.startTick(), tile.duration()) : 0.0D;
            double lead = charging ? ForgeAssembly.chargeLead(progress, tile.chargePermille()) : 0.0D;
            int tierRgb = (charging ? tile.tier() : tile.doneTier()).color() & 0xFFFFFF;

            if (tile.isFormed()) {
                renderFormed(tile, time, charging, lead, tierRgb);
            }
            renderPreview(tile, time);
            renderWork(tile, time, charging, lead);
            if (tile.pylonCount() > 0 && !charging) {
                renderIdle(tile, time, tierRgb);
            }
            if (charging) {
                renderCharge(tile, time, chargingTime, lead, tierRgb);
            }
            renderAfterglow(tile, time);
            if (tile.beginClientFxTick(world.getTotalWorldTime())) {
                spawnParticles(tile, world);
            }
        } finally {
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    // ------------------------------------------------------------------ GL state helpers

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

    private static void beginEffects() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void glow(ResourceLocation texture) {
        beginEffects();
        GL11.glEnable(GL11.GL_BLEND);
        StarFx.beginGlow();
        StarFx.bind(texture);
    }

    private static void dark(ResourceLocation texture) {
        beginEffects();
        GL11.glEnable(GL11.GL_BLEND);
        StarFx.beginDark();
        StarFx.bind(texture);
    }

    // ------------------------------------------------------------------ assembled forge

    private static void renderFormed(TileEntityStarForge tile, double time, boolean charging, double lead,
        int tierRgb) {
        World world = tile.getWorldObj();
        int light = world.getLightBrightnessForSkyBlocks(tile.xCoord, tile.yCoord + 1, tile.zCoord, 0);
        double since = time - tile.formedAt();
        boolean anim = StarRender.anim();
        int glowTint = ForgeAssembly.glowColour(tierRgb, time, charging, tile.doneTick());

        beginModels();
        model("star_forge/base", glowTint, light);
        int pylons = tile.pylons();
        for (int corner = 0; corner < 4; corner++) {
            if ((pylons & 1 << corner) == 0) {
                continue;
            }
            int[] point = StarForgeRules.CORNERS[corner];
            double tx = point[0] < 0 ? -0.75D : 1.75D;
            double tz = point[1] < 0 ? -0.75D : 1.75D;
            double yaw = Math.toDegrees(ForgeAssembly.armYawRadians(corner));
            double pitch = ForgeAssembly.armPitchDegrees(since, charging, tile.chargePermille(), time, corner, anim);
            GL11.glPushMatrix();
            GL11.glTranslated(tx, 0.6875D, tz);
            GL11.glRotated(yaw, 0.0D, 1.0D, 0.0D);
            GL11.glRotated(-pitch, 1.0D, 0.0D, 0.0D);
            GL11.glTranslated(-0.5D, 0.0D, -0.5D);
            model("star_forge/arm", glowTint, light);
            GL11.glPopMatrix();
        }

        if (ForgeAssembly.formationShockwaveActive(since, anim)) {
            for (int i = 0; i < 2; i++) {
                double t = ForgeAssembly.formationShockwaveT(since, i);
                if (t >= 0.0D && t <= 1.0D) {
                    glow(StarFx.SHOCKWAVE);
                    StarFx.flat(
                        0.5D,
                        0.25D,
                        0.5D,
                        (float) ForgeAssembly.formationShockwaveRadius(t),
                        BUILD_GLOW,
                        (float) ForgeAssembly.formationShockwaveAlpha(t),
                        0.0F,
                        0.0F);
                }
            }
        }

        double unfold = ForgeAssembly.ringUnfold(since, anim);
        if (unfold > 0.01D) {
            double ringYaw = ForgeAssembly.ringYRotation(time, charging, lead, anim);
            double ringTilt = ForgeAssembly.ringXTilt(time, anim);
            beginModels();
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, ForgeAssembly.FOCUS_Y, 0.5D);
            GL11.glScaled(unfold, unfold, unfold);
            GL11.glRotated(ringYaw, 0.0D, 1.0D, 0.0D);
            GL11.glRotated(ringTilt, 1.0D, 0.0D, 0.0D);
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            model("star_forge/ring", glowTint, 0xF000F0);
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, ForgeAssembly.FOCUS_Y, 0.5D);
            float secondScale = (float) ForgeAssembly.ringSecondScale(unfold);
            GL11.glScaled(secondScale, secondScale, secondScale);
            GL11.glRotated(-ringYaw * 1.4D, 0.0D, 1.0D, 0.0D);
            GL11.glRotated(58.0D, 1.0D, 0.0D, 0.0D);
            GL11.glTranslated(-0.5D, -0.5D, -0.5D);
            model("star_forge/ring", glowTint, 0xF000F0);
            GL11.glPopMatrix();

            int orbs = ForgeAssembly.upgradeOrbCount(tile.overclock(), tile.regulator());
            if (orbs > 0) {
                glow(StarFx.GLOW);
                for (int i = 0; i < orbs; i++) {
                    double angle = ForgeAssembly.upgradeOrbAngle(time, charging, lead, anim, i, orbs);
                    double radius = 1.05D * unfold;
                    double ox = 0.5D + Math.cos(angle) * radius;
                    double oz = 0.5D + Math.sin(angle) * radius;
                    double oy = ForgeAssembly.upgradeOrbY(angle, i);
                    float orbRadius = (float) ForgeAssembly.upgradeOrbRadius(charging, time, i, anim);
                    int orbColor = i < tile.overclock() ? ORB_OVERCLOCK : ORB_REGULATOR;
                    StarFx.billboard(ox, oy, oz, orbRadius, orbColor, 0.55F, 0.0F);
                    StarFx.billboard(ox, oy, oz, 0.11F, 0xFFFFFF, 0.95F, 0.0F);
                }
            }
        }
    }

    // ------------------------------------------------------------------ work item

    private static void renderWork(TileEntityStarForge tile, double time, boolean charging, double lead) {
        ItemStack work = tile.getStackInSlot(StarForgeRules.SLOT_WORK);
        ItemStack output = tile.getStackInSlot(StarForgeRules.SLOT_OUTPUT);
        ItemStack shown = work != null && work.stackSize > 0 ? work : output;
        if (shown == null || shown.stackSize <= 0 || shown.getItem() == null) {
            return;
        }
        double y = ForgeAssembly.workItemY(charging, lead) + ForgeAssembly.workItemBob(time, StarRender.anim());
        double spin = ForgeAssembly.workItemSpin(time, charging, lead, StarRender.anim());
        StarRender.drawItem(shown, 0.5D, y, 0.5D, (float) spin, 0.5F);
    }

    // ------------------------------------------------------------------ idle glows

    private static void renderIdle(TileEntityStarForge tile, double time, int tierRgb) {
        boolean anim = StarRender.anim();
        double since = time - tile.formedAt();
        glow(StarFx.GLOW);
        int pylons = tile.pylons();
        for (int corner = 0; corner < 4; corner++) {
            if ((pylons & 1 << corner) == 0) {
                continue;
            }
            ForgeAssembly.tip(tile.isFormed(), corner, since, false, tile.chargePermille(), time, anim, TIP);
            double pulse = ForgeAssembly.idlePylonPulse(time, corner);
            StarFx.billboard(
                TIP[0],
                TIP[1],
                TIP[2],
                (float) (0.18D + 0.05D * pulse),
                tierRgb,
                (float) (0.35D + 0.2D * pulse),
                0.0F);
        }
        if (tile.isFormed()) {
            StarFx.billboard(
                0.5D,
                ForgeAssembly.FOCUS_Y,
                0.5D,
                (float) ForgeAssembly.idleFocusRadius(time),
                BUILD_GLOW,
                (float) ForgeAssembly.idleFocusAlpha(time),
                0.0F);
            StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, 0.07F, 0xFFFFFF, 0.8F, 0.0F);
        }
    }

    // ------------------------------------------------------------------ charge

    private static void renderCharge(TileEntityStarForge tile, double time, double chargingTime, double lead,
        int tierRgb) {
        boolean anim = StarRender.anim();
        double since = time - tile.formedAt();
        double remaining = tile.duration() - chargingTime;
        ForgeRecipe.Event event = tile.event();
        int color = tierRgb;
        float scroll = anim ? (float) (-AssemblyMath.wrap(time) * 0.15D) : 0.0F;
        int pylons = tile.pylons();
        if (anim) {
            for (int corner = 0; corner < 4; corner++) {
                if ((pylons & 1 << corner) == 0) {
                    continue;
                }
                ForgeAssembly.tip(tile.isFormed(), corner, since, true, tile.chargePermille(), time, anim, TIP);
                float pulse = 0.8F + 0.2F * (float) Math.sin(time * 1.7D + corner * 2.1D);
                float width = 0.09F + 0.06F * (float) lead;
                glow(StarFx.LASER);
                StarFx.ribbon(
                    TIP[0],
                    TIP[1],
                    TIP[2],
                    0.5D,
                    ForgeAssembly.FOCUS_Y,
                    0.5D,
                    width,
                    width * 0.6F,
                    AssemblyMath.mix(color, 0xFFFFFF, 0.35F),
                    0.95F * pulse,
                    0xFFFFFF,
                    0.9F * pulse,
                    scroll,
                    scroll + 2.0F);
                if (tile.isFormed()) {
                    arcs(TIP[0], TIP[1], TIP[2], corner, lead, color, time);
                }
            }
            if (tile.isFormed()) {
                for (int i = 0; i < 3; i++) {
                    double angle = Math.PI * 2.0D * (i / 3.0D) + Math.floor(time / 6.0D) * 1.3D;
                    double sx = 0.5D + Math.cos(angle) * 0.36D;
                    double sz = 0.5D + Math.sin(angle) * 0.36D;
                    arcs(sx, 0.56D, sz, 4 + i, lead, color, time);
                }
            }
        }
        for (int corner = 0; corner < 4; corner++) {
            if ((pylons & 1 << corner) == 0) {
                continue;
            }
            ForgeAssembly.tip(tile.isFormed(), corner, since, true, tile.chargePermille(), time, anim, TIP);
            float pulse = 0.8F + 0.2F * (float) Math.sin(time * 1.7D + corner * 2.1D);
            float width = 0.09F + 0.06F * (float) lead;
            glow(StarFx.GLOW);
            if (anim) {
                StarFx.ribbon(
                    TIP[0],
                    TIP[1],
                    TIP[2],
                    0.5D,
                    ForgeAssembly.FOCUS_Y,
                    0.5D,
                    width * 4.0F,
                    width * 3.0F,
                    color,
                    0.25F * pulse,
                    color,
                    0.35F * pulse,
                    0.0D,
                    1.0D);
            }
            StarFx.billboard(TIP[0], TIP[1], TIP[2], 0.3F * pulse, color, 0.8F, 0.0F);
        }

        double charge = ForgeAssembly.chargeOrbRadius(lead);
        float plasmaScroll = anim ? (float) (AssemblyMath.wrap(time) * 0.05D) : 0.0F;
        if (event == ForgeRecipe.Event.SUPERNOVA && remaining < 14.0D) {
            charge *= ForgeAssembly.supernovaFactor(remaining);
            color = AssemblyMath.mix(color, 0xFFFFFF, (float) ForgeAssembly.supernovaSpike(remaining));
        }
        if (event == ForgeRecipe.Event.COLLAPSE && remaining < 32.0D) {
            renderCollapse(time, Math.max(0.0D, remaining) / 32.0D, color);
        } else {
            glow(StarFx.GLOW);
            StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, (float) (charge * 3.2D), color, 0.35F, 0.0F);
            glow(StarFx.PLASMA);
            StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, (float) (charge * 1.4D), color, 0.95F, plasmaScroll);
            StarFx.billboard(
                0.5D,
                ForgeAssembly.FOCUS_Y,
                0.5D,
                (float) (charge * 1.15D),
                AssemblyMath.mix(color, 0xFFFFFF, 0.4F),
                0.8F,
                -plasmaScroll * 1.7F);
            glow(StarFx.GLOW);
            StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, (float) (charge * 0.9D), 0xFFFFFF, 0.9F, 0.0F);
            if (tile.tier() == SccTier.NEUTRON_STAR || event == ForgeRecipe.Event.SUPERNOVA) {
                double pulse = Math.pow(Math.abs(Math.sin(time * Math.PI / 8.0D)), 8.0D);
                StarFx.billboard(
                    0.5D,
                    ForgeAssembly.FOCUS_Y,
                    0.5D,
                    (float) (charge * 4.5D),
                    15135999,
                    (float) (0.3D * pulse),
                    0.0F);
            }
        }
    }

    private static void arcs(double startX, double startY, double startZ, int seed, double lead, int tierRgb,
        double time) {
        long tick = (long) (time / 2.0D);
        int count = lead > 0.66D ? 2 : 1;
        double dx = 0.5D - startX;
        double dy = ForgeAssembly.FOCUS_Y - startY;
        double dz = 0.5D - startZ;
        for (int sub = 0; sub < count; sub++) {
            ARC_RANDOM.setSeed(tick * 7919L + seed * 104729L + sub * 31L);
            if (ARC_RANDOM.nextFloat() > 0.45F + 0.5F * lead) {
                continue;
            }
            double fraction = time / 2.0D - tick;
            float alpha = (float) (1.0D - fraction) * (0.7F + 0.3F * (float) lead);
            double sideX = dy * 0.0D - dz * 1.0D;
            double sideY = dz * 0.0D - dx * 0.0D;
            double sideZ = dx * 1.0D - dy * 0.0D;
            double sideLenSq = sideX * sideX + sideY * sideY + sideZ * sideZ;
            if (sideLenSq < 1.0E-6D) {
                sideX = 1.0D;
                sideY = 0.0D;
                sideZ = 0.0D;
                sideLenSq = 1.0D;
            }
            double sideInv = 1.0D / Math.sqrt(sideLenSq);
            sideX *= sideInv;
            sideY *= sideInv;
            sideZ *= sideInv;
            double upX = dy * sideZ - dz * sideY;
            double upY = dz * sideX - dx * sideZ;
            double upZ = dx * sideY - dy * sideX;
            double upInv = 1.0D / Math.sqrt(upX * upX + upY * upY + upZ * upZ);
            upX *= upInv;
            upY *= upInv;
            upZ *= upInv;
            double wobble = 0.06D + 0.12D * lead;
            glow(StarFx.LASER);
            double prevX = startX;
            double prevY = startY;
            double prevZ = startZ;
            int segments = 6;
            for (int i = 1; i <= segments; i++) {
                double t = (double) i / segments;
                double px = startX + dx * t;
                double py = startY + dy * t;
                double pz = startZ + dz * t;
                if (i < segments) {
                    double offset = wobble * Math.sin(t * Math.PI);
                    double r1 = ARC_RANDOM.nextDouble() * 2.0D - 1.0D;
                    double r2 = ARC_RANDOM.nextDouble() * 2.0D - 1.0D;
                    px += sideX * r1 * offset + upX * r2 * offset;
                    py += sideY * r1 * offset + upY * r2 * offset;
                    pz += sideZ * r1 * offset + upZ * r2 * offset;
                }
                StarFx.ribbon(
                    prevX,
                    prevY,
                    prevZ,
                    px,
                    py,
                    pz,
                    0.05F,
                    0.05F,
                    AssemblyMath.mix(tierRgb, 0xFFFFFF, 0.6F),
                    alpha,
                    0xFFFFFF,
                    alpha,
                    0.0D,
                    1.0D);
                prevX = px;
                prevY = py;
                prevZ = pz;
            }
        }
    }

    // ------------------------------------------------------------------ collapse and afterglow

    private static void renderCollapse(double time, double remainingFraction, int tierRgb) {
        double played = 1.0D - remainingFraction;
        float flash = (float) Math.max(0.0D, 1.0D - played * 1.4D);
        glow(StarFx.GLOW);
        StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, (float) (0.9D * flash + 0.1D), tierRgb, 0.6F * flash, 0.0F);
        StarFx.billboard(
            0.5D,
            ForgeAssembly.FOCUS_Y,
            0.5D,
            (float) (0.9D + 0.5D * played),
            COLLAPSE_GLOW,
            (float) (0.35D * played),
            0.0F);
        double radius = ForgeAssembly.collapseHoleRadius(remainingFraction);
        if (radius < 0.02D) {
            return;
        }
        double animTime = ForgeAssembly.collapseAnimTime(remainingFraction, StarRender.anim());
        int frame = ForgeAssembly.collapseFrame(animTime);
        float blend = ForgeAssembly.collapseFrameBlend(animTime);
        float alpha = (float) ForgeAssembly.collapseHoleAlpha(remainingFraction);
        dark(StarFx.BLACK_HOLE);
        drawHole(radius, frame, alpha);
        if (blend > 0.01F) {
            drawHole(radius, (frame + 1) % 32, alpha * blend);
        }
    }

    private static void drawHole(double radius, int frame, float alpha) {
        float minV = frame / 32.0F;
        float maxV = (frame + 1) / 32.0F;
        StarFx.billboardRect(
            0.5D,
            ForgeAssembly.FOCUS_Y,
            0.5D,
            (float) radius,
            (float) (radius / 2.0D),
            0xFFFFFF,
            alpha,
            0.14F,
            minV,
            maxV);
    }

    private static void renderAfterglow(TileEntityStarForge tile, double time) {
        double dt = time - tile.doneTick();
        if (!ForgeAssembly.afterglowActive(time, tile.doneTick(), StarRender.anim())) {
            return;
        }
        int baseColor = tile.doneTier()
            .color() & 0xFFFFFF;
        ForgeRecipe.Event event = tile.doneEvent();
        int eventId = event == ForgeRecipe.Event.SUPERNOVA ? ForgeAssembly.EVENT_SUPERNOVA
            : (event == ForgeRecipe.Event.COLLAPSE ? ForgeAssembly.EVENT_COLLAPSE : ForgeAssembly.EVENT_NORMAL);
        if (dt < 10.0D) {
            float fade = (float) ForgeAssembly.afterglowFlashAlpha(dt);
            float radius = (float) ForgeAssembly.afterglowFlashRadius(dt, eventId);
            int color = event == ForgeRecipe.Event.COLLAPSE ? COLLAPSE_GLOW
                : AssemblyMath.mix(baseColor, 0xFFFFFF, 0.6F);
            glow(StarFx.GLOW);
            StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, radius, color, fade, 0.0F);
        }
        if (event != ForgeRecipe.Event.NORMAL) {
            float radius = (float) ForgeAssembly.afterglowShockRadius(dt);
            float alpha = ForgeAssembly.afterglowShockAlpha(dt);
            if (event == ForgeRecipe.Event.SUPERNOVA) {
                glow(StarFx.SHOCKWAVE);
                StarFx.flat(0.5D, ForgeAssembly.FOCUS_Y - 0.4D, 0.5D, radius, SUPERNOVA_RING, alpha, 0.0F, 0.0F);
                StarFx.flat(
                    0.5D,
                    ForgeAssembly.FOCUS_Y - 0.4D,
                    0.5D,
                    radius * 0.7F,
                    baseColor,
                    alpha * 0.6F,
                    (float) (dt * 0.02D),
                    0.0F);
                StarFx.billboard(0.5D, ForgeAssembly.FOCUS_Y, 0.5D, radius * 0.6F, 0xFFFFFF, alpha * 0.5F, 0.0F);
            } else {
                dark(StarFx.SHOCKWAVE);
                StarFx.flat(0.5D, ForgeAssembly.FOCUS_Y - 0.4D, 0.5D, radius, COLLAPSE_DARK, alpha * 0.8F, 0.0F, 0.0F);
                glow(StarFx.SHOCKWAVE);
                StarFx.flat(
                    0.5D,
                    ForgeAssembly.FOCUS_Y - 0.38D,
                    0.5D,
                    radius * 1.02F,
                    COLLAPSE_GLOW,
                    alpha * 0.5F,
                    0.0F,
                    0.0F);
            }
        }
    }

    // ------------------------------------------------------------------ preview

    private static void renderPreview(TileEntityStarForge tile, double time) {
        World world = tile.getWorldObj();
        if (world == null
            || !StarRender.playerNear(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D, 256.0D)) {
            return;
        }
        Item frameItem = Item.getItemFromBlock(ForgeBlocks.STAR_FORGE_FRAME);
        Item pylonItem = Item.getItemFromBlock(ForgeBlocks.FOCUS_PYLON);
        if (!StarRender.playerHolds(frameItem, pylonItem)) {
            return;
        }
        float alpha = ForgeAssembly.previewAlpha(time);
        double[] frameBox = { 0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D };
        double[] pylonBox = { 2.0D / 16.0D, 0.0D, 2.0D / 16.0D, 14.0D / 16.0D, 1.0D, 14.0D / 16.0D };
        for (int dx = -1; dx <= 1 && !tile.isFormed(); dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int bx = tile.xCoord + dx;
                int bz = tile.zCoord + dz;
                if (!world.blockExists(bx, tile.yCoord, bz)) {
                    continue;
                }
                Block block = world.getBlock(bx, tile.yCoord, bz);
                if (block instanceof BlockStarForgeFrame) {
                    continue;
                }
                if (block != null && (block == Blocks.air || block.isReplaceable(world, bx, tile.yCoord, bz))) {
                    StarRender.ghost("star_forge_frame", dx, 0.0D, dz, alpha, frameBox);
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            int cx = tile.xCoord + StarForgeRules.CORNERS[i][0];
            int cz = tile.zCoord + StarForgeRules.CORNERS[i][1];
            int fy = tile.yCoord;
            int py = tile.yCoord + 1;
            if (!world.blockExists(cx, fy, cz) || !world.blockExists(cx, py, cz)) {
                continue;
            }
            if (!(world.getBlock(cx, fy, cz) instanceof BlockStarForgeFrame)) {
                continue;
            }
            Block above = world.getBlock(cx, py, cz);
            if (above instanceof BlockFocusPylon) {
                continue;
            }
            if (above != null && (above == Blocks.air || above.isReplaceable(world, cx, py, cz))) {
                StarRender.ghost(
                    "focus_pylon",
                    StarForgeRules.CORNERS[i][0],
                    1.0D,
                    StarForgeRules.CORNERS[i][1],
                    alpha * 0.8F,
                    pylonBox);
            }
        }
    }

    // ------------------------------------------------------------------ client particles

    private static void spawnParticles(TileEntityStarForge tile, World world) {
        if (!world.isRemote || !StarRender.anim() || tile.phase() != TileEntityStarForge.Phase.CHARGE) {
            return;
        }
        if (!StarRender.playerNear(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D, 2304.0D)) {
            return;
        }
        long gameTime = world.getTotalWorldTime();
        double focusX = tile.xCoord + 0.5D;
        double focusY = tile.yCoord + ForgeAssembly.FOCUS_Y;
        double focusZ = tile.zCoord + 0.5D;
        int rgb = tile.tier()
            .color() & 0xFFFFFF;
        double red = (rgb >> 16 & 0xFF) / 255.0D;
        double green = (rgb >> 8 & 0xFF) / 255.0D;
        double blue = (rgb & 0xFF) / 255.0D;
        int pylons = tile.pylons();
        double since = gameTime - tile.formedAt();
        for (int corner = 0; corner < 4; corner++) {
            if ((pylons & 1 << corner) == 0 || world.rand.nextInt(3) != 0) {
                continue;
            }
            ForgeAssembly
                .tip(tile.isFormed(), corner, since, true, tile.chargePermille(), gameTime, StarRender.anim(), TIP);
            world.spawnParticle(
                "reddust",
                tile.xCoord + TIP[0],
                tile.yCoord + TIP[1],
                tile.zCoord + TIP[2],
                red,
                green,
                blue);
        }
        double remaining = tile.duration() - (gameTime - tile.startTick());
        ForgeRecipe.Event event = tile.event();
        if (event == ForgeRecipe.Event.COLLAPSE && remaining < 36.0D) {
            for (int i = 0; i < 4; i++) {
                double angle = world.rand.nextDouble() * Math.PI * 2.0D;
                double distance = 2.5D + world.rand.nextDouble() * 2.0D;
                double px = focusX + Math.cos(angle) * distance;
                double py = focusY + (world.rand.nextDouble() - 0.5D) * 1.5D;
                double pz = focusZ + Math.sin(angle) * distance;
                world.spawnParticle(
                    "portal",
                    px,
                    py,
                    pz,
                    (focusX - px) * 0.05D,
                    (focusY - py) * 0.05D,
                    (focusZ - pz) * 0.05D);
            }
        }
        if (event == ForgeRecipe.Event.SUPERNOVA && remaining < 14.0D && world.rand.nextBoolean()) {
            world.spawnParticle(
                "instantSpell",
                focusX,
                focusY,
                focusZ,
                (world.rand.nextDouble() - 0.5D) * 0.2D,
                (world.rand.nextDouble() - 0.5D) * 0.2D,
                (world.rand.nextDouble() - 0.5D) * 0.2D);
        }
    }
}
