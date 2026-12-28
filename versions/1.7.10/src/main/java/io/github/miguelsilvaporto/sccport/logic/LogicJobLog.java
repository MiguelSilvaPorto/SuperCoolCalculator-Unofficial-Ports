/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Last finished network orders for the Job finished (jobend) node, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/JobEndLog.java. The port has no terminal job
 * queue; ProcessingOrders machine jobs and immediate logic order results are recorded with
 * their anchor (the logic block or terminal position).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

public final class LogicJobLog {

    private static final int KEEP = 128;
    private static final ArrayDeque<End> ENDS = new ArrayDeque<End>();
    private static long seq;

    private LogicJobLog() {}

    public static final class End {

        private final long seq;
        private final int dimension;
        private final int x;
        private final int y;
        private final int z;
        private final ItemKey item;
        private final boolean ok;
        private final boolean cancelled;

        public End(long seq, int dimension, int x, int y, int z, ItemKey item, boolean ok, boolean cancelled) {
            this.seq = seq;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.item = item;
            this.ok = ok;
            this.cancelled = cancelled;
        }

        public long seq() {
            return seq;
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

        public ItemKey item() {
            return item;
        }

        public boolean ok() {
            return ok;
        }

        public boolean cancelled() {
            return cancelled;
        }
    }

    public static synchronized void note(World world, int x, int y, int z, ItemKey item, boolean ok,
        boolean cancelled) {
        if (world == null) {
            return;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        ENDS.addLast(new End(++seq, dimension, x, y, z, item, ok, cancelled));
        while (ENDS.size() > KEEP) {
            ENDS.removeFirst();
        }
    }

    public static synchronized long latest() {
        return seq;
    }

    public static synchronized List<End> since(long since) {
        List<End> result = new ArrayList<End>();
        for (End end : ENDS) {
            if (end.seq > since) {
                result.add(end);
            }
        }
        return result;
    }

    public static synchronized void clear() {
        ENDS.clear();
        seq = 0L;
    }
}
