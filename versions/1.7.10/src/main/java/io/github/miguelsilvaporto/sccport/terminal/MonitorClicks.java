/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor item gestures adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/StorageMonitorBlockEntity.java (handOut, takeIn, storeOne) and StorageMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Pure item gestures of a Storage Monitor on a network store and a player inventory: right click
 * empty (take one), sneak right click empty (clear), right click with item (store stack / watch),
 * sneak right click with item (store every matching stack), left click (take a stack). Every
 * item movement goes through {@link ItemStore}/{@link StorageLogic} and leftovers are returned
 * so the caller can drop them; nothing is lost or duplicated.
 */
public final class MonitorClicks {

    public enum Sound {
        NONE,
        STORED,
        TAKEN
    }

    public static final class Result {

        private final boolean changed;
        private final Sound sound;
        private final String messageKey;
        private final Object[] messageArgs;
        private final ItemStack overflow;

        Result(boolean changed, Sound sound, String messageKey, Object[] messageArgs, ItemStack overflow) {
            this.changed = changed;
            this.sound = sound == null ? Sound.NONE : sound;
            this.messageKey = messageKey;
            this.messageArgs = messageArgs == null ? new Object[0] : messageArgs;
            this.overflow = normalize(overflow);
        }

        public boolean isChanged() {
            return changed;
        }

        public Sound getSound() {
            return sound;
        }

        public String getMessageKey() {
            return messageKey;
        }

        public Object[] getMessageArgs() {
            return messageArgs;
        }

        public ItemStack getOverflow() {
            return overflow;
        }
    }

    private MonitorClicks() {}

    static ItemStack normalize(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        return stack;
    }

