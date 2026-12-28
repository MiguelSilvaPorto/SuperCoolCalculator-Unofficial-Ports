/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Lasso,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarLassoItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAmbientCreature;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class StarLassoItem extends GadgetItem {

    public StarLassoItem() {
        super("star_lasso");
    }

    /** @return the key of the reason, or null when the creature can be caught */
    static String refusal(EntityPlayer player, Entity entity) {
        if (!(entity instanceof EntityLiving) || Gadgets.isArmourStand(entity) || !entity.isEntityAlive()) {
            return "scc.lasso.no.kind";
        }
        if (Gauntlet.heldByAnyone(entity)) {
            return "scc.lasso.no.owned";
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        if (Gadgets.isBoss(living)) {
            return "scc.lasso.no.boss";
        }
        if (Gadgets.ownedByOther(player, entity)) {
            return "scc.lasso.no.owned";
        }
        if (entity instanceof IMob) {
            if (living.getMaxHealth() > Gadgets.CATCH_HOSTILE_MAX_HEALTH) {
                return "scc.lasso.no.big";
            }
            return living.getHealth() > living.getMaxHealth() * Gadgets.CATCH_HOSTILE_HEALTH_SHARE
                ? "scc.lasso.no.healthy"
                : null;
        }
        return living.getMaxHealth() > Gadgets.CATCH_MAX_HEALTH ? "scc.lasso.no.big" : null;
    }

    static int kindOf(EntityLivingBase living) {
        if (living instanceof IMob) {
            return StarBubbleItem.HOSTILE;
        }
        return living instanceof EntityAmbientCreature || living instanceof EntityWaterMob || living.height < 0.8F
            ? StarBubbleItem.SMALL
            : StarBubbleItem.PASSIVE;
    }

    /** The creature is only taken out of the world once its bubble has a place. */
    static boolean tryCatch(EntityPlayer player, ItemStack lasso, Entity target) {
        World world = player.worldObj;
        if (Gadgets.cooling(player, lasso.getItem())) {
            return false;
        }
        String refusal = refusal(player, target);
        if (refusal == null
            && !GravityProtection.mayPlaceAt(player, world, target.posX, target.boundingBox.minY, target.posZ)) {
            refusal = "scc.lasso.no.claim";
        }
        int slot = refusal == null ? emptyBubble(player) : -1;
        if (refusal == null && slot < 0) {
            refusal = "scc.lasso.no.bubble";
        }
        int cost = target instanceof IMob ? Gadgets.FE_CATCH_HOSTILE : Gadgets.FE_CATCH;
        if (refusal == null && !Gadgets.canPay(player, lasso, cost)) {
            refusal = "scc.gadget.nofe";
        }
        if (refusal != null) {
            GravityNotices.refuse(player, refusal);
            return false;
        }
        EntityLiving living = (EntityLiving) target;
        if (living.riddenByEntity != null) {
            living.riddenByEntity.mountEntity(null);
        }
        if (living.ridingEntity != null) {
            living.mountEntity(null);
        }
        if (living.getLeashed()) {
            living.clearLeashed(true, true);
        }
        NBTTagCompound creature = save(living);
        ItemStack bubble = creature == null ? null : StarBubbleItem.fill(creature, kindOf(living));
        if (bubble == null) {
            GravityNotices.refuse(player, "scc.lasso.no.kind");
            return false;
        }
        if (!store(player, slot, bubble)) {
            GravityNotices.refuse(player, "scc.lasso.no.bubble");
            return false;
        }
        living.setDead();
        closeWindows(world);
        Gadgets.pay(player, lasso, cost);
        double middle = living.boundingBox.minY + living.height / 2.0F;
        Sparks.burst(
            world,
            SparkKind.END_ROD,
            living.posX,
            middle,
            living.posZ,
            20,
            living.width / 2.0F,
            living.height / 2.0F,
            living.width / 2.0F,
            0.05D);
        ServerSounds.playAt(world, living.posX, middle, living.posZ, SccSoundEvents.AMETHYST_RESONATE, 1.0F, 1.4F);
        Gadgets.cool(player, lasso.getItem(), Gadgets.CD_LASSO);
        return true;
    }

    /** Null when the creature cannot be saved, or saved but not brought back. */
    private static NBTTagCompound save(EntityLiving living) {
        try {
            NBTTagCompound tag = new NBTTagCompound();
            if (!living.writeToNBTOptional(tag)) {
                return null;
            }
            tag.removeTag("UUIDMost");
            tag.removeTag("UUIDLeast");
            tag.removeTag("Riding");
            return EntityList.createEntityFromNBT((NBTTagCompound) tag.copy(), living.worldObj) == null ? null : tag;
        } catch (Throwable error) {
            SccPort.LOG.warn("Star Lasso: cannot save " + living.getClass(), error);
            return null;
        }
    }

    private static int emptyBubble(EntityPlayer player) {
        ItemStack[] slots = player.inventory.mainInventory;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null && slots[i].stackSize > 0
                && slots[i].getItem() instanceof StarBubbleItem
                && !StarBubbleItem.filled(slots[i])) {
                return i;
            }
        }
        return -1;
    }

    /** Uses up one empty bubble and puts the filled one there, in a free slot or on the ground. */
    private static boolean store(EntityPlayer player, int slot, ItemStack bubble) {
        ItemStack[] slots = player.inventory.mainInventory;
        if (slots[slot].stackSize == 1) {
            slots[slot] = bubble;
        } else {
            int free = player.inventory.getFirstEmptyStack();
            if (free >= 0) {
                slots[free] = bubble;
            } else {
                EntityItem item = new EntityItem(
                    player.worldObj,
                    player.posX,
                    player.boundingBox.minY + 0.5D,
                    player.posZ,
                    bubble);
                item.delayBeforeCanPickup = 10;
                if (!player.worldObj.spawnEntityInWorld(item)) {
                    return false;
                }
            }
            slots[slot].stackSize--;
        }
        player.inventory.markDirty();
        return true;
    }

    /** Somebody may look into the saddlebags right now; what he takes would exist twice. */
    private static void closeWindows(World world) {
        for (Object each : world.playerEntities.toArray()) {
            EntityPlayer other = (EntityPlayer) each;
            if (other.openContainer != null && other.openContainer != other.inventoryContainer
                && !other.openContainer.canInteractWith(other)) {
                other.closeScreen();
            }
        }
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            Entity clicked = Gauntlet.takeClick(player);
            if (clicked instanceof EntityLivingBase) {
                tryCatch(player, stack, clicked);
            }
        }
        return stack;
    }
}
