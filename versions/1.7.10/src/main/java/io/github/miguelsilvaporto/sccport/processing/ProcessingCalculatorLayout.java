/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Processing Calculator window so texts and buttons can be measured without
 * the game. Coordinates are window-relative pixels.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Window geometry and testable main-tab labels of the Processing Calculator. */
public final class ProcessingCalculatorLayout {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 242;
    public static final int TITLE_X = 8;
    public static final int TITLE_Y = 4;
    /** The tabs stand above the window, as many pixels as this. */
    public static final int TAB_UP = 20;
    public static final int TAB_W = 26;
    public static final int ICON = 16;
    public static final int SLOT_X = 8;

    public static final int NAME_X = 40;
    public static final int NAME_Y = 21;
    public static final int NAME_W = 92;
    public static final int MANUAL_X = 134;
    public static final int DETECT_X = 152;
    public static final int MACHINE_BTN_Y = 19;
    public static final int TOGGLE_Y = 70;
    public static final int BATCH_Y = 90;
    public static final int BATCH_X = 50;
    public static final int BATCH_W = 32;
    public static final int PRIORITY_LABEL_X = 86;
    public static final int PRIORITY_LABEL_W = 54;
    public static final int PRIORITY_X = 142;
    public static final int PRIORITY_W = 26;
    public static final int MODULES_Y = 110;
    public static final int STATUS_Y = 133;
    /** A table or an anvil has its two rows where other machines have the modules, and those one row higher. */
    public static final int STATION_Y = 110;
    public static final int STATION_STATUS_Y = 149;
    public static final int STATION_ITEM_X = 30;
    public static final int STATION_ITEM_W = 82;
    public static final int STATION_MINUS_X = 116;
    public static final int STATION_PLUS_X = 154;
    public static final int INFO_SCROLL_Y = 118;

    public static final int PATTERN_TITLE_Y = 19;
    public static final int PATTERN_ROWS = 3;
    public static final int PATTERN_ROW_X = 8;
    public static final int PATTERN_ROW_Y = 32;
    public static final int PATTERN_ROW_STEP = 20;
    public static final int PATTERN_ROW_W = 120;
    public static final int PATTERN_NEW_X = 8;
    public static final int PATTERN_NEW_Y = 96;
    public static final int PATTERN_NEW_W = 96;
    public static final int PATTERN_NEW_H = 18;

    public static final int SIDE_CELL = 24;
    public static final int SIDE_Y = 30;
    public static final int ROUTING_COL_X = 116;
    public static final int ROUTING_HINT_Y = 112;
    /** Down, up, north, south, west, east on the unfolded block. */
    private static final int[] SIDE_COLUMN = { 1, 1, 1, 3, 0, 2 };
    private static final int[] SIDE_ROW = { 2, 0, 1, 1, 1, 1 };

    public static final int SUPPLY_TITLE_Y = 19;
    public static final int SUPPLY_FUEL_X = 30;
    public static final int SUPPLY_FUEL_Y = 32;
    public static final int SUPPLY_FUEL_W = 82;
    public static final int SUPPLY_MINUS_X = 116;
    public static final int SUPPLY_PLUS_X = 154;
    public static final int SUPPLY_NAME_Y = 51;
    public static final int SUPPLY_FE_Y = 64;
    public static final int SUPPLY_FE_W = 80;
    public static final int SUPPLY_BAR_X = 92;
    public static final int SUPPLY_BAR_W = 76;
    public static final int SUPPLY_HINT_Y = 88;

    private ProcessingCalculatorLayout() {}

    public static int tabX(int index) {
        return 4 + index * 28;
    }

    public static int toggleX(int column) {
        return 8 + column * 18;
    }

    public static int moduleSlotX(int index) {
        return 114 + index * 18;
    }

    public static int sideX(int face) {
        return 8 + SIDE_COLUMN[face] * 26;
    }

    public static int sideY(int face) {
        return SIDE_Y + SIDE_ROW[face] * 26;
    }

    /** Texts of the pages; the layout test fills them. */
    public static final class State {

        public String title = "";
        public String badge = "";
        public String machine = "";
        public String ready = "";
        public String modules = "";
        public String batch = "";
        public String priority = "";
        public String now = "";
        public String message = "";
        public boolean station = false;
        public String stationItem = "";
        public String stationExtra = "";
        public String stationValue = "";
        public String stationSlot = "";
        public String[] routeShort = new String[0];
        public String routingAuto = "";
        public String routingHint = "";
        public String supplyTitle = "";
        public String supplyFuel = "";
        public String supplyName = "";
        public String supplyFe = "";
        public String supplyNoFe = "";
        public String supplyHint = "";
        public String patternTitle = "";
        public String patternEmpty = "";
        public String[] patternRows = new String[3];
        public String newRecipe = "";
    }

    /** Builds the measurable machine page. */
    public static WindowLayout main(TextFit.Width metrics, State state) {
        return main(metrics, state, "ProcessingCalculator");
    }

