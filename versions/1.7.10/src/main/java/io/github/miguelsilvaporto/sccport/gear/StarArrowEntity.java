package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;
import io.netty.buffer.ByteBuf;

/**
 * Star Arrow adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StarArrowEntity.java. It carries the bow tier and bit mask (1 bolt, 2 gravity,
 * 4 seek) in its data watcher, never lands for pickup, and chooses the texture
 * by tier.
 */
public class StarArrowEntity extends EntityArrow implements IEntityAdditionalSpawnData {

    public static final int BOLT = 1;
    public static final int GRAVITY = 2;
    public static final int SEEK = 4;
    private static final int DATA_TIER = 17;
    private static final int DATA_MODE = 18;
    private static final int DATA_EMBER = 19;
    private static final int DATA_STRAIGHT = 20;
    /** The velocity packet of the game cuts every axis off here. */
    private static final double PACKET_LIMIT = 3.89D;
    private static final double SEEK_RANGE = 48.0D;
    private static final double SEEK_COS = Math.cos(Math.toRadians(75.0D));
    private static final int BOLT_LIFE = 30;
    private static final int LIFE = 200;
    private static final int BOLT_HITS = 3;

    private boolean starStraight;
    private boolean starEmber;
    private int starLife;
    private int starTargets;
    private int seekTarget = -1;
    private boolean pulsed;
    private int starTicksInAir;
    private int knockback;
    private final Set<Integer> boltHits = new HashSet<Integer>();

    public StarArrowEntity(World world) {
        super(world);
        this.renderDistanceWeight = 10.0D;
        this.setSize(0.5F, 0.5F);
        this.yOffset = 0.0F;
    }