    public static String displayName(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "?";
        }
        try {
            String name = stack.getDisplayName();
            return name == null || name.isEmpty() ? "?" : name;
        } catch (RuntimeException e) {
            return "?";
        }
    }

    private static ItemStack addToInventory(IInventory inventory, ItemStack stack) {
        ItemStack input = normalize(stack);
        if (input == null) {
            return null;
        }
        if (inventory == null) {
            return input.copy();
        }
        ItemStack remainder = StorageLogic.insert(Collections.singletonList(inventory), input.copy(), false);
        return normalize(remainder);
    }

    static Result result(boolean changed, Sound sound, String message, Object... args) {
        return new Result(changed, sound, message, args, null);
    }

    static Result result(boolean changed, Sound sound, ItemStack overflow, String message, Object... args) {
        return new Result(changed, sound, message, args, overflow);
    }

    /** Right click with empty hand: take 1, or sneak to clear the watch. */
    public static Result emptyHand(ItemStore storage, StorageMonitorState state, IInventory playerInventory,
        boolean sneaking) {
        if (state == null) {
            return result(false, Sound.NONE, null);
        }
        if (sneaking) {
            if (state.hasWatch()) {
                state.clear();
                return result(true, Sound.NONE, "scc.msg.monitor.cleared");
            }
            return result(false, Sound.NONE, "scc.msg.monitor.no_watch");
        }
        ItemStack watched = state.watched();
        ItemKey key = state.watchedKey();
        if (watched == null || key == null) {
            return result(false, Sound.NONE, "scc.msg.monitor.no_watch");
        }
        ItemStack taken = storage == null ? null : storage.extract(key, 1, false);
        if (taken == null || taken.stackSize <= 0) {
            return result(false, Sound.NONE, "scc.msg.monitor.empty", displayName(watched));
        }
        if (taken.stackSize > 1) {
            taken.stackSize = 1;
        }
        ItemStack overflow = addToInventory(playerInventory, taken);
        state.setCount(storage.count(key));
        MonitorSync.note(state);
        return result(true, Sound.TAKEN, overflow, "scc.msg.monitor.taken", displayName(taken));
    }

    /** Left click (not sneaking): take a full stack. */
    public static Result leftClick(ItemStore storage, StorageMonitorState state, IInventory playerInventory) {
        if (state == null) {
            return result(false, Sound.NONE, null);
        }
        ItemStack watched = state.watched();
        ItemKey key = state.watchedKey();
        if (watched == null || key == null) {
            return result(false, Sound.NONE, "scc.msg.monitor.no_watch");
        }
        int maxStack = watched.getMaxStackSize();
        if (maxStack <= 0) {
            maxStack = 64;
        }
        ItemStack taken = storage == null ? null : storage.extract(key, maxStack, false);
        if (taken == null || taken.stackSize <= 0) {
            return result(false, Sound.NONE, "scc.msg.monitor.empty", displayName(watched));
        }
        if (taken.stackSize > maxStack) {
            taken.stackSize = maxStack;
        }
        ItemStack overflow = addToInventory(playerInventory, taken);
        state.setCount(storage.count(key));
        MonitorSync.note(state);
        return result(true, Sound.TAKEN, overflow, "scc.msg.monitor.taken", displayName(taken));
    }

    /** Right click with an item in the hand: store the stack (or all matching stacks when sneaking). */
    public static Result withItem(ItemStore storage, StorageMonitorState state, IInventory playerInventory,
        int heldSlot, boolean sneaking) {
        if (state == null || playerInventory == null
            || heldSlot < 0
            || heldSlot >= playerInventory.getSizeInventory()) {
            return result(false, Sound.NONE, null);
        }
        ItemStack held = normalize(playerInventory.getStackInSlot(heldSlot));
        if (held == null || held.getItem() == null) {
            return emptyHand(storage, state, playerInventory, sneaking);
        }
        ItemKey heldKey = ItemKey.of(held);
        if (heldKey == null) {
            return result(false, Sound.NONE, null);
        }
        boolean watchChanged = false;
        ItemKey watchedKey = state.watchedKey();
        if (watchedKey == null) {
            // An empty panel (including a fluid watch) takes its item from the first stack put in.
            state.setWatched(held.copy());
            watchChanged = true;
        } else if (!watchedKey.equals(heldKey)) {
            if (sneaking) {
                return result(false, Sound.NONE, null);
            }
            state.setWatched(held.copy());
            watchChanged = true;
        }
        String name = displayName(held);
        if (sneaking) {
            int stored = 0;
            ItemStack overflow = null;
            boolean partial = false;
            for (int slot = 0; slot < playerInventory.getSizeInventory(); slot++) {
                ItemStack stack = normalize(playerInventory.getStackInSlot(slot));
                if (stack == null || !heldKey.equals(ItemKey.of(stack))) {
                    continue;
                }
                int before = stack.stackSize;
                ItemStack remainder = storage == null ? stack.copy() : storage.insert(stack.copy(), false);
                int accepted = before - (remainder == null ? 0 : remainder.stackSize);
                if (accepted <= 0) {
                    partial = true;
                    continue;
                }
                stored += accepted;
                ItemStack left = normalize(remainder);
                if (left == null) {
                    playerInventory.setInventorySlotContents(slot, null);
                } else {
                    left.stackSize = Math.min(left.stackSize, before - accepted);
                    playerInventory.setInventorySlotContents(slot, left);
                    partial = true;
                }
            }
            if (statedWatched(state, heldKey)) {
                state.setCount(storage == null ? 0L : storage.count(heldKey));
            }
            if (stored > 0) {
                MonitorSync.note(state);
                return result(
                    true,
                    Sound.STORED,
                    overflow,
                    partial ? "scc.msg.monitor.stored_part" : "scc.msg.monitor.stored",
                    Integer.valueOf(stored),
                    name);
            }
            if (watchChanged) {
                MonitorSync.note(state);
            }
            return result(
                watchChanged,
                Sound.NONE,
                watchChanged ? null : "scc.msg.monitor.full",
                watchChanged ? null : name);
        }
        int before = held.stackSize;
        ItemStack remainder = storage == null ? held.copy() : storage.insert(held.copy(), false);
        int accepted = before - (remainder == null ? 0 : remainder.stackSize);
        if (accepted > 0) {
            ItemStack left = normalize(remainder);
            playerInventory.setInventorySlotContents(heldSlot, left);
            if (state.hasWatched()) {
                state.setCount(storage == null ? 0L : storage.count(state.watchedKey()));
            }
            MonitorSync.note(state);
            return result(
                true,
                Sound.STORED,
                left == null ? "scc.msg.monitor.stored" : "scc.msg.monitor.stored_part",
                Integer.valueOf(accepted),
                name);
        }
        if (watchChanged) {
            if (state.hasWatched()) {
                state.setCount(storage == null ? 0L : storage.count(state.watchedKey()));
            }
            MonitorSync.note(state);
            return result(true, Sound.NONE, null);
        }
        return result(false, Sound.NONE, "scc.msg.monitor.full", name);
    }

    private static boolean statedWatched(StorageMonitorState state, ItemKey key) {
        ItemKey watched = state.watchedKey();
        return watched != null && watched.equals(key);
    }
}
