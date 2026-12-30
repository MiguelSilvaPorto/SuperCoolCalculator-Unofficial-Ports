/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Logbook milestone toast adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/StarLogToast.java. 1.7.10 has no toast API, so it is drawn on the HUD overlay.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.StarLog;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

@SideOnly(Side.CLIENT)
public final class StarLogToast extends net.minecraft.client.gui.Gui {

    private static final long SHOW_MS = 5000L;
    private static final int WIDTH = 160;
    private static final int HEIGHT = 32;
    private static final int MAX_TOASTS = 3;

    private static final class Entry {

        final StarLog.Milestone milestone;
        final int day;
        final int reached;
        final int total;
        final long started;

        Entry(StarLog.Milestone milestone, int day, int reached, int total, long started) {
            this.milestone = milestone;
            this.day = day;
            this.reached = reached;
            this.total = total;
            this.started = started;
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<Entry>();
    private static final StarLogToast INSTANCE = new StarLogToast();
    private static boolean registered;

    public static void register() {
        if (!registered) {
            registered = true;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(INSTANCE);
        }
    }

    static void push(StarLog.Milestone milestone, int day, int reached, int total) {
        if (milestone == null) {
            return;
        }
        long now = Minecraft.getSystemTime();
        ENTRIES.add(0, new Entry(milestone, day, reached, total, now));
        while (ENTRIES.size() > MAX_TOASTS) {
            ENTRIES.remove(ENTRIES.size() - 1);
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event == null || event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.gameSettings == null || mc.gameSettings.hideGUI) {
            return;
        }
        if (ENTRIES.isEmpty()) {
            return;
        }
        long now = Minecraft.getSystemTime();
        for (Iterator<Entry> iterator = ENTRIES.iterator(); iterator.hasNext();) {
            Entry entry = iterator.next();
            if (now - entry.started >= SHOW_MS) {
                iterator.remove();
            }
        }
        if (ENTRIES.isEmpty()) {
            return;
        }
        int right = event.resolution.getScaledWidth() - 4;
        int top = 4;
        for (Entry entry : ENTRIES) {
            draw(entry, mc, right, top);
            top += HEIGHT + 4;
        }
    }

    private void draw(Entry entry, Minecraft mc, int right, int top) {
        int left = right - WIDTH;
        int alpha = 255;
        long elapsed = Minecraft.getSystemTime() - entry.started;
        if (elapsed < 250L) {
            alpha = (int) (elapsed * 255L / 250L);
        } else if (elapsed > SHOW_MS - 500L) {
            alpha = (int) Math.max(0L, (SHOW_MS - elapsed) * 255L / 500L);
        }
        if (alpha <= 0) {
            return;
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        int a = alpha;
        SccGui.rect(left, top, left + WIDTH, top + HEIGHT, withAlpha(SccGui.BG, a));
        SccGui.rect(left, top, left + WIDTH, top + 1, withAlpha(SccGui.WARN, a));
        SccGui.rect(left, top + HEIGHT - 1, left + WIDTH, top + HEIGHT, withAlpha(SccGui.WARN, a));
        SccGui.rect(left, top, left + 1, top + HEIGHT, withAlpha(SccGui.WARN, a));
        SccGui.rect(left + WIDTH - 1, top, left + WIDTH, top + HEIGHT, withAlpha(SccGui.WARN, a));
        FontRenderer font = mc.fontRenderer;
        String head = StatCollector.translateToLocal("scc.starlog.toast.head");
        String title = StatCollector.translateToLocal("scc.starlog." + entry.milestone.id());
        String count = StatCollector.translateToLocalFormatted(
            "scc.starlog.toast",
            Integer.valueOf(entry.reached),
            Integer.valueOf(entry.total));
        ItemStack icon = entry.milestone.iconStack();
        if (icon != null && RenderItem.getInstance() != null) {
            RenderHelper.enableGUIStandardItemLighting();
            RenderItem.getInstance()
                .renderItemAndEffectIntoGUI(font, mc.getTextureManager(), icon, left + 8, top + 8);
            RenderHelper.disableStandardItemLighting();
        }
        font.drawString(head, left + 30, top + 7, withAlpha(SccGui.WARN, a));
        String trimmed = font.trimStringToWidth(title, WIDTH - 36);
        font.drawString(trimmed, left + 30, top + 18, withAlpha(SccGui.TEXT, a));
        font.drawString(count, left + WIDTH - 6 - font.getStringWidth(count), top + 7, withAlpha(SccGui.MUTED, a));
        GL11.glPopAttrib();
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
