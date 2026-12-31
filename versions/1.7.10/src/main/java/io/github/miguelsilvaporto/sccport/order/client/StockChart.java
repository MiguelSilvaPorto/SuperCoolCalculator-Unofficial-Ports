/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stock history chart and watch texts adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/StockChart.java. Drawn with the SCC palette.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.order.StockWatch;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** Small spark line of the last hour or day of a watched item. */
@SideOnly(Side.CLIENT)
public final class StockChart {

    private StockChart() {}

    public static long[] series(OrderBookClient.Watch watch, boolean longRange) {
        if (watch == null) {
            return new long[0];
        }
        return longRange ? watch.coarse() : watch.fine();
    }

    /** Lowest and highest valid stock in the chosen window; null when no point exists. */
    public static long[] range(OrderBookClient.Watch watch, boolean longRange) {
        long[] values = series(watch, longRange);
        long low = Long.MAX_VALUE;
        long high = Long.MIN_VALUE;
        for (long value : values) {
            if (value == StockWatch.UNKNOWN) {
                continue;
            }
            low = Math.min(low, value);
            high = Math.max(high, value);
        }
        return low == Long.MAX_VALUE ? null : new long[] { low, high };
    }

    public static void draw(FontRenderer font, int x, int y, int width, int height, OrderBookClient.Watch watch,
        boolean longRange) {
        SccGui.inset(x, y, width, height);
        long[] values = series(watch, longRange);
        long[] range = range(watch, longRange);
        if (range == null) {
            if (font != null) {
                SccGui.clippedText(
                    font,
                    I18n.format("scc.gui.watch.state.idle"),
                    x + 3,
                    y + (height - 8) / 2,
                    width - 6,
                    SccGui.HINT_TEXT);
            }
            return;
        }
        long low = range[0];
        long high = range[1];
        long span = Math.max(1L, high - low);
        int innerW = Math.max(1, width - 4);
        int innerH = Math.max(1, height - 4);
        int count = values.length;
        int previousY = -1;
        for (int i = 0; i < count; i++) {
            long value = values[i];
            if (value == StockWatch.UNKNOWN) {
                previousY = -1;
                continue;
            }
            int px = x + 2 + (count <= 1 ? innerW / 2 : i * (innerW - 1) / (count - 1));
            int py = y + 2 + innerH - 1 - (int) Math.round((value - low) * (double) (innerH - 1) / span);
            SccGui.rect(px, py, px + 1, y + 2 + innerH, 0x445FC9F8);
            SccGui.rect(px, py, px + 1, py + 1, SccGui.ACCENT);
            if (previousY >= 0) {
                int top = Math.min(previousY, py);
                int bottom = Math.max(previousY, py);
                if (px > x + 2) {
                    SccGui.rect(px - 1, top, px, bottom + 1, 0x885FC9F8);
                }
            }
            previousY = py;
        }
    }

    public static String stateText(OrderBookClient.Watch watch, int ticksPerMinute) {
        if (watch == null) {
            return "";
        }
        if (watch.low()) {
            return I18n.format("scc.gui.watch.state.low", OrderFormat.number(watch.threshold()));
        }
        if (watch.stalled()) {
            int minutes = watch.sinceIn() > 0L ? (int) (watch.sinceIn() / Math.max(1, ticksPerMinute))
                : watch.stallMinutes();
            return I18n.format("scc.gui.watch.state.stopped", Integer.valueOf(minutes));
        }
        if (watch.ratePerHour() < 0L) {
            return I18n.format("scc.gui.watch.state.idle");
        }
        return I18n.format("scc.gui.watch.state.running");
    }

    public static int stateColor(OrderBookClient.Watch watch) {
        if (watch == null) {
            return SccGui.MUTED;
        }
        if (watch.low()) {
            return SccGui.BAD;
        }
        if (watch.stalled()) {
            return SccGui.WARN;
        }
        if (watch.ratePerHour() < 0L) {
            return SccGui.MUTED;
        }
        return SccGui.GOOD;
    }

    public static String lastText(OrderBookClient.Watch watch, int ticksPerMinute) {
        if (watch == null || watch.sinceIn() < 0L) {
            return "";
        }
        long minutes = watch.sinceIn() / Math.max(1L, ticksPerMinute);
        return I18n.format("scc.gui.watch.last", Long.valueOf(minutes));
    }

    public static String minMaxText(OrderBookClient.Watch watch, boolean longRange) {
        long[] range = range(watch, longRange);
        if (range == null) {
            return "";
        }
        return I18n
            .format("scc.gui.watch.minmax", OrderFormat.shortNumber(range[0]), OrderFormat.shortNumber(range[1]));
    }
}
