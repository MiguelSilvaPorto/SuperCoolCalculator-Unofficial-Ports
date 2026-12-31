/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Last finished orders for the job strip, toasts and the finished-order details key,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) network/JobEndLog.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Bounded in-memory log of finished orders with their final detail snapshot. */
public final class JobEndLog {

    private static final int KEEP = 256;
    private static final long KEEP_TICKS = 1200L;
    private static final long KEEP_MILLIS = 30L * 60L * 1000L;
    private static final ArrayDeque<End> ENDS = new ArrayDeque<End>();
    private static long seq;

    private JobEndLog() {}

    public static final class End {

        private final long seq;
        private final long jobId;
        private final JobSource source;
        private final String origin;
        private final int dimension;
        private final int anchorX;
        private final int anchorY;
        private final int anchorZ;
        private final String networkKey;
        private final ItemKey item;
        private final long count;
        private final boolean ok;
        private final boolean cancelled;
        private final boolean quiet;
        private final String reason;
        private final String owner;
        private final long tick;
        private final long millis;
        private final int steps;
        private final long bornMillis;
        private final String detail;

        End(long seq, long jobId, JobSource source, String origin, int dimension, int anchorX, int anchorY,
            int anchorZ, String networkKey, ItemKey item, long count, boolean ok, boolean cancelled, boolean quiet,
            String reason, String owner, long tick, long millis, int steps, long bornMillis, String detail) {
            this.seq = seq;
            this.jobId = jobId;
            this.source = source == null ? JobSource.PROCESSING : source;
            this.origin = origin == null ? "order" : origin;
            this.dimension = dimension;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.networkKey = networkKey == null ? "" : networkKey;
            this.item = item;
            this.count = count;
            this.ok = ok;
            this.cancelled = cancelled;
            this.quiet = quiet;
            this.reason = reason == null ? "" : reason;
            this.owner = owner == null ? "" : owner;
            this.tick = tick;
            this.millis = millis;
            this.steps = steps;
            this.bornMillis = bornMillis;
            this.detail = detail == null ? "" : detail;
        }

        public long seq() {
            return seq;
        }

        public long jobId() {
            return jobId;
        }

        public JobSource source() {
            return source;
        }

        public String origin() {
            return origin;
        }

        public int dimension() {
            return dimension;
        }

        public int anchorX() {
            return anchorX;
        }

        public int anchorY() {
            return anchorY;
        }

        public int anchorZ() {
            return anchorZ;
        }

        public String networkKey() {
            return networkKey;
        }

        public ItemKey item() {
            return item;
        }

        public long count() {
            return count;
        }

        public boolean ok() {
            return ok;
        }

        public boolean cancelled() {
            return cancelled;
        }

        public boolean quiet() {
            return quiet;
        }

        public String reason() {
            return reason;
        }

        public String owner() {
            return owner;
        }

        public long tick() {
            return tick;
        }

        public long millis() {
            return millis;
        }

        public int steps() {
            return steps;
        }

        public String detail() {
            return detail;
        }
    }

    public static synchronized void note(World world, JobView view, boolean ok, boolean cancelled, boolean quiet,
        String reason, String detail) {
        if (world == null || view == null || view.target == null) {
            return;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        long now = System.currentTimeMillis();
        long bornMillis = view.born > 0L ? Math.max(0L, (world.getTotalWorldTime() - view.born) * 50L) : 0L;
        ENDS.addLast(
            new End(
                ++seq,
                view.id,
                view.source,
                view.origin,
                dimension,
                view.anchorX,
                view.anchorY,
                view.anchorZ,
                view.networkKey,
                view.target,
                view.amount,
                ok,
                cancelled,
                quiet,
                reason,
                view.owner,
                world.getTotalWorldTime(),
                now,
                view.stepCount,
                bornMillis,
                detail));
        while (ENDS.size() > KEEP) {
            ENDS.removeFirst();
        }
    }

    public static synchronized long latest() {
        return seq;
    }

    public static synchronized List<End> recentForNetwork(String networkKey, long nowTick) {
        List<End> result = new ArrayList<End>();
        if (networkKey == null || networkKey.isEmpty()) {
            return result;
        }
        long nowMillis = System.currentTimeMillis();
        for (End end : ENDS) {
            if (!networkKey.equals(end.networkKey)) {
                continue;
            }
            if (nowTick > 0L && end.tick > 0L && nowTick - end.tick > KEEP_TICKS) {
                continue;
            }
            if (end.millis > 0L && nowMillis - end.millis > KEEP_MILLIS) {
                continue;
            }
            result.add(end);
        }
        return result;
    }

    public static synchronized End find(long jobId, JobSource source) {
        End found = null;
        for (End end : ENDS) {
            if (end.jobId == jobId && (source == null || end.source == source)) {
                found = end;
            }
        }
        return found;
    }

    /** Detail text of a finished job for its owner, or null when unknown or expired. */
    public static synchronized String detailFor(String owner, long jobId, JobSource source) {
        long nowMillis = System.currentTimeMillis();
        End found = null;
        for (End end : ENDS) {
            if (end.jobId != jobId || end.cancelled) {
                continue;
            }
            if (owner != null && !owner.isEmpty() && !end.owner.isEmpty() && !owner.equalsIgnoreCase(end.owner)) {
                continue;
            }
            if (source != null && end.source != source) {
                continue;
            }
            if (end.millis > 0L && nowMillis - end.millis > KEEP_MILLIS) {
                continue;
            }
            found = end;
        }
        return found == null ? null : found.detail;
    }

    public static synchronized void clear() {
        ENDS.clear();
        seq = 0L;
    }
}
