package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Pure click actions on a storage network, the player's main inventory and the cursor stack. All
 * item movement goes through {@link StorageLogic} for the storage side, so item conservation only
 * depends on these rules.
 */
public final class TerminalClicks {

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
    public static ItemStack apply(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click) {
        ItemStack currentCursor = normalize(cursor);
        if (click == null || storage == null || playerMain == null) {
            return currentCursor;
        }
        ItemStack result;
        if (click.getArea() == TerminalClick.AREA_STORAGE) {
            result = applyStorage(storage, playerMain, currentCursor, click);
        } else if (click.getArea() == TerminalClick.AREA_PLAYER) {
            result = applyPlayer(storage, playerMain, currentCursor, click);
        } else {
            return currentCursor;
        }
        playerMain.markDirty();
        return normalize(result);
    }

    private static ItemStack applyStorage(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click) {
        int button = click.getButton();
        if (button != TerminalClick.BUTTON_LEFT && button != TerminalClick.BUTTON_RIGHT) {
            return cursor;
        }
        if (cursor != null) {
            if (button == TerminalClick.BUTTON_LEFT) {
                return StorageLogic.insert(storage, cursor, false);
            }
            ItemStack one = cursor.copy();
            one.stackSize = 1;
            ItemStack remainder = StorageLogic.insert(storage, one, false);
            if (remainder != null) {
                return cursor;
            }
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
            if (button == TerminalClick.BUTTON_LEFT) {
                moveStorageToPlayer(storage, playerMain, target);
            }
            return null;
        }
        if (button == TerminalClick.BUTTON_LEFT) {
            ItemStack prototype = target.toStack(1);
            int maxTake = prototype.getMaxStackSize();
            if (maxTake <= 0) {
                return null;
            }
            return StorageLogic.extract(storage, prototype, maxTake, false);
        }

        ItemStack prototype = target.toStack(1);
        int maxStack = prototype.getMaxStackSize();
        if (maxStack <= 0) {
            return null;
        }
        long upToStack = countUpTo(storage, target, maxStack);
        if (upToStack <= 0L) {
            return null;
        }
        int amount = (int) ((upToStack + 1L) / 2L);
        if (amount <= 0) {
            return null;
        }
        return StorageLogic.extract(storage, prototype, amount, false);
    }

    /**
     * Counts matching storage items only up to {@code cap}. The 1.7.3 right click never needs
     * more than one stack, so the rest of the network does not have to be read or listed.
     */
    private static long countUpTo(List<IInventory> storage, ItemKey target, int cap) {
        long total = 0L;
        for (IInventory inventory : storage) {
            if (inventory == null) {
                continue;
            }
            int size = inventory.getSizeInventory();
            for (int slot = 0; slot < size && total < cap; slot++) {
                ItemStack existing = inventory.getStackInSlot(slot);
                if (existing != null && existing.stackSize > 0 && target.matches(existing)) {
                    total += existing.stackSize;
                }
            }
            if (total >= cap) {
                return cap;
            }
        }
        return total;
    }

    private static void moveStorageToPlayer(List<IInventory> storage, IInventory playerMain, ItemKey target) {
        ItemStack prototype = target.toStack(1);
        int maxStack = prototype.getMaxStackSize();
        if (maxStack <= 0) {
            return;
        }
        ItemStack wanted = prototype.copy();
        wanted.stackSize = maxStack;
        List<IInventory> playerInventories = Collections.singletonList(playerMain);
        ItemStack simulated = StorageLogic.insert(playerInventories, wanted, true);
        int fits = maxStack - (simulated == null ? 0 : simulated.stackSize);
        if (fits <= 0) {
            return;
        }
        ItemStack extracted = StorageLogic.extract(storage, prototype, fits, false);
        if (extracted == null) {
            return;
        }
        ItemStack remainder = StorageLogic.insert(playerInventories, extracted, false);
        if (remainder != null) {
            // The simulation fits, so this should not happen. Put any leftover back to stay safe.
            StorageLogic.insert(storage, remainder, false);
        }
    }

    private static ItemStack applyPlayer(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalClick click) {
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
            if (stored == null) {
                return cursor;
            }
            ItemStack remainder = StorageLogic.insert(storage, stored, false);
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
