package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Thrown plasma sickle adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * PlasmaSickleEntity.java. It flies for up to 14 ticks, cuts up to 5 valid targets, gains 15 %
 * damage per bounce and turns towards the next creature within 9 blocks.
 */
public class PlasmaSickleEntity extends Entity {

    public static final int LIFE = 14;
    public static final int MAX_HITS = 5;
    public static final double SPEED = 1.8D;
    public static final double BOUNCE_RANGE = 9.0D;
    public static final float BOUNCE_BONUS = 0.15F;
    public static final float KNOCKBACK = 0.35F;

    private float damage;
    private int age;
    private int bounces;
    private EntityPlayer owner;
    private String ownerName;
    private final Set<Integer> hitIds = new HashSet<Integer>();

    public PlasmaSickleEntity(World world) {
        super(world);
        setSize(0.6F, 0.6F);
        yOffset = 0.2F;
        noClip = true;
    }

    public PlasmaSickleEntity(World world, EntityPlayer owner, float damage, Entity excluded) {
        this(world);
        this.damage = damage;
        this.owner = owner;
        this.ownerName = owner == null ? null : owner.getCommandSenderName();
        if (owner != null) {
            Vec3 look = owner.getLookVec();
            setPosition(
                owner.posX + look.xCoord * 0.6D,
                owner.posY + owner.getEyeHeight() - 0.4D + look.yCoord * 0.6D,
                owner.posZ + look.zCoord * 0.6D);
            motionX = look.xCoord * SPEED;
            motionY = look.yCoord * SPEED;
            motionZ = look.zCoord * SPEED;
        }
        if (excluded != null) {
            hitIds.add(Integer.valueOf(excluded.getEntityId()));
        }
    }

    @Override
    protected void entityInit() {}

    public static float damageWithBounces(float base, int bounces) {
        return base * (1.0F + BOUNCE_BONUS * bounces);
    }

    public float damage() {
        return damageWithBounces(damage, bounces);
    }

    public int bounces() {
        return bounces;
    }

    public int age() {
        return age;
    }

    /** Original PlasmaSickleRenderer.getBlockLightLevel: 15, full bright in dark places. */
    @Override
    public int getBrightnessForRender(float partialTicks) {
        return 0xF000F0;
    }

