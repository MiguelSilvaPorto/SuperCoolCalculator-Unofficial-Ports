/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid snapshot rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/TerminalBlockEntity.java (sorted fluidSnapshot and change check).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Server side snapshot of the fluid rows; a list is produced only when the snapshot changed. */
public final class TerminalFluidListTracker {

    public static final int DEFAULT_LIMIT = 1024;

    public enum Kind {
        NONE,
        FULL
    }

    public static final class Update {

        private final Kind kind;
        private final int version;
        private final List<TerminalFluidAmount> entries;
        private final boolean limitReached;

        private Update(Kind kind, int version, List<TerminalFluidAmount> entries, boolean limitReached) {
            this.kind = kind;
            this.version = version;
            this.entries = entries;
            this.limitReached = limitReached;
        }

        public Kind getKind() {
            return kind;
        }

        public int getVersion() {
            return version;
        }

        public List<TerminalFluidAmount> getEntries() {
            return entries;
        }

        public boolean isLimitReached() {
            return limitReached;
        }
    }

    private final int limit;
    private List<TerminalFluidAmount> sent = Collections.emptyList();
    private boolean sentLimitReached;
    private int version;
    private boolean started;

    public TerminalFluidListTracker() {
        this(DEFAULT_LIMIT);
    }

    public TerminalFluidListTracker(int limit) {
        this.limit = Math.max(1, limit);
    }

    public int getLimit() {
        return limit;
    }

    public boolean isStarted() {
        return started;
    }

    public List<TerminalFluidAmount> snapshot() {
        return new ArrayList<TerminalFluidAmount>(sent);
    }

    public boolean matches(Map<TerminalFluidKey, Long> current) {
        return started && sameSnapshot(current);
    }

    public Update next(Map<TerminalFluidKey, Long> current) {
        List<TerminalFluidAmount> next = TerminalFluidAmount.sorted(current, limit);
        boolean limitReached = countPositive(current) > limit;
        if (started && sent.equals(next) && sentLimitReached == limitReached) {
            return new Update(Kind.NONE, version, Collections.<TerminalFluidAmount>emptyList(), false);
        }
        started = true;
        version++;
        sent = next;
        sentLimitReached = limitReached;
        return new Update(Kind.FULL, version, new ArrayList<TerminalFluidAmount>(next), limitReached);
    }

    /** Forgets entries that could not be encoded, so they are never treated as delivered. */
    public void exclude(Collection<TerminalFluidKey> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<TerminalFluidAmount> remaining = new ArrayList<TerminalFluidAmount>(sent.size());
        for (TerminalFluidAmount entry : sent) {
            if (!keys.contains(entry.getKey())) {
                remaining.add(entry);
            }
        }
        sent = remaining;
    }

    private boolean sameSnapshot(Map<TerminalFluidKey, Long> current) {
        List<TerminalFluidAmount> next = TerminalFluidAmount.sorted(current, limit);
        return sent.equals(next) && sentLimitReached == (countPositive(current) > limit);
    }

    private static int countPositive(Map<TerminalFluidKey, Long> current) {
        int count = 0;
        if (current == null) {
            return 0;
        }
        for (Map.Entry<TerminalFluidKey, Long> entry : current.entrySet()) {
            if (entry != null && entry.getKey() != null
                && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                count++;
            }
        }
        return count;
    }

    @Override
    public String toString() {
        return "TerminalFluidListTracker{limit=" + limit
            + ", entries="
            + sent.size()
            + ", version="
            + version
            + ", started="
            + started
            + "}";
    }
}
