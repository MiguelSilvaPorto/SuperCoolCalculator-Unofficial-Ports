package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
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
     */
    public static List<TerminalCell> join(List<TerminalEntry> items, List<TerminalFluidEntry> fluids,
        TerminalSearch.SortMode mode) {
        List<TerminalCell> cells = new ArrayList<TerminalCell>(items.size() + fluids.size());
        int i = 0;
        int f = 0;
        while (i < items.size() || f < fluids.size()) {
            if (f >= fluids.size() || i < items.size() && !fluidFirst(items.get(i), fluids.get(f), mode)) {
                cells.add(new TerminalCell(items.get(i++), null));
            } else {
                cells.add(new TerminalCell(null, fluids.get(f++)));
            }
        }
        return cells;
    }

    private static boolean fluidFirst(TerminalEntry item, TerminalFluidEntry fluid, TerminalSearch.SortMode mode) {
        if (mode == TerminalSearch.SortMode.COUNT) {
            return fluid.getAmount() > item.getCount();
        }
        return mode == TerminalSearch.SortMode.NAME && fluid.getName()
            .compareToIgnoreCase(item.getName()) < 0;
    }
}
