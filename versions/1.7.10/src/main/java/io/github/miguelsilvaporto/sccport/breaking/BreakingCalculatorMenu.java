/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window container of the Breaking Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/BreakingCalculatorMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import io.github.miguelsilvaporto.sccport.container.SccContainer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/** Container of the Breaking Calculator: one tool slot, player inventory and actions. */
public final class BreakingCalculatorMenu extends SccContainer {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 222;
    public static final int TOOL_X = 14;
    public static final int TOOL_Y = 32;
    public static final int FILTER_X = 8;
    public static final int FILTER_Y = 68;
    public static final int FILTER_COLS = 9;
    public static final int FILTER_ROWS = 3;
    public static final int STATUS_Y = 125;
    public static final int INV_Y = 140;
    public static final int HOTBAR_Y = 198;
    public static final int PLAYER_SLOTS = 36;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final TileEntityBreakingCalculator tile;
    private final IInventory toolInventory;
    private long lastSyncTime = Long.MIN_VALUE;
    private int lastRevision = -1;
    private boolean sentOnce;

    /** Client-side dummy so slot 0 is synced by the vanilla container packet without a client tile. */
    private static final class ClientToolInventory implements IInventory {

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
            ItemStack taken = stack.copy();
            stack = null;
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack value) {
            if (slot != 0) {
                return;
            }
            stack = value == null ? null : value.copy();
            if (stack != null) {
                stack.stackSize = 1;
            }
        }

        @Override
        public String getInventoryName() {
            return "container.breaking_calculator";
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
            return slot == 0;
        }
    }

    public BreakingCalculatorMenu(EntityPlayer player, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        TileEntityBreakingCalculator found = world == null || world.isRemote ? null : serverTile();
        this.tile = found;
        this.toolInventory = found == null ? new ClientToolInventory() : found;
        addSlotToContainer(new Slot(toolInventory, 0, TOOL_X, TOOL_Y) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return stack != null && stack.getItem() != null && (tile == null || tile.isItemValidForSlot(0, stack));
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }

            @Override
            public void onSlotChanged() {
                super.onSlotChanged();
                if (tile != null) {
                    tile.wake();
                }
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, 8 + col * 18, HOTBAR_Y));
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

    public boolean matches(int x, int y, int z) {
        return this.x == x && this.y == y && this.z == z;
    }

    public TileEntityBreakingCalculator tile() {
        return tile != null ? tile : serverTile();
    }

    private TileEntityBreakingCalculator serverTile() {
        if (world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityBreakingCalculator ? (TileEntityBreakingCalculator) tile : null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        if (world.isRemote) {
            if (!(world.getBlock(x, y, z) instanceof BlockBreakingCalculator)) {
                return false;
            }
        } else if (!(world.getTileEntity(x, y, z) instanceof TileEntityBreakingCalculator)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @SuppressWarnings("unchecked")
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (world == null || world.isRemote || index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack current = slot.getStack();
        if (current == null || current.getItem() == null || current.stackSize <= 0) {
            return null;
        }
        TileEntityBreakingCalculator calculator = serverTile();
        ItemStack copy = current.copy();
        if (index == 0) {
            boolean moved = ForgeContainerTransfer.move(inventorySlots, current, 1, inventorySlots.size(), false);
            if (!moved) {
                return null;
            }
            if (current.stackSize <= 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            if (calculator != null) {
                calculator.wake();
            }
            return copy;
        }
        if (BreakingFilters.isBlockItem(current)) {
            if (calculator != null) {
                calculator.addFilter(current.copy());
            }
            return null;
        }
        if (calculator == null || calculator.getStackInSlot(0) != null) {
            return null;
        }
        boolean moved = ForgeContainerTransfer.move(inventorySlots, current, 0, 1, false);
        if (!moved) {
            return null;
        }
        if (current.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        calculator.wake();
        return copy;
    }

    public boolean handleAction(EntityPlayer player, int action, int slot, String entry) {
        TileEntityBreakingCalculator calculator = serverTile();
        if (calculator == null || player == null || !canInteractWith(player)) {
            return false;
        }
        return BreakingActionMessage
            .applyOnServer(new BreakingActionMessage(x, y, z, action, slot, entry), player, calculator);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote || crafters == null || crafters.isEmpty()) {
            return;
        }
        TileEntityBreakingCalculator calculator = serverTile();
        if (calculator == null) {
            return;
        }
        long now = world.getTotalWorldTime();
        int revision = calculator.syncRevision();
        boolean due = !sentOnce || revision != lastRevision || now < lastSyncTime || now - lastSyncTime >= 10L;
        if (!due) {
            return;
        }
        sentOnce = true;
        lastRevision = revision;
        lastSyncTime = now;
        for (Object crafter : crafters) {
            if (crafter instanceof EntityPlayerMP) {
                BreakingNetwork.sendSync((EntityPlayerMP) crafter, calculator);
            }
        }
    }
}
