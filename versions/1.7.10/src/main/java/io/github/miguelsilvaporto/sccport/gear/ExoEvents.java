package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Exo armour runtime adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * ExoEvents.java: star hull, plasma shield, core heat, gravity boots, night
 * vision, solar skin, flight and event horizon. Star Wings/eElytra and the full
 * gravity-boot rotation are still study-only.
 */
public class ExoEvents {

    public static final int FE_NIGHT_VISION = 20;
    public static final int NV_DURATION = 400;
    public static final String TAG_FLIGHT = "scc_exo_flight";
    private static final int PLASMA_RGB = 0x59A6FF;
    private static final float PLASMA_SIZE = 1.3F;
    private static final int TRAIL_RGB = 0xB86BFF;
    private static final int WARM_RGB = 0xFF7326;
    private static final float WARM_SIZE = 0.7F;
    private static final Map<UUID, Integer> SHIELD_TIMER = new HashMap<UUID, Integer>();
    private static final Set<UUID> BOOSTING = new HashSet<UUID>();

    public static ItemStack worn(EntityPlayer player, GearEffect.Kind kind) {
        if (player == null || kind == null || !kind.exo()) {
            return null;
        }
        int index;
        switch (kind) {
            case EXO_HELMET:
                index = 3;
                break;
            case EXO_CHEST:
                index = 2;
                break;
            case EXO_LEGS:
                index = 1;
                break;
            case EXO_BOOTS:
                index = 0;
                break;
            default:
                return null;
        }
        ItemStack stack = player.inventory.armorInventory[index];
        if (stack != null && stack.getItem() instanceof StellarExoItem
            && ((StellarExoItem) stack.getItem()).kind() == kind) {
            return stack;
        }
        return null;
    }

