/*
 * Part of Super Cool Calculator (Unofficial Port).
 * FML bus tick and player events of the cosmos package.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;

/** Server ticks, player ticks and login for meteors, Star Logbook and the observatory. */
public final class CosmosEvents {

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
        try {
            StarLog.onLogin(player);
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG.warn("Cosmos login failed: {}", error.toString());
        }
    }

    public static void clear() {
        MeteorShowers.clear();
        Meteors.clear();
        ObservatoryServer.clear();
        TileEntityChronoDial.clearLeaders();
    }
}
