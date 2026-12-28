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

    private boolean wasDown;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        boolean pressed = false;
        while (ToolsClientKeys.POCKET.isPressed()) {
            pressed = true;
        }
        // 1.7.10 tells only one binding of a key; the manual uses the same key inside windows.
        boolean down = GuiPocketWheel.keyStillDown();
        pressed |= down && !wasDown;
        wasDown = down;
        if (pressed && mc.currentScreen == null) {
            GuiPocketWheel.open();
        }
    }
}
