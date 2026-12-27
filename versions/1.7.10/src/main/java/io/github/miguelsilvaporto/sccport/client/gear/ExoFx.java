/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Exo armour aura and thrusters adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/ExoFx.java. Particles go through the common sparks package. 1.7.10 has no
 * ArmorStand, so the armour-stand aura branch of the original has no equivalent here.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;

/**
 * Per-tier Exo chestplate effects: an aura around every nearby player (and not the local
 * player in first person) and thruster particles while moving fast or gliding. Nothing is
 * cached: when no chestplate is worn no particle is spawned and no memory is kept.
 */
@SideOnly(Side.CLIENT)
public final class ExoFx {

    private ExoFx() {}

    public static void tick(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null || mc.isGamePaused()) {
            return;
        }
        Entity view = mc.renderViewEntity;
        if (view == null) {
            return;
        }
        World world = mc.theWorld;
        double camX = view.posX;
        double camY = view.posY + view.getEyeHeight();
        double camZ = view.posZ;
        boolean firstPersonSelf = mc.gameSettings != null && mc.gameSettings.thirdPersonView == 0;
        List<?> players = world.playerEntities;
        for (int i = 0; i < players.size(); i++) {
            Object value = players.get(i);
            if (!(value instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) value;
            if (player.isInvisible() || player == mc.thePlayer && firstPersonSelf) {
                continue;
            }
            double dx = player.posX - camX;
            double dy = player.boundingBox.minY - camY;
            double dz = player.posZ - camZ;
            if (dx * dx + dy * dy + dz * dz > ExoFxRules.EFFECT_RANGE_SQ) {
                continue;
            }
            ItemStack chest = player.inventory != null && player.inventory.armorInventory.length > 2
                ? player.inventory.armorInventory[2]
                : null;
            if (chest == null || !(chest.getItem() instanceof StellarExoItem)) {
                continue;
            }
            int tier = ExoFxRules.clampTier(StellarGear.tier(chest));
            double yaw = Math.toRadians(player.renderYawOffset);
            double[] forward = { Math.sin(yaw), 0.0D, -Math.cos(yaw) };
            double[] side = { -Math.cos(yaw), 0.0D, -Math.sin(yaw) };
            double crouch = player.isSneaking() ? 0.2D : 0.0D;
            double[] base = { player.posX, player.boundingBox.minY - crouch, player.posZ };
            aura(world, tier, base, forward, side);
            double horizontalSpeedSq = player.motionX * player.motionX + player.motionZ * player.motionZ;
            boolean wingsGlide = player.capabilities != null && player.capabilities.isFlying
                && StellarGear.wingsElytra(chest);
            if (ExoFxRules.thrustersActive(
                player.isInWater(),
                horizontalSpeedSq,
                player.isSprinting(),
                player.capabilities != null && player.capabilities.isFlying,
                wingsGlide)) {
                thrusters(world, tier, base, forward, side);
            }
        }
    }

    private static void aura(World world, int tier, double[] base, double[] forward, double[] side) {
        if (tier <= 0) {
            return;
        }
        if (!ExoFxRules.auraEmits(tier, world.rand.nextInt(ExoFxRules.auraChanceDenominator(tier)))) {
            return;
        }
        double[] point = new double[3];
        double vx = 0.0D;
        double vy = 0.0D;
        double vz = 0.0D;
        SparkKind kind;
        switch (tier) {
            case 1: {
                ExoFxRules
                    .auraTier1(base, world.rand.nextDouble(), world.rand.nextDouble(), world.rand.nextDouble(), point);
                kind = world.rand.nextInt(4) == 0 ? SparkKind.FLAME : SparkKind.DUST;
                vy = 0.025D;
                break;
            }
            case 2: {
                double sign = world.rand.nextBoolean() ? 1.0D : -1.0D;
                ExoFxRules
                    .auraTier2(base, forward, side, sign, world.rand.nextDouble(), world.rand.nextDouble(), point);
                kind = world.rand.nextInt(3) == 0 ? SparkKind.END_ROD : SparkKind.DUST;
                vy = 0.01D;
                break;
            }
            case 3: {
                double sign = world.rand.nextBoolean() ? 1.0D : -1.0D;
                boolean sideBranch = world.rand.nextBoolean();
                ExoFxRules.auraTier3(
                    base,
                    forward,
                    side,
                    sign,
                    sideBranch,
                    world.rand.nextDouble(),
                    world.rand.nextDouble(),
                    point);
                kind = world.rand.nextBoolean() ? SparkKind.ELECTRIC_SPARK : SparkKind.DUST;
                break;
            }
            case 4: {
                double sign = world.rand.nextBoolean() ? 1.0D : -1.0D;
                boolean topBranch = world.rand.nextBoolean();
                ExoFxRules.auraTier4(
                    base,
                    side,
                    sign,
                    topBranch,
                    world.rand.nextDouble(),
                    world.rand.nextDouble(),
                    world.rand.nextDouble(),
                    point);
                kind = world.rand.nextInt(3) == 0 ? SparkKind.REVERSE_PORTAL : SparkKind.DUST;
                vy = 0.01D;
                break;
            }
            case 5: {
                ExoFxRules.auraTier5(base, forward, point);
                double[] velocity = new double[3];
                ExoFxRules.portalVelocity(
                    world.rand.nextDouble(),
                    world.rand.nextDouble(),
                    world.rand.nextDouble(),
                    velocity);
                spawn(world, SparkKind.PORTAL, point, velocity, 0xFFFFFF, 1.0F);
                return;
            }
            default:
                return;
        }
        if (kind == SparkKind.DUST) {
            SparkClient.dust(
                world,
                point[0],
                point[1],
                point[2],
                vx,
                vy,
                vz,
                ExoFxRules.glowColor(tier),
                ExoFxRules.auraDustSize(tier));
        } else if (kind == SparkKind.FLAME) {
            // SMALL_FLAME: half the size of a flame.
            SparkClient.flame(world, point[0], point[1], point[2], vx, vy, vz, 0.5F, false);
        } else {
            spawn(world, kind, point, new double[] { vx, vy, vz }, 0xFFFFFF, 1.0F);
        }
    }

    private static void thrusters(World world, int tier, double[] base, double[] forward, double[] side) {
        SparkKind flame = ExoFxRules.thrusterSoulFlame(tier) ? SparkKind.SOUL_FIRE_FLAME : SparkKind.FLAME;
        for (int s = -1; s <= 1; s += 2) {
            double[] point = new double[3];
            ExoFxRules.thrusterPoint(base, forward, side, s, point);
            double[] velocity = new double[3];
            ExoFxRules.thrusterVelocity(forward, world.rand.nextDouble(), velocity);
            if (tier == 5 && world.rand.nextBoolean()) {
                SparkClient.dust(
                    world,
                    point[0],
                    point[1],
                    point[2],
                    velocity[0],
                    velocity[1],
                    velocity[2],
                    ExoFxRules.glowColor(5),
                    0.7F);
            } else {
                spawn(world, flame, point, velocity, 0xFFFFFF, 1.0F);
            }
            if (world.rand.nextInt(3) == 0) {
                SparkClient.dust(
                    world,
                    point[0],
                    point[1] - 0.1D,
                    point[2],
                    velocity[0],
                    velocity[1],
                    velocity[2],
                    ExoFxRules.glowColor(tier),
                    0.6F);
            }
        }
    }

    private static void spawn(World world, SparkKind kind, double[] point, double[] velocity, int rgb, float size) {
        SparkClient.spawn(world, kind, point[0], point[1], point[2], velocity[0], velocity[1], velocity[2], rgb, size);
    }
}
