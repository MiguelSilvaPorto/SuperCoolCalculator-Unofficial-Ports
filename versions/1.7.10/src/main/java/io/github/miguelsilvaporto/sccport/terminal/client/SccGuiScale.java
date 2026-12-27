/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window scale rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccGuiScale.java and the scale grip of client/screen/SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Fits a window on the current screen by lowering Minecraft's GUI scale while the window is
 * open, and putting the player's own value back when it closes. The user's raw value is kept in
 * {@link #saved} and is never written to options.txt by this class.
 */
@SideOnly(Side.CLIENT)
public final class SccGuiScale {

    private static int saved = -1;

    private SccGuiScale() {}

    /** Highest GUI scale the display allows, as in the 1.7.3 {@code SccGuiScale.max()} and 1.7.10 auto scale. */
    public static int maxFor(int displayWidth, int displayHeight) {
        int scale = 1;
        while (displayWidth / (scale + 1) >= 320 && displayHeight / (scale + 1) >= 240) {
            scale++;
        }
        return Math.max(1, scale);
    }

    static int maxFor(int displayWidth, int displayHeight, boolean unicode) {
        int max = maxFor(displayWidth, displayHeight);
        if (unicode && max > 1 && max % 2 != 0) {
            max--;
        }
        return Math.max(1, max);
    }

    /**
     * Effective GUI scale of a raw {@code gameSettings.guiScale} value. Zero means auto. Unicode
     * font in 1.7.10 treats odd scales above one as the even scale below, as
     * {@code ScaledResolution} does.
     */
    public static int effectiveFor(int displayWidth, int displayHeight, int rawScale, boolean unicode) {
        int limit = rawScale <= 0 ? Integer.MAX_VALUE : rawScale;
        int scale = 1;
        while (scale < limit && displayWidth / (scale + 1) >= 320 && displayHeight / (scale + 1) >= 240) {
            scale++;
        }
        if (unicode && scale > 1 && scale % 2 != 0) {
            scale--;
        }
        return Math.max(1, scale);
    }

    /** Highest scale the window fits at; at least one. */
    public static int fittingFor(int displayWidth, int displayHeight, int width, int height, int max) {
        for (int scale = Math.max(1, max); scale > 1; scale--) {
            if (displayWidth / scale >= width && displayHeight / scale >= height) {
                return scale;
            }
        }
        return 1;
    }

    static int fittingFor(int displayWidth, int displayHeight, int width, int height, int max, boolean unicode) {
        for (int scale = Math.max(1, max); scale > 1; scale--) {
            if (unicode && scale % 2 != 0) {
                continue;
            }
            if (displayWidth / scale >= width && displayHeight / scale >= height) {
                return scale;
            }
        }
        return 1;
    }

    /** Scale to apply while a window is open, 0 when the user's scale already fits. */
    public static int wantedFor(int displayWidth, int displayHeight, int width, int height, int base) {
        return wantedFor(displayWidth, displayHeight, width, height, 0, base);
    }

    /**
     * Pure form of {@link #wanted}: {@code configured} is the window's saved scale (0 = as set)
     * and {@code base} the effective user scale before the window was applied.
     */
    public static int wantedFor(int displayWidth, int displayHeight, int width, int height, int configured, int base) {
        int fit = fittingFor(displayWidth, displayHeight, width, height, maxFor(displayWidth, displayHeight));
        if (configured > 0) {
            return Math.min(configured, fit);
        }
        return fit < base ? fit : 0;
    }

    public static int max() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return 1;
        }
        return maxFor(mc.displayWidth, mc.displayHeight, unicode(mc));
    }

    public static int current() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return 1;
        }
        return effectiveFor(mc.displayWidth, mc.displayHeight, mc.gameSettings.guiScale, unicode(mc));
    }

    public static int clamp(int scale) {
        int value = Math.max(1, scale);
        int max = max();
        if (value > max) {
            value = max;
        }
        if (unicodeEnabled() && value > 1 && value % 2 != 0) {
            value--;
        }
        return Math.max(1, value);
    }

    /** The player's own effective scale, or the currently active one before a window touched it. */
    public static int base() {
        if (saved < 0) {
            return current();
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return saved == 0 ? max() : clamp(saved);
        }
        return effectiveFor(mc.displayWidth, mc.displayHeight, saved, unicode(mc));
    }

    public static int fitting(int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0 || width <= 0 || height <= 0) {
            return max();
        }
        return fittingFor(mc.displayWidth, mc.displayHeight, width, height, max(), unicode(mc));
    }

    public static int wanted(int configured, int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return 0;
        }
        int fit = width > 0 && height > 0
            ? fittingFor(mc.displayWidth, mc.displayHeight, width, height, max(), unicode(mc))
            : max();
        if (configured > 0) {
            return clamp(Math.min(configured, fit));
        }
        int base = base();
        return fit < base ? fit : 0;
    }

    /** Pixel width left on the screen at the effective scale, as in the 1.7.3 room helpers. */
    public static int roomW(int configuredScale, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return Integer.MAX_VALUE;
        }
        int scale = configuredScale > 0 ? clamp(configuredScale) : base();
        int fit = fitting(1, height);
        return mc.displayWidth / Math.max(1, Math.min(scale, fit));
    }

    public static int roomH(int configuredScale, int width) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return Integer.MAX_VALUE;
        }
        int scale = configuredScale > 0 ? clamp(configuredScale) : base();
        int fit = fitting(width, 1);
        return mc.displayHeight / Math.max(1, Math.min(scale, fit));
    }

    /**
     * Applies a temporary GUI scale. The user's value is taken before the first change and is
     * only put back by {@link #restore()}; options.txt is never written here.
     */
    public static boolean apply(int requested) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return false;
        }
        int target = clamp(requested);
        if (target == current()) {
            return false;
        }
        boolean wasTouched = saved >= 0;
        int userValue = wasTouched ? saved : mc.gameSettings.guiScale;
        if (!wasTouched) {
            saved = userValue;
        }
        mc.gameSettings.guiScale = target;
        try {
            mc.resize(mc.displayWidth, mc.displayHeight);
        } catch (RuntimeException e) {
            restoreUserValue(mc, userValue);
            throw e;
        } catch (Error e) {
            restoreUserValue(mc, userValue);
            throw e;
        }
        return true;
    }

    private static void restoreUserValue(Minecraft mc, int userValue) {
        saved = -1;
        if (mc != null && mc.gameSettings != null) {
            mc.gameSettings.guiScale = userValue;
        }
    }

    /** Puts the user's own value back and clears the temporary state. */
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

    /** Average diagonal drag distance in pixels; one GUI scale step per 50 px. */
    public static int scaleDeltaForDrag(double deltaX, double deltaY) {
        return (int) Math.round((deltaX + deltaY) / 2.0D / 50.0D);
    }

    /** Next saved scale of the terminal's window-scale button: 0 (as set), 1 .. max, then 0 again. */
    public static int nextStoredScale(int stored, int max) {
        int limit = Math.max(1, max);
        if (stored >= limit) {
            return 0;
        }
        return Math.max(0, stored) + 1;
    }

    private static boolean unicodeEnabled() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && unicode(mc);
    }

    private static boolean unicode(Minecraft mc) {
        try {
            return mc.func_152349_b();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
