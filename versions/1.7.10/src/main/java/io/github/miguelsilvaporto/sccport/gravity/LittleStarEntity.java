/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Little Star: a tame light that follows its owner and collects items,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/LittleStarEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class LittleStarEntity extends EntityLiving implements IEntityOwnable {

    private static final int SITTING = 20;
    private static final int OWNER = 21;

    private int stuck;
    private boolean itemGiven;

    public LittleStarEntity(World world) {
        super(world);
        setSize(0.5F, 0.5F);
        isImmuneToFire = true;
        func_110163_bv();
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3D);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(SITTING, Byte.valueOf((byte) 0));
        dataWatcher.addObject(OWNER, "");
    }

    void setOwner(String owner) {
        dataWatcher.updateObject(OWNER, owner == null ? "" : owner);
    }

    @Override
    public String func_152113_b() {
        return dataWatcher.getWatchableObjectString(OWNER);
    }

    @Override
    public Entity getOwner() {
        return ownerPlayer();
    }

    EntityPlayer ownerPlayer() {
        String owner = func_152113_b();
        if (!owner.isEmpty()) {
            for (Object each : worldObj.playerEntities) {
                EntityPlayer player = (EntityPlayer) each;
                if (owner.equals(
                    player.getUniqueID()
                        .toString())) {
                    return player;
                }
            }
        }
        return null;
    }

    public boolean sitting() {
        return dataWatcher.getWatchableObjectByte(SITTING) != 0;
    }

    public void setSitting(boolean sitting) {
        dataWatcher.updateObject(SITTING, Byte.valueOf((byte) (sitting ? 1 : 0)));
    }

    /** Planetarium Call button: brings this star to its owner from the server side. */
    public void recall(EntityPlayer player) {
        if (player == null || worldObj == null || worldObj.isRemote) {
            return;
        }
        setPositionAndUpdate(player.posX, player.posY + 1.0D, player.posZ);
        motionX = 0.0D;
        motionY = 0.0D;
        motionZ = 0.0D;
    }

    ItemStack toItem() {
        ItemStack stack = new ItemStack(GravityContent.LITTLE_STAR);
        if (hasCustomNameTag()) {
            stack.setStackDisplayName(getCustomNameTag());
        }
        return stack;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("StarOwner", func_152113_b());
        tag.setBoolean("StarSitting", sitting());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setOwner(tag.getString("StarOwner"));
        setSitting(tag.getBoolean("StarSitting"));
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return source == DamageSource.outOfWorld && super.attackEntityFrom(source, amount);
    }

    /** Not a drop of a creature: it comes back even where creatures drop nothing. */
    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!worldObj.isRemote && !itemGiven) {
            itemGiven = true;
            entityDropItem(toItem(), 0.0F);
        }
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void collideWithEntity(Entity entity) {}

    @Override
    public void applyEntityCollision(Entity entity) {}

    @Override
    public boolean allowLeashing() {
        return false;
    }

    @Override
    protected void fall(float distance) {}

    @Override
    protected void updateFallState(double distance, boolean onGround) {
        fallDistance = 0.0F;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    protected boolean isAIEnabled() {
        return true;
    }

    /** It floats: no gravity and no steps. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (!worldObj.isRemote) {
            moveEntity(motionX, motionY, motionZ);
            motionX *= 0.82D;
            motionY *= 0.82D;
            motionZ *= 0.82D;
        }
    }

    private double[] spot(EntityPlayer player) {
        float yaw = player.rotationYaw * (float) Math.PI / 180.0F;
        double side = 0.9D;
        double back = -0.5D;
        return new double[] { player.posX - Math.sin(yaw) * back - Math.cos(yaw) * side,
            player.boundingBox.minY + player.height + 0.25D + Math.sin(ticksExisted * 0.12D) * 0.12D,
            player.posZ + Math.cos(yaw) * back - Math.sin(yaw) * side };
    }

    @Override
    protected void updateAITasks() {
        EntityPlayer owner = ownerPlayer();
        if (posY < 2.0D) {
            rescue(owner);
        }
        if (!sitting() && owner != null && owner.isEntityAlive()) {
            follow(spot(owner));
            rotationYaw = owner.rotationYaw;
            renderYawOffset = owner.rotationYaw;
            rotationYawHead = owner.rotationYaw;
        } else {
            motionX *= 0.5D;
            motionY = motionY * 0.5D + Math.sin(ticksExisted * 0.12D) * 0.004D;
            motionZ *= 0.5D;
        }
        if (ticksExisted % 5 == 0) {
            collect(owner);
        }
    }

    private void follow(double[] spot) {
        double dx = spot[0] - posX;
        double dy = spot[1] - posY;
        double dz = spot[2] - posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > Gadgets.STAR_TELEPORT || stuck > 60) {
            jumpTo(spot[0], spot[1], spot[2]);
        } else if (distance > 0.15D) {
            double force = Math.min(0.55D, 0.08D + distance * 0.12D) * 0.5D / distance;
            motionX = motionX * 0.6D + dx * force;
            motionY = motionY * 0.6D + dy * force;
            motionZ = motionZ * 0.6D + dz * force;
            double movedX = posX - prevPosX;
            double movedY = posY - prevPosY;
            double movedZ = posZ - prevPosZ;
            boolean still = movedX * movedX + movedY * movedY + movedZ * movedZ < 4.0E-4D;
            stuck = distance > 3.0D && still ? stuck + 1 : 0;
        }
    }

    private void jumpTo(double x, double y, double z) {
        setLocationAndAngles(x, y, z, rotationYaw, rotationPitch);
        motionX = 0.0D;
        motionY = 0.0D;
        motionZ = 0.0D;
        stuck = 0;
        Sparks.burst(worldObj, SparkKind.END_ROD, x, y, z, 6, 0.15D, 0.15D, 0.15D, 0.02D);
    }

    /** Never lost in the void. */
    private void rescue(EntityPlayer owner) {
        if (owner != null && owner.boundingBox.minY >= 2.0D) {
            setSitting(false);
            double[] spot = spot(owner);
            jumpTo(spot[0], spot[1], spot[2]);
        } else {
            int x = MathHelper.floor_double(posX);
            int z = MathHelper.floor_double(posZ);
            jumpTo(posX, Math.max(4, worldObj.getHeightValue(x, z)) + 2.5D, posZ);
        }
    }

    private void collect(EntityPlayer owner) {
        double range = Gadgets.STAR_GIVE_RANGE;
        if (owner == null || !owner.isEntityAlive() || owner.getDistanceSqToEntity(this) > range * range) {
            return;
        }
        double radius = Gadgets.STAR_COLLECT_RADIUS;
        for (Object each : worldObj
            .getEntitiesWithinAABB(EntityItem.class, boundingBox.expand(radius, radius, radius))) {
            EntityItem item = (EntityItem) each;
            double distanceSq = item.getDistanceSqToEntity(this);
            if (!wants(item, owner) || distanceSq > radius * radius) {
                continue;
            }
            if (distanceSq > 1.2D) {
                double distance = Math.sqrt(distanceSq);
                double speed = Math.min(0.6D, 0.15D + distance * 0.08D) / distance;
                item.motionX = (posX - item.posX) * speed;
                item.motionY = (posY - item.posY) * speed;
                item.motionZ = (posZ - item.posZ) * speed;
                item.isAirBorne = true;
            } else {
                give(item, owner);
            }
        }
    }

    static boolean wants(EntityItem item, EntityPlayer owner) {
        if (item.isDead || item.delayBeforeCanPickup > 0
            || Gauntlet.fixed(item)
            || Gauntlet.heldByAnyone(item)
            || !GravityProtection.mayPlaceAt(owner, item.worldObj, item.posX, item.boundingBox.minY, item.posZ)) {
            return false;
        }
        String name = owner.getCommandSenderName();
        // What somebody else is meant to get stays for him, as with picking it up by hand.
        if (item.func_145798_i() != null && !item.func_145798_i()
            .isEmpty()
            && !item.func_145798_i()
                .equals(name)) {
            return false;
        }
        return !name.equals(item.func_145800_j()) || item.age >= 100;
    }

    /** @return how many arrived in the inventory */
    int give(EntityItem item, EntityPlayer owner) {
        ItemStack lying = item.getEntityItem();
        if (lying == null || lying.stackSize <= 0
            || MinecraftForge.EVENT_BUS.post(new EntityItemPickupEvent(owner, item))
            || item.isDead) {
            return 0;
        }
        ItemStack rest = item.getEntityItem()
            .copy();
        int before = rest.stackSize;
        // In creative mode the game swallows what does not fit.
        if (owner.capabilities.isCreativeMode && owner.inventory.getFirstEmptyStack() < 0) {
            return 0;
        }
        PlayerItems.give(owner, rest, false);
        int given = before - Math.max(0, rest.stackSize);
        if (given <= 0) {
            return 0;
        }
        if (rest.stackSize <= 0) {
            item.setDead();
        } else {
            item.setEntityItemStack(rest);
        }
        ServerSounds.playAt(worldObj, posX, posY, posZ, SccSoundEvents.AMETHYST_CHIME, 0.4F, 1.9F);
        Sparks.burst(worldObj, SparkKind.END_ROD, posX, posY + 0.2D, posZ, 3, 0.1D, 0.1D, 0.1D, 0.02D);
        return given;
    }

    @Override
    protected boolean interact(EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() == Items.name_tag && held.hasDisplayName()) {
            // The game itself names it.
            return false;
        }
        if (worldObj.isRemote) {
            return true;
        }
        if (Gadgets.ownedByOther(player, this) || func_152113_b().isEmpty()) {
            GravityNotices.send(player, EnumChatFormatting.GRAY, "scc.star.notyours");
        } else if (player.isSneaking() && held == null) {
            if (!isDead && !itemGiven) {
                itemGiven = true;
                setDead();
                player.inventory.mainInventory[player.inventory.currentItem] = toItem();
                ServerSounds.playAt(worldObj, posX, posY, posZ, SccSoundEvents.AMETHYST_RESONATE, 0.8F, 1.6F);
            }
        } else {
            setSitting(!sitting());
            GravityNotices.send(player, EnumChatFormatting.GOLD, sitting() ? "scc.star.sit" : "scc.star.follow");
            ServerSounds
                .playAt(worldObj, posX, posY, posZ, SccSoundEvents.AMETHYST_CHIME, 0.6F, sitting() ? 0.9F : 1.5F);
        }
        return true;
    }
}
