package io.github.miguelsilvaporto.sccport.terminal;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;

import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidEntry;

/** One place in the list of the terminal: an item or a fluid. */
public final class TerminalCell {

    private final TerminalEntry item;
    private final TerminalFluidEntry fluid;

    private TerminalCell(TerminalEntry item, TerminalFluidEntry fluid) {
        this.item = item;
        this.fluid = fluid;
    }

    /** The item, or null for a fluid. */
    public TerminalEntry item() {
        return item;
    }

    /** The fluid, or null for an item. */
    public TerminalFluidEntry fluid() {
        return fluid;
    }

    /**
     * Joins two lists that are both sorted by {@code mode} already. Amounts are compared as numbers
     * (mB against pieces) and names as names, as in the original; otherwise the items come first.
     * Only the places of the fluids are worked out; the cells are made when they are looked at.
     */
    public static List<TerminalCell> join(final List<TerminalEntry> items, final List<TerminalFluidEntry> fluids,
        TerminalSearch.SortMode mode) {
        final int[] places = new int[fluids.size()];
        int from = 0;
        for (int f = 0; f < places.length; f++) {
            int low = from;
            int high = items.size();
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (fluidFirst(items.get(middle), fluids.get(f), mode)) {
                    high = middle;
                } else {
                    low = middle + 1;
                }
            }
            from = low;
            places[f] = low + f;
        }
        return new AbstractList<TerminalCell>() {

            @Override
            public TerminalCell get(int index) {
                int found = Arrays.binarySearch(places, index);
                return found >= 0 ? new TerminalCell(null, fluids.get(found))
                    : new TerminalCell(items.get(index + found + 1), null);
            }

            @Override
            public int size() {
                return items.size() + places.length;
            }
        };
    }

    private static boolean fluidFirst(TerminalEntry item, TerminalFluidEntry fluid, TerminalSearch.SortMode mode) {
        if (mode == TerminalSearch.SortMode.COUNT) {
            return fluid.getAmount() > item.getCount();
        }
        return mode == TerminalSearch.SortMode.NAME && (!item.isNamed() || fluid.getName()
            .compareToIgnoreCase(item.getName()) < 0);
    }
}