    /** Builds the machine page under a separate test name (for the station rows). */
    public static WindowLayout main(TextFit.Width metrics, State state, String name) {
        WindowLayout layout = new WindowLayout(name, WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        layout.label(state.machine, NAME_X, NAME_Y, NAME_W, true);
        layout.label(state.ready, NAME_X, NAME_Y + 10, NAME_W, true);
        layout.button("manual", "", MANUAL_X, MACHINE_BTN_Y, ICON, ICON);
        layout.button("detect", "", DETECT_X, MACHINE_BTN_Y, ICON, ICON);
        for (int column = 0; column < 6; column++) {
            layout.button("toggle-" + column, "", toggleX(column), TOGGLE_Y, ICON, ICON);
        }
        int modules = state.station ? MODULES_Y - 20 : MODULES_Y;
        layout.label(state.modules, 8, modules + 4, moduleSlotX(0) - 12, true);
        if (state.station) {
            layout.button("station-item", state.stationItem, STATION_ITEM_X, STATION_Y, STATION_ITEM_W, 14);
            layout.button(
                "station-second",
                state.stationSlot.isEmpty() ? state.stationExtra : state.stationSlot,
                STATION_ITEM_X,
                STATION_Y + 20,
                STATION_ITEM_W,
                14);
            layout.button("station-", "", STATION_MINUS_X, STATION_Y, 14, 14);
            layout.label(
                state.stationValue,
                STATION_MINUS_X + 15,
                STATION_Y + 3,
                STATION_PLUS_X - STATION_MINUS_X - 16,
                false);
            layout.button("station+", "", STATION_PLUS_X, STATION_Y, 14, 14);
            layout.label(state.message, 8, STATION_STATUS_Y, WIDTH - 16, true);
        } else {
            layout.label(state.batch, 8, BATCH_Y + 3, 40, true);
            layout.button("batch", "x4096", BATCH_X, BATCH_Y, BATCH_W, 14);
            layout.label(state.priority, PRIORITY_LABEL_X, BATCH_Y + 3, PRIORITY_LABEL_W, true);
            layout.button("priority", "10", PRIORITY_X, BATCH_Y, PRIORITY_W, 14);
            layout.label(state.now, 8, STATUS_Y, WIDTH - 16, true);
            layout.label(state.message, 8, STATUS_Y + 10, WIDTH - 16, true);
        }
        return layout;
    }

    /** Builds the measurable Routing page. */
    public static WindowLayout routing(TextFit.Width metrics, State state) {
        WindowLayout layout = new WindowLayout("ProcessingCalculatorRouting", WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        layout.label(state.machine, 8, 19, WIDTH - 16, true);
        for (int face = 0; face < state.routeShort.length; face++) {
            layout.button("side-" + face, state.routeShort[face], sideX(face), sideY(face), SIDE_CELL, SIDE_CELL);
        }
        layout.button("items", "", ROUTING_COL_X, SIDE_Y, ICON, ICON);
        layout.button("fluids", "", ROUTING_COL_X + 18, SIDE_Y, ICON, ICON);
        layout.button("auto", state.routingAuto, ROUTING_COL_X, SIDE_Y + 20, 52, ICON);
        layout.lines(state.routingHint, 8, ROUTING_HINT_Y, WIDTH - 16, 4);
        return layout;
    }

    /** Builds the measurable Supply page. */
    public static WindowLayout supply(TextFit.Width metrics, State state) {
        WindowLayout layout = new WindowLayout("ProcessingCalculatorSupply", WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        layout.label(state.supplyTitle, 8, SUPPLY_TITLE_Y, WIDTH - 16, true);
        layout.button("fuel", state.supplyFuel, SUPPLY_FUEL_X, SUPPLY_FUEL_Y, SUPPLY_FUEL_W, 14);
        layout.button("fuel-", "-", SUPPLY_MINUS_X, SUPPLY_FUEL_Y, 14, 14);
        layout.button("fuel+", "+", SUPPLY_PLUS_X, SUPPLY_FUEL_Y, 14, 14);
        layout.label(state.supplyName, SUPPLY_FUEL_X, SUPPLY_NAME_Y, WIDTH - SUPPLY_FUEL_X - 8, true);
        layout.button("fe", state.supplyFe, 8, SUPPLY_FE_Y, SUPPLY_FE_W, 14);
        layout.label(state.supplyNoFe, SUPPLY_BAR_X, SUPPLY_FE_Y + 3, SUPPLY_BAR_W, true);
        layout.lines(state.supplyHint, 8, SUPPLY_HINT_Y, WIDTH - 16, 3);
        return layout;
    }

    /** Builds the measurable page of the own recipes. */
    public static WindowLayout pattern(TextFit.Width metrics, State state) {
        WindowLayout layout = new WindowLayout("ProcessingCalculatorPattern", WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        layout.label(state.patternTitle, 8, PATTERN_TITLE_Y, WIDTH - 16, true);
        if (!state.patternEmpty.isEmpty() && state.patternRows.length == 0) {
            layout.lines(state.patternEmpty, 8, 34, WIDTH - 16, 2);
        }
        for (int row = 0; row < PATTERN_ROWS && row < state.patternRows.length; row++) {
            int rowY = PATTERN_ROW_Y + row * PATTERN_ROW_STEP;
            layout.label(state.patternRows[row], PATTERN_ROW_X + 4, rowY + 5, PATTERN_ROW_W - 8, true);
            layout.button("edit-" + row, "E", PATTERN_ROW_X + 122, rowY + 1, 16, 16);
            layout.button("delete-" + row, "X", PATTERN_ROW_X + 140, rowY + 1, 16, 16);
        }
        layout.button("new-recipe", state.newRecipe, PATTERN_NEW_X, PATTERN_NEW_Y, PATTERN_NEW_W, PATTERN_NEW_H);
        return layout;
    }

    /** Adds the shared title and tier badge, keeping the title clear of the badge. */
    public static void title(WindowLayout layout, TextFit.Width metrics, String title, String badge) {
        int badgeWidth = badge == null || badge.isEmpty() ? 0 : metrics.of(badge);
        int max = Math.max(0, WIDTH - TITLE_X * 2 - (badgeWidth == 0 ? 0 : badgeWidth + 6));
        layout.label(title, TITLE_X, TITLE_Y, max, true);
        if (badgeWidth > 0) {
            layout.label(badge, WIDTH - 8 - badgeWidth, TITLE_Y, badgeWidth, false);
        }
    }
}
