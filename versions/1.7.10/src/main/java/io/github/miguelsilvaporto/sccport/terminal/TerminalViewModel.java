package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;
import io.github.miguelsilvaporto.sccport.tag.TagGrouping;

/**
 * The filtered and sorted list of a terminal window. It is kept in order instead of being made
 * anew: changed lines are merged into the sorted list. Everything that has to touch the whole list
 * (names, another order, another search) is done in small steps between two pictures; until it is
 * finished the window goes on with the list it has.
 */
public final class TerminalViewModel {

    /** Limits of one step, besides its time. */
    static final int NAMES_PER_STEP = 500;
    static final int CHANGES_PER_STEP = 1500;
    static final int SORTED_PER_STEP = 16000;
    static final int SEARCHED_PER_STEP = 8000;
    /** Names are sorted in together, because each time costs one walk over the list. */
    private static final int NAMES_TOGETHER = 4000;

    private static final Comparator<TerminalEntry> BY_COUNT = TerminalSearch.order(TerminalSearch.SortMode.COUNT);

    private final Map<ItemKey, TerminalEntry> live = new HashMap<ItemKey, TerminalEntry>();
    /** Every line in the chosen order, including lines that are gone and wait for the next merge. */
    private TerminalEntry[] sorted = new TerminalEntry[0];
    private int sortedSize;
    private int goneInSorted;
    private final ArrayDeque<TerminalEntry> added = new ArrayDeque<TerminalEntry>();
    private final ArrayDeque<TerminalEntry> unnamed = new ArrayDeque<TerminalEntry>();
    private final List<TerminalEntry> named = new ArrayList<TerminalEntry>();

    private Comparator<TerminalEntry> order = BY_COUNT;
    private SortJob sorting;
    private int search = 1;
    private TerminalSearch.Query query = new TerminalSearch.Query("");
    private int searchCursor;
    private boolean viewOld;

    private List<TerminalEntry> given = Collections.emptyList();
    private List<TerminalEntry> view = Collections.emptyList();
    private String queryText = "";
    private TerminalSearch.SortMode sortMode = TerminalSearch.SortMode.COUNT;
    private TerminalCategory category = TerminalCategory.ALL;
    private String filterMod = "";
    private TerminalRecency recency;
    private NetworkTags networkTags;
    private java.util.Set<Integer> collapsedTagGroups = java.util.Collections.<Integer>emptySet();
    private TagGrouping.Result<TerminalEntry> grouped;
    private int networkTagsVersion = -1;

    /** Work units done since the model was made, for tests: lines named, merged, sorted, searched. */
    private long work;

    /** Replaces all lines. */
    public void setEntries(List<TerminalEntry> entries) {
        List<TerminalEntry> next = entries == null ? Collections.<TerminalEntry>emptyList() : entries;
        if (given == next) {
            return;
        }
        given = next;
        for (ItemKey key : new ArrayList<ItemKey>(live.keySet())) {
            remove(key);
        }
        for (TerminalEntry entry : next) {
            if (entry != null) {
                remove(entry.getKey());
                add(entry);
            }
        }
    }

    /** Sets the network tags used for grouping. A new version forces regrouping. */
    public void setNetworkTags(NetworkTags tags) {
        this.networkTags = tags;
        this.networkTagsVersion = tags == null ? -1 : tags.getVersion();
        viewOld = true;
    }

    public void setCollapsedTagGroups(java.util.Set<Integer> collapsed) {
        this.collapsedTagGroups = collapsed == null ? java.util.Collections.<Integer>emptySet() : collapsed;
        viewOld = true;
    }

    public TagGrouping.Result<TerminalEntry> grouped() {
        return grouped;
    }

    /** Sets the amount of one kind; zero is a line too (something that could be crafted). */
    public void set(ItemKey key, long count) {
        TerminalEntry old = live.get(key);
        if (old == null) {
            add(new TerminalEntry(key, count, null, TerminalSearch.modIdOf(key.getItem())).with(count, recentOf(key)));
        } else if (old.getCount() != count || old.recent() != recentOf(key)) {
            remove(key);
            add(old.with(count, recentOf(key)));
        }
    }

    private long recentOf(ItemKey key) {
        return recency == null ? 0L : recency.of(key);
    }

    private void add(TerminalEntry entry) {
        entry.gone = false;
        entry.searched = 0;
        live.put(entry.getKey(), entry);
        added.addLast(entry);
        if (!entry.isNamed()) {
            unnamed.addLast(entry);
        }
    }

