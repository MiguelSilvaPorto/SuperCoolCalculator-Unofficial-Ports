/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Grid and pattern layout adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CraftingTerminalBlockEntity.java (gridItems, pattern, gridVersion) and
 * network/CraftingTerminalMenu.java (3x3 grid, pattern memory, refill).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * The shared 3x3 crafting grid of a Crafting Terminal: nine stacks plus the nine remembered
 * ingredient patterns used to refill empty slots from the network. One instance lives in the
 * block/panel/tile entity or in the wireless terminal item, so no caller needs to copy this
 * logic. A revision counter drives client sync without per-tick work.
 */
public final class CraftingGridState {

    public static final int SLOTS = 9;
    private static final int NBT_VERSION = 1;
    private static final int NBT_LIST = 10;

    private final ItemStack[] grid = new ItemStack[SLOTS];
    private final ItemStack[] pattern = new ItemStack[SLOTS];
    private long revision;
    /** The result picked where a grid fits several recipes; stays until another one is picked. */
    private ItemStack choice;

    public long revision() {
        return revision;
    }

    public ItemStack choice() {
        return choice == null ? null : choice.copy();
    }

    public void setChoice(ItemStack picked) {
        choice = normalize(picked) == null ? null : picked.copy();
        touch();
    }

    private void touch() {
        revision++;
    }

    public static ItemStack normalize(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        return stack;
    }

    private static ItemStack copyOne(ItemStack stack) {
        if (normalize(stack) == null) {
            return null;
        }
        ItemStack one = stack.copy();
        one.stackSize = 1;
        return one;
    }

    public ItemStack stack(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return null;
        }
        return normalize(grid[slot]);
    }

    /** Internal setter used by the crafting logic; counts as a grid change without touching pattern. */
    public void setStack(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        grid[slot] = normalize(stack);
        touch();
    }

    /** Manual grid placement also remembers (or clears) that slot's pattern. */
    public void setStackAndPattern(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        grid[slot] = normalize(stack);
        pattern[slot] = copyOne(grid[slot]);
        touch();
    }

    public ItemStack pattern(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return null;
        }
        return copyOne(pattern[slot]);
    }

    public ItemKey patternKey(int slot) {
        ItemStack remembered = pattern(slot);
        return remembered == null ? null : ItemKey.of(remembered);
    }

    public void setPattern(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        pattern[slot] = copyOne(stack);
        touch();
    }

    public void clearPattern(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        if (pattern[slot] != null) {
            pattern[slot] = null;
            touch();
        }
    }

    public void clearPatterns() {
        boolean changed = false;
        for (int i = 0; i < SLOTS; i++) {
            if (pattern[i] != null) {
                pattern[i] = null;
                changed = true;
            }
        }
        if (changed) {
            touch();
        }
    }

    /** Whether any slot holds a real item stack. */
    public boolean hasItems() {
        for (int i = 0; i < SLOTS; i++) {
            if (normalize(grid[i]) != null) {
                return true;
            }
        }
        return false;
    }

    public boolean hasPattern() {
        for (int i = 0; i < SLOTS; i++) {
            if (normalize(pattern[i]) != null) {
                return true;
            }
        }
        return false;
    }

    public int countItems() {
        int total = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (normalize(grid[i]) != null) {
                total += grid[i].stackSize;
            }
        }
        return total;
    }

    /** Copies the nine grid stacks (null for empty); used by the recipe lookup. */
    public ItemStack[] snapshotGrid() {
        ItemStack[] copy = new ItemStack[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            copy[i] = grid[i] == null ? null : grid[i].copy();
        }
        return copy;
    }

    public ItemStack[] snapshotPatterns() {
        ItemStack[] copy = new ItemStack[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            copy[i] = pattern[i] == null ? null : pattern[i].copy();
        }
        return copy;
    }

    /**
     * Replaces the nine grid stacks in one change notification: the revision only rises when at
     * least one slot really changed. Used by the batch and budgeted crafting loops so a tick of
     * work produces one client sync instead of one per slot. The stacks are taken over, not copied.
     */
    public boolean replaceGrid(ItemStack[] stacks) {
        boolean changed = false;
        for (int i = 0; i < SLOTS; i++) {
            ItemStack next = stacks == null || i >= stacks.length ? null : normalize(stacks[i]);
            ItemStack current = normalize(grid[i]);
            if (!sameContent(current, next)) {
                changed = true;
                grid[i] = next;
            }
        }
        if (changed) {
            touch();
        }
        return changed;
    }

    private static boolean sameContent(ItemStack first, ItemStack second) {
        if (first == null || second == null) {
            return first == second;
        }
        if (first.stackSize != second.stackSize) {
            return false;
        }
        ItemKey firstKey = ItemKey.of(first);
        ItemKey secondKey = ItemKey.of(second);
        return firstKey != null && firstKey.equals(secondKey);
    }

    /** Empties the grid and returns its stacks (used when the block or panel is broken). */
    public List<ItemStack> drain() {
        List<ItemStack> dropped = new ArrayList<ItemStack>();
        boolean changed = false;
        for (int i = 0; i < SLOTS; i++) {
            if (grid[i] != null) {
                dropped.add(grid[i].copy());
                grid[i] = null;
                changed = true;
            }
        }
        if (changed) {
            touch();
        }
        return dropped;
    }

    /** Empties the grid, clears patterns and returns the dropped stacks. */
    public List<ItemStack> drainAndForgetPatterns() {
        List<ItemStack> dropped = drain();
        clearPatterns();
        return dropped;
    }

    public void clearGrid() {
        boolean changed = false;
        for (int i = 0; i < SLOTS; i++) {
            if (grid[i] != null) {
                grid[i] = null;
                changed = true;
            }
        }
        if (changed) {
            touch();
        }
    }

    public void readFromNBT(NBTTagCompound tag) {
        for (int i = 0; i < SLOTS; i++) {
            grid[i] = null;
            pattern[i] = null;
        }
        choice = null;
        if (tag == null) {
            touch();
            return;
        }
        if (tag.hasKey("Choice", NBT_LIST)) {
            choice = normalize(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Choice")));
        }
        readStacks(tag.getTagList("Grid", NBT_LIST), grid);
        readStacks(tag.getTagList("Pattern", NBT_LIST), pattern);
        touch();
    }

    private static void readStacks(NBTTagList list, ItemStack[] target) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int slot = entry.getInteger("Slot");
            if (slot < 0 || slot >= SLOTS || !entry.hasKey("Stack", NBT_LIST)) {
                continue;
            }
            NBTTagCompound stackTag = entry.getCompoundTag("Stack");
            if (stackTag.hasNoTags()) {
                continue;
            }
            ItemStack stack = ItemStack.loadItemStackFromNBT(stackTag);
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                target[slot] = stack;
            }
        }
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setByte("Version", (byte) NBT_VERSION);
        tag.setTag("Grid", writeStacks(grid));
        tag.setTag("Pattern", writeStacks(pattern));
        if (choice != null) {
            NBTTagCompound picked = new NBTTagCompound();
            choice.writeToNBT(picked);
            tag.setTag("Choice", picked);
        } else {
            tag.removeTag("Choice");
        }
    }

    private static NBTTagList writeStacks(ItemStack[] source) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = normalize(source[i]);
            if (stack == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("Slot", i);
            NBTTagCompound stackTag = new NBTTagCompound();
            stack.writeToNBT(stackTag);
            entry.setTag("Stack", stackTag);
            list.appendTag(entry);
        }
        return list;
    }
}
