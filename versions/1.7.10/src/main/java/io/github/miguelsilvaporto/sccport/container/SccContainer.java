/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared slot-click guard: a click never puts more items into a slot than the slot and the stack accept.
 */
package io.github.miguelsilvaporto.sccport.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * Base class of every mod container. Vanilla 1.7.10 puts the whole hotbar stack into an empty slot
 * with a number key and swaps stacks into a slot without checking the item's own stack limit. The
 * guard here keeps every click conservative: the capacity of a slot is the smaller of
 * {@link Slot#getSlotStackLimit()} and the stack's max stack size, and whatever does not fit stays
 * with the player.
 */
public abstract class SccContainer extends Container {

    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        if (player == null || player.inventory == null || mode < 0 || mode > 6) {
            return super.slotClick(slotId, button, mode, player);
        }
        if (mode == 2) {
            return numberKeyClick(slotId, button, player);
        }
        if (mode == 0 && (button == 0 || button == 1) && slotId >= 0 && slotId < inventorySlots.size()) {
            Slot slot = inventorySlots.get(slotId);
            ItemStack cursor = player.inventory.getItemStack();
            if (slot != null && cursor != null && cursor.stackSize > 0 && cursor.getItem() != null) {
                int capacity = capacity(slot, cursor);
                if (!slot.getHasStack()) {
                    if (slot.isItemValid(cursor)) {
                        placeIntoEmpty(slot, button, cursor, player, capacity);
                        return null;
                    }
                } else {
                    ItemStack inSlot = slot.getStack();
                    if (sameStack(inSlot, cursor)) {
                        if (inSlot.stackSize >= capacity) {
                            return inSlot.copy();
                        }
                    } else if (slot.canTakeStack(player) && slot.isItemValid(cursor) && cursor.stackSize > capacity) {
                        return inSlot.copy();
                    }
                }
            }
        }
        ItemStack result = super.slotClick(slotId, button, mode, player);
        if (mode == 1 && player.worldObj != null && !player.worldObj.isRemote) {
            resend = true;
        }
        return result;
    }

    /**
     * After a click both sides agree on, the game writes the changes down as sent without sending them. A Shift click
     * whose result only the server knows left items on the screen that were gone, and hid those that had come.
     */
    private boolean resend;

    @Override
    public void detectAndSendChanges() {
        if (resend) {
            boolean later = false;
            for (Object each : crafters) {
                later |= each instanceof EntityPlayerMP && ((EntityPlayerMP) each).isChangingQuantityOnly;
            }
            if (!later) {
                resend = false;
                for (Object each : crafters) {
                    if (each instanceof ICrafting) {
                        ((ICrafting) each).sendContainerAndContentsToPlayer(this, getInventory());
                    }
                }
            }
        }
        super.detectAndSendChanges();
    }

    private ItemStack numberKeyClick(int slotId, int button, EntityPlayer player) {
        if (slotId < 0 || slotId >= inventorySlots.size() || button < 0 || button > 8) {
            return null;
        }
        Slot slot = inventorySlots.get(slotId);
        if (slot == null || !slot.canTakeStack(player)) {
            return null;
        }
        InventoryPlayer inventory = player.inventory;
        ItemStack held = inventory.mainInventory[button];
        ItemStack inSlot = slot.getStack();
        if (inSlot == null) {
            if (held == null || held.stackSize <= 0 || held.getItem() == null || !slot.isItemValid(held)) {
                return null;
            }
            int capacity = capacity(slot, held);
            if (capacity <= 0) {
                return null;
            }
            int take = Math.min(held.stackSize, capacity);
            ItemStack placed = held.splitStack(take);
            if (held.stackSize <= 0) {
                inventory.mainInventory[button] = null;
            }
            slot.putStack(placed);
            ItemStack stored = slot.getStack();
            int storedCount = stored == null || stored.getItem() == null ? 0 : stored.stackSize;
            int missing = take - storedCount;
            if (missing > 0) {
                restoreHotbar(inventory, button, placed, missing);
            }
            inventory.markDirty();
            return null;
        }
        if (held == null || held.stackSize <= 0 || held.getItem() == null) {
            // Picking the slot stack into an empty hotbar slot is already conservative.
            return super.slotClick(slotId, button, 2, player);
        }
        if (slot.isSlotInInventory(inventory, button)) {
            return null;
        }
        if (slot.inventory == inventory) {
            if (held.stackSize > capacity(slot, held) || !slot.isItemValid(held)) {
                return null;
            }
            if (inSlot.stackSize > hotbarCapacity(inSlot)) {
                return null;
            }
            return super.slotClick(slotId, button, 2, player);
        }
        // A slot of a tile entity (or another custom inventory) never takes a stack that would be
        // cut off in the player's inventory; normal valid stacks keep vanilla's move-to-inventory
        // number-key behaviour.
        if (inSlot.stackSize > hotbarCapacity(inSlot) || held.stackSize > hotbarCapacity(held)) {
            return null;
        }
        return super.slotClick(slotId, button, 2, player);
    }

    private static void placeIntoEmpty(Slot slot, int button, ItemStack cursor, EntityPlayer player, int capacity) {
        if (capacity <= 0) {
            return;
        }
        int wanted = button == 0 ? cursor.stackSize : 1;
        int take = Math.min(wanted, capacity);
        if (take <= 0) {
            return;
        }
        ItemStack placed = cursor.splitStack(take);
        if (cursor.stackSize <= 0) {
            player.inventory.setItemStack(null);
        }
        slot.putStack(placed);
        ItemStack stored = slot.getStack();
        int storedCount = stored == null || stored.getItem() == null ? 0 : stored.stackSize;
        int missing = take - storedCount;
        if (missing > 0) {
            restoreCursor(player.inventory, placed, missing);
        }
        player.inventory.markDirty();
    }

    private static int capacity(Slot slot, ItemStack stack) {
        if (slot == null || stack == null || stack.getItem() == null) {
            return 0;
        }
        int item = Math.max(0, stack.getMaxStackSize());
        int slotLimit = Math.max(0, slot.getSlotStackLimit());
        return Math.min(slotLimit, item);
    }

    private static int hotbarCapacity(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return 0;
        }
        return Math.min(64, Math.max(0, stack.getMaxStackSize()));
    }

    private static boolean sameStack(ItemStack a, ItemStack b) {
        return a != null && b != null
            && a.getItem() == b.getItem()
            && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static void restoreHotbar(InventoryPlayer inventory, int button, ItemStack template, int amount) {
        if (template == null || amount <= 0) {
            return;
        }
        ItemStack current = inventory.mainInventory[button];
        if (current == null || current.getItem() == null) {
            ItemStack restored = template.copy();
            restored.stackSize = amount;
            inventory.mainInventory[button] = restored;
        } else {
            current.stackSize += amount;
        }
    }

    private static void restoreCursor(InventoryPlayer inventory, ItemStack template, int amount) {
        if (template == null || amount <= 0) {
            return;
        }
        ItemStack current = inventory.getItemStack();
        if (current == null || current.getItem() == null) {
            ItemStack restored = template.copy();
            restored.stackSize = amount;
            inventory.setItemStack(restored);
        } else {
            current.stackSize += amount;
        }
    }
}
