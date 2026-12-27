/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Opening fade and sweep adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/WindowFade.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Opening animation of every SCC window: eight horizontal bands fade out from the top for
 * 160 ms while a bright accent line sweeps across the upper edge for 420 ms after an 80 ms
 * delay. The numbers are the same as in the 1.7.3 WindowFade.
 */
@SideOnly(Side.CLIENT)
public final class WindowFade {

    public static final long TIME_MS = 160L;
    public static final int BANDS = 8;
    public static final long SWEEP_DELAY_MS = 80L;
    public static final long SWEEP_MS = 420L;
    public static final float BAND_ALPHA = 235.0F;
    public static final float SWEEP_ALPHA = 230.0F;

    private WindowFade() {}

    public static boolean isEnabled() {
        try {
            return TerminalClientConfig.get()
                .isWindowFade();
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** Renders using the client setting and the current clock. */
    public static void render(long openedAt, int x, int y, int width, int height) {
        render(isEnabled(), openedAt, System.currentTimeMillis(), x, y, width, height);
    }

    /** Renders only when enabled; separated so the timing can be tested without OpenGL. */
    public static void render(boolean enabled, long openedAt, long now, int x, int y, int width, int height) {
        if (!enabled || openedAt <= 0L || width <= 0 || height <= 0) {
            return;
        }
        long elapsed = now - openedAt;
        if (elapsed < 0L) {
            return;
        }
        sweep(elapsed, x, y, width);
        if (elapsed < TIME_MS) {
            int bandHeight = Math.max(1, height / BANDS);
            int bg = SccGui.BG & 0xFFFFFF;
            for (int band = 0; band < BANDS; band++) {
                int top = y + band * bandHeight;
                int bottom = band == BANDS - 1 ? y + height : top + bandHeight;
                if (bottom <= top) {
                    continue;
                }
                int alpha = bandAlpha(band, elapsed);
                if (alpha > 2) {
                    SccGui.rect(x, top, x + width, bottom, alpha << 24 | bg);
                }
            }
        }
    }

    /** Alpha of band 0..7 at the given elapsed time; zero after 160 ms. */
    public static int bandAlpha(int band, long elapsed) {
        if (band < 0 || band >= BANDS || elapsed < 0L || elapsed >= TIME_MS) {
            return 0;
        }
        float remaining = 1.0F - (float) elapsed / (float) TIME_MS;
        float curve = remaining * remaining;
        float threshold = band / 16.0F;
        float factor = Math.max(0.0F, Math.min(1.0F, (curve - threshold) / (1.0F - threshold)));
        int alpha = Math.round(factor * BAND_ALPHA);
        return alpha > 2 ? alpha : 0;
    }

    public static int sweepWidth(int width) {
        return Math.max(12, width / 4);
    }

    public static boolean isSweepActive(long elapsed) {
        return elapsed >= SWEEP_DELAY_MS && elapsed < SWEEP_DELAY_MS + SWEEP_MS;
    }

    /** Left pixel of the sweeping glow at the given elapsed time. */
    public static int sweepStart(int width, long elapsed) {
        float fraction = (float) (elapsed - SWEEP_DELAY_MS) / (float) SWEEP_MS;
        int glowWidth = sweepWidth(width);
        return Math.round((width + glowWidth) * fraction) - glowWidth;
    }

    /** Alpha of pixel index 0..sweepWidth-1 of the sweeping glow. */
    public static int sweepAlpha(int index, int width, long elapsed) {
        if (!isSweepActive(elapsed)) {
            return 0;
        }
        int glowWidth = sweepWidth(width);
        if (index < 0 || index >= glowWidth) {
            return 0;
        }
        float fraction = (float) (elapsed - SWEEP_DELAY_MS) / (float) SWEEP_MS;
        float fade = 1.0F - fraction;
        float strength = (float) index / glowWidth * fade;
        int alpha = Math.round(strength * SWEEP_ALPHA);
        return alpha > 4 ? alpha : 0;
    }

    private static void sweep(long elapsed, int x, int y, int width) {
        if (!isSweepActive(elapsed)) {
            return;
        }
        int glowWidth = sweepWidth(width);
        int start = x + sweepStart(width, elapsed);
        int accent = SccGui.ACCENT & 0xFFFFFF;
        for (int i = 0; i < glowWidth; i++) {
            int pixel = start + i;
            if (pixel < x || pixel >= x + width) {
                continue;
            }
            int alpha = sweepAlpha(i, width, elapsed);
            if (alpha > 4) {
                SccGui.rect(pixel, y, pixel + 1, y + 1, alpha << 24 | accent);
                SccGui.rect(pixel, y + 1, pixel + 1, y + 2, alpha / 3 << 24 | accent);
            }
        }
    }
}
