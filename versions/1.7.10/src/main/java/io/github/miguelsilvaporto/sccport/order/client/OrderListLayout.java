/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure geometry of the order list and farm watch window adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/screen/OrderListScreen.java. No Minecraft client classes
 * are used here so the widths can be tested.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Geometry and text layout of the order list / farm watch window. */
public final class OrderListLayout {

    public static final int PANEL_W_MAX = 440;
    public static final int PANEL_H_MAX = 276;
    public static final int TAB = 14;
    public static final int LIST_ROW = 12;
    public static final int ROW_H = 18;
    public static final int WATCH_H = 30;
    public static final int LEFT_W = 108;

    /** Width of the status column (text and both side margins) sized with the 1.7.10 font. */
    public static final int STATE_W = 84;
    /** Distance between the right edges of the amount and stock columns. */
    public static final int STOCK_GAP = 44;
    /** Gap between the stock and status columns. */
    public static final int STOCK_STATE_GAP = 6;

    private OrderListLayout() {}

    public static int panelWidth(int screenWidth) {
        return Math.max(220, Math.min(screenWidth - 40, PANEL_W_MAX));
    }

    public static int panelHeight(int screenHeight) {
        return Math.max(180, Math.min(screenHeight - 16, PANEL_H_MAX));
    }

    public static int left(int screenWidth, int panelWidth) {
        return (screenWidth - panelWidth) / 2 + 7;
    }

    public static int top(int screenHeight, int panelHeight) {
        return (screenHeight - panelHeight) / 2;
    }

    public static int areaBottom(int top, int panelH) {
        return top + panelH - 44;
    }

    public static int listBottom(int top, int panelH) {
        return areaBottom(top, panelH) - 34;
    }

    public static int listRows(int panelH) {
        return Math.max(1, (listBottom(0, panelH) - 32) / LIST_ROW);
    }

    public static int rx(int left, boolean watchPage) {
        return watchPage ? left + 6 : left + LEFT_W + 12;
    }

    public static int rw(int panelW, boolean watchPage) {
        int left = 0;
        return left + panelW - 6 - rx(left, watchPage);
    }

    public static int lineTop(int top) {
        return top + 48;
    }

    public static int lineRows(int top, int panelH) {
        return Math.max(1, (areaBottom(top, panelH) - lineTop(top)) / ROW_H);
    }

    public static int colStatus(int left, int panelW) {
        return rx(left, false) + rw(panelW, false) - STATE_W;
    }

    public static int colStock(int left, int panelW) {
        return colStatus(left, panelW) - STOCK_STATE_GAP;
    }

    public static int colAmount(int left, int panelW) {
        return colStock(left, panelW) - STOCK_GAP;
    }

    /** Width left for the item name left of the amount field. */
    public static int nameWidth(int left, int panelW) {
        int amountLeft = colAmount(left, panelW) - 46;
        return Math.max(0, amountLeft - rx(left, false) - 23);
    }

    public static int watchTop(int top) {
        return top + 38;
    }

    public static int watchRows(int top, int panelH) {
        return Math.max(1, (areaBottom(top, panelH) - watchTop(top)) / WATCH_H);
    }

    /** Left edge of the three farm watch top buttons, right-aligned as in the original. */
    public static int watchAddX(int left, int panelW) {
        return rx(left, true) + rw(panelW, true) - 276 - 4;
    }

    public static int watchPinnedX(int left, int panelW) {
        return rx(left, true) + rw(panelW, true) - 184 - 2;
    }

    public static int watchRangeX(int left, int panelW) {
        return rx(left, true) + rw(panelW, true) - 92;
    }

    public static int stateTextWidth() {
        return STATE_W - 8;
    }

    private static void rightLabel(WindowLayout layout, String value, int right, int y, TextFit.Width metrics) {
        int width = metrics.of(value);
        layout.label(value, right - width, y, width, false);
    }

    /** Layout of the order list page with one representative edit state. */
    public static WindowLayout build(TextFit.Width metrics, TextSource text) {
        return build(metrics, text, PANEL_W_MAX, PANEL_H_MAX);
    }

