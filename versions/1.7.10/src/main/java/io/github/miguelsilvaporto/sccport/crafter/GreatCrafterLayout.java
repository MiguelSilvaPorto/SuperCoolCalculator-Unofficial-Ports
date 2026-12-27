/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Great Crafter window.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable labels of the Great Crafter window. */
public final class GreatCrafterLayout {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 170;
    public static final int LIST_X = 8;
    public static final int LIST_Y = 46;
    public static final int LIST_W = 160;
    public static final int ROW_H = 18;
    public static final int VISIBLE_ROWS = 5;

    private GreatCrafterLayout() {}

    public static WindowLayout build(TextFit.Width metrics, TextSource text, String badge, int units) {
        WindowLayout layout = new WindowLayout("GreatCrafter", WIDTH, HEIGHT, metrics);
        int badgeWidth = badge == null || badge.isEmpty() ? 0 : metrics.of(badge);
        int titleMax = WIDTH - 16 - (badgeWidth == 0 ? 0 : badgeWidth + 6);
        layout.label(text.text("scc.gui.greatcrafter.title", text.text("scc.tier.basic")), 8, 4, titleMax, true);
        if (badgeWidth > 0) {
            layout.label(badge, WIDTH - 8 - badgeWidth, 4, badgeWidth, true);
        }
        layout.label(text.text("scc.gui.greatcrafter.formed", String.valueOf(units)), 8, 20, WIDTH - 16, true);
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int y = LIST_Y + row * ROW_H;
            layout.label(text.text("tile.calculation_crafter.name"), LIST_X + 22, y + 4, 92, true);
            String count = "x" + (row + 1);
            layout.label(count, LIST_X + LIST_W - 6 - metrics.of(count), y + 4, 40, true);
        }
        layout.label(text.text("scc.gui.greatcrafter.units", String.valueOf(units)), 8, HEIGHT - 15, 132, true);
        layout.label("2 / 3", WIDTH - 8 - 30, HEIGHT - 15, 30, true);
        return layout;
    }
}
