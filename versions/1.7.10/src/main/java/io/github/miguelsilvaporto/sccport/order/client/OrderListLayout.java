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
        return rx(left, false) + rw(panelW, false) - 16 - 86;
    }

    public static int colStock(int left, int panelW) {
        return colStatus(left, panelW) - 6;
    }

    public static int colAmount(int left, int panelW) {
        return colStock(left, panelW) - 50;
    }

    public static int watchTop(int top) {
        return top + 38;
    }

    public static int watchRows(int top, int panelH) {
        return Math.max(1, (areaBottom(top, panelH) - watchTop(top)) / WATCH_H);
    }

    /** Layout of the order list page with one representative edit state. */
    public static WindowLayout build(TextFit.Width metrics, TextSource text) {
        int w = PANEL_W_MAX;
        int h = PANEL_H_MAX;
        WindowLayout layout = new WindowLayout("OrderList", w, h, metrics);
        layout.label(text.text("scc.gui.orderlist.title"), 6, 4, 112, true);
        layout.label(text.text("scc.gui.orderlist.shared"), 122, 4, 300, true);
        layout.label(text.text("scc.gui.orderlist.lists"), 6, 20, 96, true);
        layout.lines(text.text("scc.gui.orderlist.empty"), 10, 34, 100, 6);
        layout.label(text.text("scc.gui.orderlist.name"), rx(0, false) + 3, 22, 180);
        layout.button("mode", text.text("scc.gui.orderlist.mode.topup"), 332, 19, 96, 14, 74);
        int rx = rx(0, false);
        int rw = rw(w, false);
        int status = colStatus(0, w);
        int stock = colStock(0, w);
        int amount = colAmount(0, w);
        layout.label(text.text("scc.gui.orderlist.col.item"), rx + 2, 38, Math.max(30, amount - 50 - rx));
        layout.label(text.text("scc.gui.orderlist.col.target"), amount - 48, 38, 46);
        layout.label(text.text("scc.gui.orderlist.col.stock"), stock - 34, 38, 32);
        layout.label(text.text("scc.gui.orderlist.col.state"), status + 4, 38, 80);
        layout.lines(text.text("scc.gui.orderlist.pickone"), rx + 4, 48, rw - 8, 4);
        layout.button("clipboard", text.text("scc.gui.orderlist.clipboard"), 6, 200, 108, 15, 85);
        layout.button("blueprint", text.text("scc.gui.blueprint.open"), 6, 217, 108, 15, 85);
        layout.button("new", text.text("scc.gui.orderlist.new"), 6, 236, 53, 15, 30);
        layout.button("delete", text.text("scc.gui.orderlist.delete"), 61, 236, 53, 15, 30);
        layout.button("add", text.text("scc.gui.orderlist.add"), rx, 236, 98, 15, 75);
        layout.button("inventory", text.text("scc.gui.orderlist.inventory"), rx + 100, 236, 98, 15, 75);
        layout.button("bookmarks", text.text("scc.gui.orderlist.bookmarks"), rx + 200, 236, 102, 15, 79);
        String summary = text.text("scc.gui.orderlist.summary", "12", "2", "1");
        layout.label(summary, 6, 260, 254);
        layout.button("order", text.text("scc.gui.orderlist.order"), 270, 256, 100, 15, 77);
        layout.button("back", text.text("scc.gui.orderlist.back"), 374, 256, 60, 15, 37);
        return layout;
    }

    /** Layout of the farm watch page with one representative state. */
    public static WindowLayout watch(TextFit.Width metrics, TextSource text) {
        int w = PANEL_W_MAX;
        int h = PANEL_H_MAX;
        WindowLayout layout = new WindowLayout("FarmWatch", w, h, metrics);
        layout.label(text.text("scc.gui.watch.title"), 6, 4, 180, true);
        layout.label(text.text("scc.gui.watch.count", "0", "32"), 6, 22, 130);
        layout.button("watch.add", text.text("scc.gui.watch.add"), 154, 19, 92, 14, 70);
        layout.button("watch.pinned", text.text("scc.gui.watch.pinned"), 248, 19, 92, 14, 70);
        layout.button("watch.range", text.text("scc.gui.watch.range.hour"), 342, 19, 92, 14, 70);
        layout.lines(text.text("scc.gui.watch.empty"), 10, 44, 420, 6);
        layout.button("back", text.text("scc.gui.orderlist.back"), 374, 256, 60, 15, 37);
        return layout;
    }

}
