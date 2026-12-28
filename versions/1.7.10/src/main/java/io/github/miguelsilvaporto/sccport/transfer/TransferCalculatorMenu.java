/*
 * Menu (container) of the Transfer Calculator window, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), de/scc/calculator/network/TransferCalculatorMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.container.SccContainer;

/**
 * Container of the Transfer Calculator. It owns only the player's own 36 slots (3x9 and hotbar);
 * the 27 filter slots are virtual ghost slots drawn and edited by the screen, so nothing can ever
 * be taken out of or created by a filter slot. Shift-clicking a player stack adds it as a filter
 * without moving the stack, exactly like the original quickMoveStack.
 */
public final class TransferCalculatorMenu extends SccContainer {

    public static final int INV_Y = 148;
    public static final int HOTBAR_Y = 206;
    public static final int PLAYER_SLOTS = 36;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final int side;
    private int page;
    private long lastSyncTime = Long.MIN_VALUE;
    private int lastRevision = -1;
    private boolean sentOnce;

    public TransferCalculatorMenu(EntityPlayer player, World world, int x, int y, int z) {
        this(player, world, x, y, z, -1);
    }

    public TransferCalculatorMenu(EntityPlayer player, World world, int x, int y, int z, int side) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        if (player == null) {
            throw new IllegalArgumentException("player");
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

    public int side() {
        return side;
    }

    public int page() {
        return page;
    }

    public void setPage(int value) {
        if (value == 0 || value == 1) {
            page = value;
        }
    }

    public boolean matches(int x, int y, int z) {
        return this.x == x && this.y == y && this.z == z;
    }

    public TileEntityTransferCalculator tile() {
        if (world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityTransferCalculator ? (TileEntityTransferCalculator) tile : null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityTransferCalculator)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    /**
     * Shift-clicking a player slot adds the stack as a filter on the active page and never moves
     * or consumes the stack, as the original quickMoveStack does.
     */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (world == null || world.isRemote || index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null) {
            return null;
        }
        ItemStack stack = slot.getStack();
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        TileEntityTransferCalculator tile = tile();
        if (tile != null) {
            tile.addFilter(page, stack.copy());
        }
        return null;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote || crafters == null || crafters.isEmpty()) {
            return;
        }
        TileEntityTransferCalculator tile = tile();
        if (tile == null) {
            return;
        }
        long now = world.getTotalWorldTime();
        int revision = tile.syncRevision();
        boolean due = !sentOnce || revision != lastRevision || now < lastSyncTime || now - lastSyncTime >= 20L;
        if (!due) {
            return;
        }
        sentOnce = true;
        lastRevision = revision;
        lastSyncTime = now;
        for (Object crafter : crafters) {
            if (crafter instanceof ICrafting) {
                sendSync((ICrafting) crafter, tile);
            }
        }
    }

    private void sendSync(ICrafting crafter, TileEntityTransferCalculator tile) {
        if (crafter instanceof EntityPlayerMP) {
            TransferCalculatorNetwork.sendSync((EntityPlayerMP) crafter, tile, side);
        }
    }
}
