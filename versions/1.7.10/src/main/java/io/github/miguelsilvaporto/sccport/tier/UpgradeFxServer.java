package io.github.miguelsilvaporto.sccport.tier;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Runs the 19-tick upgrade shot queue on the server, doing nothing when it is empty. */
public final class UpgradeFxServer {

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            UpgradeEffect.tickServer();
        }
    }
}
