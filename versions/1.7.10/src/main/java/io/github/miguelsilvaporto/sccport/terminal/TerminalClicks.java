package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Pure click actions on a storage network, the player's main inventory and the cursor stack. All
 * item movement goes through {@link ItemStore} for the storage side, so item conservation only
 * depends on these rules.
 */
public final class TerminalClicks {

    public enum Sound {
        NONE,
        STORED,
        TAKEN
    }

    /** New cursor stack and the storage sound caused by a click. */
    public static final class Result {

        private final ItemStack cursor;
        private final Sound sound;

        private Result(ItemStack cursor, Sound sound) {
            this.cursor = cursor;
            this.sound = sound;
        }

        public ItemStack getCursor() {
            return cursor;
        }

        public Sound getSound() {
            return sound;
        }
    }

    private TerminalClicks() {}

    public static ItemStack normalize(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        return stack;
    }

    /**
     * Applies one click and returns the new cursor stack. The storage inventories and the player
     * inventory are changed in place.
     */
    public static ItemStack apply(ItemStore storage, IInventory playerMain, ItemStack cursor, TerminalClick click) {
        return applyWithSound(storage, playerMain, cursor, click).getCursor();
    }

    /** Same for a plain list of inventories. */
    public static ItemStack apply(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click) {
        return apply(storage == null ? null : new InventoryStore(storage), playerMain, cursor, click);
    }

    /** Applies one click and also reports whether the storage took or gave items. */
    public static Result applyWithSound(ItemStore storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click) {
        return applyWithSound(storage, playerMain, cursor, click, null);
    }

    /**
     * Same, but refuses to store {@code protectedStack} (the open wireless terminal). Extra
     * terminals whose key differs or that are not the open one remain storable.
     */
    public static Result applyWithSound(ItemStore storage, IInventory playerMain, ItemStack cursor, TerminalClick click,
        ItemStack protectedStack) {
        ItemStack currentCursor = normalize(cursor);
        if (click == null || storage == null || playerMain == null) {
            return new Result(currentCursor, Sound.NONE);
        }
        Sound[] sound = new Sound[] { Sound.NONE };
        ItemStack result;
        if (click.getArea() == TerminalClick.AREA_STORAGE) {
            result = applyStorage(storage, playerMain, currentCursor, click, protectedStack, sound);
        } else if (click.getArea() == TerminalClick.AREA_PLAYER) {
            result = applyPlayer(storage, playerMain, currentCursor, click, protectedStack, sound);
        } else {
            return new Result(currentCursor, Sound.NONE);
        }
        playerMain.markDirty();
        return new Result(normalize(result), sound[0]);
    }

    private static boolean isProtected(ItemStack stack, ItemStack protectedStack) {
        if (stack == null || protectedStack == null) {
            return false;
        }
        if (stack == protectedStack) {
            return true;
        }
        ItemKey a = ItemKey.of(stack);
        ItemKey b = ItemKey.of(protectedStack);
        return a != null && a.equals(b);
    }

