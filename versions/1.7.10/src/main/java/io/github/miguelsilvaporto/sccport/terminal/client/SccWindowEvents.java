/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window scale rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/SccClientEvents.java (tickWindowScale) and client/screen/SccGuiScale.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.order.client.AvailableClient;

/**
 * Keeps Minecraft's temporary GUI scale in step with the open SCC window and always restores
 * the player's own value: on close, on leaving the world, on opening another screen and every
 * client tick when no SCC window is open (which also covers a window that failed).
 */
@SideOnly(Side.CLIENT)
public final class SccWindowEvents {

    public static final SccWindowEvents INSTANCE = new SccWindowEvents();

    private SccWindowEvents() {}

    public static void register() {
        FMLCommonHandler.instance()
            .bus()
            .register(INSTANCE);
        MinecraftForge.EVENT_BUS.register(INSTANCE);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        if (mc.currentScreen instanceof ScaledWindow) {
            GuiScreen screen = mc.currentScreen;
            int wanted = ((ScaledWindow) screen).wantedGuiScale();
            if (wanted > 0) {
                SccGuiScale.apply(wanted);
            } else if (SccGuiScale.touched()) {
                SccGuiScale.restore();
                if (mc.currentScreen == screen) {
                    mc.resize(mc.displayWidth, mc.displayHeight);
                }
            }
        } else if (SccGuiScale.touched()) {
            boolean changed = SccGuiScale.restore();
            if (changed && mc.currentScreen != null) {
                mc.resize(mc.displayWidth, mc.displayHeight);
            }
        }
    }

    /** The resize corner lies above everything the window draws. */
    @SubscribeEvent
    public void onWindowDrawn(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event != null && event.gui instanceof SizedWindow) {
            SizedWindow window = (SizedWindow) event.gui;
            window.sizeGrip()
                .draw(event.gui, window, event.mouseX, event.mouseY);
        }
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event != null && !(event.gui instanceof ScaledWindow) && SccGuiScale.touched()) {
            SccGuiScale.restore();
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        SccGuiScale.restore();
        TerminalScreens.clear();
        AvailableClient.clear();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event != null && event.world != null && event.world.isRemote) {
            SccGuiScale.restore();
            TerminalScreens.clear();
            AvailableClient.clear();
        }
    }
}
