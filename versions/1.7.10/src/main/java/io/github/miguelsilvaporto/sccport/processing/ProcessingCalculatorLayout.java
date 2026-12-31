/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Processing Calculator window so texts and buttons can be measured without
 * the game. Coordinates are window-relative pixels.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Window geometry and testable main-tab labels of the Processing Calculator. */
public final class ProcessingCalculatorLayout {

    public static final int WIDTH = 220;
    public static final int HEIGHT = 230;
    public static final int TAB_X = 8;
    public static final int TAB_Y = 18;
    public static final int TAB_W = WIDTH - 16;
    public static final int TAB_H = 14;
    public static final int TAB_GAP = 2;
    public static final int TITLE_X = 8;
    public static final int TITLE_Y = 4;

    public static final int MACHINE_X = 8;
    public static final int MACHINE_Y = 35;
    public static final int MACHINE_W = WIDTH - 16;
    public static final int MACHINE_TEXT_W = MACHINE_W - 38;
    public static final int DETECT_X = 180;
    public static final int MANUAL_X = 196;
    public static final int MACHINE_BTN_Y = 33;
    public static final int MACHINE_BTN = 14;
    public static final int DILATION_X = 176;
    public static final int DILATION_Y = 60;
    public static final int DILATION_W = 36;
    public static final int DILATION_H = 12;
    public static final int STATUS_X = 8;
    public static final int STATUS_Y = 46;
    public static final int STATUS_W = 104;
    public static final int PREV_X = 8;
    public static final int PREV_Y = 56;
    public static final int NEXT_X = 22;
    public static final int PAGE_X = 36;
    public static final int PAGE_Y = 58;
    public static final int PAGE_W = 78;

    public static final int MODULE_LABEL_X = 118;
    public static final int MODULE_LABEL_Y = 62;
    public static final int MODULE_LABEL_W = 54;
    public static final int MODULE_SLOT_X = 118;
    public static final int MODULE_SLOT_Y = 45;

    public static final int RECIPE_X = 8;
    public static final int RECIPE_Y = 72;
    public static final int RECIPE_CELL = 18;
    public static final int RECIPE_COLS = 9;

    public static final int ACTION_Y = 94;
    public static final int ACTION_H = 14;
    public static final int START_X = 8;
    public static final int START_W = 44;
    public static final int CANCEL_X = 54;
    public static final int CANCEL_W = 54;
    public static final int FORGET_X = 110;
    public static final int FORGET_W = 58;

    public static final int TOGGLE_Y = 110;
    public static final int TOGGLE_H = 14;
    public static final int PULL_X = 8;
    public static final int PULL_W = 34;
    public static final int DRAIN_X = 44;
    public static final int DRAIN_W = 38;
    public static final int LOCK_X = 84;
    public static final int LOCK_W = 32;
    public static final int REVERSE_X = 118;
    public static final int REVERSE_W = 50;
    public static final int REPEAT_X = 170;
    public static final int REPEAT_W = 44;
    public static final int SLOT_X = (WIDTH - 162) / 2;

    public static final int CONTROL_Y = 126;
    public static final int CONTROL_BTN = 12;
    public static final int BATCH_LABEL_X = 8;
    public static final int BATCH_LABEL_Y = 128;
    public static final int BATCH_LABEL_W = 38;
    public static final int BATCH_MINUS_X = 48;
    public static final int BATCH_PLUS_X = 62;
    public static final int PRIORITY_LABEL_X = 78;
    public static final int PRIORITY_LABEL_Y = 128;
    public static final int PRIORITY_LABEL_W = 62;
    public static final int PRIORITY_MINUS_X = 142;
    public static final int PRIORITY_PLUS_X = 156;

    public static final int STATION_Y = 124;
    public static final int STATION_H = 12;
    public static final int STATION_ITEM_X = 8;
    public static final int STATION_ITEM_W = 62;
    public static final int STATION_EXTRA_X = 72;
    public static final int STATION_EXTRA_W = 56;
    public static final int STATION_MINUS_X = 130;
    public static final int STATION_MINUS_W = 14;
    public static final int STATION_VALUE_X = 146;
    public static final int STATION_VALUE_W = 20;
    public static final int STATION_PLUS_X = 168;
    public static final int STATION_PLUS_W = 14;
    public static final int STATION_SLOT_X = 184;
    public static final int STATION_SLOT_W = 26;

    public static final int MESSAGE_X = 8;
    public static final int MESSAGE_Y = 138;
    public static final int MESSAGE_W = WIDTH - 16;
    public static final int INFO_SCROLL_Y = 136;

