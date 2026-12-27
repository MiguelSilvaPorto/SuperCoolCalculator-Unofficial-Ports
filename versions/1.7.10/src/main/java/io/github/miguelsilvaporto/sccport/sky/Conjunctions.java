/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/Conjunctions.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Windows where two sky objects stand close together and both give double yield for 10 minutes
 * (12,000 ticks around the alignment). Shared by server yields and the client sky overlay.
 */
public final class Conjunctions {

    public static final double MAX_SEPARATION = 12.0D;
    public static final long WINDOW = 12000L;
    public static final double BONUS = 2.0D;
    private static final long DAY = 24000L;
    private static final long HALF_WINDOW = WINDOW / 2L;

    public static final class Event {

        private final SkyObject a;
        private final SkyObject b;
        private final long peak;

        Event(SkyObject a, SkyObject b, long peak) {
            this.a = a;
            this.b = b;
            this.peak = peak;
        }

        public SkyObject a() {
            return a;
        }

        public SkyObject b() {
            return b;
        }

        public long peak() {
            return peak;
        }

        public long start() {
            return peak - HALF_WINDOW;
        }

        public long end() {
            return peak + HALF_WINDOW;
        }

        public boolean activeAt(long dayTime) {
            return dayTime >= start() && dayTime < end();
        }

        public boolean involves(SkyObject object) {
            return object == a || object == b;
        }

        public double separation() {
            return Math.abs(a.polarDistance - b.polarDistance);
        }

        public String key() {
            return a.id() + "+" + b.id() + "@" + peak;
        }
    }

    private Conjunctions() {}

    public static boolean enabled() {
        return SkyConfig.conjunctions();
    }

    public static List<SkyObject[]> pairs() {
        List<SkyObject[]> result = new ArrayList<SkyObject[]>();
        SkyObject[] all = SkyObject.values();
        for (int i = 0; i < all.length; i++) {
            for (int j = i + 1; j < all.length; j++) {
                SkyObject a = all[i];
                SkyObject b = all[j];
                if (a.drift != b.drift && Math.abs(a.polarDistance - b.polarDistance) <= MAX_SEPARATION) {
                    result.add(new SkyObject[] { a, b });
                }
            }
        }
        return result;
    }

    static Event nextOf(SkyObject a, SkyObject b, long dayTime) {
        double drift = a.drift - b.drift;
        double phase = a.phase - b.phase;
        double periodDays = 360.0D / Math.abs(drift);
        double first = (-phase / drift % periodDays + periodDays) % periodDays;
        double turn = (dayTime - HALF_WINDOW) / (double) DAY;
        double cycles = Math.ceil((turn - first) / periodDays);
        double peakTurn = first + Math.max(0.0D, cycles) * periodDays;
        long peak = Math.round(peakTurn * DAY);
        if (peak + HALF_WINDOW <= dayTime) {
            peak = Math.round((peakTurn + periodDays) * DAY);
        }
        return new Event(a, b, peak);
    }

    public static List<Event> active(long dayTime) {
        List<Event> result = new ArrayList<Event>(2);
        if (!enabled()) {
            return result;
        }
        for (SkyObject[] pair : pairs()) {
            Event event = nextOf(pair[0], pair[1], dayTime);
            if (event.activeAt(dayTime)) {
                result.add(event);
            }
        }
        return result;
    }

    public static Event next(long dayTime) {
        if (!enabled()) {
            return null;
        }
        Event best = null;
        for (SkyObject[] pair : pairs()) {
            Event event = nextOf(pair[0], pair[1], dayTime);
            if (event.start() <= dayTime) {
                event = nextOf(pair[0], pair[1], event.end());
            }
            if (best == null || event.start() < best.start()) {
                best = event;
            }
        }
        return best;
    }

    public static double factor(SkyObject object, long dayTime) {
        if (object == null || !enabled()) {
            return 1.0D;
        }
        for (Event event : active(dayTime)) {
            if (event.involves(object)) {
                return BONUS;
            }
        }
        return 1.0D;
    }

    public static String clock(long ticks) {
        long seconds = Math.max(0L, ticks) / 20L;
        long hours = seconds / 3600L;
        long minutes = seconds % 3600L / 60L;
        long rest = seconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, rest);
    }
}