    public void remove(ItemKey key) {
        TerminalEntry old = live.remove(key);
        if (old != null) {
            old.gone = true;
            goneInSorted++;
        }
    }

    public TerminalEntry get(ItemKey key) {
        return live.get(key);
    }

    /** All lines, not filtered and in no order. Do not keep it. */
    public Collection<TerminalEntry> all() {
        return Collections.unmodifiableCollection(live.values());
    }

    public void setQuery(String query) {
        String next = query == null ? "" : query;
        if (!Objects.equals(queryText, next)) {
            queryText = next;
            this.query = new TerminalSearch.Query(next);
            searchAgain();
        }
    }

    public void setCategory(TerminalCategory category) {
        TerminalCategory next = category == null ? TerminalCategory.ALL : category;
        if (this.category != next) {
            this.category = next;
            searchAgain();
        }
    }

    public void setFilterMod(String filterMod) {
        String next = filterMod == null ? "" : filterMod;
        if (!Objects.equals(this.filterMod, next)) {
            this.filterMod = next;
            searchAgain();
        }
    }

    private void searchAgain() {
        search++;
        searchCursor = 0;
        viewOld = true;
    }

    public void setSortMode(TerminalSearch.SortMode sortMode) {
        TerminalSearch.SortMode next = sortMode == null ? TerminalSearch.SortMode.COUNT : sortMode;
        if (this.sortMode != next) {
            this.sortMode = next;
            orderChanged();
        }
    }

    /** Lines get their place in this order when they change, see {@link #set}. */
    public void setRecency(TerminalRecency recency) {
        if (this.recency != recency) {
            this.recency = recency;
            orderChanged();
        }
    }

    private void orderChanged() {
        order = TerminalSearch.order(sortMode);
        sorting = new SortJob(order);
    }

    /** The list as far as it is ready. The same object until something changed. */
    public List<TerminalEntry> view() {
        return view;
    }

    /** True while a step has something to do. */
    public boolean isBusy() {
        return sorting != null || goneInSorted > 0
            || !added.isEmpty()
            || !unnamed.isEmpty()
            || !named.isEmpty()
            || viewOld;
    }

    /** Finishes everything at once and returns the list; for short lists and tests. */
    public List<TerminalEntry> getView() {
        while (step(Long.MAX_VALUE)) {}
        return view;
    }

    /** Works until the time is over or the limits of a step are reached. True when more is left. */
    public boolean step(long nanos) {
        if (!isBusy()) {
            return false;
        }
        long deadline = nanos == Long.MAX_VALUE ? Long.MAX_VALUE : System.nanoTime() + nanos;
        if (sorting != null) {
            if (sorting.work(SORTED_PER_STEP, deadline)) {
                sorting = null;
                // A search that had not finished has to look for its open lines in the new order.
                searchCursor = 0;
                viewOld = true;
            }
            return true;
        }
        findNames(deadline);
        if (goneInSorted > 0 || !added.isEmpty()) {
            merge();
        }
        if (viewOld && searchOn(deadline)) {
            collect();
            viewOld = false;
        }
        return isBusy();
    }

    private void findNames(long deadline) {
        int left = NAMES_PER_STEP;
        while (left > 0 && !unnamed.isEmpty()) {
            if ((left & 7) == 0 && over(deadline)) {
                break;
            }
            TerminalEntry entry = unnamed.removeFirst();
            if (entry.gone) {
                continue;
            }
            left--;
            work++;
            entry.getName();
            named.add(entry);
        }
        if (named.size() < NAMES_TOGETHER && !unnamed.isEmpty()) {
            return;
        }
        for (TerminalEntry entry : named) {
            if (!entry.gone) {
                if (entry.sortedWithoutName()) {
                    remove(entry.getKey());
                    add(entry.with(entry.getCount(), entry.recent()));
                }
            }
        }
        named.clear();
    }

    private static boolean over(long deadline) {
        return deadline != Long.MAX_VALUE && System.nanoTime() >= deadline;
    }