    public static ItemStack wornActive(EntityPlayer player, GearEffect effect, int minEnergy) {
        if (effect == null || !effect.kind.exo()) {
            return null;
        }
        ItemStack stack = worn(player, effect.kind);
        if (stack != null && StellarGear.active(stack, effect) && StellarGear.energy(stack) >= Math.max(1, minEnergy)) {
            return stack;
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onHurt(LivingHurtEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj.isRemote || event.source == null) {
            return;
        }
        DamageSource source = event.source;
        if (trySwallowImpact(player, source)) {
            event.setCanceled(true);
            return;
        }
        ItemStack chest = worn(player, GearEffect.Kind.EXO_CHEST);
        if (chest != null && StellarGear.active(chest, GearEffect.PLASMA_SHIELD)
            && StellarGear.shield(chest) > 0
            && event.ammount > 0.0F
            && GearProtection.shieldable(source)
            && player.hurtResistantTime <= 10
            && !player.capabilities.disableDamage) {
            StellarGear.setShield(chest, StellarGear.shield(chest) - 1);
            SHIELD_TIMER.remove(player.getUniqueID());
            player.hurtResistantTime = 20;
            event.setCanceled(true);
            flash(player);
            return;
        }
        final float incoming = event.ammount;
        boolean unblockable = source.isUnblockable() || source == DamageSource.outOfWorld || source.canHarmInCreative();
        if (!unblockable && incoming > 0.0F) {
            GearProtection.HullResult plan = GearProtection
                .planHull(incoming, player.inventory.armorInventory, true, player.capabilities.isCreativeMode);
            if (!plan.fullyBlocked && plan.absorbed > 0.0F) {
                float absorbed = 0.0F;
                for (int i = 0; i < 4; i++) {
                    if (!plan.used[i]) {
                        continue;
                    }
                    ItemStack piece = player.inventory.armorInventory[i];
                    if (piece != null && StellarGear.use(piece, plan.rawCost[i], player)) {
                        absorbed += plan.pieceAbsorbed[i];
                    }
                }
                absorbed = Math.min(incoming, Math.max(0.0F, absorbed));
                if (absorbed > 0.0F && (absorbed >= incoming * 0.5F || player.ticksExisted % 5 == 0)) {
                    hullParticles(player, absorbed);
                }
                float remaining = incoming - absorbed;
                if (remaining <= GearProtection.CANCEL_THRESHOLD) {
                    if (absorbed > 0.0F) {
                        event.setCanceled(true);
                    }
                    return;
                }
                if (absorbed > 0.0F) {
                    event.ammount = remaining;
                }
            } else if (plan.fullyBlocked) {
                for (int i = 0; i < 4; i++) {
                    if (plan.used[i]) {
                        ItemStack piece = player.inventory.armorInventory[i];
                        if (piece != null) {
                            StellarGear.use(piece, plan.rawCost[i], player);
                        }
                    }
                }
                if (incoming >= incoming * 0.5F || player.ticksExisted % 5 == 0) {
                    hullParticles(player, incoming);
                }
                event.setCanceled(true);
                return;
            }
        }
        ItemStack legs = worn(player, GearEffect.Kind.EXO_LEGS);
        if (legs != null && StellarGear.active(legs, GearEffect.CORE_HEAT)
            && StellarGear.energy(legs) > 0
            && source.isFireDamage()) {
            event.ammount *= StellarGear.HEAT_FIRE_FACTOR;
            StellarGear.use(legs, StellarGear.FE_HEAT, player);
            Sparks.dust(
                player.worldObj,
                player.posX,
                player.posY + 0.5D,
                player.posZ,
                4,
                0.3D,
                0.4D,
                0.3D,
                0.0D,
                WARM_RGB,
                WARM_SIZE);
        }
    }

    private static void hullParticles(EntityPlayer player, float absorbed) {
        int count = Math.min(12, 2 + (int) absorbed);
        Sparks.dust(
            player.worldObj,
            player.posX,
            player.posY + player.height * 0.55D,
            player.posZ,
            count,
            0.35D,
            0.5D,
            0.35D,
            0.0D,
            PLASMA_RGB,
            PLASMA_SIZE);
    }

    private static void flash(EntityPlayer player) {
        if (player instanceof EntityPlayerMP && player.worldObj instanceof WorldServer) {
            WorldServer world = (WorldServer) player.worldObj;
            double cx = player.posX;
            double cy = player.posY + player.height * 0.55D;
            double cz = player.posZ;
            for (int i = 0; i < 40; i++) {
                double y = world.rand.nextDouble() * 2.0D - 1.0D;
                double angle = world.rand.nextDouble() * Math.PI * 2.0D;
                double radius = Math.sqrt(1.0D - y * y);
                Sparks.dust(
                    world,
                    cx + Math.cos(angle) * radius * 0.9D,
                    cy + y * 1.1D,
                    cz + Math.sin(angle) * radius * 0.9D,
                    1,
                    0.0D,
                    0.0D,
                    0.0D,
                    0.0D,
                    PLASMA_RGB,
                    PLASMA_SIZE);
            }
            Sparks.burst(world, SparkKind.ELECTRIC_SPARK, cx, cy, cz, 12, 0.5D, 0.6D, 0.5D, 0.15D);
            ServerSounds.playAtEntity(world, player, SoundCues.EXO_FLASH_BLOCK);
            ServerSounds.playAtEntity(world, player, SoundCues.EXO_FLASH_DEACTIVATE);
        }
    }

    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj.isRemote || event.distance <= 3.0F) {
            return;
        }
        ItemStack boots = worn(player, GearEffect.Kind.EXO_BOOTS);
        if (boots != null && StellarGear.active(boots, GearEffect.GRAVITY_BOOTS) && StellarGear.energy(boots) >= 100) {
            StellarGear.use(boots, StellarGear.FE_FALL, player);
            event.setCanceled(true);
            if (player.worldObj instanceof WorldServer) {
                WorldServer world = (WorldServer) player.worldObj;
                Sparks.burst(
                    world,
                    SparkKind.REVERSE_PORTAL,
                    player.posX,
                    player.posY + 0.1D,
                    player.posZ,
                    12,
                    0.4D,
                    0.05D,
                    0.4D,
                    0.02D);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayer player = event.player;
        if (player.worldObj.isRemote || !player.isEntityAlive()) {
            return;
        }
        flight(player);
        horizon(player, player.ticksExisted);
        if (player.ticksExisted % 20 == 0 && wornActive(player, GearEffect.CORE_HEAT, 1) != null) {
            Sparks.dust(
                player.worldObj,
                player.posX,
                player.posY + 0.6D,
                player.posZ,
                2,
                0.25D,
                0.3D,
                0.25D,
                0.0D,
                WARM_RGB,
                WARM_SIZE);
        }
        if (player.ticksExisted % 20 == 0) {
            nightVision(player);
            solar(player);
        }
        shieldRecharge(player);
    }

    // ---------------------------------------------------------------------------------------
    // Flight
    // ---------------------------------------------------------------------------------------

    static boolean flightFlag(EntityPlayer player) {
        return player != null && player.getEntityData()
            .getBoolean(TAG_FLIGHT);
    }

    static void setFlightFlag(EntityPlayer player, boolean value) {
        if (player == null) {
            return;
        }
        NBTTagCompound data = player.getEntityData();
        if (value) {
            data.setBoolean(TAG_FLIGHT, true);
        } else {
            data.removeTag(TAG_FLIGHT);
        }
    }

    private static void sendAbilities(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).sendPlayerAbilities();
        } else {
            player.sendPlayerAbilities();
        }
    }

    /** Removes only flight this mod granted; creative mode and foreign flight stay untouched. */
    public static void clearFlight(EntityPlayer player, boolean revoke) {
        if (player == null || !flightFlag(player)) {
            return;
        }
        setFlightFlag(player, false);
        if (revoke && !player.capabilities.isCreativeMode) {
            player.capabilities.allowFlying = false;
            player.capabilities.isFlying = false;
            sendAbilities(player);
        }
    }

    public static void flight(EntityPlayer player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        ItemStack chest = worn(player, GearEffect.Kind.EXO_CHEST);
        boolean creative = player.capabilities.isCreativeMode;
        boolean can = !creative && chest != null
            && !StellarGear.wingsElytra(chest)
            && ExoFlight.canFly(
                GearProtection.fullSingularitySet(player.inventory.armorInventory),
                StellarGear.active(chest, GearEffect.FLIGHT),
                StellarGear.hasEnergy(chest, StellarGear.FE_FLIGHT));
        boolean allowed = player.capabilities.allowFlying;
        boolean flying = player.capabilities.isFlying;
        boolean ourFlag = flightFlag(player);
        ExoFlight.Plan plan = ExoFlight.plan(can, creative, allowed, flying, ourFlag);
        if (plan.setFlag) {
            setFlightFlag(player, true);
        } else if (plan.clearFlag) {
            setFlightFlag(player, false);
        }
        if (plan.grantAbility) {
            player.capabilities.allowFlying = true;
            sendAbilities(player);
        }
        if (plan.revokeAbility) {
            player.capabilities.allowFlying = false;
            player.capabilities.isFlying = false;
            sendAbilities(player);
        }
        if (can && plan.charge) {
            StellarGear.use(chest, StellarGear.FE_FLIGHT, player);
            player.fallDistance = 0.0F;
        }
        if (chest != null && StellarGear.wingsElytra(chest)) {
            wingsBoost(player, chest);
        } else {
            BOOSTING.remove(player.getUniqueID());
        }
    }

    /** Original ExoEvents.wingsReady: wings, active Flight, full set and a safe boost budget. */
    public static boolean wingsReady(EntityPlayer player, ItemStack chest) {
        if (player == null || chest == null
            || !StellarGear.wingsElytra(chest)
            || !StellarGear.active(chest, GearEffect.FLIGHT)
            || !GearProtection.fullSingularitySet(player.inventory.armorInventory)) {
            return false;
        }
        return player.capabilities.isFlying || player.capabilities.isCreativeMode || StellarGear.hasEnergy(chest, 10);
    }

    /**
     * Original ExoEvents.boostLevel. 1.7.10 has no fall-flying pose; flying with the Exo chestplate
     * and wings in elytra mode is the equivalent trigger.
     */
    public static int boostLevel(EntityPlayer player, ItemStack chest) {
        if (player == null || chest == null
            || !player.capabilities.isFlying
            || player.isSneaking()
            || !StellarGear.wingsElytra(chest)) {
            return 0;
        }
        int level = StellarGear.wingsBoost(chest);
        if (level <= 0) {
            return 0;
        }
        if (!player.capabilities.isCreativeMode
            && !StellarGear.hasEnergy(chest, 10 + StellarGear.FE_WINGS_BOOST[level])) {
            return 0;
        }
        return level;
    }

    /** Original ExoEvents.push: accelerates along the look vector up to WINGS_BOOST_SPEED[level]. */
    public static void push(EntityPlayer player, int level) {
        if (player == null || level <= 0 || level >= StellarGear.WINGS_BOOST_SPEED.length) {
            return;
        }
        net.minecraft.util.Vec3 look = player.getLookVec();
        double target = StellarGear.WINGS_BOOST_SPEED[level];
        double dot = player.motionX * look.xCoord + player.motionY * look.yCoord + player.motionZ * look.zCoord;
        if (dot >= target) {
            return;
        }
        double pull = StellarGear.WINGS_BOOST_PULL[level];
        player.motionX += look.xCoord * 0.03D + (look.xCoord * target - player.motionX) * pull;
        player.motionY += look.yCoord * 0.03D + (look.yCoord * target - player.motionY) * pull;
        player.motionZ += look.zCoord * 0.03D + (look.zCoord * target - player.motionZ) * pull;
        player.velocityChanged = true;
    }

    private static void wingsBoost(EntityPlayer player, ItemStack chest) {
        int level = boostLevel(player, chest);
        if (level > 0 && StellarGear.use(chest, StellarGear.FE_WINGS_BOOST[level], player)) {
            if (BOOSTING.add(player.getUniqueID())) {
                ServerSounds.playAtEntity(player.worldObj, player, SoundCues.wingsBoost(level));
            }
            push(player, level);
            if (player.ticksExisted % 2 == 0 && player.worldObj instanceof WorldServer) {
                WorldServer world = (WorldServer) player.worldObj;
                double x = player.posX - player.getLookVec().xCoord * 0.8D;
                double y = player.posY + player.height * 0.5D - player.getLookVec().yCoord * 0.8D;
                double z = player.posZ - player.getLookVec().zCoord * 0.8D;
                Sparks.dust(world, x, y, z, level, 0.2D, 0.12D, 0.2D, 0.0D, TRAIL_RGB, 0.8F);
                if (player.ticksExisted % 6 == 0) {
                    Sparks.burst(world, SparkKind.END_ROD, x, y, z, 1, 0.1D, 0.1D, 0.1D, 0.01D);
                }
            }
        } else {
            BOOSTING.remove(player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onLoggedIn(PlayerLoggedInEvent event) {
        if (event.player != null) {
            clearFlight(event.player, true);
            SHIELD_TIMER.remove(event.player.getUniqueID());
            BOOSTING.remove(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onLoggedOut(PlayerLoggedOutEvent event) {
        if (event.player != null) {
            clearFlight(event.player, true);
            SHIELD_TIMER.remove(event.player.getUniqueID());
            BOOSTING.remove(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerChangedDimensionEvent event) {
        if (event.player != null) {
            clearFlight(event.player, true);
            SHIELD_TIMER.remove(event.player.getUniqueID());
            BOOSTING.remove(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onRespawn(PlayerRespawnEvent event) {
        if (event.player != null) {
            clearFlight(event.player, true);
            SHIELD_TIMER.remove(event.player.getUniqueID());
            BOOSTING.remove(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        if (event.source == null || event.entityLiving == null) {
            return;
        }
        if (event.entityLiving instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) event.entityLiving;
            if (!player.worldObj.isRemote) {
                clearFlight(player, true);
                SHIELD_TIMER.remove(player.getUniqueID());
                BOOSTING.remove(player.getUniqueID());
            }
        }
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone event) {
        if (event.original != null) {
            clearFlight(event.original, true);
            BOOSTING.remove(event.original.getUniqueID());
        }
        if (event.entityPlayer != null) {
            clearFlight(event.entityPlayer, true);
            BOOSTING.remove(event.entityPlayer.getUniqueID());
        }
    }

    // ---------------------------------------------------------------------------------------
    // Event Horizon
    // ---------------------------------------------------------------------------------------

    static boolean isProjectile(Entity entity) {
        return entity instanceof EntityArrow || entity instanceof EntityThrowable || entity instanceof EntityFireball;
    }

    static Entity projectileOwner(Entity projectile) {
        if (projectile instanceof EntityArrow) {
            return ((EntityArrow) projectile).shootingEntity;
        }
        if (projectile instanceof EntityFireball) {
            return ((EntityFireball) projectile).shootingEntity;
        }
        if (projectile instanceof EntityThrowable) {
            return ((EntityThrowable) projectile).getThrower();
        }
        return null;
    }

    public static boolean hostileShot(EntityPlayer player, Entity projectile) {
        if (player == null || projectile == null) {
            return false;
        }
        Entity owner = projectileOwner(projectile);
        if (owner == null) {
            return EventHorizon.hostile(false, false, false, false);
        }
        if (owner == player) {
            return false;
        }
        boolean pet = owner instanceof EntityTameable && ((EntityTameable) owner).getOwner() == player;
        boolean sameTeam = owner instanceof EntityLivingBase && player.isOnSameTeam((EntityLivingBase) owner);
        return EventHorizon.hostile(false, pet, sameTeam, true);
    }

    static boolean swallow(EntityPlayer player, ItemStack chest, Entity projectile) {
        if (!StellarGear.use(chest, StellarGear.FE_HORIZON, player)) {
            return false;
        }
        double x = projectile.posX;
        double y = projectile.posY;
        double z = projectile.posZ;
        if (player.worldObj instanceof WorldServer) {
            WorldServer world = (WorldServer) player.worldObj;
            Sparks.burst(world, SparkKind.REVERSE_PORTAL, x, y, z, 14, 0.15D, 0.15D, 0.15D, 0.06D);
            Sparks.burst(world, SparkKind.SQUID_INK, x, y, z, 3, 0.05D, 0.05D, 0.05D, 0.0D);
        }
        ServerSounds.playAt(player.worldObj, x, y, z, SoundCues.EXO_SWALLOW_TELEPORT);
        projectile.setDead();
        return true;
    }

    private static boolean trySwallowImpact(EntityPlayer player, DamageSource source) {
        ItemStack chest = wornActive(player, GearEffect.EVENT_HORIZON, StellarGear.FE_HORIZON);
        if (chest == null) {
            return false;
        }
        Entity direct = source.getSourceOfDamage();
        if (direct != null && direct != player && isProjectile(direct) && hostileShot(player, direct)) {
            return swallow(player, chest, direct);
        }
        Entity causing = source.getEntity();
        return causing != null && causing != player
            && isProjectile(causing)
            && hostileShot(player, causing)
            && swallow(player, chest, causing);
    }

    private static void horizon(EntityPlayer player, int ticks) {
        ItemStack chest = wornActive(player, GearEffect.EVENT_HORIZON, StellarGear.FE_HORIZON);
        if (chest == null) {
            return;
        }
        double cx = player.posX;
        double cy = player.posY + player.height * 0.5D;
        double cz = player.posZ;
        AxisAlignedBB area = player.boundingBox
            .expand(StellarGear.HORIZON_RANGE, StellarGear.HORIZON_RANGE, StellarGear.HORIZON_RANGE);
        List<?> entities = player.worldObj.getEntitiesWithinAABB(Entity.class, area);
        for (Object object : entities) {
            if (!(object instanceof Entity)) {
                continue;
            }
            Entity entity = (Entity) object;
            if (entity.isDead || !isProjectile(entity) || !hostileShot(player, entity)) {
                continue;
            }
            if (!EventHorizon.approaching(
                entity.posX,
                entity.posY,
                entity.posZ,
                entity.motionX,
                entity.motionY,
                entity.motionZ,
                cx,
                cy,
                cz)) {
                continue;
            }
            if (!swallow(player, chest, entity)) {
                break;
            }
        }
        if (ticks % 10 == 0) {
            boolean slowed = false;
            List<?> foes = player.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, area);
            for (Object object : foes) {
                if (!(object instanceof EntityLivingBase)) {
                    continue;
                }
                EntityLivingBase living = (EntityLivingBase) object;
                if (living == player || !BladeAbilities.isFoe(player, living)
                    || living.getDistanceSqToEntity(player) > StellarGear.HORIZON_RANGE * StellarGear.HORIZON_RANGE) {
                    continue;
                }
                if (living instanceof EntityLiving) {
                    living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 30, 0, true));
                } else {
                    living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 30, 0));
                }
                slowed = true;
            }
            if (slowed && ticks % 40 == 0 && player.worldObj instanceof WorldServer) {
                WorldServer world = (WorldServer) player.worldObj;
                Sparks.burst(
                    world,
                    SparkKind.REVERSE_PORTAL,
                    cx,
                    cy,
                    cz,
                    10,
                    StellarGear.HORIZON_RANGE * 0.4D,
                    0.6D,
                    StellarGear.HORIZON_RANGE * 0.4D,
                    0.01D);
            }
        }
    }

    static void nightVision(EntityPlayer player) {
        ItemStack helmet = worn(player, GearEffect.Kind.EXO_HELMET);
        if (helmet != null && StellarGear.active(helmet, GearEffect.NIGHT_VISION)
            && StellarGear.hasEnergy(helmet, FE_NIGHT_VISION)
            && StellarGear.use(helmet, FE_NIGHT_VISION, player)) {
            PotionEffect active = player.getActivePotionEffect(Potion.nightVision);
            if (active == null || active.getDuration() <= NV_DURATION) {
                player.addPotionEffect(new PotionEffect(Potion.nightVision.id, NV_DURATION, 0, true));
            }
        }
    }

    static void solar(EntityPlayer player) {
        ItemStack helmet = worn(player, GearEffect.Kind.EXO_HELMET);
        if (helmet == null || !StellarGear.active(helmet, GearEffect.SOLAR_SKIN)) {
            return;
        }
        if (!GearEvents.sunny(player)) {
            return;
        }
        int budget = StellarGear.SOLAR_RATE[StellarGear.tier(helmet)] * 20;
        if (budget <= 0) {
            return;
        }
        List<ItemStack> gear = new ArrayList<ItemStack>();
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (usableCharger(stack)) {
                gear.add(stack);
            }
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (usableCharger(held) && !containsSame(gear, held)) {
            gear.add(held);
        }
        while (budget > 0 && !gear.isEmpty()) {
            int share = Math.max(1, budget / gear.size());
            Iterator<ItemStack> iterator = gear.iterator();
            while (iterator.hasNext() && budget > 0) {
                ItemStack stack = iterator.next();
                int room = StellarGear.capacity(stack) - StellarGear.energy(stack);
                int add = Math.min(Math.min(room, share), budget);
                if (add > 0) {
                    StellarGear.setEnergy(stack, StellarGear.energy(stack) + add);
                    budget -= add;
                }
                if (StellarGear.energy(stack) >= StellarGear.capacity(stack)) {
                    iterator.remove();
                }
            }
        }
    }

    private static boolean usableCharger(ItemStack stack) {
        return StellarGear.isGear(stack) && stack.stackSize == 1
            && StellarGear.energy(stack) < StellarGear.capacity(stack);
    }

    private static boolean containsSame(List<ItemStack> list, ItemStack stack) {
        for (ItemStack other : list) {
            if (other == stack) {
                return true;
            }
        }
        return false;
    }

    private static void shieldRecharge(EntityPlayer player) {
        ItemStack chest = worn(player, GearEffect.Kind.EXO_CHEST);
        if (chest == null || !StellarGear.active(chest, GearEffect.PLASMA_SHIELD)
            || StellarGear.shield(chest) >= StellarGear.SHIELD_MAX) {
            SHIELD_TIMER.remove(player.getUniqueID());
            return;
        }
        Integer count = SHIELD_TIMER.get(player.getUniqueID());
        int next = (count == null ? 0 : count) + 1;
        SHIELD_TIMER.put(player.getUniqueID(), next);
        if (next >= StellarGear.SHIELD_RECHARGE) {
            if (StellarGear.use(chest, StellarGear.FE_SHIELD, player)) {
                StellarGear.setShield(chest, StellarGear.shield(chest) + 1);
                SHIELD_TIMER.remove(player.getUniqueID());
                if (player.worldObj instanceof WorldServer) {
                    WorldServer world = (WorldServer) player.worldObj;
                    ServerSounds.playAtEntity(world, player, SoundCues.EXO_RECHARGE_BEACON);
                }
            }
        }
    }
}
