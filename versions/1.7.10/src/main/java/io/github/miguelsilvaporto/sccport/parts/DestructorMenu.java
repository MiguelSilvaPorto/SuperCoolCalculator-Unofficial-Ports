/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Destructor container with the tool slot, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/DestructorMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

public class DestructorMenu extends SccContainer {

    public static final int STAGE_Y = 18;
    public static final int STAGE_H = 44;
    public static final int TOOL_X = 14;
    public static final int TOOL_Y = 32;
    public static final int EVERY_Y = 66;
    public static final int FILTER_SLOTS_Y = 84;
    public static final int STATUS_Y = 107;
    public static final int INV_X = 8;
    public static final int INV_Y = 122;
    public static final int HOTBAR_Y = 180;
    public static final int ACTION_EVERY = 2000;
    public static final int ACTION_TURN = 10;
    public static final int ACTION_TURN_BACK = 11;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final IInventory toolInventory;

    public DestructorMenu(EntityPlayer player, World world, int x, int y, int z) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        TileEntityDestructor tile = tile();
        this.toolInventory = tile != null ? tile : new EmptyToolInventory();
        addSlotToContainer(new Slot(toolInventory, 0, TOOL_X, TOOL_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, INV_X + col * 18, HOTBAR_Y));
        }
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

    public TileEntityDestructor tile() {
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityDestructor ? (TileEntityDestructor) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z) || tile() == null) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = index >= 0 && index < inventorySlots.size() ? (Slot) inventorySlots.get(index) : null;
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        if (index == 0) {
            ItemStack moving = stack.copy();
            if (mergeItemStack(moving, 1, inventorySlots.size(), true)) {
                slot.putStack(moving.stackSize > 0 ? moving : null);
            }
            return null;
        }
        Block block = Block.getBlockFromItem(stack.getItem());
        if (block != null && block != Blocks.air) {
            if (!world.isRemote) {
                TileEntityDestructor tile = tile();
                if (tile != null) {
                    if (tile.addFilter(stack)) {
                        slot.onSlotChanged();
                    }
                }
            }
            return null;
        }
        // The tool slot holds a single item; mergeItemStack would put the whole stack there and lose the rest.
        Slot tool = (Slot) inventorySlots.get(0);
        if (!tool.getHasStack() && tool.isItemValid(stack)) {
            ItemStack one = stack.copy();
            one.stackSize = 1;
            tool.putStack(one);
            ItemStack rest = stack.copy();
            rest.stackSize--;
            slot.putStack(rest.stackSize > 0 ? rest : null);
        }
        return null;
    }

    private static final class EmptyToolInventory implements IInventory {

        private ItemStack stack;

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? stack : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            if (slot != 0 || stack == null) {
                return null;
            }
            ItemStack taken;
            if (stack.stackSize <= amount) {
                taken = stack;
                stack = null;
            } else {
                taken = stack.splitStack(amount);
            }
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack value) {
            if (slot == 0) {
                stack = value == null ? null : value.copy();
                if (stack != null) {
                    stack.stackSize = Math.min(1, stack.stackSize);
                }
            }
        }

        @Override
        public String getInventoryName() {
            return "container.scc_destructor";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack value) {
            return slot == 0 && value != null && value.getItem() != null;
        }
    }
}
