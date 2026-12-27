/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Paper-doll Stellar Pocket container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/PocketMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/** 178-pixel paper-doll window showing the pocket slots and the player inventory. */
public final class ContainerPocket extends Container {

    public static final int WIDTH = 178;
    public static final int PAD = 8;
    public static final int TOP = 18;
    public static final int GAP = 14;

    private final InventoryPlayer playerInventory;
    private final ItemStack pocket;
    private final PocketInventory pocketInventory;
    private final int lockedInv;
    private final int size;

    public ContainerPocket(InventoryPlayer playerInventory, ItemStack pocket, int lockedInv) {
        this.playerInventory = playerInventory != null ? playerInventory : new InventoryPlayer(null);
        this.pocket = pocket;
        this.pocketInventory = new PocketInventory(pocket);
        this.lockedInv = lockedInv;
        this.size = StellarPocket.size(pocket);
        for (int i = 0; i < size; i++) {
            addSlotToContainer(new PocketSlot(pocketInventory, i, PAD + (i % 9) * 18, TOP + (i / 9) * 18));
        }
        int invY = invY(size);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int invIndex = 9 + row * 9 + col;
                addSlotToContainer(new PlayerSlot(this.playerInventory, invIndex, PAD + col * 18, invY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new PlayerSlot(this.playerInventory, col, PAD + col * 18, invY + 58));
        }
    }

    public static int invY(int size) {
        int clamped = Math.max(1, Math.min(StellarPocket.MAX_SLOTS, size));
        return TOP + ((clamped + 8) / 9) * 18 + GAP;
    }

    public static int height(int size) {
        return invY(size) + 58 + 18 + 8;
    }

    public ItemStack pocket() {
        return pocket;
    }

    public int size() {
        return size;
    }

    public PocketInventory inventory() {
        return pocketInventory;
    }

    public InventoryPlayer playerInventory() {
        return playerInventory;
    }

    public int lockedInv() {
        return lockedInv;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return player != null && !player.isDead && StellarPocket.stillHas(player, pocket);
    }

    @SuppressWarnings("unchecked")
    private List<Slot> slotList() {
        return (List<Slot>) (List<?>) inventorySlots;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack() || !slot.canTakeStack(player)) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < size) {
            moved = ForgeContainerTransfer.move(slotList(), stack, size, inventorySlots.size(), true);
        } else if (StellarPocket.fits(stack)) {
            moved = ForgeContainerTransfer.move(slotList(), stack, 0, size, false);
        } else {
            return null;
        }
        if (!moved) {
            return null;
        }
        if (stack.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return original;
    }

    private final class PocketSlot extends Slot {

        PocketSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return StellarPocket.fits(stack);
        }
    }

    private final class PlayerSlot extends Slot {

        private final int invIndex;

        PlayerSlot(IInventory inventory, int invIndex, int x, int y) {
            super(inventory, invIndex, x, y);
            this.invIndex = invIndex;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return invIndex != lockedInv && super.isItemValid(stack);
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return invIndex != lockedInv && super.canTakeStack(player);
        }
    }
}
