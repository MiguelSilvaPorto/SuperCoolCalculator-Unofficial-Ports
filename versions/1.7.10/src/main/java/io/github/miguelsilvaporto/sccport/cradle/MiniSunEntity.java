/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Thrown Mini Sun entity adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file gear/MiniSunEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Facing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.parts.PartProtection;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Mini Sun in flight. It flies like a snowball, then rises up to two blocks if the spot above
 * is free; if nothing is in the way it places the Mini Sun carrying the item's FE and owner.
 */
public class MiniSunEntity extends EntityThrowable {

    private ItemStack held;
    private UUID owner;
    private String ownerName = "";

    public MiniSunEntity(World world) {
        super(world);
    }

    public MiniSunEntity(World world, EntityLivingBase thrower) {
        super(world, thrower);
        setPosition(thrower.posX, thrower.boundingBox.minY + thrower.getEyeHeight() - 0.1D, thrower.posZ);
        if (thrower instanceof EntityPlayer) {
            owner = thrower.getUniqueID();
            ownerName = thrower.getCommandSenderName();
        }
    }

    public void setItem(ItemStack stack) {
        held = stack == null ? null : stack.copy();
    }

    public ItemStack getItem() {
        return held;
    }

    public void setOwner(UUID owner, String name) {
        this.owner = owner;
        this.ownerName = name == null ? "" : name;
    }

    /** Gives the thrower's aim to the projectile (1.7.10 version of shootFromRotation). */
    public void setPositionAndRotationFromThrower() {
        if (getThrower() instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) getThrower();
            held = held == null ? null : held.copy();
            setLocationAndAngles(
                player.posX,
                player.boundingBox.minY + player.getEyeHeight() - 0.1D,
                player.posZ,
                player.rotationYaw,
                player.rotationPitch);
        }
    }

    public void shoot() {
        if (getThrower() != null) {
            net.minecraft.util.Vec3 look = getThrower().getLookVec();
            setThrowableHeading(look.xCoord, look.yCoord, look.zCoord, 0.9F, 1.0F);
        } else {
            setThrowableHeading(motionX, motionY, motionZ, 0.9F, 1.0F);
        }
    }

    @Override
    protected float func_70182_d() {
        return 1.0F;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        if (hit == null || worldObj == null || worldObj.isRemote) {
            return;
        }
        int bx;
        int by;
        int bz;
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            bx = hit.blockX + Facing.offsetsXForSide[hit.sideHit];
            by = hit.blockY + Facing.offsetsYForSide[hit.sideHit];
            bz = hit.blockZ + Facing.offsetsZForSide[hit.sideHit];
        } else {
            bx = net.minecraft.util.MathHelper.floor_double(hit.hitVec.xCoord);
            by = net.minecraft.util.MathHelper.floor_double(hit.hitVec.yCoord);
            bz = net.minecraft.util.MathHelper.floor_double(hit.hitVec.zCoord);
        }
        if (!worldObj.blockExists(bx, by, bz)) {
            dropOrDiscard(bx + 0.5D, by + 0.5D, bz + 0.5D);
            return;
        }
        for (int i = 0; i < 2; i++) {
            if (!worldObj.blockExists(bx, by + 1, bz)) {
                break;
            }
            Block above = worldObj.getBlock(bx, by + 1, bz);
            if (above != null && above.isReplaceable(worldObj, bx, by + 1, bz)
                && above.getMaterial() != null
                && !above.getMaterial()
                    .isLiquid()) {
                by++;
            } else {
                break;
            }
        }
        Block target = worldObj.getBlock(bx, by, bz);
        boolean replaceable = target != null && target.isReplaceable(worldObj, bx, by, bz)
            && target.getMaterial() != null
            && !target.getMaterial()
                .isLiquid();
        if (replaceable && mayPlace(bx, by, bz) && held != null && held.getItem() != null) {
            worldObj.setBlock(bx, by, bz, Cradle.MINI_SUN, 0, 3);
            TileEntity tile = worldObj.getTileEntity(bx, by, bz);
            if (tile instanceof TileEntityMiniSun) {
                TileEntityMiniSun sun = (TileEntityMiniSun) tile;
                sun.setEnergy(StellarGear.energy(held));
                sun.setOwner(owner);
            }
            ServerSounds
                .playAt(worldObj, bx + 0.5D, by + 0.5D, bz + 0.5D, SccSoundEvents.AMETHYST_RESONATE, 1.0F, 1.4F);
            Sparks.burst(worldObj, SparkKind.END_ROD, bx + 0.5D, by + 0.5D, bz + 0.5D, 16, 0.3D, 0.3D, 0.3D, 0.05D);
            setDead();
        } else {
            dropOrDiscard(posX, posY, posZ);
        }
    }

    private void dropOrDiscard(double x, double y, double z) {
        if (held != null && held.stackSize > 0) {
            if (!worldObj.isRemote) {
                EntityItem item = new EntityItem(worldObj, x, y, z, held.copy());
                item.delayBeforeCanPickup = 10;
                worldObj.spawnEntityInWorld(item);
            }
        }
        setDead();
    }

    private boolean mayPlace(int bx, int by, int bz) {
        EntityPlayer actor = getThrower() instanceof EntityPlayer ? (EntityPlayer) getThrower() : null;
        if (actor == null && owner != null && worldObj.playerEntities != null) {
            for (Object each : worldObj.playerEntities) {
                if (each instanceof EntityPlayer && owner.equals(((EntityPlayer) each).getUniqueID())) {
                    actor = (EntityPlayer) each;
                    break;
                }
            }
        }
        if (actor != null) {
            if (!SccSecurity.checkNear(actor, worldObj, bx, by, bz, SccSecurity.Right.BUILD)) {
                return false;
            }
            if (!PartProtection.canPlace(worldObj, bx, by, bz, worldObj.getBlock(bx, by - 1, bz), actor, null)) {
                return false;
            }
            MinecraftServer server = MinecraftServer.getServer();
            return server == null || !server.isBlockProtected(worldObj, bx, by, bz, actor);
        }
        if (owner != null) {
            return SccSecurity.mayNear(owner, worldObj, bx, by, bz, SccSecurity.Right.BUILD);
        }
        return true;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (held != null) {
            NBTTagCompound item = new NBTTagCompound();
            held.writeToNBT(item);
            tag.setTag("SunItem", item);
        }
        if (owner != null) {
            tag.setString("SunOwner", owner.toString());
        }
        tag.setString("SunOwnerName", ownerName);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        held = tag.hasKey("SunItem", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SunItem")) : null;
        if (tag.hasKey("SunOwner")) {
            try {
                owner = UUID.fromString(tag.getString("SunOwner"));
            } catch (RuntimeException ignored) {
                owner = null;
            }
        }
        ownerName = tag.hasKey("SunOwnerName") ? tag.getString("SunOwnerName") : "";
    }

    @Override
    protected float getGravityVelocity() {
        return 0.03F;
    }
}