    public boolean hasHit(int entityId) {
        return hitIds.contains(Integer.valueOf(entityId));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj == null) {
            return;
        }
        Vec3 from = Vec3.createVectorHelper(posX, posY, posZ);
        Vec3 motion = Vec3.createVectorHelper(motionX, motionY, motionZ);
        Vec3 to = from.addVector(motion.xCoord, motion.yCoord, motion.zCoord);
        if (worldObj.isRemote) {
            trail(from, motion);
            setPosition(to.xCoord, to.yCoord, to.zCoord);
            return;
        }
        net.minecraft.util.MovingObjectPosition blockHit = worldObj.rayTraceBlocks(from, to);
        boolean stoppedByBlock = blockHit != null;
        if (blockHit != null) {
            to = Vec3.createVectorHelper(blockHit.hitVec.xCoord, blockHit.hitVec.yCoord, blockHit.hitVec.zCoord);
        }
        EntityPlayer owner = owner();
        if (owner != null) {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                Math.min(from.xCoord, to.xCoord) - 0.35D,
                Math.min(from.yCoord, to.yCoord) - 0.35D,
                Math.min(from.zCoord, to.zCoord) - 0.35D,
                Math.max(from.xCoord, to.xCoord) + 0.35D,
                Math.max(from.yCoord, to.yCoord) + 0.35D,
                Math.max(from.zCoord, to.zCoord) + 0.35D);
            List<?> entities = worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box);
            for (Object object : entities) {
                if (!(object instanceof EntityLivingBase)) {
                    continue;
                }
                EntityLivingBase living = (EntityLivingBase) object;
                if (hitIds.contains(Integer.valueOf(living.getEntityId())) || living == owner
                    || !BladeAbilities.isSickleTarget(owner, living)) {
                    continue;
                }
                hitIds.add(Integer.valueOf(living.getEntityId()));
                strike(owner, living);
                if (hitIds.size() >= MAX_HITS) {
                    vanish();
                    return;
                }
                EntityLivingBase next = nextTarget(owner, living);
                if (next != null) {
                    Vec3 center = centerOf(living);
                    Vec3 targetCenter = centerOf(next);
                    Vec3 direction = Vec3
                        .createVectorHelper(
                            targetCenter.xCoord - center.xCoord,
                            targetCenter.yCoord - center.yCoord,
                            targetCenter.zCoord - center.zCoord)
                        .normalize();
                    arc(center, targetCenter);
                    bounces++;
                    age = Math.max(0, age - 6);
                    setPosition(
                        center.xCoord + direction.xCoord * 0.5D,
                        center.yCoord + direction.yCoord * 0.5D,
                        center.zCoord + direction.zCoord * 0.5D);
                    motionX = direction.xCoord * SPEED;
                    motionY = direction.yCoord * SPEED;
                    motionZ = direction.zCoord * SPEED;
                    velocityChanged = true;
                    return;
                }
            }
        }
        if (!stoppedByBlock && ++age <= LIFE) {
            setPosition(to.xCoord, to.yCoord, to.zCoord);
        } else {
            vanish();
        }
    }

    private EntityPlayer owner() {
        if (owner == null && ownerName != null && worldObj != null) {
            owner = worldObj.getPlayerEntityByName(ownerName);
        }
        return owner;
    }

    private EntityLivingBase nextTarget(EntityPlayer owner, EntityLivingBase from) {
        AxisAlignedBB area = from.boundingBox.expand(BOUNCE_RANGE, BOUNCE_RANGE, BOUNCE_RANGE);
        List<?> entities = worldObj.getEntitiesWithinAABB(EntityLivingBase.class, area);
        EntityLivingBase best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase candidate = (EntityLivingBase) object;
            if (candidate == from || hitIds.contains(Integer.valueOf(candidate.getEntityId()))
                || !BladeAbilities.isSickleTarget(owner, candidate)) {
                continue;
            }
            double distance = candidate.getDistanceSqToEntity(from);
            if (distance > BOUNCE_RANGE * BOUNCE_RANGE || !from.canEntityBeSeen(candidate)) {
                continue;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    private void strike(EntityPlayer owner, EntityLivingBase target) {
        float amount = damage();
        target.attackEntityFrom(DamageSource.causeThrownDamage(this, owner), amount);
        target.knockBack(owner, KNOCKBACK, -motionX, -motionZ);
        Vec3 center = centerOf(target);
        Sparks.burst(
            worldObj,
            SparkKind.FLAME,
            center.xCoord,
            center.yCoord,
            center.zCoord,
            14,
            0.25D,
            0.35D,
            0.25D,
            0.08D);
        Sparks.burst(
            worldObj,
            SparkKind.ELECTRIC_SPARK,
            center.xCoord,
            center.yCoord,
            center.zCoord,
            18,
            0.3D,
            0.4D,
            0.3D,
            0.35D);
        Sparks.burst(
            worldObj,
            SparkKind.END_ROD,
            center.xCoord,
            center.yCoord,
            center.zCoord,
            6,
            0.2D,
            0.3D,
            0.2D,
            0.12D);
        ServerSounds.playAtEntity(worldObj, target, SoundCues.sickleHit(bounces));
        ServerSounds.playAtEntity(worldObj, target, SoundCues.SICKLE_HIT_TRIDENT);
    }

    private static Vec3 centerOf(EntityLivingBase entity) {
        return Vec3.createVectorHelper(entity.posX, entity.posY + entity.height * 0.5D, entity.posZ);
    }

    private void arc(Vec3 from, Vec3 to) {
        int steps = Math.max(4, (int) (from.distanceTo(to) / 0.3D));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / (double) steps;
            Vec3 point = Vec3.createVectorHelper(
                from.xCoord + (to.xCoord - from.xCoord) * t,
                from.yCoord + (to.yCoord - from.yCoord) * t,
                from.zCoord + (to.zCoord - from.zCoord) * t);
            double jitter = Math.sin(t * Math.PI) * 0.25D;
            double px = point.xCoord + (worldObj.rand.nextDouble() - 0.5D) * jitter;
            double py = point.yCoord + (worldObj.rand.nextDouble() - 0.5D) * jitter;
            double pz = point.zCoord + (worldObj.rand.nextDouble() - 0.5D) * jitter;
            Sparks.burst(
                worldObj,
                (i & 1) == 0 ? SparkKind.ELECTRIC_SPARK : SparkKind.FLAME,
                px,
                py,
                pz,
                1,
                0.0D,
                0.0D,
                0.0D,
                0.0D);
        }
    }

    public void vanish() {
        if (worldObj != null && !worldObj.isRemote) {
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8.0D;
                Sparks.burst(
                    worldObj,
                    SparkKind.FLAME,
                    posX,
                    posY + 0.25D,
                    posZ,
                    0,
                    Math.cos(angle),
                    0.05D,
                    Math.sin(angle),
                    0.18D);
            }
            Sparks.burst(worldObj, SparkKind.ELECTRIC_SPARK, posX, posY, posZ, 14, 0.3D, 0.1D, 0.3D, 0.25D);
            ServerSounds.playAt(worldObj, posX, posY, posZ, SoundCues.SICKLE_VANISH_FIZZ);
        }
        setDead();
    }

    @SideOnly(Side.CLIENT)
    private void trail(Vec3 at, Vec3 velocity) {
        Vec3 dir = velocity.lengthVector() < 0.001D ? Vec3.createVectorHelper(0.0D, 0.0D, 1.0D) : velocity.normalize();
        Vec3 side = Vec3.createVectorHelper(-dir.zCoord, 0.0D, dir.xCoord);
        if (side.lengthVector() < 0.001D) {
            side = Vec3.createVectorHelper(1.0D, 0.0D, 0.0D);
        }
        side.normalize();
        for (int i = -4; i <= 4; i++) {
            double s = i * 0.2D;
            SparkClient.spawn(
                worldObj,
                SparkKind.FLAME,
                at.xCoord + side.xCoord * s - dir.xCoord * s * s * 0.018D,
                at.yCoord + 0.25D,
                at.zCoord + side.zCoord * s - dir.zCoord * s * s * 0.018D,
                -dir.xCoord * 0.02D,
                0.0D,
                -dir.zCoord * 0.02D,
                0xFFFFFF,
                1.0F);
        }
        for (int sign = -1; sign <= 1; sign += 2) {
            SparkClient.spawn(
                worldObj,
                SparkKind.GLOW,
                at.xCoord + side.xCoord * sign * 0.95D - dir.xCoord * 0.3D,
                at.yCoord + 0.25D,
                at.zCoord + side.zCoord * sign * 0.95D - dir.zCoord * 0.3D,
                0.0D,
                0.0D,
                0.0D,
                0xFFFFFF,
                1.0F);
        }
        SparkClient.spawn(
            worldObj,
            SparkKind.ELECTRIC_SPARK,
            at.xCoord,
            at.yCoord + 0.25D,
            at.zCoord,
            0.0D,
            0.0D,
            0.0D,
            0xFFFFFF,
            1.0F);
        if (rand.nextInt(2) == 0) {
            SparkClient.spawn(
                worldObj,
                SparkKind.END_ROD,
                at.xCoord,
                at.yCoord + 0.25D,
                at.zCoord,
                -dir.xCoord * 0.05D,
                0.01D,
                -dir.zCoord * 0.05D,
                0xFFFFFF,
                1.0F);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setFloat("Damage", damage);
        tag.setInteger("Age", age);
        tag.setInteger("Bounces", bounces);
        if (ownerName != null) {
            tag.setString("OwnerName", ownerName);
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        damage = tag.getFloat("Damage");
        age = tag.getInteger("Age");
        bounces = tag.getInteger("Bounces");
        ownerName = tag.hasKey("OwnerName") ? tag.getString("OwnerName") : null;
    }
}
