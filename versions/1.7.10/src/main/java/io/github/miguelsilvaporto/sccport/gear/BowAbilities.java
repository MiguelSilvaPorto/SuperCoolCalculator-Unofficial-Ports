package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Stellar Bow firing adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * BowAbilities.java: plasma arrow, Ember Shot, Solar Volley, Plasma Bolt,
 * Gravity Arrow, Seeking Star and Power module.
 */
public final class BowAbilities {

    private BowAbilities() {}

    public static final float VOLLEY_ANGLE = 8.0F;
    public static final double VOLLEY_DAMAGE = 0.6D;
    public static final float BOLT_SPEED = 4.5F;
    public static final double GRAVITY_RADIUS = 5.0D;
    private static final Map<UUID, Long> GRAVITY_READY = new HashMap<UUID, Long>();

    public static void resetCooldowns(UUID uuid) {
        GRAVITY_READY.remove(uuid);
    }

    public static boolean gravityReady(EntityPlayer player) {
        Long ready = GRAVITY_READY.get(player.getUniqueID());
        return ready == null || ready <= player.worldObj.getTotalWorldTime();
    }

    public static void fire(World world, EntityPlayer player, ItemStack bow, float power) {
        if (world == null || player == null || bow == null || world.isRemote) {
            return;
        }
        if (!StellarGear.use(bow, StellarGear.FE_ARROW, player)) {
            return;
        }
        int tier = StellarGear.tier(bow);
        boolean full = power >= 1.0F;
        boolean ember = StellarGear.active(bow, GearEffect.EMBER_SHOT)
            && StellarGear.use(bow, StellarGear.FE_EMBER_SHOT, player);
        boolean bolt = full && StellarGear.active(bow, GearEffect.PLASMA_BOLT)
            && StellarGear.use(bow, StellarGear.FE_BOLT, player);
        boolean gravity = full && StellarGear.active(bow, GearEffect.GRAVITY_ARROW)
            && gravityReady(player)
            && StellarGear.use(bow, StellarGear.FE_GRAVITY_ARROW, player);
        boolean volley = full && StellarGear.active(bow, GearEffect.SOLAR_VOLLEY)
            && StellarGear.use(bow, StellarGear.FE_VOLLEY, player);
        boolean seek = full && StellarGear.active(bow, GearEffect.SEEKING_STAR)
            && StellarGear.bowTargets(bow) != 3
            && StellarGear.use(bow, StellarGear.FE_SEEK, player);
        int mode = (bolt ? 1 : 0) | (gravity ? 2 : 0) | (seek && !bolt ? 4 : 0);
        shoot(
            world,
            player,
            bow,
            tier,
            mode,
            0.0F,
            bolt ? BOLT_SPEED : power * 3.0F,
            bolt ? 0.0F : 1.0F,
            full,
            ember,
            1.0D);
        if (volley) {
            int sideMode = seek ? 4 : 0;
            shoot(world, player, bow, tier, sideMode, -VOLLEY_ANGLE, power * 3.0F, 1.0F, full, ember, VOLLEY_DAMAGE);
            shoot(world, player, bow, tier, sideMode, VOLLEY_ANGLE, power * 3.0F, 1.0F, full, ember, VOLLEY_DAMAGE);
        }
        if (gravity) {
            long cooldown = player.capabilities.isCreativeMode ? 40L : StellarGear.CD_GRAVITY_ARROW;
            GRAVITY_READY.put(player.getUniqueID(), world.getTotalWorldTime() + cooldown);
        }
        ServerSounds.playAtEntity(world, player, bolt ? SoundCues.BOW_FIRE_BOLT : SoundCues.BOW_FIRE_NORMAL);
        PlayerItems.changed(player);
    }

