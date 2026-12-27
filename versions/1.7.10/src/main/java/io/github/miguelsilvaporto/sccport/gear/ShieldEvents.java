package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;

/**
 * Star Shield effects adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * ShieldEvents.java. 1.7.10 has no off-hand and no LivingShieldBlockEvent, so the raised shield
 * is the main-hand item in use with {@link net.minecraft.item.EnumAction#block}, and the effects
 * fire from the hurt event for blocked hits.
 */
public class ShieldEvents {

    public static final int FE_MIRROR = 250;
    public static final int FE_EMBER_RIM = 100;
    public static final int FE_PUSH = 200;
    public static final int FE_NOVA = 1000;
    public static final int NOVA_COOLDOWN = 100;
    public static final double NOVA_RANGE = 6.0D;
    public static final double HOMING_RANGE = 48.0D;
    public static final String TAG_REFLECTED = "scc_reflected";

    private static final Map<UUID, Long> NOVA_READY = new HashMap<UUID, Long>();

    public static ItemStack raised(EntityPlayer player) {
        if (player == null || player.worldObj == null || !player.isUsingItem() || !player.isBlocking()) {
            return null;
        }
        ItemStack stack = player.getItemInUse();
        return stack != null && stack.getItem() instanceof StarShieldItem ? stack : null;
    }