    private static ItemStack applyStorage(ItemStore storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click, ItemStack protectedStack, Sound[] sound) {
        int button = click.getButton();
        if (button != TerminalClick.BUTTON_LEFT && button != TerminalClick.BUTTON_RIGHT) {
            return cursor;
        }
        if (cursor != null) {
            if (isProtected(cursor, protectedStack)) {
                return cursor;
            }
            if (button == TerminalClick.BUTTON_LEFT) {
                int before = cursor.stackSize;
                ItemStack remainder = storage.insert(cursor, false);
                if (before > (remainder == null ? 0 : remainder.stackSize)) {
                    sound[0] = Sound.STORED;
                }
                return remainder;
            }
            ItemStack one = cursor.copy();
            one.stackSize = 1;
            ItemStack remainder = storage.insert(one, false);
            if (remainder != null) {
                return cursor;
            }
            sound[0] = Sound.STORED;
            if (cursor.stackSize <= 1) {
                return null;
            }
            ItemStack rest = cursor.copy();
            rest.stackSize = cursor.stackSize - 1;
            return rest;
        }

        ItemKey target = click.getTarget();
        if (target == null) {
            return null;
        }
        if (click.isShift()) {
            if (button == TerminalClick.BUTTON_LEFT && moveStorageToPlayer(storage, playerMain, target)) {
                sound[0] = Sound.TAKEN;
            }
            return null;
        }
        if (button == TerminalClick.BUTTON_LEFT) {
            ItemStack prototype = target.toStack(1);
            int maxTake = prototype.getMaxStackSize();
            if (maxTake <= 0) {
                return null;
            }
            ItemStack taken = extractFresh(storage, target, maxTake, false);
            if (taken != null) {
                sound[0] = Sound.TAKEN;
            }
            return taken;
        }

        ItemStack prototype = target.toStack(1);
        int maxStack = prototype.getMaxStackSize();
        if (maxStack <= 0) {
            return null;
        }
        ItemStack available = extractFresh(storage, target, maxStack, true);
        int upToStack = available == null ? 0 : available.stackSize;
        if (upToStack <= 0) {
            return null;
        }
        int amount = (upToStack + 1) / 2;
        ItemStack taken = extractFresh(storage, target, amount, false);
        if (taken != null) {
            sound[0] = Sound.TAKEN;
        }
        return taken;
    }

    /**
     * Before a click gives up on a short extraction, finishes the missing part of the network
     * when it fits in one turn and tries the rest once more.
     */
    private static ItemStack extractFresh(ItemStore storage, ItemKey target, int amount, boolean simulate) {
        ItemStack taken = storage.extract(target, amount, simulate);
        int got = taken == null ? 0 : taken.stackSize;
        if (got >= amount || !(storage instanceof NetworkView)) {
            return taken;
        }
        NetworkView view = (NetworkView) storage;
        if (!view.isRefreshing()) {
            return taken;
        }
        boolean fresh = view.readMissing();
        if (!fresh) {
            return taken;
        }
        if (got <= 0) {
            return storage.extract(target, amount, simulate);
        }
        ItemStack more = storage.extract(target, amount - got, simulate);
        if (more == null || more.stackSize <= 0) {
            return taken;
        }
        ItemStack combined = taken.copy();
        combined.stackSize = got + more.stackSize;
        return combined;
    }

    private static boolean moveStorageToPlayer(ItemStore storage, IInventory playerMain, ItemKey target) {
        ItemStack prototype = target.toStack(1);
        int maxStack = prototype.getMaxStackSize();
        if (maxStack <= 0) {
            return false;
        }
        ItemStack wanted = prototype.copy();
        wanted.stackSize = maxStack;
        List<IInventory> playerInventories = Collections.singletonList(playerMain);
        ItemStack simulated = StorageLogic.insert(playerInventories, wanted, true);
        int fits = maxStack - (simulated == null ? 0 : simulated.stackSize);
        if (fits <= 0) {
            return false;
        }
        ItemStack extracted = extractFresh(storage, target, fits, false);
        if (extracted == null) {
            return false;
        }
        int extractedSize = extracted.stackSize;
        ItemStack remainder = StorageLogic.insert(playerInventories, extracted, false);
        if (remainder != null) {
            // The simulation fits, so this should not happen. Put any leftover back to stay safe.
            storage.insert(remainder, false);
        }
        return extractedSize > (remainder == null ? 0 : remainder.stackSize);
    }