    /** Layout of the order list page at the given window size. */
    public static WindowLayout build(TextFit.Width metrics, TextSource text, int panelW, int panelH) {
        int w = panelW;
        int h = panelH;
        WindowLayout layout = new WindowLayout("OrderList", w, h, metrics);
        layout.label(text.text("scc.gui.orderlist.title"), 6, 4, Math.min(112, Math.max(10, w - 12)), true);
        layout.label(text.text("scc.gui.orderlist.shared"), 122, 4, Math.max(0, w - 128), true);
        layout.label(text.text("scc.gui.orderlist.lists"), 6, 20, Math.min(96, Math.max(10, w - 12)), true);
        layout.lines(text.text("scc.gui.orderlist.empty"), 10, 34, Math.min(100, Math.max(10, w - 16)), 6);
        int rx = rx(0, false);
        int rw = rw(w, false);
        int amount = colAmount(0, w);
        int stock = colStock(0, w);
        int status = colStatus(0, w);
        layout.label(text.text("scc.gui.orderlist.name"), rx + 3, 22, Math.max(0, rw - 108), true);
        layout.button("mode", text.text("scc.gui.orderlist.mode.topup"), rx + rw - 96, 19, 96, 14, 74);
        layout.label(
            text.text("scc.gui.orderlist.col.item"),
            rx + 2,
            38,
            Math.max(20, Math.min(120, amount - 50 - rx)),
            true);
        rightLabel(layout, text.text("scc.gui.orderlist.col.target"), amount, 38, metrics);
        rightLabel(layout, text.text("scc.gui.orderlist.col.stock"), stock, 38, metrics);
        layout.label(
            text.text("scc.gui.orderlist.col.state"),
            status + 4,
            38,
            Math.max(10, stateTextWidth()),
            false);
        layout.lines(text.text("scc.gui.orderlist.pickone"), rx + 4, 48, Math.max(10, rw - 8), 4);

        int listY = h - 78;
        layout.button("clipboard", text.text("scc.gui.orderlist.clipboard"), 6, listY + 2, 108, 15, 85);
        layout.button("blueprint", text.text("scc.gui.blueprint.open"), 6, listY + 19, 108, 15, 85);
        int bottomY = h - 40;
        layout.button("new", text.text("scc.gui.orderlist.new"), 6, bottomY, 53, 15, 30);
        layout.button("delete", text.text("scc.gui.orderlist.delete"), 61, bottomY, 53, 15, 30);
        int third = Math.max(1, (rw - 4) / 3);
        int bookmarkW = Math.max(1, rw - (third + 2) * 2);
        layout.button("add", text.text("scc.gui.orderlist.add"), rx, bottomY, third, 15, Math.max(0, third - 23));
        layout.button(
            "inventory",
            text.text("scc.gui.orderlist.inventory"),
            rx + third + 2,
            bottomY,
            third,
            15,
            Math.max(0, third - 23));
        layout.button(
            "bookmarks",
            text.text("scc.gui.orderlist.bookmarks"),
            rx + (third + 2) * 2,
            bottomY,
            bookmarkW,
            15,
            Math.max(0, bookmarkW - 23));
        String summary = text.text("scc.gui.orderlist.summary", "12", "2", "1");
        layout.label(summary, 6, h - 16, Math.max(10, w - 186), true);
        layout.button("order", text.text("scc.gui.orderlist.order"), w - 170, h - 20, 100, 15, 77);
        layout.button("back", text.text("scc.gui.orderlist.back"), w - 66, h - 20, 60, 15, 56);
        layout.button("remove", "", rx + rw - 12, 51, 12, 12, 8);
        return layout;
    }

    /** Layout of the farm watch page with one representative state. */
    public static WindowLayout watch(TextFit.Width metrics, TextSource text) {
        return watch(metrics, text, PANEL_W_MAX, PANEL_H_MAX, false);
    }

    /** Layout of the farm watch page at the given window size. */
    public static WindowLayout watch(TextFit.Width metrics, TextSource text, int panelW, int panelH) {
        return watch(metrics, text, panelW, panelH, false);
    }

    /** Layout of the farm watch page, empty or with one watched row. */
    public static WindowLayout watch(TextFit.Width metrics, TextSource text, int panelW, int panelH,
        boolean populated) {
        int w = panelW;
        int h = panelH;
        WindowLayout layout = new WindowLayout(populated ? "FarmWatchRows" : "FarmWatch", w, h, metrics);
        layout.label(text.text("scc.gui.watch.title"), 6, 4, Math.max(10, Math.min(180, w - 12)), true);
        layout.label(text.text("scc.gui.watch.count", populated ? "1" : "0", "32"), 6, 22,
            Math.max(10, w - 12), true);
        layout.button("watch.add", text.text("scc.gui.watch.add"), watchAddX(0, w), 19, 92, 14, 70);
        layout.button("watch.pinned", text.text("scc.gui.watch.pinned"), watchPinnedX(0, w), 19, 92, 14, 70);
        layout.button("watch.range", text.text("scc.gui.watch.range.hour"), watchRangeX(0, w), 19, 92, 14, 70);
        int right = w - 12;
        if (populated) {
            layout.button("watch.remove", "", right - 16, 45, 16, 16, 12);
            layout.button("watch.stall", "10m", right - 48, 45, 30, 16, 26);
            layout.button("watch.alarm", "", right - 66, 45, 16, 16, 12);
        } else {
            layout.lines(text.text("scc.gui.watch.empty"), 10, 44, Math.max(10, w - 20), 6);
        }
        layout.button("back", text.text("scc.gui.orderlist.back"), w - 66, h - 20, 60, 15, 56);
        return layout;
    }

}
