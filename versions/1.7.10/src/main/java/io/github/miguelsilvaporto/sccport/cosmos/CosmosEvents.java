/*
 * Part of Super Cool Calculator (Unofficial Port).
 * FML bus tick and player events of the cosmos package.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;

/** Server ticks, player ticks and login for meteors, Star Logbook and the orbit ticker. */
public final class CosmosEvents {

    private static final Set<String> LOGGED_IN = new HashSet<String>();

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event == null || event.phase != Phase.END) {
            return;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            return;
        }
        try {
            MeteorShowers.tick(server);
            Meteors.tick(server);
            OrbitTicker.tickServer(server);
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG.warn("Cosmos server tick failed: {}", error.toString());
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event == null || event.phase != Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        try {
            StarLog.tickPlayer(player);
            OrbitTicker.tickPlayer(player);
            OrbitLights.tickPlayer(player);
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG.warn("Cosmos player tick failed: {}", error.toString());
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event == null || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        LOGGED_IN.add(
            player.getUniqueID()
                .toString());
        try {
            StarLog.onLogin(player);
            OrbitTicker.onLogin(player);
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG.warn("Cosmos login failed: {}", error.toString());
        }
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event != null && event.player instanceof EntityPlayerMP) {
            OrbitTicker.onRespawn((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event != null && event.player instanceof EntityPlayerMP) {
            OrbitTicker.onChangedDimension((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event != null && event.player instanceof EntityPlayerMP) {
            LOGGED_IN.remove(
                event.player.getUniqueID()
                    .toString());
            OrbitTicker.onLogout((EntityPlayerMP) event.player);
        }
    }

    public static void clear() {
        LOGGED_IN.clear();
        MeteorShowers.clear();
        Meteors.clear();
        OrbitTicker.clear();
        ObservatoryServer.clear();
        TileEntityChronoDial.clearLeaders();
        OrbitLights.clear();
    }

    public static boolean seen(EntityPlayerMP player) {
        return player != null && LOGGED_IN.contains(
            player.getUniqueID()
                .toString());
    }
}
