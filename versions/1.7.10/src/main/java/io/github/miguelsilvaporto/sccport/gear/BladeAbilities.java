package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Stellar Blade abilities adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * BladeAbilities.java and TimeStop.java.
 *
 * <p>
 * 1.7.10 has no off-hand shield and no attack cooldown meter; the cooldown is tracked per player
 * on the server and the strike is triggered by AttackEntityEvent (or the swing packet for air).
 * </p>
 */
public final class BladeAbilities {

    public static final int FLASH = 0;
    public static final int SICKLE = 1;
    public static final int GRAVITY = 2;
    public static final int TIMESTOP = 3;

    public static final int RELEASE_NONE = 0;
    public static final int RELEASE_FLASH = 1;
    public static final int RELEASE_TIMESTOP = 2;

    public static final double FLASH_RANGE = 8.0D;
    public static final double FLASH_COS = Math.cos(Math.toRadians(50.0D));
    public static final double GRAVITY_RANGE = 6.0D;
    public static final double SICKLE_DAMAGE_FACTOR = 0.85D;
    public static final double TIMESTOP_RANGE = 10.0D;

    private static final Map<UUID, long[]> READY_AT = new HashMap<UUID, long[]>();

    private BladeAbilities() {}

    /** Held ticks before release: 20 ticks charge Time Stop, anything shorter is Sun Flash. */
    public static int releaseAction(int heldTicks) {
        return heldTicks >= StellarGear.TIMESTOP_CHARGE ? RELEASE_TIMESTOP : RELEASE_FLASH;
    }

    /** The charging chime plays once, on the tick the hold reaches 20. */
    public static boolean chargeChime(int heldTicks) {
        return heldTicks == StellarGear.TIMESTOP_CHARGE;
    }

    public static void resetCooldowns(UUID uuid) {
        if (uuid != null) {
            READY_AT.remove(uuid);
        }
    }

    public static void resetCooldowns(EntityPlayer player) {
        if (player != null) {
            resetCooldowns(player.getUniqueID());
        }
    }

    static long now(EntityPlayer player) {
        return player == null || player.worldObj == null ? 0L : player.worldObj.getTotalWorldTime();
    }

    public static boolean ready(UUID uuid, int slot, long now) {
        if (uuid == null) {
            return true;
        }
        long[] times = READY_AT.get(uuid);
        return times == null || slot < 0 || slot >= times.length || times[slot] <= now;
    }

    public static void setCooldown(UUID uuid, int slot, long now, int ticks, boolean creative) {
        if (uuid == null || slot < 0 || slot >= 4) {
            return;
        }
        int duration = creative && ticks > 40 ? 40 : ticks;
        long[] times = READY_AT.get(uuid);
        if (times == null) {
            times = new long[4];
            READY_AT.put(uuid, times);
        }
        times[slot] = now + duration;
    }

    public static long remainingSeconds(UUID uuid, int slot, long now) {
        if (uuid == null) {
            return 0L;
        }
        long[] times = READY_AT.get(uuid);
        if (times == null || slot < 0 || slot >= times.length) {
            return 0L;
        }
        long left = times[slot] - now;
        return left <= 0L ? 0L : (left + 19L) / 20L;
    }

    private static boolean ready(EntityPlayer player, int slot, boolean notify) {
        long now = now(player);
        if (ready(player.getUniqueID(), slot, now)) {
            return true;
        }
        if (notify) {
            SccNotices.actionBar(
                player,
                new ChatComponentTranslation(
                    "scc.gear.msg.cooldown",
                    new ChatComponentTranslation("scc.gear.effect." + idOf(slot)),
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers
                        .number(remainingSeconds(player.getUniqueID(), slot, now))));
        }
        return false;
    }

    private static String idOf(int slot) {
        switch (slot) {
            case FLASH:
                return GearEffect.SUN_FLASH.id;
            case SICKLE:
                return GearEffect.PLASMA_ARC.id;
            case GRAVITY:
                return GearEffect.GRAVITY.id;
            default:
                return GearEffect.TIME_STOP.id;
        }
    }

    private static void cooldown(EntityPlayer player, int slot, int ticks) {
        setCooldown(player.getUniqueID(), slot, now(player), ticks, player.capabilities.isCreativeMode);
    }

    public static boolean flashReady(EntityPlayer player, ItemStack stack) {
        return player != null && stack != null
            && StellarGear.active(stack, GearEffect.SUN_FLASH)
            && (player.capabilities.isCreativeMode || StellarGear.hasEnergy(stack, StellarGear.FE_FLASH))
            && ready(player.getUniqueID(), FLASH, now(player));
    }

