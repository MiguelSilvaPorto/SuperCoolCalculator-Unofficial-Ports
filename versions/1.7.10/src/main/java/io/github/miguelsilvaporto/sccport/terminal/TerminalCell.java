package io.github.miguelsilvaporto.sccport.terminal;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;

import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidEntry;

/** One place in the list of the terminal: an item, a fluid, or a tag-group header. */
public final class TerminalCell {

    public static final class Header {

        public final String name;
        public final net.minecraft.item.ItemStack icon;
        public final int color;
        public final int tagIndex;
        public final boolean collapsed;
        public final int count;

        public Header(String name, net.minecraft.item.ItemStack icon, int color, int tagIndex, boolean collapsed,
            int count) {
            this.name = name == null ? "" : name;
            this.icon = icon;
            this.color = color;
            this.tagIndex = tagIndex;
            this.collapsed = collapsed;
            this.count = count;
        }
    }

    private final TerminalEntry item;
    private final TerminalFluidEntry fluid;
    private final Header header;

    private TerminalCell(TerminalEntry item, TerminalFluidEntry fluid) {
        this(item, fluid, null);
    }

    private TerminalCell(TerminalEntry item, TerminalFluidEntry fluid, Header header) {
        this.item = item;
        this.fluid = fluid;
        this.header = header;
    }

    public static TerminalCell header(Header header) {
        return new TerminalCell(null, null, header);
    }

    public static TerminalCell empty() {
        return new TerminalCell(null, null, null);
    }

    public static TerminalCell ofItem(TerminalEntry entry) {
        return new TerminalCell(entry, null);
    }

    public static TerminalCell ofFluid(TerminalFluidEntry entry) {
        return new TerminalCell(null, entry);
    }

    public boolean isEmpty() {
        return item == null && fluid == null && header == null;
    }

    /** The item, or null for a fluid/header. */
    public TerminalEntry item() {
        return item;
    }

    /** The fluid, or null for an item/header. */
    public TerminalFluidEntry fluid() {
        return fluid;
    }

    public Header header() {
        return header;
    }

    public boolean isHeader() {
        return header != null;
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
