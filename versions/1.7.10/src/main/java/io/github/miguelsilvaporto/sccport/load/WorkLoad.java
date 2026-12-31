/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The safety net for the server: time budgets shared by all players and orders, and networks
 * whose background work costs too much are served less often.
 */
package io.github.miguelsilvaporto.sccport.load;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraftforge.common.config.Configuration;

/**
 * Every kind of work tells here how long it took and for which network. A server tick has 50 ms
 * for everything, so the work of one tick is limited in total: with more workers each gets a
 * smaller part, and nobody waits for the others to finish. When one network needs more than its
 * share during a second, the pauses between its background checks grow until it fits again.
 * Used on the server thread only.
 */
public final class WorkLoad {

    /** What the time was spent on. The id is part of the text keys of {@code /scc status}. */
    public enum Kind {

        CRAFTING("crafting", 2.0D, 6.0D, "shift clicks in crafting terminals"),
        TERMINALS("terminals", 1.0D, 4.0D, "sending item lists to open terminals"),
        ORDERS("orders", 2.0D, 6.0D, "autocrafting orders that use machines");

        private final String id;
        private final double defaultEach;
        private final double defaultTotal;
        private final String comment;
        private long each;
        private long total;
        private int asked;
        private int askedBefore;

        Kind(String id, double each, double total, String comment) {
            this.id = id;
            this.defaultEach = each;
            this.defaultTotal = total;
            this.comment = comment;
            limits(each, total);
        }

        private void limits(double eachMillis, double totalMillis) {
            each = (long) (eachMillis * 1_000_000.0D);
            total = (long) (totalMillis * 1_000_000.0D);
        }

        public String id() {
            return id;
        }
    }

    /** One network that is over its share. */
    public static final class Slowed {

        private final int dimension;
        private final int x;
        private final int y;
        private final int z;
        private final Kind cause;
        private final double millisPerTick;
        private final int factor;

        private Slowed(Record record) {
            this.dimension = record.dimension;
            this.x = record.x;
            this.y = record.y;
            this.z = record.z;
            this.cause = record.cause();
            this.millisPerTick = record.lastNanos / 1_000_000.0D / WINDOW_TICKS;
            this.factor = record.factor;
        }

        public int dimension() {
            return dimension;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public Kind cause() {
            return cause;
        }

        public double millisPerTick() {
            return millisPerTick;
        }

        /** How many times longer the pauses between two checks are now. */
        public int factor() {
            return factor;
        }
    }

    private static final class Record {

        int dimension;
        int x;
        int y;
        int z;
        final long[] nanos = new long[Kind.values().length];
        final long[] lastByKind = new long[Kind.values().length];
        long lastNanos;
        int factor = 1;

        Kind cause() {
            Kind cause = Kind.TERMINALS;
            for (Kind kind : Kind.values()) {
                if (lastByKind[kind.ordinal()] > lastByKind[cause.ordinal()]) {
                    cause = kind;
                }
            }
            return cause;
        }
    }

    public static final int WINDOW_TICKS = 20;
    public static final int MAX_FACTOR = 20;
    /** Even with a crowd everybody gets on a little. */
    public static final long SMALLEST_SLICE_NANOS = 100_000L;
    private static final double DEFAULT_SHARE = 2.0D;

    private static final Map<Object, Record> NETWORKS = new WeakHashMap<Object, Record>();
    private static long shareNanos = (long) (DEFAULT_SHARE * 1_000_000.0D);
    private static int ticks;

    private WorkLoad() {}

    public static void load(File file) {
        if (file == null) {
            resetLimits();
            return;
        }
        Configuration config = new Configuration(file);
        config.load();
        for (Kind kind : Kind.values()) {
            double each = read(
                config,
                kind.id + "MsEach",
                kind.defaultEach,
                0.2D,
                10.0D,
                "Time in one server tick for one player, window or order: " + kind.comment);
            double total = read(
                config,
                kind.id + "MsTotal",
                kind.defaultTotal,
                0.5D,
                25.0D,
                "Time in one server tick for all of them together: " + kind.comment);
            kind.limits(each, total);
        }
        double share = read(
            config,
            "networkMsPerTick",
            DEFAULT_SHARE,
            0.5D,
            25.0D,
            "Average time in a server tick that the background work of one network may need. "
                + "A network above it is checked less often until it fits again; /scc status names it.");
        shareNanos = (long) (share * 1_000_000.0D);
        if (config.hasChanged()) {
            config.save();
        }
    }

