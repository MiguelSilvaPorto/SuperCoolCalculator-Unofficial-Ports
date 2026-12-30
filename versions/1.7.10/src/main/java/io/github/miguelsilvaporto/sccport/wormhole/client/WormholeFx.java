/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wormhole textures and particles adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/WormholeFx.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityPortalFX;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeColors;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeMod;
import io.github.miguelsilvaporto.sccport.wormhole.WormholePortalEntity;

@SideOnly(Side.CLIENT)
public final class WormholeFx {

    private static final int PARTICLE = 15093247;
    private static final ResourceLocation[] TUNNELS = new ResourceLocation[WormholeColors.COUNT];
    private static final ResourceLocation[] CRACKS = new ResourceLocation[WormholeColors.COUNT];

    static {
        for (int i = 0; i < WormholeColors.COUNT; i++) {
            TUNNELS[i] = tex("wormhole_tunnel", i);
            CRACKS[i] = tex("wormhole_crack", i);
        }
    }

    private WormholeFx() {}

    private static ResourceLocation tex(String base, int color) {
        int index = WormholeColors.clamp(color);
        String suffix = index == 0 ? "" : "_" + WormholeColors.NAMES[index];
        return new ResourceLocation(WormholeMod.MODID, "textures/effect/" + base + suffix + ".png");
    }

    public static ResourceLocation tunnel(int color) {
        return TUNNELS[WormholeColors.clamp(color)];
    }

    public static ResourceLocation crack(int color) {
        return CRACKS[WormholeColors.clamp(color)];
    }

    /** The two particles a running gate emits every tick; colored unless classic. */
    public static void gateParticles(World world, int x, int y, int z, Random random, int color) {
        if (world == null || random == null) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            addPortal(
                world,
                x + 0.5D,
                y + 1.6D,
                z + 0.5D,
                (random.nextDouble() - 0.5D) * 1.4D,
                (random.nextDouble() - 0.5D) * 1.2D,
                (random.nextDouble() - 0.5D) * 1.4D,
                color,
                random);
        }
    }

    /** Adds one colored portal particle, respecting the vanilla particle setting. */
    public static void addPortal(World world, double x, double y, double z, double vx, double vy, double vz, int color,
        Random random) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.gameSettings == null || minecraft.effectRenderer == null || world == null) {
            return;
        }
        int setting = minecraft.gameSettings.particleSetting;
        if (setting >= 2 || (setting == 1 && random != null && random.nextInt(3) != 0)) {
            return;
        }
        EntityPortalFX fx = new EntityPortalFX(world, x, y, z, vx, vy, vz);
        applyColor(fx, color, random);
        minecraft.effectRenderer.addEffect(fx);
    }

    private static void applyColor(EntityFX fx, int color, Random random) {
        if (fx == null || color == 0) {
            return;
        }
        int rgb = WormholeColors.shift(PARTICLE, WormholeColors.CRACK_REF, color);
        float brightness = 0.55F + (random == null ? 0.5F : random.nextFloat() * 0.45F);
        fx.setRBGColorF(
            (rgb >> 16 & 0xFF) / 255.0F * brightness,
            (rgb >> 8 & 0xFF) / 255.0F * brightness,
            (rgb & 0xFF) / 255.0F * brightness);
    }

    /** Client tick effects of a pocket rift. */
    public static void portalTick(WormholePortalEntity portal) {
        if (portal == null || portal.worldObj == null) {
            return;
        }
        World world = portal.worldObj;
        Random random = world.rand;
        double x = portal.posX;
        double y = portal.posY + 1.1D;
        double z = portal.posZ;
        int color = portal.portalColor();
        if (portal.closing() && portal.clientClosingSince < 0) {
            portal.clientClosingSince = portal.ticksExisted;
        }
        if (portal.ticksExisted == 1) {
            for (int i = 0; i < 40; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double vx = Math.cos(angle) * 0.25D;
                double vy = (random.nextDouble() - 0.5D) * 0.2D;
                double vz = Math.sin(angle) * 0.25D;
                if (color == 0) {
                    SparkClient.spawn(world, SparkKind.REVERSE_PORTAL, x, y, z, vx, vy, vz, 0xFFFFFF, 1.0F);
                } else {
                    addPortal(world, x, y, z, vx, vy, vz, color, random);
                }
            }
            world.playSound(x, y, z, SccSoundEvents.WORMHOLE_JUMP, 0.9F, 0.7F, false);
            world.playSound(x, y, z, SccSoundEvents.BEACON_ACTIVATE, 0.6F, 1.6F, false);
        }
        if (portal.clientClosingSince < 0) {
            for (int i = 0; i < 4; i++) {
                double vx = (random.nextDouble() - 0.5D) * 2.6D;
                double vy = (random.nextDouble() - 0.5D) * 2.2D;
                double vz = (random.nextDouble() - 0.5D) * 2.6D;
                addPortal(world, x, y, z, vx, vy, vz, color, random);
            }
            if (random.nextInt(3) == 0) {
                SparkClient.spawn(
                    world,
                    SparkKind.ELECTRIC_SPARK,
                    x + (random.nextDouble() - 0.5D) * 0.6D,
                    y + (random.nextDouble() - 0.5D) * 2.0D,
                    z + (random.nextDouble() - 0.5D) * 0.6D,
                    (random.nextDouble() - 0.5D) * 0.2D,
                    (random.nextDouble() - 0.3D) * 0.1D,
                    (random.nextDouble() - 0.5D) * 0.2D,
                    0xFFFFFF,
                    1.0F);
            }
        }
    }
}
