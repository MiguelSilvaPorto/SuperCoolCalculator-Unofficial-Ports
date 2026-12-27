/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Layout, slot positions, amount action encoding and the >64 swap rule adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/InterfaceMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Container of the Interface window: nine take-only buffer slots and the player inventory. */
public class InterfaceMenu extends Container {

    public static final int TEMPLATE_Y = 31;
    public static final int BUFFER_Y = 74;
    public static final int SLOT_X = 8;
    public static final int INV_Y = 108;
    public static final int HOTBAR_Y = 166;
    public static final int AMOUNT_STRIDE = 100000;
    public static final int SOUL_MODE_BUTTON = 900001;
    public static final int SLOTS = InterfaceEngine.SLOTS;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final EntityPlayer player;
    private final InterfaceBufferInventory buffer;
    private final ItemKey[] lastKeys = new ItemKey[SLOTS];
    private final int[] lastCounts = new int[SLOTS];
    private boolean bufferSynced;

    public InterfaceMenu(EntityPlayer player, World world, int x, int y, int z) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        this.player = player;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        boolean remote = world != null && world.isRemote;
        TileEntityInterface tile = tile();
        this.buffer = new InterfaceBufferInventory(tile, remote);
        for (int slot = 0; slot < SLOTS; slot++) {
            addSlotToContainer(new BufferSlot(buffer, slot, SLOT_X + slot * 18, BUFFER_Y));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    public static int amountAction(int slot, int amount) {
        int clamped = Math.max(0, Math.min(99999, amount));
        return slot * AMOUNT_STRIDE + clamped;
    }

    public World world() {
        return world;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public TileEntityInterface tile() {
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityInterface ? (TileEntityInterface) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (!world.blockExists(x, y, z) || !(tile() != null)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    private static final class BufferSlot extends Slot {

        BufferSlot(InterfaceBufferInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return false;
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (player == null || world == null || index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        if (index < SLOTS) {
            // Buffer to player: take from the real buffer first, then deliver through slots.
            TileEntityInterface tile = tile();
            if (tile == null || world.isRemote) {
                return null;
            }
            ItemStack taken = tile.takeFromBuffer(index, stack.stackSize);
            if (taken == null || taken.stackSize <= 0) {
                return null;
            }
            if (!mergeItemStack(taken, SLOTS, inventorySlots.size(), true)) {
                // No room in the player inventory: put the stack back where it came from.
                int back = tile.addToBuffer(index, taken);
                if (back < taken.stackSize) {
                    ItemStack rest = taken.copy();
                    rest.stackSize = taken.stackSize - back;
                    tile.setInventorySlotContents(index, rest);
                }
                return null;
            }
            if (taken.stackSize > 0) {
                int back = tile.addToBuffer(index, taken);
                if (back < taken.stackSize) {
                    ItemStack rest = taken.copy();
                    rest.stackSize = taken.stackSize - back;
                    tile.setInventorySlotContents(index, rest);
                }
            }
            slot.onSlotChanged();
            return null;
        }
        // Player to Interface: straight into the network; if it is full, keep the rest in a
        // buffer slot so the player keeps what was not accepted.
        TileEntityInterface tile = tile();
        if (tile == null || world.isRemote) {
            return null;
        }
        ItemStack remaining = tile.insertIntoNetwork(stack.copy(), false);
        int accepted = stack.stackSize - (remaining == null ? 0 : remaining.stackSize);
        if (remaining != null && remaining.stackSize > 0) {
            for (int target = 0; target < SLOTS && remaining.stackSize > 0; target++) {
                int added = tile.addToBuffer(target, remaining);
                if (added > 0) {
                    accepted += added;
                    if (added >= remaining.stackSize) {
                        remaining = null;
                    } else {
                        ItemStack rest = remaining.copy();
                        rest.stackSize = remaining.stackSize - added;
                        remaining = rest;
                    }
                }
            }
        }
        if (accepted <= 0) {
            return null;
        }
        slot.decrStackSize(accepted);
        slot.onSlotChanged();
        return null;
    }

    /**
     * Sends a fresh buffer slot whenever the real count or item changed, also when both old and
     * new counts are capped at 64 in the slot so the vanilla diff alone would miss it.
     */
    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote) {
            return;
        }
        TileEntityInterface tile = tile();
        if (tile == null) {
            return;
        }
        boolean changed = !bufferSynced;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack prototype = tile.engine()
                .heldPrototype(slot);
            ItemKey key = prototype == null ? null : ItemKey.of(prototype);
            int count = tile.engine()
                .held(slot);
            if (key == null || !key.equals(lastKeys[slot]) || count != lastCounts[slot]) {
                changed = true;
                lastKeys[slot] = key;
                lastCounts[slot] = count;
            }
        }
        bufferSynced = true;
        if (!changed) {
            return;
        }
        if (crafters != null) {
            for (Object crafter : crafters) {
                if (!(crafter instanceof ICrafting)) {
                    continue;
                }
                for (int slot = 0; slot < SLOTS; slot++) {
                    ((ICrafting) crafter)
                        .sendSlotContents(this, slot, tile.menuStack(slot));
                }
            }
        }
    }

    /** Used by tests and the window to read live counts. */
    public List<ItemStack> bufferStacks() {
        TileEntityInterface tile = tile();
        return tile == null ? java.util.Collections.<ItemStack>emptyList()
            : tile.bufferSnapshot();
    }
}