    private static double read(Configuration config, String key, double normal, double least, double most,
        String comment) {
        double value = config.get("load", key, normal, comment + " [range: " + least + " ~ " + most + "]", least, most)
            .getDouble(normal);
        return Double.isNaN(value) ? normal : Math.max(least, Math.min(most, value));
    }

    static void resetLimits() {
        for (Kind kind : Kind.values()) {
            kind.limits(kind.defaultEach, kind.defaultTotal);
        }
        shareNanos = (long) (DEFAULT_SHARE * 1_000_000.0D);
    }

    /**
     * The time one worker may use now. The total of the kind is divided by the number of workers
     * that asked in the tick before.
     */
    public static long slice(Kind kind) {
        kind.asked++;
        int workers = Math.max(kind.asked, kind.askedBefore);
        return Math.max(SMALLEST_SLICE_NANOS, Math.min(kind.each, kind.total / workers));
    }

    /** Current limits for the diagnostics report. */
    public static List<String> reportSettings() {
        List<String> lines = new ArrayList<String>();
        lines.add(
            String.format(
                java.util.Locale.ROOT,
                "load.networkMsPerTick = %.2f",
                Double.valueOf(shareNanos / 1_000_000.0D)));
        for (Kind kind : Kind.values()) {
            lines.add(
                String.format(
                    java.util.Locale.ROOT,
                    "load.%sMsEach = %.2f, load.%sMsTotal = %.2f",
                    kind.id,
                    Double.valueOf(kind.each / 1_000_000.0D),
                    kind.id,
                    Double.valueOf(kind.total / 1_000_000.0D)));
        }
        return lines;
    }

    /** Adds time spent for a network; the position names it in the report. */
    public static void spent(Kind kind, Object network, int dimension, int x, int y, int z, long nanos) {
        if (network == null || nanos <= 0L) {
            return;
        }
        Record record = NETWORKS.get(network);
        if (record == null) {
            record = new Record();
            record.dimension = dimension;
            record.x = x;
            record.y = y;
            record.z = z;
            NETWORKS.put(network, record);
        }
        record.nanos[kind.ordinal()] += nanos;
    }

    /** The pause between two background checks of this network: longer while it needs too much. */
    public static long pause(Object network, long normalTicks) {
        Record record = network == null ? null : NETWORKS.get(network);
        return record == null ? normalTicks : normalTicks * record.factor;
    }

    /** Called once in every server tick. */
    public static void tick() {
        for (Kind kind : Kind.values()) {
            kind.askedBefore = kind.asked;
            kind.asked = 0;
        }
        if (++ticks < WINDOW_TICKS) {
            return;
        }
        ticks = 0;
        long share = shareNanos * WINDOW_TICKS;
        for (Record record : NETWORKS.values()) {
            long sum = 0L;
            for (int i = 0; i < record.nanos.length; i++) {
                record.lastByKind[i] = record.nanos[i];
                sum += record.nanos[i];
                record.nanos[i] = 0L;
            }
            record.lastNanos = sum;
            if (sum > share) {
                long wanted = (record.factor * sum + share - 1L) / share;
                record.factor = (int) Math.min(MAX_FACTOR, Math.max(record.factor + 1L, wanted));
            } else if (sum * 2L < share && record.factor > 1) {
                record.factor = Math.max(1, record.factor / 2);
            }
        }
    }

    /** Networks that are slowed down at the moment, the most expensive first. */
    public static List<Slowed> slowed() {
        List<Slowed> result = new ArrayList<Slowed>();
        for (Record record : NETWORKS.values()) {
            if (record.factor > 1) {
                result.add(new Slowed(record));
            }
        }
        Collections.sort(result, (a, b) -> Double.compare(b.millisPerTick, a.millisPerTick));
        return result;
    }

    /** Called when a server starts or stops. */
    public static void clear() {
        NETWORKS.clear();
        ticks = 0;
        for (Kind kind : Kind.values()) {
            kind.asked = 0;
            kind.askedBefore = 0;
        }
    }
}
