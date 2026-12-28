/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Pocket container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/PocketMenu.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import io.github.miguelsilvaporto.sccport.container.SccContainer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/**
 * The pocket slots above the player inventory. The slot that holds the pocket is locked, so the pocket stays where it
 * is while the window is open.
 */
public final class ContainerPocket extends SccContainer {

    public static final int WIDTH = 178;
    public static final int PAD = 8;
    public static final int TOP = 18;
    public static final int GAP = 14;

    private final InventoryPlayer playerInventory;
    private final PocketInventory box;
    private final int lockedInv;
    private final int size;
    /** The item written to; null in the window of the client, which only shows what the server sends. */
    private ItemStack pocket;

    /** Window of the client. */
    public ContainerPocket(InventoryPlayer playerInventory, int size, int lockedInv) {
        this(playerInventory, null, clampSize(size), lockedInv);
    }

    /** Window of the server for the pocket in slot {@code lockedInv} of the main inventory. */
    public ContainerPocket(InventoryPlayer playerInventory, ItemStack pocket, int lockedInv) {
        this(playerInventory, pocket, StellarPocket.size(pocket), lockedInv);
    }

    private ContainerPocket(InventoryPlayer playerInventory, ItemStack pocket, int size, int lockedInv) {
        this.playerInventory = playerInventory;
        this.pocket = pocket;
        this.lockedInv = lockedInv;
        this.size = size;
        this.box = new PocketInventory(size, new Runnable() {

            @Override
            public void run() {
                save();
            }
        });
        if (pocket != null) {
            box.load(StellarPocket.contents(pocket));
        }
        for (int i = 0; i < size; i++) {
            addSlotToContainer(new PocketSlot(box, i, PAD + (i % 9) * 18, TOP + (i / 9) * 18));
        }
        int invY = invY(size);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new PlayerSlot(playerInventory, 9 + row * 9 + col, PAD + col * 18, invY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new PlayerSlot(playerInventory, col, PAD + col * 18, invY + 58));
        }
    }

    private static int clampSize(int size) {
        return Math.max(1, Math.min(StellarPocket.MAX_SLOTS, size));
    }

    public static int invY(int size) {
        return TOP + (clampSize(size) + 8) / 9 * 18 + GAP;
    }

    public static int height(int size) {
        return invY(size) + 58 + 18 + 8;
    }

    public int size() {
        return size;
    }

    public int lockedInv() {
        return lockedInv;
    }

    private void save() {
        if (pocket != null) {
            holdsPocket();
            StellarPocket.setContents(pocket, box.stacks());
        }
    }

    /**
     * True while the opened pocket is still in its slot. Minecraft 1.7.10 puts a copy of the held item in its place
     * after every right click, so an equal pocket in the same slot is the same pocket and is written to from then on.
     */
    private boolean holdsPocket() {
        ItemStack now = lockedInv >= 0 && lockedInv < playerInventory.mainInventory.length
            ? playerInventory.mainInventory[lockedInv]
            : null;
        if (now == null) {
            return false;
        }
        if (now == pocket) {
            return true;
        }
        if (StellarPocket.isPocket(now) && ItemStack.areItemStacksEqual(now, pocket)) {
            pocket = now;
            return true;
        }
        return false;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return pocket == null || player.isEntityAlive() && holdsPocket();
    }

    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        // The number keys would move the pocket out of its locked slot.
        if (mode == 2 && button == lockedInv) {
            return null;
        }
        // The server closes windows once per tick only; a click before that must not touch a pocket that is gone.
        if (!canInteractWith(player)) {
            return null;
        }
        return super.slotClick(slotId, button, mode, player);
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
        if (!slot.getHasStack() || !slot.canTakeStack(player)) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < size) {
            moved = ForgeContainerTransfer.move(slotList(), stack, size, inventorySlots.size(), true);
        } else {
            moved = StellarPocket.fits(stack) && ForgeContainerTransfer.move(slotList(), stack, 0, size, false);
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

    private static final class PocketSlot extends Slot {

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
