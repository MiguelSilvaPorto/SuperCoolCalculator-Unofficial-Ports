/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Action bar style messages of the Logic Calculator Message node. 1.7.10 has no action bar
 * packet, so a short line above the hotbar is drawn client side (same text as chat, 3 s).
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Draws the latest Logic Calculator action bar message above the hotbar. */
@SideOnly(Side.CLIENT)
public final class LogicHud {

    private static final long DURATION_MS = 3000L;
    private static volatile String message = "";
    private static volatile long until;

    public static void show(String text) {
        message = text == null ? ""
            : text.replace('\n', ' ')
                .replace('\r', ' ');
        until = System.currentTimeMillis() + DURATION_MS;
        LogicClientBridge.markActionBar();
    }

    @SubscribeEvent
    public void onRender(RenderGameOverlayEvent.Post event) {
        if (event == null || event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        long now = System.currentTimeMillis();
        String text = message;
        if (now >= until || text == null || text.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.fontRenderer == null) {
            return;
        }
        FontRenderer font = minecraft.fontRenderer;
        int width = event.resolution == null ? minecraft.displayWidth : event.resolution.getScaledWidth();
        int height = event.resolution == null ? minecraft.displayHeight : event.resolution.getScaledHeight();
        int alpha = 255;
        long left = until - now;
        if (left < 600L) {
            alpha = (int) Math.max(0L, Math.min(255L, left * 255L / 600L));
            alpha = Math.max(8, alpha);
        }
        int x = (width - font.getStringWidth(text)) / 2;
        // Above hearts, armour and whatever else other mods stack there, as the newer game does.
        int bars = Math.max(
            net.minecraftforge.client.GuiIngameForge.left_height,
            net.minecraftforge.client.GuiIngameForge.right_height);
        int y = height - Math.max(68, bars + 9) - 4;
        int color = (alpha << 24) | 0xFFFFFF;
        font.drawStringWithShadow(text, x, y, color);
    }
}