    public StarArrowEntity(World world, EntityLivingBase shooter, int tier, int mode, boolean ember) {
        this(world);
        this.shootingEntity = shooter;
        this.canBePickedUp = 0;
        this.setTierAndMode(tier, mode);
        this.starEmber = ember;
        this.dataWatcher.updateObject(DATA_EMBER, Byte.valueOf((byte) (ember ? 1 : 0)));
        this.setDamage(StellarGear.BOW_DAMAGE[Math.max(0, Math.min(StellarGear.MAX_TIER, tier))]);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_TIER, Byte.valueOf((byte) 0));
        this.dataWatcher.addObject(DATA_MODE, Byte.valueOf((byte) 0));
        this.dataWatcher.addObject(DATA_EMBER, Byte.valueOf((byte) 0));
        this.dataWatcher.addObject(DATA_STRAIGHT, Byte.valueOf((byte) 0));
    }

    private void setTierAndMode(int tier, int mode) {
        int clamped = Math.max(0, Math.min(StellarGear.MAX_TIER, tier));
        this.dataWatcher.updateObject(DATA_TIER, Byte.valueOf((byte) clamped));
        this.dataWatcher.updateObject(DATA_MODE, Byte.valueOf((byte) mode));
    }

    public int tier() {
        return this.dataWatcher.getWatchableObjectByte(DATA_TIER) & 0xFF;
    }

    /** Original StarArrowRenderer.getBlockLightLevel: 15, full bright in dark places. */
    @Override
    public int getBrightnessForRender(float partialTicks) {
        return 0xF000F0;
    }

    public int mode() {
        return this.dataWatcher.getWatchableObjectByte(DATA_MODE) & 0xFF;
    }

    public boolean has(int bit) {
        return (mode() & bit) != 0;
    }

    public boolean isEmber() {
        return this.starEmber || (this.dataWatcher.getWatchableObjectByte(DATA_EMBER) & 1) != 0;
    }

    public void setEmber(boolean ember) {
        this.starEmber = ember;
        this.dataWatcher.updateObject(DATA_EMBER, Byte.valueOf((byte) (ember ? 1 : 0)));
    }

    public void setStraight(boolean straight) {
        this.starStraight = straight;
        this.dataWatcher.updateObject(DATA_STRAIGHT, Byte.valueOf((byte) (straight ? 1 : 0)));
    }

    public boolean isStraight() {
        return starStraight || dataWatcher.getWatchableObjectByte(DATA_STRAIGHT) != 0;
    }

    public void setTargets(int targets) {
        this.starTargets = targets;
    }

    public int targetMode() {
        return starTargets;
    }

    public int seekTarget() {
        return seekTarget;
    }

    public void setKnockbackStrength(int strength) {
        this.knockback = strength;
    }

    public void shootFromPlayer(EntityPlayer player, float yawOffset, float speed, float inaccuracy) {
        float yaw = player.rotationYaw + yawOffset;
        float pitch = player.rotationPitch;
        double dirX = -MathHelper.sin(yaw / 180.0F * (float) Math.PI)
            * MathHelper.cos(pitch / 180.0F * (float) Math.PI);
        double dirY = -MathHelper.sin(pitch / 180.0F * (float) Math.PI);
        double dirZ = MathHelper.cos(yaw / 180.0F * (float) Math.PI) * MathHelper.cos(pitch / 180.0F * (float) Math.PI);
        double startX = player.posX + dirX * 0.16D;
        double startY = player.posY + player.getEyeHeight() - 0.1D;
        double startZ = player.posZ + dirZ * 0.16D;
        this.setLocationAndAngles(startX, startY, startZ, yaw, pitch);
        this.setPosition(startX, startY, startZ);
        this.yOffset = 0.0F;
        this.setThrowableHeading(dirX, dirY, dirZ, speed, inaccuracy);
    }

    @Override
    public void onUpdate() {
        // Entity base tick only; EntityArrow.onUpdate is replaced by this port's star arrow physics.
        super.onEntityUpdate();
        if (worldObj.isRemote) {
            trail();
            flyOnClient();
            return;
        }
        if (++starLife > (has(BOLT) ? BOLT_LIFE : LIFE)) {
            vanish();
            return;
        }
        if (has(SEEK) && !inGroundCustom()) {
            steer();
        }
        starTicksInAir++;
        Vec3 from = Vec3.createVectorHelper(posX, posY, posZ);
        Vec3 to = Vec3.createVectorHelper(posX + motionX, posY + motionY, posZ + motionZ);
        MovingObjectPosition blockHit = worldObj.func_147447_a(from, to, false, true, false);
        Vec3 limit = blockHit == null ? to : blockHit.hitVec;
        double blockDistance = blockHit == null ? Double.MAX_VALUE : from.distanceTo(blockHit.hitVec);
        Entity hit = null;
        double best = blockDistance;
        AxisAlignedBB search = boundingBox.addCoord(motionX, motionY, motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        List<?> entities = worldObj.getEntitiesWithinAABBExcludingEntity(this, search);
        for (Object object : entities) {
            if (!(object instanceof Entity)) {
                continue;
            }
            Entity entity = (Entity) object;
            if (!entity.canBeCollidedWith() || !canHitEntity(entity)) {
                continue;
            }
            if (entity == shootingEntity && starTicksInAir < 5) {
                continue;
            }
            AxisAlignedBB box = entity.boundingBox.expand(0.3D, 0.3D, 0.3D);
            MovingObjectPosition intercept = box.calculateIntercept(from, limit);
            if (intercept == null) {
                continue;
            }
            double distance = from.distanceTo(intercept.hitVec);
            if (distance < best) {
                best = distance;
                hit = entity;
            }
        }
        if (hit != null) {
            boolean vanishNow = hitEntity(hit, from, blockHit == null ? to : blockHit.hitVec);
            if (vanishNow) {
                return;
            }
            if (has(BOLT) && isDead) {
                return;
            }
        } else if (blockHit != null) {
            pulse(blockHit.hitVec.xCoord, blockHit.hitVec.yCoord, blockHit.hitVec.zCoord);
            posX = blockHit.hitVec.xCoord;
            posY = blockHit.hitVec.yCoord;
            posZ = blockHit.hitVec.zCoord;
            ServerSounds.playAt(worldObj, posX, posY, posZ, SoundCues.starArrowGroundHit(rand.nextFloat()));
            vanish();
            return;
        }
        advance();
    }

    /**
     * The player's own game moves the arrow as well; waiting for the server's packets let it hang in front of the bow.
     */
    private void flyOnClient() {
        Vec3 from = Vec3.createVectorHelper(posX, posY, posZ);
        Vec3 to = Vec3.createVectorHelper(posX + motionX, posY + motionY, posZ + motionZ);
        MovingObjectPosition hit = worldObj.func_147447_a(from, to, false, true, false);
        if (hit != null) {
            // The server takes it away; until then it rests where it struck.
            setPosition(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord);
            motionX = 0.0D;
            motionY = 0.0D;
            motionZ = 0.0D;
            return;
        }
        if (motionX != 0.0D || motionY != 0.0D || motionZ != 0.0D) {
            advance();
        }
    }

    @Override
    public void writeSpawnData(ByteBuf data) {
        data.writeDouble(motionX);
        data.writeDouble(motionY);
        data.writeDouble(motionZ);
    }

    @Override
    public void readSpawnData(ByteBuf data) {
        motionX = data.readDouble();
        motionY = data.readDouble();
        motionZ = data.readDouble();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void setVelocity(double x, double y, double z) {
        if (Math.abs(x) < PACKET_LIMIT && Math.abs(y) < PACKET_LIMIT && Math.abs(z) < PACKET_LIMIT) {
            super.setVelocity(x, y, z);
        }
    }

    /** One tick of flight, the same on both sides. */
    private void advance() {
        posX += motionX;
        posY += motionY;
        posZ += motionZ;
        float horizontal = MathHelper.sqrt_double(motionX * motionX + motionZ * motionZ);
        rotationYaw = (float) (Math.atan2(motionX, motionZ) * 180.0D / Math.PI);
        rotationPitch = (float) (Math.atan2(motionY, horizontal) * 180.0D / Math.PI);
        while (rotationPitch - prevRotationPitch < -180.0F) {
            prevRotationPitch -= 360.0F;
        }
        while (rotationPitch - prevRotationPitch >= 180.0F) {
            prevRotationPitch += 360.0F;
        }
        while (rotationYaw - prevRotationYaw < -180.0F) {
            prevRotationYaw -= 360.0F;
        }
        while (rotationYaw - prevRotationYaw >= 180.0F) {
            prevRotationYaw += 360.0F;
        }
        float drag = 0.99F;
        if (isInWater()) {
            for (int i = 0; i < 4; i++) {
                worldObj.spawnParticle(
                    "bubble",
                    posX - motionX * 0.25D,
                    posY - motionY * 0.25D,
                    posZ - motionZ * 0.25D,
                    motionX,
                    motionY,
                    motionZ);
            }
            drag = 0.8F;
        }
        if (isWet()) {
            extinguish();
        }
        motionX *= drag;
        motionY *= drag;
        motionZ *= drag;
        if (!isStraight() && !has(SEEK) && !has(BOLT)) {
            motionY -= 0.05D;
        }
        setPosition(posX, posY, posZ);
    }

    private boolean inGroundCustom() {
        // Star arrows vanish when hitting a block; kept for seek parity if a port keeps one alive.
        return isDead;
    }

    private boolean canHitEntity(Entity entity) {
        if (entity == null || entity == this || !entity.isEntityAlive()) {
            return false;
        }
        if (!has(BOLT)) {
            return true;
        }
        if (!(shootingEntity instanceof EntityPlayer)) {
            return true;
        }
        if (boltHits.contains(entity.getEntityId())) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) shootingEntity;
        if (starTargets == 3) {
            return BowAbilities.isSickleTarget(player, entity);
        }
        return BowAbilities.isTarget(player, entity, starTargets);
    }

    /** Returns true when the arrow was removed. */
    private boolean hitEntity(Entity target, Vec3 from, Vec3 to) {
        double speed = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
        int amount = MathHelper.ceiling_double_int(speed * getDamage());
        if (getIsCritical()) {
            amount += rand.nextInt(amount / 2 + 2);
        }
        DamageSource source = DamageSource.causeArrowDamage(this, shootingEntity == null ? this : shootingEntity);
        if (isEmber()) {
            target.setFire(5);
        }
        boolean hurt = target.attackEntityFrom(source, (float) Math.max(0, amount));
        if (hurt) {
            if (target instanceof EntityLivingBase) {
                EntityLivingBase living = (EntityLivingBase) target;
                if (!worldObj.isRemote) {
                    living.setArrowCountInEntity(living.getArrowCountInEntity() + 1);
                }
                if (knockback > 0) {
                    float horizontal = MathHelper.sqrt_double(motionX * motionX + motionZ * motionZ);
                    if (horizontal > 0.0F) {
                        target.addVelocity(
                            motionX * knockback * 0.6D / horizontal,
                            0.1D,
                            motionZ * knockback * 0.6D / horizontal);
                    }
                }
                if (shootingEntity instanceof EntityLivingBase) {
                    net.minecraft.enchantment.EnchantmentHelper.func_151384_a(living, shootingEntity);
                    net.minecraft.enchantment.EnchantmentHelper
                        .func_151385_b((EntityLivingBase) shootingEntity, living);
                }
            }
            if (has(BOLT)) {
                ServerSounds.playAt(worldObj, posX, posY, posZ, SoundCues.ARROW_BOLT_HIT);
            } else {
                ServerSounds.playAt(worldObj, posX, posY, posZ, SoundCues.starArrowEntityHit(rand.nextFloat()));
            }
            if (has(BOLT) && !worldObj.isRemote) {
                Sparks.burst(
                    worldObj,
                    SparkKind.ELECTRIC_SPARK,
                    target.posX,
                    target.posY + target.height * 0.5D,
                    target.posZ,
                    6,
                    0.2D,
                    0.3D,
                    0.2D,
                    0.1D);
            }
        } else {
            motionX *= -0.1D;
            motionY *= -0.1D;
            motionZ *= -0.1D;
            rotationYaw += 180.0F;
            prevRotationYaw += 180.0F;
            starTicksInAir = 0;
        }
        pulse(target.posX, target.posY + target.height * 0.5D, target.posZ);
        if (has(BOLT)) {
            boltHits.add(target.getEntityId());
            if (boltHits.size() >= BOLT_HITS) {
                vanish();
                return true;
            }
            return false;
        }
        vanish();
        return true;
    }

    private void steer() {
        if (!(shootingEntity instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) shootingEntity;
        double speed = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
        if (speed < 0.05D) {
            return;
        }
        Vec3 dir = Vec3.createVectorHelper(motionX / speed, motionY / speed, motionZ / speed);
        Vec3 position = Vec3.createVectorHelper(posX, posY, posZ);
        EntityLivingBase target = null;
        Entity existing = seekTarget < 0 ? null : worldObj.getEntityByID(seekTarget);
        if (existing instanceof EntityLivingBase) {
            EntityLivingBase candidate = (EntityLivingBase) existing;
            if (candidate.isEntityAlive() && candidate.getDistanceSqToEntity(this) < SEEK_RANGE * SEEK_RANGE
                && BowAbilities.isTarget(player, candidate, starTargets)) {
                target = candidate;
            }
        }
        if (target == null) {
            seekTarget = -1;
            if ((ticksExisted & 1) != 0 && ticksExisted > 1) {
                return;
            }
            target = acquire(player, position, dir);
            if (target == null) {
                return;
            }
            seekTarget = target.getEntityId();
        }
        Vec3 aim = aimPoint(target);
        double distance = aim.distanceTo(position);
        double goalSpeed = Math.max(speed, 1.8D);
        aim = aim.addVector(
            target.motionX * Math.min(10.0D, distance / goalSpeed) * 0.5D,
            target.motionY * Math.min(10.0D, distance / goalSpeed) * 0.5D,
            target.motionZ * Math.min(10.0D, distance / goalSpeed) * 0.5D);
        Vec3 desired = aim.subtract(position)
            .normalize();
        double turn = distance < 6.0D ? 1.0D : 0.6D;
        Vec3 blended = dir
            .addVector(
                (desired.xCoord - dir.xCoord) * turn,
                (desired.yCoord - dir.yCoord) * turn,
                (desired.zCoord - dir.zCoord) * turn)
            .normalize();
        motionX = blended.xCoord * goalSpeed;
        motionY = blended.yCoord * goalSpeed;
        motionZ = blended.zCoord * goalSpeed;
        setStraight(true);
        velocityChanged = true;
        isAirBorne = true; // the tracker tells the players at once, not only every second
    }

    private EntityLivingBase acquire(EntityPlayer player, Vec3 position, Vec3 dir) {
        EntityLivingBase best = null;
        double bestScore = Double.MAX_VALUE;
        List<?> entities = worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, boundingBox.expand(SEEK_RANGE, SEEK_RANGE, SEEK_RANGE));
        for (Object object : entities) {
            EntityLivingBase candidate = (EntityLivingBase) object;
            if (candidate == player || !candidate.isEntityAlive() || !candidate.canBeCollidedWith()) {
                continue;
            }
            if (!BowAbilities.isTarget(player, candidate, starTargets)) {
                continue;
            }
            Vec3 aim = aimPoint(candidate);
            Vec3 delta = aim.subtract(position);
            double distance = delta.lengthVector();
            if (distance > SEEK_RANGE || distance < 0.3D) {
                continue;
            }
            double dot = delta.xCoord / distance * dir.xCoord + delta.yCoord / distance * dir.yCoord
                + delta.zCoord / distance * dir.zCoord;
            if (dot < SEEK_COS) {
                continue;
            }
            double score = distance * (1.0D + (1.0D - dot) * 6.0D);
            if (score >= bestScore) {
                continue;
            }
            if (worldObj.rayTraceBlocks(position, aim) != null) {
                continue;
            }
            best = candidate;
            bestScore = score;
        }
        return best;
    }

    private static Vec3 aimPoint(EntityLivingBase entity) {
        return Vec3.createVectorHelper(entity.posX, entity.posY + entity.height * 0.5D, entity.posZ);
    }

    private void pulse(double x, double y, double z) {
        if (!pulsed && has(GRAVITY) && shootingEntity instanceof EntityPlayer) {
            pulsed = true;
            BowAbilities.gravityPulse(worldObj, (EntityPlayer) shootingEntity, x, y, z);
        }
    }

    private void vanish() {
        if (worldObj != null && !worldObj.isRemote) {
            Sparks.dust(worldObj, posX, posY, posZ, 6, 0.15D, 0.15D, 0.15D, 0.0D, color(tier(), true), 0.8F);
            Sparks.burst(worldObj, SparkKind.ELECTRIC_SPARK, posX, posY, posZ, 4, 0.1D, 0.1D, 0.1D, 0.08D);
        }
        setDead();
    }

    static int color(int tier, boolean bright) {
        switch (tier) {
            case 0:
                return bright ? 14209256 : 10129328;
            case 1:
                return bright ? 16747630 : 13781050;
            case 2:
                return bright ? 16771194 : 15777324;
            case 3:
                return bright ? 10274047 : 4161010;
            case 4:
                return bright ? 16051455 : 11570416;
            default:
                return bright ? 16756312 : 9059536;
        }
    }

    @SideOnly(Side.CLIENT)
    private void trail() {
        if (inGroundCustom()) {
            return;
        }
        int particleCount = has(BOLT) ? 3 : 1;
        float size = has(BOLT) ? 0.8F : 0.5F;
        for (int i = 0; i < particleCount; i++) {
            double f = (double) i / particleCount;
            SparkClient.dust(
                worldObj,
                posX - motionX * f,
                posY - motionY * f,
                posZ - motionZ * f,
                0.0D,
                0.0D,
                0.0D,
                color(tier(), rand.nextBoolean()),
                size);
        }
        if (has(BOLT) && rand.nextInt(2) == 0) {
            SparkClient.spawn(worldObj, SparkKind.ELECTRIC_SPARK, posX, posY, posZ, 0.0D, 0.0D, 0.0D, 0xFFFFFF, 1.0F);
        }
        if (has(GRAVITY) && rand.nextInt(2) == 0) {
            SparkClient.spawn(worldObj, SparkKind.REVERSE_PORTAL, posX, posY, posZ, 0.0D, 0.0D, 0.0D, 0xFFFFFF, 1.0F);
        }
    }

    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        // Star arrows cannot be picked up.
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setByte("StarTier", (byte) tier());
        tag.setByte("StarMode", (byte) mode());
        tag.setBoolean("StarEmber", isEmber());
        tag.setBoolean("StarStraight", starStraight);
        tag.setShort("StarLife", (short) starLife);
        tag.setByte("StarTargets", (byte) starTargets);
        tag.setDouble("StarKnockback", knockback);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("StarTier")) {
            setTierAndMode(tag.getByte("StarTier") & 0xFF, tag.getByte("StarMode") & 0xFF);
        }
        starEmber = tag.getBoolean("StarEmber");
        dataWatcher.updateObject(DATA_EMBER, Byte.valueOf((byte) (starEmber ? 1 : 0)));
        starStraight = tag.getBoolean("StarStraight");
        starLife = tag.getShort("StarLife");
        starTargets = tag.getByte("StarTargets") & 0xFF;
        knockback = (int) tag.getDouble("StarKnockback");
        canBePickedUp = 0;
    }
}
