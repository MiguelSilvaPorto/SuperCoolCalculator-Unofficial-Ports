/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Number and dimension labels of the wireless windows; numbers are formatted on the client.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.util.Locale;

/** Client-side understandable labels shared by the wireless windows and messages. */
public final class WirelessText {

    private WirelessText() {}

    /** Exact FE/t text of original SccPower.format: "2 FE/t" or "2.40 FE/t". */
    public static String formatPower(long hundredthsPerTick) {
        long whole = hundredthsPerTick / 100L;
        long fraction = Math.abs(hundredthsPerTick % 100L);
        if (fraction == 0L) {
            return whole + " FE/t";
        }
        return whole + "." + (fraction < 10L ? "0" + fraction : String.valueOf(fraction)) + " FE/t";
    }

    /** Compact FE/t text of original SccPower.compact, used on the transmitter badge. */
    public static String compactPower(long hundredthsPerTick) {
        String[] units = new String[] { "K", "M", "G", "T", "P", "E" };
        long whole = Math.abs(hundredthsPerTick / 100L);
        if (whole < 1000L) {
            return formatPower(hundredthsPerTick);
        }
        double value = Math.abs((double) hundredthsPerTick) / 100.0D;
        int unit = -1;
        while (value >= 999.995D && unit < units.length - 1) {
            value /= 1000.0D;
            unit++;
        }
        return (hundredthsPerTick < 0L ? "-" : "") + String.format(Locale.ROOT, "%.2f", Double.valueOf(value))
            + " "
            + units[unit]
            + "FE/t";
    }

    public static String dimensionLabel(int dimension) {
        return WirelessReceivers.dimensionName(dimension);
    }
}
