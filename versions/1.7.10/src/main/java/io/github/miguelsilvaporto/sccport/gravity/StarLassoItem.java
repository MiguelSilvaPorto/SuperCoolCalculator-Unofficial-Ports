/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Lasso,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarLassoItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IMerchant;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAmbientCreature;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class StarLassoItem extends GadgetItem {

    private static final Field[] UNREADABLE = new Field[0];
    private static final ConcurrentHashMap<Class<?>, Field[]> FIELDS = new ConcurrentHashMap<Class<?>, Field[]>();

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
        closeWindows(world, living);
        Gadgets.pay(player, lasso, cost);
        PlayerItems.changed(player);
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

    /** Somebody may look into the saddlebags or trade with the creature right now; what he takes would exist twice. */
    private static void closeWindows(World world, Entity target) {
        if (world == null || world.playerEntities == null || target == null) {
            return;
        }
        for (Object each : world.playerEntities.toArray()) {
            EntityPlayer other = (EntityPlayer) each;
            Container open = other.openContainer;
            if (open == null || open == other.inventoryContainer) {
                continue;
            }
            if (belongsTo(open, target, other)) {
                other.closeScreen();
            }
        }
    }

    /**
     * Finds the creature in the open window: its fields and its slots' inventories, one or two levels deep. A
     * merchant serving the window's player counts when the creature is that merchant. Without readable fields,
     * only players within eight blocks are close enough to be looking into the creature.
     */
    private static boolean belongsTo(Container open, Entity target, EntityPlayer player) {
        Boolean found = scan(open, target, player, 2);
        if (found == null) {
            return withinEightBlocks(player, target);
        }
        if (found.booleanValue()) {
            return true;
        }
        if (open.inventorySlots == null) {
            return false;
        }
        Set<Object> inventories = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        inventories.add(open);
        for (Object each : open.inventorySlots.toArray()) {
            if (!(each instanceof Slot)) {
                continue;
            }
            IInventory inventory = ((Slot) each).inventory;
            if (inventory == null || inventory == player.inventory || !inventories.add(inventory)) {
                continue;
            }
            found = scan(inventory, target, player, 2);
            if (found == null) {
                return withinEightBlocks(player, target);
            }
            if (found.booleanValue()) {
                return true;
            }
        }
        return false;
    }

    /** True or false when the fields could be read, null when a class in the way could not. */
    private static Boolean scan(Object owner, Entity target, EntityPlayer player, int depth) {
        Field[] fields = fieldsOf(owner.getClass());
        if (fields == null) {
            return null;
        }
        for (Field field : fields) {
            Object value;
            try {
                value = field.get(owner);
            } catch (Throwable error) {
                return null;
            }
            if (value == null) {
                continue;
            }
            if (refersToCreature(value, target, player)) {
                return Boolean.TRUE;
            }
            if (depth > 1 && mayHoldCreature(value)) {
                Boolean nested = scan(value, target, player, depth - 1);
                if (nested == null) {
                    return null;
                }
                if (nested.booleanValue()) {
                    return Boolean.TRUE;
                }
            }
        }
        return Boolean.FALSE;
    }

    /**
     * The creature itself, or a merchant wrapper serving the player while the caught creature is also that
     * merchant's customer. Another villager, whose customer is its own trader, does not match.
     */
    private static boolean refersToCreature(Object value, Entity target, EntityPlayer player) {
        if (value == target) {
            return true;
        }
        if (!(value instanceof IMerchant) || value instanceof Entity) {
            return false;
        }
        IMerchant merchant = (IMerchant) value;
        try {
            EntityPlayer customer = merchant.getCustomer();
            if (customer == null || customer != player) {
                return false;
            }
            return target instanceof IMerchant && ((IMerchant) target).getCustomer() == customer;
        } catch (Throwable error) {
            return false;
        }
    }

    private static boolean mayHoldCreature(Object value) {
        if (value instanceof EntityPlayer || value instanceof World) {
            return false;
        }
        Class<?> type = value.getClass();
        if (type.isArray() || type.isEnum()) {
            return false;
        }
        String name = type.getName();
        return !name.startsWith("java.") && !name.startsWith("javax.")
            && !name.startsWith("sun.")
            && !name.startsWith("com.sun.")
            && !name.startsWith("jdk.");
    }

    private static boolean withinEightBlocks(EntityPlayer player, Entity target) {
        return player.getDistanceToEntity(target) < 8.0F;
    }

    /** Fields of the class and its superclasses, cached per class; null when the class cannot be read. */
    private static Field[] fieldsOf(Class<?> type) {
        Field[] cached = FIELDS.get(type);
        if (cached != null) {
            return cached == UNREADABLE ? null : cached;
        }
        Field[] fields;
        try {
            List<Field> found = new ArrayList<Field>();
            for (Class<?> current = type; current != null
                && current != Object.class; current = current.getSuperclass()) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || field.getType()
                        .isPrimitive()) {
                        continue;
                    }
                    if (field.isSynthetic() && current.getEnclosingClass() != null
                        && field.getType() == current.getEnclosingClass()) {
                        continue;
                    }
                    field.setAccessible(true);
                    found.add(field);
                }
            }
            fields = found.toArray(new Field[found.size()]);
        } catch (Throwable error) {
            fields = UNREADABLE;
        }
        Field[] existing = FIELDS.putIfAbsent(type, fields);
        Field[] stored = existing == null ? fields : existing;
        return stored == UNREADABLE ? null : stored;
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