    public static final int PATTERN_TITLE_Y = 35;
    public static final int PATTERN_ROWS = 3;
    public static final int PATTERN_ROW_X = 8;
    public static final int PATTERN_ROW_Y = 48;
    public static final int PATTERN_ROW_STEP = 20;
    public static final int PATTERN_ROW_W = 120;
    public static final int PATTERN_NEW_X = 8;
    public static final int PATTERN_NEW_Y = 110;
    public static final int PATTERN_NEW_W = 96;
    public static final int PATTERN_NEW_H = 18;

    public static final int ROUTING_TITLE_Y = 35;
    public static final int ROUTING_LABEL_Y0 = 45;
    public static final int ROUTING_LABEL_Y1 = 88;
    public static final int ROUTING_BUTTON_Y0 = 54;
    public static final int ROUTING_BUTTON_Y1 = 97;
    public static final int ROUTING_TOGGLE_Y0 = 70;
    public static final int ROUTING_TOGGLE_Y1 = 113;
    public static final int ROUTING_HINT_Y = 129;

    public static final int SUPPLY_TITLE_Y = 35;
    public static final int SUPPLY_ITEM_Y = 47;
    public static final int SUPPLY_FLUID_Y = 65;
    public static final int SUPPLY_BUTTON_W = 96;
    public static final int SUPPLY_STATE_X = 108;
    public static final int SUPPLY_STATE_W = 60;
    public static final int SUPPLY_KEEP_ITEM_Y = 84;
    public static final int SUPPLY_KEEP_FLUID_Y = 102;
    public static final int SUPPLY_KEEP_W = 120;
    public static final int SUPPLY_KEEP_MINUS_X = 132;
    public static final int SUPPLY_KEEP_PLUS_X = 148;
    public static final int SUPPLY_KEEP_ITEM_BTN_Y = 81;
    public static final int SUPPLY_KEEP_FLUID_BTN_Y = 99;
    public static final int SUPPLY_HINT_Y = 116;

    public static final String[] TAB_KEYS = { "scc_processing.tab.main", "scc_processing.tab.routing",
        "scc_processing.tab.supply", "scc_processing.tab.pattern", "scc_processing.tab.info" };

    private ProcessingCalculatorLayout() {}

    public static int tabWidth(int visibleTabs) {
        int count = Math.max(1, visibleTabs);
        return (TAB_W - (count - 1) * TAB_GAP) / count;
    }

    public static int tabX(int index, int visibleTabs) {
        return TAB_X + index * (tabWidth(visibleTabs) + TAB_GAP);
    }

    public static int moduleSlotX(int index) {
        return MODULE_SLOT_X + index * 18;
    }

    /** Inputs of the main tab labels; the screen and the layout test fill the same fields. */
    public static final class State {

        public String title = "";
        public String badge = "";
        public String[] tabLabels = new String[0];
        public int visibleTabs = 1;
        public String machine = "";
        public String status = "";
        public String page = "";
        public String modules = "";
        public String[] moduleSlots = new String[0];
        public String batch = "";
        public String priority = "";
        public String message = "";
        public String dilation = "";
        public boolean station = false;
        public String stationItem = "";
        public String stationExtra = "";
        public String stationValue = "";
        public String stationSlot = "";
        public String[] actions = new String[3];
        public String[] toggles = new String[5];
        public String routingTitle = "";
        public String routingItems = "";
        public String routingFluids = "";
        public String[] routeShort = new String[6];
        public String[] routeToggle = new String[3];
        public String routingHint = "";
        public String supplyTitle = "";
        public String[] supplyFuel = new String[2];
        public String[] supplyState = new String[2];
        public String supplyHint = "";
        public String patternTitle = "";
        public String patternEmpty = "";
        public String[] patternRows = new String[3];
        public String newRecipe = "";
    }

    /** Builds the measurable main tab layout. */
    public static WindowLayout main(TextFit.Width metrics, TextSource text, State state) {
        return main(metrics, text, state, "ProcessingCalculator");
    }

