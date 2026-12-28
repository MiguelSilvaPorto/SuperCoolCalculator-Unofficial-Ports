/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order patience choices and tick resolution adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/OrderTimeouts.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.craft;

/** Order patience: controller network value, player value, server default and server cap. */
public final class OrderTimeouts {

    public static final int NEVER = 536870911;
    public static final int[] CHOICES = { 0, 30, 60, 120, 300, 600, 1800, -1 };
    public static final String[] NAMES = { "default", "30s", "1m", "2m", "5m", "10m", "30m", "never" };

    private OrderTimeouts() {}

    public static boolean never(int ticks) {
        return ticks >= NEVER;
    }

    public static int clamp(int seconds) {
        if (seconds < 0) {
            return -1;
        }
        return Math.min(seconds, 604800);
    }

    public static int codeOf(String name) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(name)) {
                return CHOICES[i];
            }
        }
        return 0;
    }

    public static String nameOf(int seconds) {
        if (seconds < 0) {
            return "never";
        }
        if (seconds == 0) {
            return "default";
        }
        for (int i = 1; i < CHOICES.length - 1; i++) {
            if (seconds <= CHOICES[i]) {
                return NAMES[i];
            }
        }
        return NAMES[NAMES.length - 2];
    }

    public static int next(int seconds, boolean backwards) {
        String name = nameOf(seconds);
        int index = 0;
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(name)) {
                index = i;
            }
        }
        index = Math.floorMod(index + (backwards ? -1 : 1), CHOICES.length);
        return CHOICES[index];
    }

    /**
     * Resolves the patience in ticks. Controller network value wins over the player value, which
     * wins over the server default; zero means "not set" at every level except after resolving to
     * zero (no timeout configured). Never is the maximum representable wait. A positive server cap
     * limits both finite and Never values, as in the original.
     */
    public static int ticks(int controllerSeconds, int playerSeconds, int serverDefault, int serverMax) {
        int seconds = controllerSeconds != 0 ? controllerSeconds
            : (playerSeconds != 0 ? playerSeconds : serverDefault);
        if (seconds == 0) {
            return 0;
        }
        long ticks = seconds < 0 ? NEVER : Math.min((long) NEVER, (long) seconds * 20L);
        if (serverMax > 0) {
            ticks = Math.min(ticks, (long) serverMax * 20L);
        }
        return (int) Math.max(0L, Math.min((long) NEVER, ticks));
    }
}
