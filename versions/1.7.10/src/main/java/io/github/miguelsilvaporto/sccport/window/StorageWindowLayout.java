/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Storage Connector and the own storage block windows.
 */
package io.github.miguelsilvaporto.sccport.window;

/** Testable geometry and texts of the connector and vault storage windows. */
public final class StorageWindowLayout {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 270;
    public static final int STAGE_X = 7;
    public static final int STAGE_Y = 18;
    public static final int STAGE_W = 162;
    public static final int STAGE_H = 44;
    public static final int TEXT_X = STAGE_X + 60;
    public static final int TEXT_W = STAGE_X + STAGE_W - TEXT_X - 2;
    public static final int STAGE_TEXT_Y = STAGE_Y + 6;
    public static final int STAGE_FLOW_Y = STAGE_Y + STAGE_H - 10;
    public static final int PRIORITY_X = 122;
    public static final int PRIORITY_Y = 66;
    public static final int STATUS_Y = 99;
    public static final int FILTER_FIELD_X = 44;
    public static final int FILTER_FIELD_Y = 112;
    public static final int FILTER_FIELD_W = 124;
    public static final int FILTER_FIELD_H = 12;
    public static final int SLOTS_Y = 126;
    public static final int VAULT_BAR_X = STAGE_X + 6;
    public static final int VAULT_BAR_Y = STAGE_Y + 12;
    public static final int VAULT_BAR_W = 30;
    public static final int VAULT_BAR_H = 7;
    public static final int VAULT_TEXT_X = STAGE_X + 40;
    public static final int VAULT_RIGHT = STAGE_X + STAGE_W - 4;

    private StorageWindowLayout() {}

    /** Storage Connector window: title, stage labels, priorities, status, filter field and buttons. */
    public static WindowLayout connector(TextFit.Width metrics, TextSource text, String languageCode,
        String statusLine) {
        WindowLayout layout = new WindowLayout("StorageConnector", WIDTH, HEIGHT, metrics);
        layout.label(text.text("scc.gui.connector.title"), 8, 4, WIDTH - 16, true);
        layout.label(
            text.text("scc.gui.connector.tank", text.text("scc.gui.connector.none")),
            TEXT_X,
            STAGE_TEXT_Y,
            TEXT_W,
            true);
        layout.label(
            text.text("scc.gui.connector.locked", text.text("scc.gui.connector.any")),
            TEXT_X,
            STAGE_TEXT_Y + 12,
            TEXT_W,
            true);
        layout.label(text.text("scc.gui.connector.flow.both"), TEXT_X, STAGE_FLOW_Y, TEXT_W, true);
        String priority = text.text("scc.gui.connector.priority", "0");
        String take = text.text("scc.gui.connector.priority.out.same");
        layout.label(priority, 8, 69, PRIORITY_X - 10, true);
        layout.label(take, 8, 85, PRIORITY_X - 10, true);
        layout.label(statusLine, 8, STATUS_Y, WIDTH - 16, true);
        layout.label(text.text("scc.gui.connector.filter"), 8, 114, 34, true);
        layout.label(text.text("scc.gui.connector.filter.pattern"), 48, 115, FILTER_FIELD_W - 8, true);
        layout.button("prio-", "-", PRIORITY_X, PRIORITY_Y, 14, 14);
        layout.button("prio+", "+", PRIORITY_X + 16, PRIORITY_Y, 14, 14);
        layout.button("prio0", "=", PRIORITY_X + 32, PRIORITY_Y, 14, 14);
        layout.button("take-", "-", PRIORITY_X, PRIORITY_Y + 16, 14, 14);
        layout.button("take+", "+", PRIORITY_X + 16, PRIORITY_Y + 16, 14, 14);
        layout.button("take0", "=", PRIORITY_X + 32, PRIORITY_Y + 16, 14, 14);
        return layout;
    }

    /** Storage block window: own title/badge, card values, parent status and buttons. */
    public static WindowLayout vault(TextFit.Width metrics, TextSource text, String languageCode, String title,
        String badge, String statusLine) {
        WindowLayout layout = new WindowLayout("VaultStorage", WIDTH, HEIGHT, metrics);
        int badgeWidth = badge == null || badge.isEmpty() ? 0 : metrics.of(badge);
        int titleMax = WIDTH - 18 - (badgeWidth == 0 ? 0 : badgeWidth + 6);
        layout.label(title, 8, 4, titleMax, true);
        if (badgeWidth > 0) {
            layout.label(badge, WIDTH - 8 - badgeWidth, 4, badgeWidth, true);
        }
        String stored = text.text("scc.gui.connector.core.stored");
        String capacity = text.text("scc.gui.connector.core.capacity");
        String free = text.text("scc.gui.connector.core.free");
        String items = text.text("scc.gui.connector.fill.items", WindowNumbers.grouped(4000L, languageCode));
        cardLine(layout, metrics, stored, items, STAGE_Y + 5);
        cardLine(layout, metrics, capacity, items, STAGE_Y + 17);
        cardLine(layout, metrics, free, items, STAGE_Y + 29);
        layout.centered("100%", VAULT_BAR_X, VAULT_BAR_Y - 11, VAULT_BAR_W, true);
        String priority = text.text("scc.gui.connector.priority", "0");
        String take = text.text("scc.gui.connector.priority.out.same");
        layout.label(priority, 8, 69, PRIORITY_X - 10, true);
        layout.label(take, 8, 85, PRIORITY_X - 10, true);
        layout.label(statusLine, 8, STATUS_Y, WIDTH - 16, true);
        layout.label(text.text("scc.gui.connector.filter"), 8, 114, 34, true);
        layout.label(text.text("scc.gui.connector.filter.pattern"), 48, 115, FILTER_FIELD_W - 8, true);
        layout.button("prio-", "-", PRIORITY_X, PRIORITY_Y, 14, 14);
        layout.button("prio+", "+", PRIORITY_X + 16, PRIORITY_Y, 14, 14);
        layout.button("prio0", "=", PRIORITY_X + 32, PRIORITY_Y, 14, 14);
        layout.button("take-", "-", PRIORITY_X, PRIORITY_Y + 16, 14, 14);
        layout.button("take+", "+", PRIORITY_X + 16, PRIORITY_Y + 16, 14, 14);
        layout.button("take0", "=", PRIORITY_X + 32, PRIORITY_Y + 16, 14, 14);
        return layout;
    }

    private static void cardLine(WindowLayout layout, TextFit.Width metrics, String label, String value, int y) {
        int maxLabel = VAULT_RIGHT - VAULT_TEXT_X - 24;
        TextFit.Fit labelFit = TextFit.single(label, maxLabel, metrics, true);
        layout.addLabel(labelFit, VAULT_TEXT_X, y, maxLabel, labelFit.full);
        int valueMax = Math.max(12, VAULT_RIGHT - VAULT_TEXT_X - labelFit.width(metrics) - 3);
        TextFit.Fit valueFit = TextFit.single(value, valueMax, metrics, true);
        int valueX = VAULT_RIGHT - valueFit.width(metrics);
        layout.addLabel(valueFit, valueX, y, valueMax, valueFit.full);
    }
}