    /** Builds the main tab layout under a separate test name (for the station row state). */
    public static WindowLayout main(TextFit.Width metrics, TextSource text, State state, String name) {
        WindowLayout layout = new WindowLayout(name == null ? "ProcessingCalculator" : name, WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        int tabs = Math.max(1, Math.min(TAB_KEYS.length, state.visibleTabs));
        int width = tabWidth(tabs);
        for (int i = 0; i < tabs; i++) {
            String label = i < state.tabLabels.length ? state.tabLabels[i] : text.text(TAB_KEYS[i]);
            layout.label(label, tabX(i, tabs) + 3, TAB_Y + 3, width - 6, true);
        }
        layout.label(state.machine, MACHINE_X, MACHINE_Y, MACHINE_TEXT_W, true);
        layout.button("detect", "", DETECT_X, MACHINE_BTN_Y, MACHINE_BTN, MACHINE_BTN);
        layout.button("manual", "", MANUAL_X, MACHINE_BTN_Y, MACHINE_BTN, MACHINE_BTN);
        layout.button("dilation", state.dilation, DILATION_X, DILATION_Y, DILATION_W, DILATION_H);
        layout.label(state.status, STATUS_X, STATUS_Y, STATUS_W, true);
        layout.label(state.page, PAGE_X, PAGE_Y, PAGE_W, true);
        layout.label(state.modules, MODULE_LABEL_X, MODULE_LABEL_Y, MODULE_LABEL_W, true);
        layout.button("prev", "<", PREV_X, PREV_Y, 12, 12);
        layout.button("next", ">", NEXT_X, PREV_Y, 12, 12);
        layout.button("start", state.actions[0], START_X, ACTION_Y, START_W, ACTION_H);
        layout.button("cancel", state.actions[1], CANCEL_X, ACTION_Y, CANCEL_W, ACTION_H);
        layout.button("forget", state.actions[2], FORGET_X, ACTION_Y, FORGET_W, ACTION_H);
        layout.button("pull", state.toggles[0], PULL_X, TOGGLE_Y, PULL_W, TOGGLE_H);
        layout.button("drain", state.toggles[1], DRAIN_X, TOGGLE_Y, DRAIN_W, TOGGLE_H);
        layout.button("lock", state.toggles[2], LOCK_X, TOGGLE_Y, LOCK_W, TOGGLE_H);
        layout.button("reverse", state.toggles[3], REVERSE_X, TOGGLE_Y, REVERSE_W, TOGGLE_H);
        String repeat = state.toggles.length > 4 ? state.toggles[4] : text.text("scc_processing.gui.repeat");
        layout.button("repeat", repeat, REPEAT_X, TOGGLE_Y, REPEAT_W, TOGGLE_H);
        if (state.station) {
            layout.button("station-item", state.stationItem, STATION_ITEM_X, STATION_Y, STATION_ITEM_W, STATION_H);
            layout.button("station-extra", state.stationExtra, STATION_EXTRA_X, STATION_Y, STATION_EXTRA_W, STATION_H);
            layout.button("station-", "-", STATION_MINUS_X, STATION_Y, STATION_MINUS_W, STATION_H);
            layout.label(state.stationValue, STATION_VALUE_X, STATION_Y + 2, STATION_VALUE_W, false);
            layout.button("station+", "+", STATION_PLUS_X, STATION_Y, STATION_PLUS_W, STATION_H);
            layout.button("station-slot", state.stationSlot, STATION_SLOT_X, STATION_Y, STATION_SLOT_W, STATION_H);
        } else {
            layout.label(state.batch, BATCH_LABEL_X, BATCH_LABEL_Y, BATCH_LABEL_W, true);
            layout.button("batch-", "-", BATCH_MINUS_X, CONTROL_Y, CONTROL_BTN, CONTROL_BTN);
            layout.button("batch+", "+", BATCH_PLUS_X, CONTROL_Y, CONTROL_BTN, CONTROL_BTN);
            layout.label(state.priority, PRIORITY_LABEL_X, PRIORITY_LABEL_Y, PRIORITY_LABEL_W, true);
            layout.button("priority-", "-", PRIORITY_MINUS_X, CONTROL_Y, CONTROL_BTN, CONTROL_BTN);
            layout.button("priority+", "+", PRIORITY_PLUS_X, CONTROL_Y, CONTROL_BTN, CONTROL_BTN);
        }
        layout.label(state.message, MESSAGE_X, MESSAGE_Y, MESSAGE_W, true);
        return layout;
    }

    /** Builds the measurable Routing tab layout. */
    public static WindowLayout routing(TextFit.Width metrics, TextSource text, State state) {
        WindowLayout layout = new WindowLayout("ProcessingCalculatorRouting", WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        int tabs = Math.max(1, Math.min(TAB_KEYS.length, state.visibleTabs));
        int width = tabWidth(tabs);
        for (int i = 0; i < tabs; i++) {
            String label = i < state.tabLabels.length ? state.tabLabels[i] : text.text(TAB_KEYS[i]);
            layout.label(label, tabX(i, tabs) + 3, TAB_Y + 3, width - 6, true);
        }
        layout.label(state.routingTitle, 8, ROUTING_TITLE_Y, WIDTH - 16, true);
        layout.label(state.routingItems, 8, ROUTING_LABEL_Y0, WIDTH - 16, true);
        layout.label(state.routingFluids, 8, ROUTING_LABEL_Y1, WIDTH - 16, true);
        for (int f = 0; f < 6; f++) {
            String label = f < state.routeShort.length ? state.routeShort[f] : "";
            layout.button("side-items-" + f, label, 8 + f * 27, ROUTING_BUTTON_Y0, 25, 14);
            layout.button("side-fluids-" + f, label, 8 + f * 27, ROUTING_BUTTON_Y1, 25, 14);
        }
        layout.button(
            "cycle-items",
            state.routeToggle.length > 0 ? state.routeToggle[0] : "",
            8,
            ROUTING_TOGGLE_Y0,
            52,
            14);
        layout.button(
            "off-items",
            state.routeToggle.length > 1 ? state.routeToggle[1] : "",
            62,
            ROUTING_TOGGLE_Y0,
            52,
            14);
        layout.button(
            "auto-items",
            state.routeToggle.length > 2 ? state.routeToggle[2] : "",
            116,
            ROUTING_TOGGLE_Y0,
            52,
            14);
        layout.button(
            "cycle-fluids",
            state.routeToggle.length > 0 ? state.routeToggle[0] : "",
            8,
            ROUTING_TOGGLE_Y1,
            52,
            14);
        layout.button(
            "off-fluids",
            state.routeToggle.length > 1 ? state.routeToggle[1] : "",
            62,
            ROUTING_TOGGLE_Y1,
            52,
            14);
        layout.button(
            "auto-fluids",
            state.routeToggle.length > 2 ? state.routeToggle[2] : "",
            116,
            ROUTING_TOGGLE_Y1,
            52,
            14);
        layout.lines(state.routingHint, 8, ROUTING_HINT_Y, WIDTH - 16, 2);
        return layout;
    }

    /** Builds the measurable Supply tab layout. */
    public static WindowLayout supply(TextFit.Width metrics, TextSource text, State state) {
        WindowLayout layout = new WindowLayout("ProcessingCalculatorSupply", WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        int tabs = Math.max(1, Math.min(TAB_KEYS.length, state.visibleTabs));
        int width = tabWidth(tabs);
        for (int i = 0; i < tabs; i++) {
            String label = i < state.tabLabels.length ? state.tabLabels[i] : text.text(TAB_KEYS[i]);
            layout.label(label, tabX(i, tabs) + 3, TAB_Y + 3, width - 6, true);
        }
        layout.label(state.supplyTitle, 8, SUPPLY_TITLE_Y, WIDTH - 16, true);
        layout.button(
            "fuel-item",
            state.supplyFuel.length > 0 ? state.supplyFuel[0] : "",
            8,
            SUPPLY_ITEM_Y,
            SUPPLY_BUTTON_W,
            14);
        layout.label(
            state.supplyState.length > 0 ? state.supplyState[0] : "",
            SUPPLY_STATE_X,
            SUPPLY_ITEM_Y + 3,
            SUPPLY_STATE_W,
            true);
        layout.button(
            "fuel-fluid",
            state.supplyFuel.length > 1 ? state.supplyFuel[1] : "",
            8,
            SUPPLY_FLUID_Y,
            SUPPLY_BUTTON_W,
            14);
        layout.label(
            state.supplyState.length > 1 ? state.supplyState[1] : "",
            SUPPLY_STATE_X,
            SUPPLY_FLUID_Y + 3,
            SUPPLY_STATE_W,
            true);
        layout.button("keep-item-", "-", SUPPLY_KEEP_MINUS_X, SUPPLY_KEEP_ITEM_BTN_Y, 14, 14);
        layout.button("keep-item+", "+", SUPPLY_KEEP_PLUS_X, SUPPLY_KEEP_ITEM_BTN_Y, 14, 14);
        layout.button("keep-fluid-", "-", SUPPLY_KEEP_MINUS_X, SUPPLY_KEEP_FLUID_BTN_Y, 14, 14);
        layout.button("keep-fluid+", "+", SUPPLY_KEEP_PLUS_X, SUPPLY_KEEP_FLUID_BTN_Y, 14, 14);
        layout.lines(state.supplyHint, 8, SUPPLY_HINT_Y, WIDTH - 16, 3);
        return layout;
    }

    /** Builds the measurable My Recipes tab layout. */
    public static WindowLayout pattern(TextFit.Width metrics, TextSource text, State state) {
        WindowLayout layout = new WindowLayout("ProcessingCalculatorPattern", WIDTH, HEIGHT, metrics);
        title(layout, metrics, state.title, state.badge);
        int tabs = Math.max(1, Math.min(TAB_KEYS.length, state.visibleTabs));
        int width = tabWidth(tabs);
        for (int i = 0; i < tabs; i++) {
            String label = i < state.tabLabels.length ? state.tabLabels[i] : text.text(TAB_KEYS[i]);
            layout.label(label, tabX(i, tabs) + 3, TAB_Y + 3, width - 6, true);
        }
        layout.label(state.patternTitle, 8, PATTERN_TITLE_Y, WIDTH - 16, true);
        if (!state.patternEmpty.isEmpty() && state.patternRows.length == 0) {
            layout.lines(state.patternEmpty, 8, 50, WIDTH - 16, 2);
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
