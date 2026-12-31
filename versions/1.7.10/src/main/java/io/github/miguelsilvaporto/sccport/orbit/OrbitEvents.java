/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server events of the orbit package: player ticks, damage, spawns, tracking and login.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public final class OrbitEvents {

    OrbitEvents() {}

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END
            || event.player == null
            || event.player.worldObj == null
            || event.player.worldObj.isRemote
            || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        OrbitTicker.tickPlayer((EntityPlayerMP) event.player);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event != null && event.phase == TickEvent.Phase.END) {
            OrbitLightSupport.tickLittleStars(MinecraftServer.getServer());
        }
    }

    @SubscribeEvent
    public void onHurt(LivingHurtEvent event) {
        OrbitTicker.onHurt(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onAttack(LivingAttackEvent event) {
        OrbitTicker.onAttack(event);
    }

    @SubscribeEvent
    public void onSpawn(LivingSpawnEvent.CheckSpawn event) {
        OrbitTicker.onSpawn(event);
    }

    @SubscribeEvent
    public void onStartTracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event != null && event.target instanceof EntityPlayerMP && event.entityPlayer instanceof EntityPlayerMP) {
            OrbitTicker.sendToTracker((EntityPlayerMP) event.entityPlayer, (EntityPlayerMP) event.target);
        }
    }

    @SubscribeEvent
    public void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event == null || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        OrbitHide.onPlayerJoin(player);
        OrbitNetwork.sendConfigTo(player);
    }

    @SubscribeEvent
    public void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event != null && event.player != null) {
            OrbitTicker.onLogout(event.player);
            OrbitHide.onLogout(event.player);
        }
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event != null && event.player != null) {
            OrbitTicker.onDimension(event.player);
        }
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event != null && event.player != null) {
            OrbitTicker.onRespawn(event.player);
        }
    }
}
