/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor face renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/StorageMonitorRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.MonitorNumbers;
import io.github.miguelsilvaporto.sccport.terminal.MonitorTerminalText;
import io.github.miguelsilvaporto.sccport.terminal.StorageMonitorState;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Draws one Storage Monitor face on top of the block model. */
@SideOnly(Side.CLIENT)
public final class StorageMonitorRenderer {

    private static final int RESERVED = 0xFFFFB347;
    private static final int RESERVED_DIM = 0xFFA87A45;
    private static final float ITEM_SIZE = 29.44F;

    private StorageMonitorRenderer() {}

    /**
     * The modelview must already be translated to the master block origin. GL state is saved and
     * restored by {@link MonitorDraw}.
     */
    public static void render(StorageMonitorState state, int facing, int width, int height, float partialTicks,
        World world) {
        if (state == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc == null ? null : mc.fontRenderer;
        double time = world == null ? 0.0D : (world.getTotalWorldTime() % 100000L) + partialTicks;
        MonitorDraw.beginFace(facing, width, height);
        try {
            MonitorDraw.background(width, height);
            MonitorDraw.pushContent(width, height);
            try {
                if (!state.hasWatch()) {
                    MonitorDraw.idle(
                        font,
                        MonitorDraw.IDLE_STORAGE,
                        MonitorTerminalText.translate("scc.monitor.idle.storage", "Right-click with an item"),
                        time);
                    return;
                }
                if (state.fluidMode()) {
                    drawFluid(state, font);
                } else {
                    drawItem(state, font);
                }
            } finally {
                MonitorDraw.popContent();
            }
        } finally {
            MonitorDraw.endFace();
        }
    }

    private static void drawItem(StorageMonitorState state, FontRenderer font) {
        ItemStack watched = state.watched();
        if (watched != null) {
            MonitorDraw.item(font, watched, 32.0F, 26.0F, ITEM_SIZE, state.display3d());
        }
        long count = state.count();
        long reserved = state.reserved();
        long shown = reserved > 0L ? Math.max(0L, count - reserved) : count;
        int color;
        if (reserved > 0L) {
            color = shown > 0L ? RESERVED : RESERVED_DIM;
        } else {
            color = count > 0L ? MonitorDraw.TEXT : MonitorDraw.BAD;
        }
        if (count > 0L) {
            float flash = state.flash()
                .note(count, MonitorDraw.COUNT_FLASH) * MonitorDraw.FLASH_STRENGTH;
            color = MonitorDraw.mix(color, MonitorDraw.FLASH_TO, flash);
        }
        MonitorDraw.small(font, ClientLanguage.grouped(shown), 32.0F, reserved > 0L ? 41.0F : 44.0F, color, 0.7F);
        if (reserved > 0L) {
            String text = MonitorTerminalText
                .translate("scc.monitor.reserved", "%s reserved", ClientLanguage.grouped(reserved));
            MonitorDraw.small(font, text, 32.0F, 48.5F, RESERVED, 0.4F);
        }
        drawRate(state, font, false);
    }

    private static void drawFluid(StorageMonitorState state, FontRenderer font) {
        TerminalFluidKey key = state.watchedFluid();
        if (key != null) {
            MonitorDraw.fluid(key.getFluid(), 32.0F, 26.0F, 24.32F);
        }
        long count = state.count();
        int color = count > 0L ? MonitorDraw.TEXT : MonitorDraw.BAD;
        if (count > 0L) {
            float flash = state.flash()
                .note(count, MonitorDraw.COUNT_FLASH) * MonitorDraw.FLASH_STRENGTH;
            color = MonitorDraw.mix(color, MonitorDraw.FLASH_TO, flash);
        }
        MonitorDraw.small(font, MonitorNumbers.fluidAmount(count), 32.0F, 44.0F, color, 0.7F);
        drawRate(state, font, true);
    }

    private static void drawRate(StorageMonitorState state, FontRenderer font, boolean fluid) {
        if (!state.rateReady() || state.rate() == 0L) {
            return;
        }
        long rate = state.rate();
        String amount = fluid ? MonitorNumbers.fluidAmount(Math.abs(rate)) : ClientLanguage.grouped(Math.abs(rate));
        String text = MonitorTerminalText.translate(
            rate > 0L ? "scc.monitor.rate.up" : "scc.monitor.rate.down",
            rate > 0L ? "+%s / min" : "-%s / min",
            amount);
        MonitorDraw.small(font, text, 32.0F, 53.0F, rate > 0L ? MonitorDraw.GOOD : MonitorDraw.WARN, 0.4F);
    }
}
