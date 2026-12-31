/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Events of the gadgets,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/GadgetEvents.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public final class GadgetEvents {

    GadgetEvents() {}

    /** No trade window, no riding: the click belongs to the gadget, whose use follows right after. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onInteract(EntityInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        boolean gauntlet = held != null && held.getItem() instanceof GravityGauntletItem;
        boolean lasso = held != null && held.getItem() instanceof StarLassoItem
            && event.target instanceof EntityLivingBase;
        if (!gauntlet && !lasso) {
            return;
        }
        event.setCanceled(true);
        if (!player.worldObj.isRemote) {
            Gauntlet.click(player, event.target);
        } else if (lasso) {
            player.swingItem();
        }
    }

    /**
     * 1.7.10 cannot switch the mind of a creature off. Skipping its update has the same effect and leaves nothing
     * behind that would have to be taken back after a restart.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase living = event.entityLiving;
        if (living == null || living.worldObj == null
            || living.worldObj.isRemote
            || !living.isEntityAlive()
            || !Gauntlet.heldByAnyone(living)) {
            return;
        }
        event.setCanceled(true);
        if (living.hurtResistantTime > 0) {
            living.hurtResistantTime--;
        }
        if (living.hurtTime > 0) {
            living.hurtTime--;
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            Gauntlet.tick();
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Gauntlet.forget(event.player);
    }

    @SubscribeEvent
    public void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Gauntlet.forget(event.player);
    }
}
