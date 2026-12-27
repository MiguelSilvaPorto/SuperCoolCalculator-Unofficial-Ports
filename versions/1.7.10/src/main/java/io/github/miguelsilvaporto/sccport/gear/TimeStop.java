package io.github.miguelsilvaporto.sccport.gear;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Time Stop from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), TimeStop.java.
 * Frozen creatures skip their update while the world time is before the expiry; their hurt
 * timers tick down so they can be hit again, and portal particles mark them.
 */
public final class TimeStop {

    private static final Map<Entity, Long> FROZEN = new WeakHashMap<Entity, Long>();

    public static void freeze(Entity entity, long until) {
        if (entity != null) {
            FROZEN.put(entity, Long.valueOf(until));
        }
    }

    public static boolean frozen(Entity entity) {
        return entity != null && !FROZEN.isEmpty() && FROZEN.containsKey(entity);
    }

    public static boolean shouldFreeze(boolean alive, long now, long until) {
        return alive && now < until;
    }

    public static int activeCount() {
        return FROZEN.size();
    }

    public static void clear() {
        FROZEN.clear();
    }

    public static void expire(Entity entity) {
        if (entity != null) {
            FROZEN.remove(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        if (FROZEN.isEmpty()) {
            return;
        }
        Entity entity = event.entityLiving;
        if (entity == null || entity.worldObj == null || entity.worldObj.isRemote) {
            return;
        }
        Long until = FROZEN.get(entity);
        if (until == null) {
            return;
        }
        World world = entity.worldObj;
        if (!shouldFreeze(entity.isEntityAlive(), world.getTotalWorldTime(), until.longValue())) {
            FROZEN.remove(entity);
            return;
        }
        event.setCanceled(true);
        EntityLivingBase living = event.entityLiving;
        if (living.hurtResistantTime > 0) {
            living.hurtResistantTime--;
        }
        if (living.hurtTime > 0) {
            living.hurtTime--;
        }
        if ((world.getTotalWorldTime() + entity.getEntityId()) % 8L == 0L) {
            for (int i = 0; i < 3; i++) {
                world.spawnParticle(
                    "portal",
                    entity.posX + (world.rand.nextDouble() - 0.5D) * entity.width * 0.8D,
                    entity.posY + entity.height * 0.6D + (world.rand.nextDouble() - 0.5D) * entity.height * 0.6D,
                    entity.posZ + (world.rand.nextDouble() - 0.5D) * entity.width * 0.8D,
                    0.0D,
                    0.0D,
                    0.0D);
            }
        }
    }
}
