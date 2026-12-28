/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Human-readable remaining time for order jobs, shown in the job window and Network Tool.
 */
package io.github.miguelsilvaporto.sccport.processing;

/** Formats an estimated tick count without depending on Minecraft or the client. */
public final class ProcessingTime {

    private ProcessingTime() {}

    /** Formats ticks at 20 ticks per second; a negative estimate returns an empty string. */
    public static String formatTicks(long ticks) {
        if (ticks < 0L) {
            return "";
        }
        long seconds = Math.max(0L, (ticks + 19L) / 20L);
        if (seconds < 60L) {
            return seconds + "s";
        }
        long minutes = seconds / 60L;
        long rest = seconds % 60L;
        if (minutes < 60L) {
            return rest == 0L ? minutes + "m" : minutes + "m " + rest + "s";
        }
        long hours = minutes / 60L;
        long restMinutes = minutes % 60L;
        return restMinutes == 0L ? hours + "h" : hours + "h " + restMinutes + "m";
    }
}
