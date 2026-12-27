package io.github.miguelsilvaporto.sccport.terminal;

/** Formats long item counts as short text such as 1.2K or 3.4M. */
public final class ItemCountText {

    private static final long THOUSAND = 1000L;
    private static final long MILLION = 1000000L;
    private static final long BILLION = 1000000000L;
    private static final long TRILLION = 1000000000000L;

    private static final long K_TENTHS = 100L;
    private static final long M_TENTHS = 100000L;
    private static final long B_TENTHS = 100000000L;
    private static final long T_TENTHS = 100000000000L;

    private ItemCountText() {}

    public static String format(long count) {
        if (count < 0L) {
            return Long.toString(count);
        }
        if (count < THOUSAND) {
            return Long.toString(count);
        }
        if (count < MILLION) {
            return shortForm(count, K_TENTHS, "K");
        }
        if (count < BILLION) {
            return shortForm(count, M_TENTHS, "M");
        }
        if (count < TRILLION) {
            return shortForm(count, B_TENTHS, "B");
        }
        return shortForm(count, T_TENTHS, "T");
    }

    private static String shortForm(long count, long tenthsUnit, String suffix) {
        long tenths = count / tenthsUnit;
        return (tenths / 10L) + "." + (tenths % 10L) + suffix;
    }
}
