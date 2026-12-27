package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.List;

/**
 * Times when two sky objects are close together. Pure port of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX):
 * Conjunctions.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt. The server config switch has no
 * counterpart in this client-only sky task, so conjunctions are always enabled.
 */
public final class Conjunctions {

    public static final double MAX_SEPARATION = 12.0;
    public static final long WINDOW = 12000L;
    public static final long HALF_WINDOW = 6000L;
    public static final long WARNING = 1200L;
    public static final double BONUS = 2.0;
    private static final long DAY = 24000L;

    private static final SkyObject[][] PAIRS = buildPairs();

    private Conjunctions() {}

    private static SkyObject[][] buildPairs() {
        SkyObject[] values = SkyObject.values();
        List<SkyObject[]> pairs = new ArrayList<SkyObject[]>();
        for (int i = 0; i < values.length; i++) {
            for (int j = i + 1; j < values.length; j++) {
                SkyObject a = values[i];
                SkyObject b = values[j];
                if (a.drift != b.drift && !(Math.abs(a.polarDistance - b.polarDistance) > MAX_SEPARATION)) {
                    pairs.add(new SkyObject[] { a, b });
                }
            }
        }
        return pairs.toArray(new SkyObject[pairs.size()][]);
    }

    public static int pairCount() {
        return PAIRS.length;
    }

    public static SkyObject pairA(int index) {
        return PAIRS[index][0];
    }

    public static SkyObject pairB(int index) {
        return PAIRS[index][1];
    }

    public static List<SkyObject[]> pairs() {
        List<SkyObject[]> list = new ArrayList<SkyObject[]>(PAIRS.length);
        for (SkyObject[] pair : PAIRS) {
            list.add(new SkyObject[] { pair[0], pair[1] });
        }
        return list;
    }

    /** The peak tick of the conjunction window at or after {@code dayTime}. */
    public static long nextPeak(SkyObject a, SkyObject b, long dayTime) {
        double driftDiff = a.drift - b.drift;
        double phaseDiff = a.phase - b.phase;
        double periodDays = 360.0 / Math.abs(driftDiff);
        double firstDays = (-phaseDiff / driftDiff % periodDays + periodDays) % periodDays;
        double timeDays = (dayTime - HALF_WINDOW) / (double) DAY;
        double cycles = Math.ceil((timeDays - firstDays) / periodDays);
        double peakDays = firstDays + Math.max(0.0, cycles) * periodDays;
        long peak = Math.round(peakDays * DAY);
        if (peak + HALF_WINDOW <= dayTime) {
            peak = Math.round((peakDays + periodDays) * DAY);
        }
        return peak;
    }

    public static boolean isActive(long peak, long dayTime) {
        return dayTime >= peak - HALF_WINDOW && dayTime < peak + HALF_WINDOW;
    }

    public static Event nextOf(SkyObject a, SkyObject b, long dayTime) {
        return new Event(a, b, nextPeak(a, b, dayTime));
    }

    public static List<Event> active(long dayTime) {
        List<Event> events = new ArrayList<Event>(2);
        for (int i = 0; i < PAIRS.length; i++) {
            SkyObject a = PAIRS[i][0];
            SkyObject b = PAIRS[i][1];
            long peak = nextPeak(a, b, dayTime);
            if (isActive(peak, dayTime)) {
                events.add(new Event(a, b, peak));
            }
        }
        return events;
    }

    /** The next conjunction after any currently active one, or null when none exists. */
    public static Event next(long dayTime) {
        Event best = null;
        for (int i = 0; i < PAIRS.length; i++) {
            SkyObject a = PAIRS[i][0];
            SkyObject b = PAIRS[i][1];
            long peak = nextPeak(a, b, dayTime);
            if (peak - HALF_WINDOW <= dayTime) {
                peak = nextPeak(a, b, peak + HALF_WINDOW);
            }
            if (best == null || peak < best.peak) {
                best = new Event(a, b, peak);
            }
        }
        return best;
    }

    public static boolean isActive(SkyObject a, SkyObject b, long dayTime) {
        return isActive(nextPeak(a, b, dayTime), dayTime);
    }

    public static double factor(SkyObject object, long dayTime) {
        for (int i = 0; i < PAIRS.length; i++) {
            SkyObject a = PAIRS[i][0];
            SkyObject b = PAIRS[i][1];
            if (a != object && b != object) {
                continue;
            }
            if (isActive(nextPeak(a, b, dayTime), dayTime)) {
                return BONUS;
            }
        }
        return 1.0;
    }

    public static final class Event {

        private final SkyObject a;
        private final SkyObject b;
        private final long peak;

        public Event(SkyObject a, SkyObject b, long peak) {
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
}