    private static ItemStack applyPlayer(ItemStore storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click, ItemStack protectedStack, Sound[] sound) {
        int slot = click.getSlot();
        if (slot < 0 || slot >= playerMain.getSizeInventory()) {
            return cursor;
        }
        int button = click.getButton();
        if (button != TerminalClick.BUTTON_LEFT && button != TerminalClick.BUTTON_RIGHT) {
            return cursor;
        }
        ItemStack stored = normalize(playerMain.getStackInSlot(slot));
        if (click.isShift()) {
            if (stored == null || isProtected(stored, protectedStack)) {
                return cursor;
            }
            int before = stored.stackSize;
            ItemStack remainder = storage.insert(stored, false);
            if (before > (remainder == null ? 0 : remainder.stackSize)) {
                sound[0] = Sound.STORED;
            }
            playerMain.setInventorySlotContents(slot, remainder);
            return cursor;
        }

        if (cursor == null) {
            if (stored == null) {
                return null;
            }
            if (button == TerminalClick.BUTTON_LEFT) {
                playerMain.setInventorySlotContents(slot, null);
                return stored;
            }
            int take = (stored.stackSize + 1) / 2;
            if (take >= stored.stackSize) {
                playerMain.setInventorySlotContents(slot, null);
                return stored;
            }
            ItemStack picked = stored.copy();
            picked.stackSize = take;
            ItemStack left = stored.copy();
            left.stackSize = stored.stackSize - take;
            playerMain.setInventorySlotContents(slot, left);
            return picked;
        }

        int limit = slotLimit(playerMain, cursor);
        if (limit <= 0) {
            return cursor;
        }
        if (stored == null) {
            if (!playerMain.isItemValidForSlot(slot, cursor)) {
                return cursor;
            }
            if (button == TerminalClick.BUTTON_LEFT) {
                if (cursor.stackSize <= limit) {
                    playerMain.setInventorySlotContents(slot, cursor);
                    return null;
                }
                ItemStack placed = cursor.copy();
                placed.stackSize = limit;
                ItemStack rest = cursor.copy();
                rest.stackSize = cursor.stackSize - limit;
                playerMain.setInventorySlotContents(slot, placed);
                return rest;
            }
            ItemStack one = cursor.copy();
            one.stackSize = 1;
            playerMain.setInventorySlotContents(slot, one);
            if (cursor.stackSize <= 1) {
                return null;
            }
            ItemStack rest = cursor.copy();
            rest.stackSize = cursor.stackSize - 1;
            return rest;
        }

        if (!playerMain.isItemValidForSlot(slot, cursor)) {
            return cursor;
        }
        ItemKey storedKey = ItemKey.of(stored);
        ItemKey cursorKey = ItemKey.of(cursor);
        if (storedKey != null && storedKey.equals(cursorKey)) {
            int space = limit - stored.stackSize;
            if (space <= 0) {
                return cursor;
            }
            if (button == TerminalClick.BUTTON_LEFT) {
                int moved = Math.min(cursor.stackSize, space);
                ItemStack updated = stored.copy();
                updated.stackSize = stored.stackSize + moved;
                playerMain.setInventorySlotContents(slot, updated);
                if (moved >= cursor.stackSize) {
                    return null;
                }
                ItemStack rest = cursor.copy();
                rest.stackSize = cursor.stackSize - moved;
                return rest;
            }
            ItemStack updated = stored.copy();
            updated.stackSize = stored.stackSize + 1;
            playerMain.setInventorySlotContents(slot, updated);
            if (cursor.stackSize <= 1) {
                return null;
            }
            ItemStack rest = cursor.copy();
            rest.stackSize = cursor.stackSize - 1;
            return rest;
        }

        if (button == TerminalClick.BUTTON_LEFT) {
            playerMain.setInventorySlotContents(slot, cursor);
            return stored;
        }
        return cursor;
    }

    private static int slotLimit(IInventory inventory, ItemStack stack) {
        int inventoryLimit = inventory.getInventoryStackLimit();
        int maxStack = stack == null ? 64 : stack.getMaxStackSize();
        if (inventoryLimit <= 0 || maxStack <= 0) {
            return 0;
        }
        return Math.min(inventoryLimit, maxStack);
    }
}