    /** Takes lines that are gone out of the sorted list and puts a limited number of new ones in. */
    private void merge() {
        TerminalEntry[] fresh = new TerminalEntry[Math.min(CHANGES_PER_STEP, added.size())];
        int freshSize = 0;
        while (freshSize < fresh.length && !added.isEmpty()) {
            TerminalEntry entry = added.removeFirst();
            if (!entry.gone) {
                fresh[freshSize++] = entry;
            }
        }
        Arrays.sort(fresh, 0, freshSize, order);
        TerminalEntry[] result = new TerminalEntry[sortedSize + freshSize];
        int size = 0;
        int next = 0;
        int cursor = searchCursor;
        for (int i = 0; i < sortedSize; i++) {
            TerminalEntry entry = sorted[i];
            if (i == searchCursor) {
                cursor = size;
            }
            if (entry.gone) {
                continue;
            }
            while (next < freshSize && order.compare(fresh[next], entry) < 0) {
                look(fresh[next]);
                result[size++] = fresh[next++];
            }
            result[size++] = entry;
        }
        if (searchCursor >= sortedSize) {
            cursor = size;
        }
        while (next < freshSize) {
            look(fresh[next]);
            result[size++] = fresh[next++];
        }
        work += freshSize;
        sorted = result;
        sortedSize = size;
        searchCursor = Math.min(cursor, size);
        // Lines that went before they were ever sorted in are counted as well; both are dealt with.
        goneInSorted = 0;
        viewOld = true;
    }

    private void look(TerminalEntry entry) {
        entry.searched = search;
        entry.found = category.matches(entry.getKey()) && (filterMod.isEmpty() || filterMod.equals(entry.getModId()))
            && query.matches(entry);
    }

    /** Searches on from where it stopped. True when every line has an answer. */
    private boolean searchOn(long deadline) {
        int left = SEARCHED_PER_STEP;
        while (searchCursor < sortedSize) {
            TerminalEntry entry = sorted[searchCursor];
            if (entry.searched != search) {
                if (left-- <= 0 || (left & 31) == 0 && over(deadline)) {
                    return false;
                }
                look(entry);
                work++;
            }
            searchCursor++;
        }
        return true;
    }

    private static final TagGrouping.EntryAccess<TerminalEntry> ENTRY_STACK = new TagGrouping.EntryAccess<TerminalEntry>() {
        @Override
        public net.minecraft.item.ItemStack stack(TerminalEntry entry) {
            return entry == null ? null : entry.getIcon();
        }
    };

    private void collect() {
        TerminalEntry[] shown = new TerminalEntry[sortedSize];
        int size = 0;
        for (int i = 0; i < sortedSize; i++) {
            if (sorted[i].found) {
                shown[size++] = sorted[i];
            }
        }
        List<TerminalEntry> flat = Arrays.asList(size == shown.length ? shown : Arrays.copyOf(shown, size));
        if (networkTags != null && networkTags.size() > 0) {
            grouped = TagGrouping.group(flat, networkTags, collapsedTagGroups, ENTRY_STACK);
            // Keep flat grouped order (headers are rendered by GUI). Do not hide collapsed here;
            // GUI uses grouped() sections/visibleEntries when it supports collapse.
            view = grouped.flatEntries;
        } else {
            grouped = null;
            view = Collections.unmodifiableList(flat);
        }
    }

    long work() {
        return work;
    }

    /** Sorts the whole list by merging longer and longer runs, and can stop after any line. */
    private final class SortJob {

        private final Comparator<TerminalEntry> by;
        private TerminalEntry[] from;
        private TerminalEntry[] to;
        private int size;
        private int width = 1;
        private int start;
        private int left;
        private int right;
        private int out;

        SortJob(Comparator<TerminalEntry> by) {
            this.by = by;
        }

        /** True when finished. */
        boolean work(int limit, long deadline) {
            if (from == null) {
                from = Arrays.copyOf(sorted, sortedSize);
                size = sortedSize;
                to = new TerminalEntry[size];
                begin(0);
            }
            int done = 0;
            while (width < size) {
                if (start >= size) {
                    TerminalEntry[] swap = from;
                    from = to;
                    to = swap;
                    width *= 2;
                    begin(0);
                    continue;
                }
                if (done >= limit || (done & 127) == 127 && over(deadline)) {
                    return false;
                }
                int middle = Math.min(start + width, size);
                int end = Math.min(start + 2 * width, size);
                if (left < middle && (right >= end || by.compare(from[left], from[right]) <= 0)) {
                    to[out++] = from[left++];
                } else {
                    to[out++] = from[right++];
                }
                done++;
                TerminalViewModel.this.work++;
                if (out >= end) {
                    begin(end);
                }
            }
            sorted = from;
            return true;
        }

        private void begin(int at) {
            start = at;
            left = at;
            right = Math.min(at + width, size);
            out = at;
        }
    }
}
