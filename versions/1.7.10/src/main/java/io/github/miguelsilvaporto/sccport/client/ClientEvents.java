package io.github.miguelsilvaporto.sccport.client;

import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ClientEvents {

    private static final int CHECK_INTERVAL_TICKS = 20;
    private int tickCounter;

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        SkyManager.onWorldLoad(event);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        SkyManager.onWorldUnload(event);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickCounter++;
        if (tickCounter >= CHECK_INTERVAL_TICKS) {
            tickCounter = 0;
            SccClientConfig.reloadIfChanged();
            SkyManager.tick();
        }
    }
}