    public static boolean inFront(double lookX, double lookZ, double dx, double dz) {
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length <= 0.0D) {
            return false;
        }
        return (dx / length) * lookX + (dz / length) * lookZ < 0.0D;
    }

    public static double reflectSpeed(double motionLength) {
        return Math.max(0.9D, motionLength * 1.1D);
    }

    public static double denseDamage(double damage) {
        return damage * 2.0D;
    }

    public static boolean emberApplies(boolean active, boolean immuneToFire) {
        return active && !immuneToFire;
    }

    public static boolean mirrorApplies(boolean active, boolean hostile, boolean inFront, boolean canPay) {
        return active && hostile && inFront && canPay;
    }

    public static boolean novaApplies(boolean hostileMob, boolean alive, double distanceSq, boolean inFront) {
        return hostileMob && alive && distanceSq <= NOVA_RANGE * NOVA_RANGE && inFront;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onHurt(LivingHurtEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer) || event.source == null) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        DamageSource source = event.source;
        Entity projectile = projectileOf(source);
        if (projectile != null && projectile.getEntityData()
            .getBoolean(TAG_REFLECTED)) {
            event.setCanceled(true);
            return;
        }
        ItemStack shield = raised(player);
        if (shield == null || event.ammount <= 0.0F || source.canHarmInCreative() || source == DamageSource.outOfWorld
            || source.isUnblockable() || event.isCanceled()) {
            return;
        }
        if (projectile != null) {
            boolean hostile = ExoEvents.hostileShot(player, projectile);
            boolean front = inFront(
                player.getLookVec().xCoord,
                player.getLookVec().zCoord,
                player.posX - (projectile.posX - projectile.motionX),
                player.posZ - (projectile.posZ - projectile.motionZ));
            boolean canPay = StellarGear.hasEnergy(shield, FE_MIRROR);
            if (mirrorApplies(StellarGear.active(shield, GearEffect.STAR_MIRROR), hostile, front, canPay)
                && StellarGear.use(shield, FE_MIRROR, player)) {
                event.setCanceled(true);
                reflect(player, shield, projectile);
                flash(player, shield);
                return;
            }
        }
        boolean reduced = !source.isUnblockable() && event.ammount > 0.0F;
        if (reduced) {
            flash(player, shield);
            Entity attacker = source.getEntity();
            if (attacker instanceof EntityLivingBase && source.getSourceOfDamage() == attacker) {
                EntityLivingBase living = (EntityLivingBase) attacker;
                if (emberApplies(
                    StellarGear.active(shield, GearEffect.EMBER_RIM),
                    living.isImmuneToFire()) && StellarGear.use(shield, FE_EMBER_RIM, player)) {
                    living.setFire(3);
                }
                if (StellarGear.active(shield, GearEffect.PLASMA_PUSH)
                    && StellarGear.use(shield, FE_PUSH, player)) {
                    double dx = attacker.posX - player.posX;
                    double dz = attacker.posZ - player.posZ;
                    living.knockBack(player, 1.2F, -dx, -dz);
                    living.velocityChanged = true;
                    if (!player.worldObj.isRemote) {
                        player.worldObj.spawnParticle(
                            "reddust",
                            attacker.posX,
                            attacker.posY + attacker.height * 0.5D,
                            attacker.posZ,
                            0.0D,
                            0.0D,
                            0.0D);
                    }
                }
            }
        }
    }

    private static Entity projectileOf(DamageSource source) {
        Entity direct = source.getSourceOfDamage();
        if (direct != null && ExoEvents.isProjectile(direct)) {
            return direct;
        }
        Entity causing = source.getEntity();
        return causing != null && ExoEvents.isProjectile(causing) ? causing : null;
    }

    public static void reflect(EntityPlayer player, ItemStack shield, Entity projectile) {
        if (player == null || shield == null || projectile == null || player.worldObj == null) {
            return;
        }
        Vec3 look = player.getLookVec();
        Vec3 direction = Vec3.createVectorHelper(look.xCoord, look.yCoord, look.zCoord);
        if (direction.lengthVector() < 0.001D) {
            direction = Vec3.createVectorHelper(1.0D, 0.0D, 0.0D);
        }
        direction.normalize();
        double speed = reflectSpeed(
            Math.sqrt(
                projectile.motionX * projectile.motionX + projectile.motionY * projectile.motionY
                    + projectile.motionZ * projectile.motionZ));
        Entity owner = ExoEvents.projectileOwner(projectile);
        if (owner instanceof EntityLivingBase && owner != player && owner.isEntityAlive()
            && owner.worldObj == player.worldObj
            && StellarGear.active(shield, GearEffect.HOMING_MIRROR)
            && owner.getDistanceSqToEntity(player) < HOMING_RANGE * HOMING_RANGE) {
            double dx = owner.posX - projectile.posX;
            double dy = owner.posY + owner.height * 0.6D - projectile.posY;
            double dz = owner.posZ - projectile.posZ;
            if (projectile instanceof EntityArrow) {
                double horizontal = Math.sqrt(dx * dx + dz * dz);
                dy += horizontal * 0.04D;
            }
            direction = Vec3.createVectorHelper(dx, dy, dz);
            if (direction.lengthVector() < 0.001D) {
                direction = Vec3.createVectorHelper(look.xCoord, look.yCoord, look.zCoord);
            }
            direction.normalize();
        }
        if (projectile instanceof EntityArrow) {
            ((EntityArrow) projectile).shootingEntity = player;
            if (StellarGear.active(shield, GearEffect.DENSE_MIRROR)) {
                EntityArrow arrow = (EntityArrow) projectile;
                arrow.setDamage(denseDamage(arrow.getDamage()));
            }
        } else if (projectile instanceof net.minecraft.entity.projectile.EntityFireball) {
            ((net.minecraft.entity.projectile.EntityFireball) projectile).shootingEntity = player;
        }
        projectile.getEntityData()
            .setBoolean(TAG_REFLECTED, true);
        projectile.setPosition(
            projectile.posX + direction.xCoord * 0.6D,
            projectile.posY + direction.yCoord * 0.6D,
            projectile.posZ + direction.zCoord * 0.6D);
        projectile.motionX = direction.xCoord * speed;
        projectile.motionY = direction.yCoord * speed;
        projectile.motionZ = direction.zCoord * speed;
        projectile.velocityChanged = true;
        player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, "random.successful_hit", 1.0F, 1.2F);
        player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, "random.orb", 1.0F, 1.6F);
    }

    public static void flash(EntityPlayer player, ItemStack shield) {
        if (player == null || shield == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        World world = player.worldObj;
        Vec3 look = player.getLookVec();
        double fx = player.posX + look.xCoord * 0.8D;
        double fy = player.posY + player.getEyeHeight() - 0.4D;
        double fz = player.posZ + look.zCoord * 0.8D;
        world.spawnParticle("portal", fx, fy, fz, 0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 10; i++) {
            world.spawnParticle(
                "magicCrit",
                fx + (world.rand.nextDouble() - 0.5D) * 0.4D,
                fy + (world.rand.nextDouble() - 0.5D) * 0.6D,
                fz + (world.rand.nextDouble() - 0.5D) * 0.4D,
                0.0D,
                0.0D,
                0.0D);
        }
        if (!StellarGear.active(shield, GearEffect.NOVA_FLASH)) {
            return;
        }
        long now = world.getTotalWorldTime();
        Long ready = NOVA_READY.get(player.getUniqueID());
        if (ready != null && now < ready.longValue()) {
            return;
        }
        if (!StellarGear.use(shield, FE_NOVA, player)) {
            return;
        }
        NOVA_READY.put(player.getUniqueID(), Long.valueOf(now + NOVA_COOLDOWN));
        AxisAlignedBB area = player.boundingBox
            .expand(NOVA_RANGE, NOVA_RANGE, NOVA_RANGE);
        List<?> entities = world.getEntitiesWithinAABB(EntityLivingBase.class, area);
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) object;
            boolean front = inFront(
                look.xCoord,
                look.zCoord,
                living.posX - player.posX,
                living.posZ - player.posZ);
            if (!novaApplies(
                living instanceof IMob,
                living.isEntityAlive(),
                living.getDistanceSqToEntity(player),
                front)) {
                continue;
            }
            living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 60, 1, true));
        }
        for (int i = 0; i < 24; i++) {
            world.spawnParticle(
                "magicCrit",
                fx + (world.rand.nextDouble() - 0.5D) * 2.4D,
                fy + (world.rand.nextDouble() - 0.5D) * 1.2D,
                fz + (world.rand.nextDouble() - 0.5D) * 2.4D,
                0.0D,
                0.0D,
                0.0D);
        }
        world.playSoundEffect(player.posX, player.posY, player.posZ, "random.orb", 0.7F, 1.9F);
    }

    @SubscribeEvent
    public void onLogout(PlayerLoggedOutEvent event) {
        if (event.player != null) {
            NOVA_READY.remove(event.player.getUniqueID());
        }
    }

    static void clearCooldowns() {
        NOVA_READY.clear();
    }
}