    private static void shoot(World world, EntityPlayer player, ItemStack bow, int tier, int mode, float yawOffset,
        float speed, float inaccuracy, boolean full, boolean ember, double damageScale) {
        StarArrowEntity arrow = new StarArrowEntity(world, player, tier, mode, ember);
        int powerLevel = GearModules.level(bow, StellarModule.POWER, player);
        if (powerLevel > 0 && StellarGear.use(bow, 20 * powerLevel, player)) {
            damageScale *= 1.0D + powerLevel * 0.2D;
        }
        arrow.setDamage(StellarGear.BOW_DAMAGE[tier] * damageScale);
        arrow.setStraight(StellarGear.bowStraight(bow));
        arrow.setTargets(StellarGear.bowTargets(bow));
        if (full) {
            arrow.setIsCritical(true);
        }
        int enchantPower = EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId, bow);
        if (enchantPower > 0) {
            arrow.setDamage(arrow.getDamage() + enchantPower * 0.5D + 0.5D);
        }
        int punch = EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, bow);
        if (punch > 0) {
            arrow.setKnockbackStrength(punch);
        }
        int flame = EnchantmentHelper.getEnchantmentLevel(Enchantment.flame.effectId, bow);
        if (flame > 0) {
            arrow.setEmber(true);
        }
        arrow.shootFromPlayer(player, yawOffset, speed, inaccuracy);
        world.spawnEntityInWorld(arrow);
    }

    public static boolean isTarget(EntityPlayer player, Entity entity, int targets) {
        switch (targets) {
            case 0:
                return GearEvents.isFoe(player, entity);
            case 1:
                return isPassive(player, entity);
            case 2:
                return GearEvents.isFoe(player, entity) || isPassive(player, entity);
            default:
                return false;
        }
    }

    static boolean isPassive(EntityPlayer player, Entity entity) {
        if (entity == null || entity == player || entity instanceof EntityPlayer) {
            return false;
        }
        return !GearEvents.isFoe(player, entity) && BladeAbilities.isSickleTarget(player, entity)
            && !(entity instanceof EntityGolem);
    }

    public static boolean isSickleTarget(EntityPlayer player, Entity entity) {
        return BladeAbilities.isSickleTarget(player, entity);
    }

    public static void gravityPulse(World world, EntityPlayer player, double x, double y, double z) {
        if (world == null || world.isRemote || player == null) {
            return;
        }
        List<?> entities = world.getEntitiesWithinAABB(
            EntityLivingBase.class,
            AxisAlignedBB.getBoundingBox(
                x - GRAVITY_RADIUS,
                y - GRAVITY_RADIUS,
                z - GRAVITY_RADIUS,
                x + GRAVITY_RADIUS,
                y + GRAVITY_RADIUS,
                z + GRAVITY_RADIUS));
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) object;
            if (!living.isEntityAlive() || !GearEvents.isFoe(player, living)) {
                continue;
            }
            double dx = living.posX - x;
            double dy = living.posY - y;
            double dz = living.posZ - z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > GRAVITY_RADIUS * GRAVITY_RADIUS) {
                continue;
            }
            if (living instanceof net.minecraft.entity.boss.EntityDragon
                || living instanceof net.minecraft.entity.boss.EntityWither) {
                living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20, 0));
                continue;
            }
            double dist = Math.sqrt(distSq);
            double scale = distSq < 0.01D ? 0.0D : Math.min(1.1D, 0.35D + dist * 0.15D) / Math.max(0.01D, dist);
            double vy = living.onGround ? Math.min(0.0D, living.motionY) - 0.2D : -1.5D;
            living.motionX = -dx * scale;
            living.motionY = vy;
            living.motionZ = -dz * scale;
            living.velocityChanged = true;
            living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 30, 1));
        }
        ServerSounds.playAt(world, x, y, z, SoundCues.BOW_GRAVITY_SMASH);
        for (int i = 0; i < 28; i++) {
            double angle = Math.PI * 2.0D * i / 28.0D;
            Sparks.burst(
                world,
                SparkKind.REVERSE_PORTAL,
                x + Math.cos(angle) * GRAVITY_RADIUS * 0.8D,
                y + 0.3D,
                z + Math.sin(angle) * GRAVITY_RADIUS * 0.8D,
                2,
                0.1D,
                0.1D,
                0.1D,
                0.02D);
        }
        Sparks.burst(world, SparkKind.SQUID_INK, x, y + 0.4D, z, 10, 0.3D, 0.3D, 0.3D, 0.05D);
    }
}
