/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Star Forge window.
 */
package io.github.miguelsilvaporto.sccport.forge;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable text geometry of the Star Forge window. */
public final class ForgeWindowLayout {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 182;

    private ForgeWindowLayout() {}

    public static WindowLayout build(TextFit.Width metrics, TextSource text, String badge, String statusKey) {
        WindowLayout layout = new WindowLayout("StarForge", WIDTH, HEIGHT, metrics);
        int badgeWidth = badge == null || badge.isEmpty() ? 0 : metrics.of(badge);
        int titleMax = WIDTH - 16 - (badgeWidth == 0 ? 0 : badgeWidth + 6);
        layout.label(text.text("scc.gui.forge.title"), 8, 4, titleMax, true);
        if (badgeWidth > 0) {
            layout.label(badge, WIDTH - 8 - badgeWidth, 4, badgeWidth, true);
        }
        layout.label(text.text(statusKey), 8, 86, WIDTH - 16, true);
        return layout;
    }
}
