package io.github.miguelsilvaporto.sccport.terminal;

import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.ToolLogic;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Chooses what a recipe shown by NEI puts into the crafting grid. As in the original it is the accepted item of which
 * there is most; the marks in NEI come from the same choice, so that they never promise what is not pulled.
 */
public final class GridFill {

    /** For each slot the stack to place, also when it is missing; null for an empty slot. */
    public final ItemStack[] targets;
    public final boolean[] present;

    private GridFill(int slots) {
        targets = new ItemStack[slots];
        present = new boolean[slots];
    }

    /** {@code slots} holds the accepted stacks of each slot, {@code atHand} everything that can be used. */
    public static GridFill choose(List<List<ItemStack>> slots, List<ItemStack> atHand) {
        GridFill fill = new GridFill(slots.size());
        long[] left = new long[atHand.size()];
        for (int i = 0; i < left.length; i++) {
            left[i] = atHand.get(i) == null ? 0L : atHand.get(i).stackSize;
        }
        for (int slot = 0; slot < slots.size(); slot++) {
            List<ItemStack> accepted = slots.get(slot);
            if (accepted == null || accepted.isEmpty()) {
                continue;
            }
            int best = -1;
            for (int i = 0; i < left.length; i++) {
                if (left[i] > 0L && (best < 0 || left[i] > left[best]) && fits(accepted, atHand.get(i))) {
                    best = i;
                }
            }
            ItemStack chosen = best < 0 ? accepted.get(0) : atHand.get(best);
            if (best >= 0) {
                left[best]--;
                fill.present[slot] = true;
            }
            fill.targets[slot] = chosen.copy();
            fill.targets[slot].stackSize = 1;
        }
        return fill;
    }

    private static boolean fits(List<ItemStack> accepted, ItemStack offered) {
        for (ItemStack shown : accepted) {
            if (ToolLogic.fits(shown, offered)) {
                return true;
            }
        }
        return false;
    }

    /** The stored thing that can stand in when exactly the wanted one has gone or has changed a little since. */
    static ItemKey substitute(Iterable<ItemKey> stored, ItemStack wanted) {
        for (ItemKey key : stored) {
            if (key != null && key.getItem() == wanted.getItem() && ToolLogic.fits(wanted, key.toStack(1))) {
                return key;
            }
        }
        return null;
    }
}