    public static boolean timeStopReady(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null || !StellarGear.active(stack, GearEffect.TIME_STOP)) {
            return false;
        }
        if (player.capabilities.isCreativeMode) {
            return ready(player.getUniqueID(), TIMESTOP, now(player));
        }
        return StellarGear.hasEnergy(stack, StellarGear.FE_TIMESTOP)
            && ready(player.getUniqueID(), TIMESTOP, now(player))
            && hasChrononSource(player, stack);
    }

    public static void predictFlash(EntityPlayer player) {
        if (player != null) {
            cooldown(player, FLASH, StellarGear.CD_FLASH);
        }
    }

    private static boolean pay(EntityPlayer player, ItemStack stack, int cost) {
        if (StellarGear.use(stack, cost, player)) {
            return true;
        }
        SccNotices.actionBar(
            player,
            new ChatComponentTranslation(
                "scc.gear.msg.nopower",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(cost)));
        return false;
    }

    public static boolean isBoss(EntityLivingBase entity) {
        return entity instanceof EntityDragon || entity instanceof EntityWither;
    }

    /** Original BladeAbilities.isFoe, mapped onto 1.7.10 IMob and EntityTameable. */
    public static boolean isFoe(EntityPlayer player, Entity entity) {
        if (!(entity instanceof EntityLivingBase) || entity == player) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        if (!living.isEntityAlive() || living instanceof EntityPlayer) {
            return false;
        }
        if (living instanceof EntityTameable && ((EntityTameable) living).isTamed()) {
            return false;
        }
        if (player != null && player.isOnSameTeam(living)) {
            return false;
        }
        if (living instanceof IMob || living instanceof EntityDragon || living instanceof EntityWither) {
            return true;
        }
        return living instanceof EntityLiving && ((EntityLiving) living).getAttackTarget() == player;
    }

    /** Original BladeAbilities.isSickleTarget: foes plus wild mobs, sparing pets, named mobs, golems and villagers. */
    public static boolean isSickleTarget(EntityPlayer player, Entity entity) {
        if (entity == null || entity == player || !(entity instanceof EntityLivingBase)) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        if (!living.isEntityAlive()) {
            return false;
        }
        if (isFoe(player, entity)) {
            return true;
        }
        if (!(living instanceof EntityLiving)) {
            return false;
        }
        EntityLiving mob = (EntityLiving) living;
        if (living instanceof EntityTameable && ((EntityTameable) living).isTamed()) {
            return false;
        }
        if (mob.hasCustomNameTag() || living instanceof EntityGolem || living instanceof EntityVillager) {
            return false;
        }
        return !(player != null && player.isOnSameTeam(living));
    }

    public static boolean flash(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        if (!StellarGear.active(stack, GearEffect.SUN_FLASH)) {
            return false;
        }
        if (!ready(player, FLASH, true) || !pay(player, stack, StellarGear.FE_FLASH)) {
            return false;
        }
        World world = player.worldObj;
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        look.normalize();
        int hit = 0;
        List<?> entities = world.getEntitiesWithinAABB(
            EntityLivingBase.class,
            player.boundingBox.expand(FLASH_RANGE, FLASH_RANGE, FLASH_RANGE));
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase target = (EntityLivingBase) object;
            if (!isFoe(player, target)) {
                continue;
            }
            Vec3 delta = Vec3.createVectorHelper(
                target.posX - eye.xCoord,
                target.posY + target.getEyeHeight() - eye.yCoord,
                target.posZ - eye.zCoord);
            double length = delta.lengthVector();
            if (length > FLASH_RANGE || length < 0.01D) {
                continue;
            }
            if (delta.normalize()
                .dotProduct(look) < FLASH_COS) {
                continue;
            }
            if (!player.canEntityBeSeen(target)) {
                continue;
            }
            if (isBoss(target)) {
                target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20, 0));
            } else {
                target.addPotionEffect(new PotionEffect(Potion.blindness.id, 60, 0));
                target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 60, 1));
                if (target instanceof EntityLiving) {
                    EntityLiving living = (EntityLiving) target;
                    living.setAttackTarget(null);
                    living.getNavigator()
                        .clearPathEntity();
                }
            }
            hit++;
        }
        Vec3 flashAt = eye.addVector(look.xCoord * 1.2D, look.yCoord * 1.2D, look.zCoord * 1.2D);
        Sparks.burst(world, SparkKind.FLASH, flashAt.xCoord, flashAt.yCoord, flashAt.zCoord, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 40; i++) {
            double distance = 1.0D + world.rand.nextDouble() * (FLASH_RANGE - 1.0D);
            double factor = 0.35D * distance / FLASH_RANGE;
            Vec3 cone = look.addVector(
                world.rand.nextGaussian() * factor,
                world.rand.nextGaussian() * factor,
                world.rand.nextGaussian() * factor);
            cone.normalize();
            Vec3 point = eye.addVector(cone.xCoord * distance, cone.yCoord * distance, cone.zCoord * distance);
            Sparks
                .burst(world, SparkKind.END_ROD, point.xCoord, point.yCoord, point.zCoord, 1, 0.0D, 0.0D, 0.0D, 0.01D);
        }
        ServerSounds.playAtEntity(world, player, SoundCues.BLADE_FLASH_RESONATE);
        ServerSounds.playAtEntity(world, player, SoundCues.BLADE_FLASH_TWINKLE);
        cooldown(player, FLASH, StellarGear.CD_FLASH);
        PlayerItems.changed(player);
        return true;
    }

    public static float sickleDamage(ItemStack blade) {
        return sickleDamage(blade, null);
    }

    public static float sickleDamage(ItemStack blade, EntityPlayer player) {
        int sharpness = GearModules.level(blade, StellarModule.SHARPNESS, player);
        return (StellarGear.bladeDamage(blade) + sharpness * 2.5F) * (float) SICKLE_DAMAGE_FACTOR;
    }

    public static boolean sickle(EntityPlayer player, ItemStack stack, Entity hit) {
        if (player == null || stack == null || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        if (!StellarGear.active(stack, GearEffect.PLASMA_ARC)) {
            return false;
        }
        if (!ready(player, SICKLE, false) || !StellarGear.hasEnergy(stack, StellarGear.FE_SICKLE)) {
            return false;
        }
        StellarGear.use(stack, StellarGear.FE_SICKLE, player);
        PlasmaSickleEntity sickle = new PlasmaSickleEntity(player.worldObj, player, sickleDamage(stack, player), hit);
        player.worldObj.spawnEntityInWorld(sickle);
        ServerSounds.playAtEntity(player.worldObj, player, SoundCues.BLADE_SICKLE_SWEEP);
        ServerSounds.playAtEntity(player.worldObj, player, SoundCues.BLADE_SICKLE_BEACON);
        cooldown(player, SICKLE, StellarGear.CD_SICKLE);
        PlayerItems.changed(player);
        return true;
    }

    /** Pull velocity of one foe towards the target: [x, y, z]; the extra downward push is 0.4. */
    public static double[] gravityPull(double dx, double dy, double dz, double currentY) {
        double lengthSq = dx * dx + dy * dy + dz * dz;
        double vx = 0.0D;
        double vz = 0.0D;
        if (lengthSq >= 0.01D) {
            double length = Math.sqrt(lengthSq);
            double scale = Math.min(1.1D, 0.35D + length * 0.15D) / length;
            vx = dx * scale;
            vz = dz * scale;
        }
        double vy = Math.min(0.0D, currentY) - 0.4D;
        return new double[] { vx, vy, vz };
    }

    public static boolean gravity(EntityPlayer player, ItemStack stack, EntityLivingBase target) {
        if (player == null || stack == null || target == null || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        if (!StellarGear.active(stack, GearEffect.GRAVITY)) {
            return false;
        }
        if (!ready(player, GRAVITY, false) || !StellarGear.hasEnergy(stack, StellarGear.FE_GRAVITY)) {
            return false;
        }
        StellarGear.use(stack, StellarGear.FE_GRAVITY, player);
        World world = player.worldObj;
        AxisAlignedBB area = target.boundingBox.expand(GRAVITY_RANGE, GRAVITY_RANGE, GRAVITY_RANGE);
        List<?> entities = world.getEntitiesWithinAABB(EntityLivingBase.class, area);
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) object;
            if (living == target || !isFoe(player, living)) {
                continue;
            }
            double dx = target.posX - living.posX;
            double dy = target.posY - living.posY;
            double dz = target.posZ - living.posZ;
            if (living.getDistanceSqToEntity(target) > GRAVITY_RANGE * GRAVITY_RANGE || isBoss(living)) {
                continue;
            }
            double[] pull = gravityPull(dx, dy, dz, living.motionY);
            living.motionX = pull[0];
            living.motionY = pull[1];
            living.motionZ = pull[2];
            living.velocityChanged = true;
            living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 30, 1));
        }
        if (isBoss(target)) {
            target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20, 0));
        } else {
            if (!target.onGround) {
                target.motionY = -1.5D;
                target.velocityChanged = true;
            }
            target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 30, 2));
        }
        for (int i = 0; i < 36; i++) {
            double angle = Math.PI * 2.0D * i / 36.0D;
            Sparks.burst(
                world,
                SparkKind.REVERSE_PORTAL,
                target.posX + Math.cos(angle) * GRAVITY_RANGE * 0.8D,
                target.posY + 0.3D,
                target.posZ + Math.sin(angle) * GRAVITY_RANGE * 0.8D,
                2,
                0.1D,
                0.1D,
                0.1D,
                0.02D);
        }
        Sparks.burst(
            world,
            SparkKind.SQUID_INK,
            target.posX,
            target.posY + 0.6D,
            target.posZ,
            12,
            0.3D,
            0.3D,
            0.3D,
            0.05D);
        ServerSounds.playAtEntity(world, target, SoundCues.BLADE_GRAVITY_SMASH);
        cooldown(player, GRAVITY, StellarGear.CD_GRAVITY);
        PlayerItems.changed(player);
        return true;
    }

    private static Item chrononItem() {
        try {
            Item item = Item.itemRegistry == null ? null : (Item) Item.itemRegistry.getObject("scc:chronon");
            if (item == null && Item.itemRegistry != null) {
                item = (Item) Item.itemRegistry.getObject("scc_unofficial:chronon");
            }
            return item;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean hasChrononSource(EntityPlayer player, ItemStack stack) {
        Item chronon = chrononItem();
        if (chronon == null) {
            // 1.7.10 port has no Chronon item yet; the FE cost alone pays for Time Stop.
            return true;
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack item = player.inventory.mainInventory[i];
            if (item != null && item.getItem() == chronon) {
                return true;
            }
        }
        return GearLink.linked(stack);
    }

    private static boolean takeChronon(EntityPlayer player, ItemStack stack) {
        if (player.capabilities.isCreativeMode) {
            return true;
        }
        Item chronon = chrononItem();
        if (chronon == null) {
            return true;
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack item = player.inventory.mainInventory[i];
            if (item != null && item.getItem() == chronon) {
                item.stackSize--;
                if (item.stackSize <= 0) {
                    player.inventory.mainInventory[i] = null;
                }
                return true;
            }
        }
        NetworkView view = GearLink
            .view(player, stack, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.TAKE);
        if (view == null) {
            return false;
        }
        ItemStack extracted = view.extract(ItemKey.of(new ItemStack(chronon, 1, 0)), 1, false);
        return extracted != null && extracted.stackSize > 0;
    }

    public static boolean timeStop(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        if (!StellarGear.active(stack, GearEffect.TIME_STOP)) {
            return false;
        }
        if (!ready(player, TIMESTOP, true)) {
            return false;
        }
        if (!player.capabilities.isCreativeMode && !StellarGear.hasEnergy(stack, StellarGear.FE_TIMESTOP)) {
            pay(player, stack, StellarGear.FE_TIMESTOP);
            return false;
        }
        if (!takeChronon(player, stack)) {
            SccNotices.actionBar(player, "scc.gear.msg.nochronon");
            return false;
        }
        StellarGear.use(stack, StellarGear.FE_TIMESTOP, player);
        World world = player.worldObj;
        long until = world.getTotalWorldTime() + StellarGear.TIMESTOP_TICKS;
        int frozen = 0;
        List<?> entities = world.getEntitiesWithinAABB(
            EntityLivingBase.class,
            player.boundingBox.expand(TIMESTOP_RANGE, TIMESTOP_RANGE, TIMESTOP_RANGE));
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase target = (EntityLivingBase) object;
            if (!isFoe(player, target)) {
                continue;
            }
            if (target.getDistanceSqToEntity(player) > TIMESTOP_RANGE * TIMESTOP_RANGE) {
                continue;
            }
            if (isBoss(target)) {
                target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 60, 3));
            } else {
                TimeStop.freeze(target, until);
                frozen++;
            }
        }
        for (int i = 0; i < 64; i++) {
            double angle = Math.PI * 2.0D * i / 64.0D;
            Sparks.burst(
                world,
                SparkKind.REVERSE_PORTAL,
                player.posX + Math.cos(angle) * TIMESTOP_RANGE,
                player.posY + 1.0D,
                player.posZ + Math.sin(angle) * TIMESTOP_RANGE,
                3,
                0.1D,
                0.4D,
                0.1D,
                0.0D);
        }
        ServerSounds.playAtEntity(world, player, SoundCues.BLADE_TIMESTOP_BELL);
        ServerSounds.playAtEntity(world, player, SoundCues.BLADE_TIMESTOP_DEACTIVATE);
        SccNotices.actionBar(
            player,
            new ChatComponentTranslation(
                "scc.gear.msg.timestop",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(frozen),
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(StellarGear.TIMESTOP_TICKS / 20)));
        cooldown(player, TIMESTOP, StellarGear.CD_TIMESTOP);
        PlayerItems.changed(player);
        return true;
    }

}
