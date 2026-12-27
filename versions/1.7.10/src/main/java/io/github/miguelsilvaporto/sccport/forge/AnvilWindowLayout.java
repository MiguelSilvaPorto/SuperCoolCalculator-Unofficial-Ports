/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Star Anvil window, including its status and resonance box.
 */
package io.github.miguelsilvaporto.sccport.forge;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable text and button geometry of the Star Anvil window. */
public final class AnvilWindowLayout {

    public static final int WIDTH = 236;
    public static final int HEIGHT = 240;
    public static final int LEFT = 54;
    public static final int RIGHT = WIDTH - 8;
    public static final int TIER_Y = 23;
    public static final int ENERGY_Y = 34;
    public static final int MODULES_Y = 45;
    public static final int LOAD_Y = 55;
    public static final int MODULE_Y = 66;
    public static final int MODULE_STEP = 14;
    public static final int RESONANCE_LEFT = 52;
    public static final int RESONANCE_TOP = 124;
    public static final int RESONANCE_H = 24;
    public static final int UPGRADE_X = 6;
    public static final int UPGRADE_Y = 98;
    public static final int UPGRADE_W = 42;
    public static final int UPGRADE_H = 14;
    public static final int STATUS_Y = 148;

    private AnvilWindowLayout() {}

    public static WindowLayout build(TextFit.Width metrics, TextSource text, String badge, String tierName,
        boolean blade, int moduleRows, String statusText) {
        WindowLayout layout = new WindowLayout("StarAnvil", WIDTH, HEIGHT, metrics);
        int badgeWidth = badge == null || badge.isEmpty() ? 0 : metrics.of(badge);
        int titleMax = WIDTH - 16 - (badgeWidth == 0 ? 0 : badgeWidth + 6);
        layout.label(text.text("tile.star_anvil.name"), 8, 4, titleMax, true);
        if (badgeWidth > 0) {
            layout.label(badge, WIDTH - 8 - badgeWidth, 4, badgeWidth, true);
        }
        layout.label(text.text("scc.gear.anvil.tier", tierName), LEFT, TIER_Y, RIGHT - LEFT, true);
        layout.label(text.text("scc.gear.anvil.energy", "100", "10000"), LEFT, ENERGY_Y, RIGHT - LEFT, true);
        layout.label(text.text("scc.gear.anvil.module.title", "2", "3"), LEFT, MODULES_Y, RIGHT - LEFT, true);
        layout.label(text.text("scc.gear.anvil.module.load", "4", "8"), LEFT, LOAD_Y, RIGHT - LEFT, true);
        int rows = Math.max(0, Math.min(4, moduleRows));
        for (int i = 0; i < rows; i++) {
            int rowY = MODULE_Y + i * MODULE_STEP;
            layout.label(text.text("scc.gear.core.blade") + " III", LEFT, rowY, RIGHT - LEFT - 16, true);
            layout.button("remove-module-" + i, "-", WIDTH - 8 - 14, rowY - 3, 12, 12);
        }
        if (rows == 0) {
            layout.label(text.text("scc.gear.anvil.module.none"), LEFT, MODULE_Y, RIGHT - LEFT, true);
        }
        layout.button("upgrade", text.text("scc.gear.anvil.upgrade"), UPGRADE_X, UPGRADE_Y, UPGRADE_W, UPGRADE_H);
        if (blade) {
            String buttonLabel = text.text("scc.gear.anvil.resonance.button", "12");
            int buttonWidth = Math.max(30, metrics.of(buttonLabel) + 10);
            int buttonX = WIDTH - 10 - buttonWidth;
            layout.label(
                text.text("scc.gear.anvil.resonance", "4", "50"),
                RESONANCE_LEFT + 4,
                RESONANCE_TOP + 3,
                Math.max(20, Math.max(60, WIDTH - 52 - 8 - buttonWidth - 10)),
                true);
            layout.label(
                text.text("scc.gear.anvil.resonance.damage", "21"),
                RESONANCE_LEFT + 4,
                RESONANCE_TOP + 12,
                Math.max(20, Math.max(60, WIDTH - 52 - 8 - buttonWidth - 10)),
                true);
            layout.button("resonate", buttonLabel, buttonX, RESONANCE_TOP + 4, buttonWidth, 14);
        }
        layout.label(statusText, 8, STATUS_Y, WIDTH - 16, true);
        return layout;
    }
}
