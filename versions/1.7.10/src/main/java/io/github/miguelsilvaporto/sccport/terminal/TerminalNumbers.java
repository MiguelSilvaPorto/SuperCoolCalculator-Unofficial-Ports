/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Number formatting adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * methods shortNumber, num and stacks of client/screen/SccGui.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Locale;

/** Number formatting of the original 1.7.3 terminal: short counts, grouped numbers and stacks. */
public final class TerminalNumbers {

    private static final long THOUSAND = 1000L;
    private static final long MILLION = 1000000L;
    private static final long BILLION = 1000000000L;
    private static final long TRILLION = 1000000000000L;

    private TerminalNumbers() {}

    /**
     * Short count text as shown in the item grid. The 1.7.3 terminal truncates instead of
     * rounding and has no decimal places: 1,234 is "1K".
     */
    public static String shortNumber(long count) {
        if (count >= 0L && count < THOUSAND) {
            return Long.toString(count);
        }
        if (count >= 0L && count < TRILLION) {
            long unit;
            String suffix;
            if (count < MILLION) {
                unit = THOUSAND;
                suffix = "K";
            } else if (count < BILLION) {
                unit = MILLION;
                suffix = "M";
            } else {
                unit = BILLION;
                suffix = "B";
            }
            return (count / unit) + suffix;
        }
        if (count >= 0L) {
            return (count / BILLION) + "B";
        }
        return Long.toString(count);
    }

    /** Full count text with thousands separators, as in the original item tooltip. */
    public static String grouped(long count) {
        return String.format(Locale.ROOT, "%,d", count);
    }

    /** Stack breakdown of a count, e.g. "19 x 64 + 18"; empty when a single stack covers it. */
    public static String stacks(long count, int maxStack) {
        if (maxStack > 1 && count >= maxStack) {
            long full = count / maxStack;
            long rest = count % maxStack;
            if (rest == 0L) {
                return full + " x " + maxStack;
            }
            return full + " x " + maxStack + " + " + rest;
        }
        return "";
    }
}
