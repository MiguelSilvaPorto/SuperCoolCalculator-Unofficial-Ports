/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid amount format adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/StorageMonitorBlockEntity.java (fluidAmount).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Locale;

/** Number and fluid texts shown on monitor faces and in their windows. */
public final class MonitorNumbers {

    private MonitorNumbers() {}

    public static String count(long value) {
        return TerminalNumbers.grouped(value);
    }

    public static String fluidAmount(long amount) {
        if (amount < 1000L) {
            return amount + " mB";
        }
        double buckets = amount / 1000.0D;
        if (buckets < 100.0D) {
            return String.format(Locale.ROOT, buckets < 10.0D ? "%.2f B" : "%.1f B", buckets)
                .replace(".00 B", " B");
        }
        long whole = (long) buckets;
        if (whole < 100000L) {
            return whole + " B";
        }
        return whole < 100000000L ? whole / 1000L + "K B" : whole / 1000000L + "M B";
    }
}
