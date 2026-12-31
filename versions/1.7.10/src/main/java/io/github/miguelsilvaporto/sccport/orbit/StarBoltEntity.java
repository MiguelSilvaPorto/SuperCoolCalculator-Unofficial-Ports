/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star bolt of the Gunner satellite,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarBoltEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.BladeAbilities;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/** A short-lived projectile that damages up to two foes and returns harmlessly or vanishes on blocks. */
public class StarBoltEntity extends Entity {

    private static final int LIFE = 24;
    private static final double SPEED = 1.1D;

    private int age;
    private int hitsLeft = 1;
    private boolean glowCombo;
    private Entity owner;
    private final Set<Integer> hit = new HashSet<Integer>();

    public StarBoltEntity(World world) {
        super(world);
        setSize(0.2F, 0.2F);
        noClip = true;
    }

    public StarBoltEntity(World world, EntityPlayer player, Vec3 start, Vec3 target) {
        this(world, player, start, target, 1, false);
    }

    public StarBoltEntity(World world, EntityPlayer player, Vec3 start, Vec3 target, int targets, boolean glowCombo) {
        this(world);
        this.hitsLeft = Math.max(1, targets);
        this.glowCombo = glowCombo;
        this.owner = player;
        setPosition(start.xCoord, start.yCoord, start.zCoord);
        // 1.7.10 Vec3.subtract subtracts this from its argument, so compute the direction directly.
        double dx = target.xCoord - start.xCoord;
        double dy = target.yCoord - start.yCoord;
        double dz = target.zCoord - start.zCoord;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length > 1.0E-6D) {
            motionX = dx / length * SPEED;
            motionY = dy / length * SPEED;
            motionZ = dz / length * SPEED;
        } else {
            motionX = 0.0D;
            motionY = 0.0D;
            motionZ = 0.0D;
        }
    }

    @Override
    protected void entityInit() {}

    @Override
    public void onUpdate() {
        if (worldObj == null) {
            return;
        }
        double fromX = posX;
        double fromY = posY;
        double fromZ = posZ;
        double nextX = fromX + motionX;
        double nextY = fromY + motionY;
        double nextZ = fromZ + motionZ;
        super.onUpdate();
        if (isDead) {
            return;
        }
        if (worldObj.isRemote) {
            setPosition(nextX, nextY, nextZ);
            if (++age > LIFE) {
                setDead();
            }
            return;
        }
        Vec3 from = Vec3.createVectorHelper(fromX, fromY, fromZ);
        Vec3 to = Vec3.createVectorHelper(nextX, nextY, nextZ);
        MovingObjectPosition blockHit = worldObj.rayTraceBlocks(from, to, false);
        boolean blocked = blockHit != null && blockHit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
        if (blocked) {
            nextX = blockHit.hitVec.xCoord;
            nextY = blockHit.hitVec.yCoord;
            nextZ = blockHit.hitVec.zCoord;
        }
        if (owner instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) owner;
            AxisAlignedBB swept = AxisAlignedBB
                .getBoundingBox(
                    Math.min(boundingBox.minX, boundingBox.minX + motionX),
                    Math.min(boundingBox.minY, boundingBox.minY + motionY),
                    Math.min(boundingBox.minZ, boundingBox.minZ + motionZ),
                    Math.max(boundingBox.maxX, boundingBox.maxX + motionX),
                    Math.max(boundingBox.maxY, boundingBox.maxY + motionY),
                    Math.max(boundingBox.maxZ, boundingBox.maxZ + motionZ))
                .expand(0.2D, 0.2D, 0.2D);
            List<EntityLivingBase> living = worldObj.getEntitiesWithinAABB(EntityLivingBase.class, swept);
            for (EntityLivingBase target : living) {
                if (target == null || target == player
                    || hit.contains(Integer.valueOf(target.getEntityId()))
                    || !BladeAbilities.isFoe(player, target)) {
                    continue;
                }
                hit.add(Integer.valueOf(target.getEntityId()));
                float damage = damage(target);
                if (damage > 0.0F) {
                    target.attackEntityFrom(DamageSource.causeThrownDamage(this, player), damage);
                    if (glowCombo) {
                        OrbitGlow.mark(target, 100);
                    }
                    Sparks.burst(
                        worldObj,
                        SparkKind.CRIT,
                        target.posX,
                        target.posY + target.height * 0.6D,
                        target.posZ,
                        4,
                        0.1D,
                        0.1D,
                        0.1D,
                        0.1D);
                }
                if (--hitsLeft <= 0) {
                    setPosition(nextX, nextY, nextZ);
                    vanish();
                    return;
                }
            }
        }
        if (!blocked && ++age <= LIFE) {
            setPosition(nextX, nextY, nextZ);
        } else {
            setPosition(nextX, nextY, nextZ);
            vanish();
        }
    }

    private float damage(EntityLivingBase target) {
        float damage = 4.0F;
        if (target.getCreatureAttribute() == EnumCreatureAttribute.UNDEAD) {
            damage *= 1.5F;
        }
        if (glowCombo && OrbitGlow.glowing(target)) {
            damage *= 1.25F;
        }
        return damage;
    }

    private void vanish() {
        Sparks.burst(worldObj, SparkKind.END_ROD, posX, posY, posZ, 5, 0.1D, 0.1D, 0.1D, 0.05D);
        setDead();
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isBurning() {
        return false;
    }

    @Override
    public void setFire(int seconds) {}

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {}

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {}
}
