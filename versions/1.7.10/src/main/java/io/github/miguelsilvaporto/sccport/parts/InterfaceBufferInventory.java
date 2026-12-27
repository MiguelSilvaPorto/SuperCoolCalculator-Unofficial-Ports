/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Buffer inventory of the Interface window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/BigSlots.java and network/InterfaceMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/**
 * Inventory behind the nine buffer slots of the Interface window. On the server it reads and
 * takes from the real {@link TileEntityInterface} buffer; on the client it is a local mirror of
 * the slot contents synced by the container. Placing items into it is refused so a click can
 * never eat a stack; shift-click inserts through the tile's real network path instead.
 */
public final class InterfaceBufferInventory implements IInventory {

    private final TileEntityInterface tile;
    private final boolean client;
    private final ItemStack[] local = new ItemStack[InterfaceEngineSlots.SLOTS];

    public InterfaceBufferInventory(TileEntityInterface tile, boolean client) {
        this.tile = tile;
        this.client = client || tile == null || tile.getWorldObj() == null || tile.getWorldObj().isRemote;
    }

    public boolean isClientSide() {
        return client;
    }

    @Override
    public int getSizeInventory() {
        return InterfaceEngineSlots.SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= local.length) {
            return null;
        }
        if (!client) {
            return tile == null ? null : tile.menuStack(slot);
        }
        ItemStack stack = local[slot];
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null ? null : stack.copy();
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= local.length || amount <= 0) {
            return null;
        }
        if (!client) {
            return tile == null ? null : tile.takeFromBuffer(slot, amount);
        }
        ItemStack stack = local[slot];
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        stack.stackSize -= take;
        if (stack.stackSize <= 0) {
            local[slot] = null;
        }
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return getStackInSlot(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= local.length) {
            return;
        }
        if (!client) {
            // The server slot is take-only from the window; server packet sync never writes here.
            return;
        }
        local[slot] = stack == null || stack.stackSize <= 0 || stack.getItem() == null ? null : stack.copy();
    }

    @Override
    public String getInventoryName() {
        return "container.scc_interface";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {}

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return tile == null || tile.isUseableByPlayer(player);
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    /** Tiny holder so this class does not depend on the engine package's slot constant. */
    private static final class InterfaceEngineSlots {

        static final int SLOTS = io.github.miguelsilvaporto.sccport.iface.InterfaceEngine.SLOTS;
    }
}
