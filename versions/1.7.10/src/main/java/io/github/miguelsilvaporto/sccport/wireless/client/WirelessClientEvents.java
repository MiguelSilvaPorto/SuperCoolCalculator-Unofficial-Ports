/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client tick listener for the wireless magnet toggle key.
 */
package io.github.miguelsilvaporto.sccport.wireless.client;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessToolMessage;

/** Sends the magnet toggle action when its key is pressed. */
@SideOnly(Side.CLIENT)
public final class WirelessClientEvents {

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        while (WirelessKeys.TOGGLE_MAGNET.isPressed()) {
            WirelessNetwork.sendToServer(new WirelessToolMessage(WirelessToolMessage.TOGGLE_MAGNET), mc.thePlayer);
        }
    }
}
