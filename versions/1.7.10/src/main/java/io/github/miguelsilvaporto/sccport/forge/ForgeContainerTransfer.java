package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;

import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * Shift-click transfer for the Star Anvil and Star Forge windows. Unlike vanilla's
 * {@code Container.mergeItemStack}, this checks {@link Slot#isItemValid} on every target and
 * respects {@link Slot#getSlotStackLimit} for both merging and empty slots (tools, machine
 * inputs and the four-upgrade limits would otherwise overflow on shift-click).
 */
public final class ForgeContainerTransfer {

    private ForgeContainerTransfer() {}

    /**
     * Moves as much of {@code stack} as possible into slots {@code [start, end)}. The caller
     * owns the origin slot and clears it when {@code stack.stackSize} reaches zero. Returns true
     * when anything moved.
     */
    public static boolean move(List<Slot> slots, ItemStack stack, int start, int end, boolean reverse) {
        if (slots == null || stack == null || stack.stackSize <= 0 || start < 0 || end > slots.size() || start >= end) {
            return false;
        }
        int step = reverse ? -1 : 1;
        int first = reverse ? end - 1 : start;
        int last = reverse ? start : end - 1;
        boolean moved = false;

        if (stack.isStackable()) {
            for (int i = first; reverse ? i >= last : i <= last; i += step) {
                Slot slot = slots.get(i);
                if (slot == null) {
                    continue;
                }
                ItemStack target = slot.getStack();
                if (target == null || !sameStack(target, stack) || !slot.isItemValid(stack)) {
                    continue;
                }
                int limit = limit(slot, stack);
                if (target.stackSize >= limit) {
                    continue;
                }
                int add = Math.min(stack.stackSize, limit - target.stackSize);
                if (add <= 0) {
                    continue;
                }
                target.stackSize += add;
                stack.stackSize -= add;
                moved = true;
                slot.onSlotChanged();
                if (stack.stackSize <= 0) {
                    return true;
                }
            }
        }

        for (int i = first; reverse ? i >= last : i <= last; i += step) {
            Slot slot = slots.get(i);
            if (slot == null || slot.getHasStack() || !slot.isItemValid(stack)) {
                continue;
            }
            int limit = limit(slot, stack);
            if (limit <= 0) {
                continue;
            }
            int add = Math.min(stack.stackSize, limit);
            ItemStack copy = stack.copy();
            copy.stackSize = add;
            slot.putStack(copy);
            stack.stackSize -= add;
            moved = true;
            if (stack.stackSize <= 0) {
                return true;
            }
        }
        return moved;
    }

    private static int limit(Slot slot, ItemStack stack) {
        return Math.max(0, Math.min(slot.getSlotStackLimit(), stack.getMaxStackSize()));
    }

    private static boolean sameStack(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }
}
