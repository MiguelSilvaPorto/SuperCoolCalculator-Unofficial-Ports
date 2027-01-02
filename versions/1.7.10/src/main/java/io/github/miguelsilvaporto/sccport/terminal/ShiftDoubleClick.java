package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.item.ItemStack;

/** Two shift clicks on one slot move everything of that kind, as in the game's own windows. */
public final class ShiftDoubleClick {

    /** The same time as in the game's own windows. */
    static final long MOST_MILLIS = 250L;

    private int slot = -1;
    private ItemStack kind;
    private long when;

    /**
     * Tells of a shift click; the slot may be empty the second time, as the first click moved its stack. Returns the
     * kind of which everything has to move, or null for a single click.
     */
    public ItemStack click(int clicked, ItemStack there, long now) {
        boolean second = clicked == slot && kind != null && now >= when && now - when <= MOST_MILLIS;
        ItemStack all = second ? kind : null;
        slot = second ? -1 : clicked;
        kind = second || there == null ? null : there.copy();
        when = now;
        return all;
    }

    public static boolean same(ItemStack kind, ItemStack other) {
        return kind != null && other != null
            && kind.isItemEqual(other)
            && ItemStack.areItemStackTagsEqual(kind, other);
    }
}
