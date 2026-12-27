/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Slot limits and wall capacities adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/MonitorSlots.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** Shared slot limits and wall layout helpers of the Calculator/Crafting Monitors. */
public final class MonitorSlots {

    public static final int MAX_SLOT = 9;
    public static final int ROW = 16;
    public static final int COLUMN = 128;

    private MonitorSlots() {}

    /** A monitor that can be pinned to job 1..9 or to automatic (0). */
    public interface Slotted {

        int slot();

        void setSlot(int slot);
    }

    public static float scale(int width, int height) {
        return Math.max(1.0F, Math.min(width, height) / 2.0F);
    }

    public static int rows(int width, int height) {
        float scale = scale(width, height);
        return Math.max(1, (int) ((64 * height / scale - 16.0F) / 16.0F));
    }

    public static int columns(int width, int height) {
        float scale = scale(width, height);
        return Math.max(1, (int) ((64 * width / scale - 16.0F) / 128.0F));
    }

    public static int capacity(int width, int height) {
        return Math.min(64, rows(width, height) * columns(width, height));
    }
}
