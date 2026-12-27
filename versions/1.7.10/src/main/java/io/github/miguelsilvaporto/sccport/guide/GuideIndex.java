/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Maps an item to the manual chapter and heading that documents it, so item tooltips and NEI
 * can open the right page. The original 1.7.3 had no such index; it is a port addition.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Item to manual page index, built from the ITEM and RECIPE parts of {@link Guide}. */
public final class GuideIndex {

    public static final class Location {

        private final String chapterId;
        private final String head;

        public Location(String chapterId, String head) {
            this.chapterId = chapterId == null ? "" : chapterId;
            this.head = head == null ? "" : head;
        }

        public String chapterId() {
            return chapterId;
        }

        public String head() {
            return head;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Location)) {
                return false;
            }
            Location that = (Location) other;
            return chapterId.equals(that.chapterId) && head.equals(that.head);
        }

        @Override
        public int hashCode() {
            return 31 * chapterId.hashCode() + head.hashCode();
        }

        @Override
        public String toString() {
            return chapterId + "#" + head;
        }
    }

    private static volatile Map<Item, Location> index;

    private GuideIndex() {}

    public static void invalidate() {
        index = null;
    }

    public static Location location(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        return location(stack.getItem());
    }

    public static Location location(Item item) {
        if (item == null) {
            return null;
        }
        return index().get(item);
    }

    public static Map<Item, Location> all() {
        return index();
    }

    private static Map<Item, Location> index() {
        Map<Item, Location> value = index;
        if (value == null) {
            synchronized (GuideIndex.class) {
                value = index;
                if (value == null) {
                    value = build();
                    index = value;
                }
            }
        }
        return value;
    }

    private static Map<Item, Location> build() {
        Map<Item, Location> map = new IdentityHashMap<Item, Location>();
        for (Guide.Chapter chapter : Guide.chapters()) {
            String head = "";
            for (Guide.Part part : chapter.parts()) {
                if (part.kind() == Guide.Kind.HEAD) {
                    head = suffix(part.key());
                    continue;
                }
                if (part.kind() != Guide.Kind.ITEM && part.kind() != Guide.Kind.RECIPE) {
                    continue;
                }
                ItemStack stack = part.icon();
                if (stack == null || stack.getItem() == null) {
                    continue;
                }
                Item item = stack.getItem();
                if (!map.containsKey(item)) {
                    map.put(item, new Location(chapter.id(), head));
                }
            }
        }
        return Collections.unmodifiableMap(map);
    }

    private static String suffix(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        int dot = key.lastIndexOf('.');
        return dot < 0 ? key : key.substring(dot + 1);
    }
}
