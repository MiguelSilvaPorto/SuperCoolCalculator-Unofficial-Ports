package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** One fluid row: a key and its positive millibucket amount. */
public final class TerminalFluidAmount {

    private final TerminalFluidKey key;
    private final long amount;

    public TerminalFluidAmount(TerminalFluidKey key, long amount) {
        if (key == null) {
            throw new IllegalArgumentException("key");
        }
        this.key = key;
        this.amount = amount;
    }

    public TerminalFluidKey getKey() {
        return key;
    }

    public long getAmount() {
        return amount;
    }

    public static int compareRows(TerminalFluidAmount first, TerminalFluidAmount second) {
        int byAmount = Long.compare(second.amount, first.amount);
        if (byAmount != 0) {
            return byAmount;
        }
        return first.key.sortKey()
            .compareTo(second.key.sortKey());
    }

    /** Sorts by amount descending and then by registry name, like the original fluid snapshot. */
    public static List<TerminalFluidAmount> sorted(Map<TerminalFluidKey, Long> totals, int limit) {
        List<TerminalFluidAmount> rows = new ArrayList<TerminalFluidAmount>();
        if (totals != null) {
            for (Map.Entry<TerminalFluidKey, Long> entry : totals.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                long amount = entry.getValue()
                    .longValue();
                if (amount > 0L) {
                    rows.add(new TerminalFluidAmount(entry.getKey(), amount));
                }
            }
        }
        Collections.sort(rows, new Comparator<TerminalFluidAmount>() {

            @Override
            public int compare(TerminalFluidAmount first, TerminalFluidAmount second) {
                return compareRows(first, second);
            }
        });
        if (limit > 0 && rows.size() > limit) {
            return new ArrayList<TerminalFluidAmount>(rows.subList(0, limit));
        }
        return rows;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof TerminalFluidAmount)) {
            return false;
        }
        TerminalFluidAmount other = (TerminalFluidAmount) obj;
        return amount == other.amount && key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return 31 * key.hashCode() + Long.valueOf(amount)
            .hashCode();
    }

    @Override
    public String toString() {
        return amount + " mB " + key;
    }
}
