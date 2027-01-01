package io.github.miguelsilvaporto.sccport.tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Groups terminal entries by the first matching network tag in priority order.
 * Computed once per change (tags version or list change), not per frame.
 */
public final class TagGrouping {

    public static final class Section {

        public final NetworkTag tag; // null = "untagged"
        public final int tagIndex; // -1 = untagged
        public final int start; // index in flatEntries
        public final int count; // number of entries in this section

        public Section(NetworkTag tag, int tagIndex, int start, int count) {
            this.tag = tag;
            this.tagIndex = tagIndex;
            this.start = start;
            this.count = count;
        }

        public boolean isUntagged() {
            return tag == null;
        }
    }

    public static final class Result<T> {

        public final List<T> flatEntries;
        public final List<Section> sections;
        public final List<T> visibleEntries;
        /** Visible row descriptors: either a header section or null for item rows, aligned to visibleEntries? */
        public final List<Section> visibleHeaders;
        public final int tagsVersion;

        Result(List<T> flatEntries, List<Section> sections, List<T> visibleEntries, List<Section> visibleHeaders,
            int tagsVersion) {
            this.flatEntries = flatEntries;
            this.sections = sections;
            this.visibleEntries = visibleEntries;
            this.visibleHeaders = visibleHeaders;
            this.tagsVersion = tagsVersion;
        }

        public boolean isEmpty() {
            return flatEntries.isEmpty();
        }
    }

    private TagGrouping() {}

    public interface EntryAccess<T> {

        net.minecraft.item.ItemStack stack(T entry);
    }

    /**
     * Groups entries. Untagged entries come last. An entry with several matching tags is placed in the
     * first one in tag priority order.
     */
    public static <T> Result<T> group(List<T> entries, NetworkTags tags, Set<Integer> collapsedTagIndexes,
        EntryAccess<T> access) {
        if (entries == null || entries.isEmpty() || tags == null || tags.size() == 0) {
            List<T> flat = entries == null ? Collections.<T>emptyList()
                : Collections.unmodifiableList(new ArrayList<T>(entries));
            List<Section> sections = Collections.emptyList();
            List<Section> headers = Collections.emptyList();
            return new Result<T>(flat, sections, flat, headers, tags == null ? 0 : tags.getVersion());
        }
        int tagCount = tags.size();
        @SuppressWarnings("unchecked")
        List<T>[] buckets = new List[tagCount];
        List<T> untagged = null;
        for (int i = 0; i < entries.size(); i++) {
            T entry = entries.get(i);
            net.minecraft.item.ItemStack stack = access.stack(entry);
            int tagIndex = tags.firstMatchingTagIndex(stack);
            if (tagIndex < 0) {
                if (untagged == null) {
                    untagged = new ArrayList<T>();
                }
                untagged.add(entry);
            } else {
                if (buckets[tagIndex] == null) {
                    buckets[tagIndex] = new ArrayList<T>();
                }
                buckets[tagIndex].add(entry);
            }
        }
        List<T> flat = new ArrayList<T>(entries.size());
        List<Section> sections = new ArrayList<Section>(tagCount + 1);
        List<T> visible = new ArrayList<T>(entries.size());
        List<Section> visibleHeaders = new ArrayList<Section>();
        Set<Integer> collapsed = collapsedTagIndexes == null ? Collections.<Integer>emptySet() : collapsedTagIndexes;
        for (int i = 0; i < tagCount; i++) {
            List<T> bucket = buckets[i];
            if (bucket == null || bucket.isEmpty()) {
                continue;
            }
            Section section = new Section(tags.get(i), i, flat.size(), bucket.size());
            sections.add(section);
            flat.addAll(bucket);
            visibleHeaders.add(section);
            if (!collapsed.contains(Integer.valueOf(i))) {
                visible.addAll(bucket);
            }
        }
        if (untagged != null && !untagged.isEmpty()) {
            Section section = new Section(null, -1, flat.size(), untagged.size());
            sections.add(section);
            flat.addAll(untagged);
            visibleHeaders.add(section);
            if (!collapsed.contains(Integer.valueOf(-1))) {
                visible.addAll(untagged);
            }
        }
        return new Result<T>(
            Collections.unmodifiableList(flat),
            Collections.unmodifiableList(sections),
            Collections.unmodifiableList(visible),
            Collections.unmodifiableList(visibleHeaders),
            tags.getVersion());
    }

    /** Convenience for the common case: no collapse state. */
    public static <T> Result<T> group(List<T> entries, NetworkTags tags, EntryAccess<T> access) {
        return group(entries, tags, Collections.<Integer>emptySet(), access);
    }
}
