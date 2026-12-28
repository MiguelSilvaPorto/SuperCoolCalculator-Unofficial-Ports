/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client tick listener opening the Stellar Pocket wheel on the pocket key.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.tools.ToolsClientKeys;

/** Key press edge handling for the pocket wheel. */
@SideOnly(Side.CLIENT)
public final class ToolsClientEvents {

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        while (ToolsClientKeys.POCKET.isPressed()) {
            if (mc.currentScreen == null) {
                GuiPocketWheel.open();
            }
        }
    }
}
