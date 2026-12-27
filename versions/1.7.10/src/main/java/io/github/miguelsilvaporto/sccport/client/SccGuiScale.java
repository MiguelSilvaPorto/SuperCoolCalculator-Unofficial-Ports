package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Fits a tall window on small screens by lowering the GUI scale while the window is open and
 * restoring the player's scale when it closes. Adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), de/scc/calculator/client/screen/SccGuiScale.java.
 */
public final class SccGuiScale {

    private static int saved = -1;

    private SccGuiScale() {}

    static int maxFor(int displayWidth, int displayHeight) {
        int scale = 1;
        while (displayWidth / (scale + 1) >= 320 && displayHeight / (scale + 1) >= 240) {
            scale++;
        }
        return Math.max(1, scale);
    }

    static int fittingFor(int displayWidth, int displayHeight, int width, int height, int max) {
        for (int scale = Math.max(1, max); scale > 1; scale--) {
            if (displayWidth / scale >= width && displayHeight / scale >= height) {
                return scale;
            }
        }
        return 1;
    }

    static int wantedFor(int displayWidth, int displayHeight, int width, int height, int base) {
        int fit = fittingFor(displayWidth, displayHeight, width, height, maxFor(displayWidth, displayHeight));
        return fit < base ? fit : 0;
    }

    public static int max() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0 ? 1
            : maxFor(mc.displayWidth, mc.displayHeight);
    }

    public static int current() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return 1;
        }
        return Math.max(1, new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor());
    }

    public static int clamp(int scale) {
        return Math.max(1, Math.min(max(), scale));
    }

    public static int base() {
        if (saved < 0) {
            return current();
        }
        return saved == 0 ? max() : clamp(saved);
    }

    public static int fitting(int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return 1;
        }
        return fittingFor(mc.displayWidth, mc.displayHeight, width, height, max());
    }

    public static int wanted(int configured, int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return 0;
        }
        int fit = fitting(width, height);
        if (configured > 0) {
            return Math.min(configured, fit);
        }
        int base = base();
        return fit < base ? fit : 0;
    }

    public static boolean apply(int requested) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null) {
            return false;
        }
        int target = clamp(requested);
        if (target == current()) {
            return false;
        }
        if (saved < 0) {
            saved = mc.gameSettings.guiScale;
        }
        mc.gameSettings.guiScale = target;
        mc.resize(mc.displayWidth, mc.displayHeight);
        return true;
    }

    public static boolean restore() {
        if (saved < 0) {
            return false;
        }
        int previous = saved;
        saved = -1;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null || mc.gameSettings.guiScale == previous) {
            return false;
        }
        mc.gameSettings.guiScale = previous;
        return true;
    }

    public static boolean touched() {
        return saved >= 0;
    }
}
