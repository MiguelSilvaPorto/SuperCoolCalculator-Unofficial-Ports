package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Caches the filtered and sorted terminal view until an entry or a criterion changes. */
public final class TerminalViewModel {

    private List<TerminalEntry> entries = Collections.emptyList();
    private List<TerminalEntry> view = Collections.emptyList();
    private String query = "";
    private TerminalSearch.SortMode sortMode = TerminalSearch.SortMode.COUNT;
    private TerminalCategory category = TerminalCategory.ALL;
    private String filterMod = "";
    private TerminalRecency recency;
    private boolean dirty = true;

    public void setEntries(List<TerminalEntry> entries) {
        List<TerminalEntry> next = entries == null ? Collections.<TerminalEntry>emptyList() : entries;
        if (this.entries != next) {
            this.entries = next;
            dirty = true;
        }
    }

    public void setQuery(String query) {
        String next = query == null ? "" : query;
        if (!Objects.equals(this.query, next)) {
            this.query = next;
            dirty = true;
        }
    }

    public void setSortMode(TerminalSearch.SortMode sortMode) {
        TerminalSearch.SortMode next = sortMode == null ? TerminalSearch.SortMode.COUNT : sortMode;
        if (this.sortMode != next) {
            this.sortMode = next;
            dirty = true;
        }
    }

    public void setCategory(TerminalCategory category) {
        TerminalCategory next = category == null ? TerminalCategory.ALL : category;
        if (this.category != next) {
            this.category = next;
            dirty = true;
        }
    }

    public void setFilterMod(String filterMod) {
        String next = filterMod == null ? "" : filterMod;
        if (!Objects.equals(this.filterMod, next)) {
            this.filterMod = next;
            dirty = true;
        }
    }

    public void setRecency(TerminalRecency recency) {
        if (this.recency != recency) {
            this.recency = recency;
            dirty = true;
        }
    }

    /** Returns the cached view, rebuilding it only after one of the inputs changed. */
    public List<TerminalEntry> getView() {
        if (dirty) {
            view = TerminalSearch.sort(
                TerminalFilters.applyMod(TerminalSearch.filter(entries, query, category), filterMod),
                sortMode,
                recency);
            dirty = false;
        }
        return view;
    }
}
