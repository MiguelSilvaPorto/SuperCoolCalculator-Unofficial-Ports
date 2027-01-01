/*
 * Menu of the Processing Calculator window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), ProcessorConfigMenu/ProcessingCalculatorBlockEntity.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/** Container of the Processing Calculator: player inventory plus ghost recipe display. */
public final class ProcessingCalculatorMenu extends SccContainer {

    public static final int INV_Y = 160;
    public static final int HOTBAR_Y = 218;
    public static final int PLAYER_SLOTS = 36;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private long lastSyncTime = Long.MIN_VALUE;
    private int lastRevision = -1;
    private boolean sentOnce;

    public ProcessingCalculatorMenu(EntityPlayer player, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(
                    new Slot(
                        player.inventory,
                        col + row * 9 + 9,
                        ProcessingCalculatorLayout.SLOT_X + col * 18,
                        INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, ProcessingCalculatorLayout.SLOT_X + col * 18, HOTBAR_Y));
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

    public TileEntityProcessingCalculator tile() {
        if (world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityProcessingCalculator ? (TileEntityProcessingCalculator) tile : null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityProcessingCalculator)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    /** Shift-clicking a player item does nothing: recipe teaching never consumes the stack. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        // Shift-click puts a module in, as in the original; only the server moves it.
        TileEntityProcessingCalculator tile = world == null || world.isRemote
            || index < 0
            || index >= inventorySlots.size() ? null : tile();
        Slot slot = tile == null ? null : (Slot) inventorySlots.get(index);
        if (slot != null && slot.getHasStack() && ProcessingModules.installFrom(player, tile, slot.getStack())) {
            if (slot.getStack().stackSize <= 0) {
                slot.putStack(null);
            }
            slot.onSlotChanged();
        }
        return null;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote || crafters == null || crafters.isEmpty()) {
            return;
        }
        TileEntityProcessingCalculator tile = tile();
        if (tile == null) {
            return;
        }
        long now = world.getTotalWorldTime();
        int revision = tile.syncRevision();
        boolean due = !sentOnce || revision != lastRevision || now < lastSyncTime || now - lastSyncTime >= 10L;
        if (!due) {
            return;
        }
        sentOnce = true;
        lastRevision = revision;
        lastSyncTime = now;
        for (Object crafter : crafters) {
            if (crafter instanceof EntityPlayerMP) {
                ProcessingNetwork.sendSync((EntityPlayerMP) crafter, tile);
            }
        }
    }
}
