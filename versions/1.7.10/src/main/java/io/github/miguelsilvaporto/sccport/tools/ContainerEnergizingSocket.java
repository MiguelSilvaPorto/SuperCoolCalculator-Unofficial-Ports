/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Energizing Socket menu adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/powah/EnergizingSocketMenu.java.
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
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/** 176x190 socket window: 8 rod slots in two 2x2 groups plus the player inventory. */
public final class ContainerEnergizingSocket extends Container {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 190;
    public static final int ROD_X = 14;
    public static final int ROD_X_RIGHT = 128;
    public static final int ROD_Y = 22;
    public static final int STAGE_Y = 18;
    public static final int STAGE_H = 44;
    public static final int INV_Y = 108;
    public static final int HOTBAR_Y = 166;
    public static final int MACHINE_SLOTS = 8;
    public static final int SLOT_COUNT = MACHINE_SLOTS + 36;

    private final InventoryPlayer playerInventory;
    private final TileEntityEnergizingSocket tile;
    private final World world;
    private final int posX;
    private final int posY;
    private final int posZ;

    public static int rodX(int index) {
        return (index < 4 ? ROD_X : ROD_X_RIGHT) + (index % 2) * 18;
    }

    public static int rodY(int index) {
        return ROD_Y + ((index % 4) / 2) * 18;
    }

    public ContainerEnergizingSocket(InventoryPlayer playerInventory, TileEntityEnergizingSocket tile, World world,
        int x, int y, int z) {
        this.playerInventory = playerInventory != null ? playerInventory : new InventoryPlayer(null);
        this.tile = tile != null ? tile : new TileEntityEnergizingSocket();
        this.world = world;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            addSlotToContainer(new RodSlot(this.tile, i, rodX(i), rodY(i)));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(this.playerInventory, 9 + row * 9 + col, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(this.playerInventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    public TileEntityEnergizingSocket tile() {
        return tile;
    }

    public InventoryPlayer playerInventory() {
        return playerInventory;
    }

    public int posX() {
        return posX;
    }

    public int posY() {
        return posY;
    }

    public int posZ() {
        return posZ;
    }

    public boolean matches(int x, int y, int z) {
        return posX == x && posY == y && posZ == z;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (world.getTileEntity(posX, posY, posZ) != tile) {
            return false;
        }
        return player.getDistanceSq(posX + 0.5D, posY + 0.5D, posZ + 0.5D) <= 64.0D;
    }

    @SuppressWarnings("unchecked")
    private List<Slot> slotList() {
        return (List<Slot>) (List<?>) inventorySlots;
    }

    /** The number keys of 1.7.10 put a whole stack into an empty slot, whatever the limit of the slot is. */
    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        if (mode == 2 && slotId >= 0 && slotId < MACHINE_SLOTS && button >= 0 && button < 9) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            ItemStack held = player.inventory.mainInventory[button];
            if (held != null && held.stackSize > 1 && !slot.getHasStack()) {
                if (slot.isItemValid(held)) {
                    slot.putStack(held.splitStack(1));
                    player.inventory.markDirty();
                }
                return null;
            }
        }
        return super.slotClick(slotId, button, mode, player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < MACHINE_SLOTS) {
            moved = ForgeContainerTransfer.move(slotList(), stack, MACHINE_SLOTS, SLOT_COUNT, true);
        } else if (SocketRods.isRod(stack)) {
            moved = ForgeContainerTransfer.move(slotList(), stack, 0, MACHINE_SLOTS, false);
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

    private static final class RodSlot extends Slot {

        RodSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return SocketRods.isRod(stack);
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }
}
