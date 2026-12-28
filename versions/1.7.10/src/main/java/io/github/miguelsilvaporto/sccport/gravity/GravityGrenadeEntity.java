/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Grenade in flight and as a tiny black hole,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/GravityGrenadeEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class GravityGrenadeEntity extends EntityThrowable {

    private static final int OPEN = 20;
    private int well;
    private UUID owner;
    private String ownerName = "";

    public GravityGrenadeEntity(World world) {
        super(world);
    }

    public GravityGrenadeEntity(World world, EntityLivingBase thrower) {
        super(world, thrower);
        // The thrown things of 1.7.10 start beside the head, those of the original in front of the eyes.
        setPosition(thrower.posX, thrower.boundingBox.minY + thrower.getEyeHeight() - 0.1D, thrower.posZ);
        if (thrower instanceof EntityPlayer) {
            owner = thrower.getUniqueID();
            ownerName = thrower.getCommandSenderName();
        }
    }

    @Override
    protected float func_70182_d() {
        return 1.2F;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(OPEN, Byte.valueOf((byte) 0));
    }

    int well() {
        return well;
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        if (well > 0 || worldObj.isRemote) {
            return;
        }
        double x = hit.hitVec.xCoord;
        double y = hit.hitVec.yCoord;
        double z = hit.hitVec.zCoord;
        if (hit.entityHit != null) {
            // Here the hit of a creature carries its feet, not the point that was hit.
            x = posX;
            y = posY;
            z = posZ;
        }
        motionX = 0.0D;
        motionY = 0.0D;
        motionZ = 0.0D;
        setPosition(x, y + 0.3D, z);
        if (!allowedAt(x, y, z)) {
            if (worldObj instanceof WorldServer) {
                ((WorldServer) worldObj).func_147487_a("smoke", x, y + 0.3D, z, 12, 0.2D, 0.2D, 0.2D, 0.02D);
            }
            ServerSounds.playAt(worldObj, x, y, z, SccSoundEvents.VANILLA_FIZZ, 0.5F, 1.4F);
            setDead();
            return;
        }
        open(1);
        ServerSounds.playAt(worldObj, x, y, z, SccSoundEvents.VANILLA_PORTAL_TRIGGER, 0.35F, 2.0F);
        ServerSounds.playAt(worldObj, x, y, z, SccSoundEvents.ANCHOR_DEPLETE, 0.8F, 0.6F);
    }

    /** The thrower if he is here; otherwise the owner saved in the entity. No owner means no permission. */
    private boolean allowedAt(double x, double y, double z) {
        EntityLivingBase thrower = getThrower();
        if (thrower instanceof EntityPlayer) {
            return GravityProtection.mayPlaceAt((EntityPlayer) thrower, worldObj, x, y, z);
        }
        return GravityProtection.mayPlace(
            owner,
            ownerName,
            worldObj,
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
    }

    private void open(int ticks) {
        well = ticks;
        dataWatcher.updateObject(OPEN, Byte.valueOf((byte) (ticks > 0 ? 1 : 0)));
    }

    @Override
    public void onUpdate() {
        if (worldObj.isRemote && well == 0 && dataWatcher.getWatchableObjectByte(OPEN) != 0) {
            well = 1;
        }
        if (well <= 0) {
            super.onUpdate();
            return;
        }
        lastTickPosX = posX;
        lastTickPosY = posY;
        lastTickPosZ = posZ;
        onEntityUpdate();
        motionX = 0.0D;
        motionY = 0.0D;
        motionZ = 0.0D;
        if (worldObj.isRemote) {
            GravityMod.proxy.swirl(this, well++);
            return;
        }
        int now = well++;
        if (now > Gadgets.GRENADE_TICKS) {
            Sparks.burst(worldObj, SparkKind.REVERSE_PORTAL, posX, posY, posZ, 30, 0.3D, 0.3D, 0.3D, 0.3D);
            ServerSounds.playAt(worldObj, posX, posY, posZ, SccSoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 0.6F);
            setDead();
            return;
        }
        double radius = Gadgets.GRENADE_RADIUS;
        for (Object each : worldObj
            .getEntitiesWithinAABBExcludingEntity(this, boundingBox.expand(radius, radius, radius))) {
            if (each instanceof EntityLivingBase && pulls((EntityLivingBase) each)) {
                pull((EntityLivingBase) each);
            }
        }
    }

    static boolean pulls(EntityLivingBase living) {
        return living.isEntityAlive() && !(living instanceof EntityPlayer)
            && !Gadgets.isArmourStand(living)
            && !Gadgets.isBoss(living)
            && Gadgets.owner(living) == null
            && !Gauntlet.heldByAnyone(living);
    }

    private void pull(Entity entity) {
        if (!allowedAt(entity.posX, entity.boundingBox.minY, entity.posZ)) {
            return;
        }
        double dx = posX - entity.posX;
        double dy = posY - (entity.boundingBox.minY + entity.height * 0.3D);
        double dz = posZ - entity.posZ;
        double distance = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
        if (distance > Gadgets.GRENADE_RADIUS) {
            return;
        }
        entity.fallDistance = 0.0F;
        if (distance < 0.7D) {
            entity.motionX *= 0.2D;
            entity.motionY *= 0.2D;
            entity.motionZ *= 0.2D;
        } else {
            double force = Math.min(0.42D, 0.12D + distance * 0.05D) / distance;
            entity.motionX = entity.motionX * 0.4D + dx * force;
            entity.motionY = entity.motionY * 0.4D + dy * force;
            entity.motionZ = entity.motionZ * 0.4D + dz * force;
        }
        entity.velocityChanged = true;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Well", well);
        if (owner != null) {
            tag.setString("ThrowerUUID", owner.toString());
            tag.setString("ThrowerName", ownerName == null ? "" : ownerName);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        String saved = tag.getString("ThrowerUUID");
        try {
            owner = saved.isEmpty() ? null : UUID.fromString(saved);
        } catch (IllegalArgumentException error) {
            owner = null;
        }
        ownerName = tag.getString("ThrowerName");
        open(Math.max(0, tag.getInteger("Well")));
    }
}
