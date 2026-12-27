package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One item line shown by the terminal screen. */
public final class TerminalEntry {

    private final ItemKey key;
    private final long count;
    private final String name;
    private final String modId;
    private final ItemStack icon;

    public TerminalEntry(ItemKey key, long count, String name, String modId) {
        if (key == null) {
            throw new IllegalArgumentException("key");
        }
        this.key = key;
        this.count = count;
        this.icon = key.toStack(1);
        this.name = name == null ? icon.getDisplayName() : name;
        this.modId = modId == null ? "" : modId;
    }

    public ItemKey getKey() {
        return key;
    }

    /** Read-only prototype stack for drawing. Do not modify it. */
    public ItemStack getIcon() {
        return icon;
    }

    public long getCount() {
        return count;
    }

    public String getName() {
        return name;
    }

    public String getModId() {
        return modId;
    }
}
