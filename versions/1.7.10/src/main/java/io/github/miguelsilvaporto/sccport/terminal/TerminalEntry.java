package io.github.miguelsilvaporto.sccport.terminal;

import java.lang.ref.SoftReference;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * One item line shown by the terminal screen. Name and picture are asked from the item when they
 * are needed for the first time, not when the line is made: a list can have 50,000 of them.
 */
public final class TerminalEntry {

    /** What stays the same when only the amount changes. */
    private static final class Text {

        private String name;
        private String folded;
        private SoftReference<ItemStack> icon;
    }

    private final ItemKey key;
    private final long count;
    private final String modId;
    private final Text text;
    /** The name this line is sorted by; empty as long as it was not known when the line was made. */
    private final String sortName;
    private final long recent;

    /** Set by the view model when this line is not part of the list anymore. */
    boolean gone;
    /** Number of the search that looked at this line last, and its answer. */
    int searched;
    boolean found;

    public TerminalEntry(ItemKey key, long count, String name, String modId) {
        this(key, count, modId, new Text(), 0L, name);
    }

    private TerminalEntry(ItemKey key, long count, String modId, Text text, long recent, String name) {
        if (key == null) {
            throw new IllegalArgumentException("key");
        }
        this.key = key;
        this.count = count;
        this.modId = modId == null ? "" : modId;
        this.text = text;
        this.recent = recent;
        if (name != null) {
            text.name = name;
        }
        this.sortName = text.name == null ? "" : text.name;
    }

    /** The same item with another amount or a name that is known by now. */
    TerminalEntry with(long newCount, long newRecent) {
        return new TerminalEntry(key, newCount, modId, text, newRecent, null);
    }

    public ItemKey getKey() {
        return key;
    }

    /** Read-only prototype stack for drawing. Do not modify it. */
    public ItemStack getIcon() {
        ItemStack stack = text.icon == null ? null : text.icon.get();
        if (stack == null) {
            stack = key.toStack(1);
            text.icon = new SoftReference<ItemStack>(stack);
        }
        return stack;
    }

    public long getCount() {
        return count;
    }

    public boolean isNamed() {
        return text.name != null;
    }

    /** Asks the item for its name when it is not known yet; only on the client's main thread. */
    public String getName() {
        if (text.name == null) {
            String name;
            try {
                name = key.toStack(1)
                    .getDisplayName();
            } catch (RuntimeException e) {
                name = null;
            } catch (LinkageError e) {
                name = null;
            }
            text.name = name == null ? "" : name;
        }
        return text.name;
    }

    /** The name in small letters without accents, made once. */
    String foldedName() {
        if (text.folded == null) {
            text.folded = TerminalSearch.fold(getName());
        }
        return text.folded;
    }

    String sortName() {
        return sortName;
    }

    /** True when the name became known after this line was sorted without it. */
    boolean sortedWithoutName() {
        return text.name != null && !text.name.equals(sortName);
    }

    long recent() {
        return recent;
    }

    public String getModId() {
        return modId;
    }
}
