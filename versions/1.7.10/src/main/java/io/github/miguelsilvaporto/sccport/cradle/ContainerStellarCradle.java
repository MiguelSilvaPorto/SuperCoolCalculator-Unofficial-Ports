/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle window container adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file star/StellarCradleMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/**
 * Container of the Stellar Cradle window: seed, matter and output slots, the player inventory
 * at the original coordinates (window 176x238) and the action handler of the diet/filter and
 * toggle buttons. Filter slots are ghost cells drawn by the window, not inventory slots.
 */
public class ContainerStellarCradle extends SccContainer {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 238;
    public static final int SEED_X = 8;
    public static final int MATTER_X = 30;
    public static final int OUTPUT_X = 52;
    public static final int SLOTS_Y = 70;
    public static final int FILTER_X = 8;
    public static final int FILTER_Y = 130;
    public static final int INV_X = 8;
    public static final int INV_Y = 156;
    public static final int HOTBAR_Y = 214;
    public static final int MACHINE_SLOTS = 3;
    public static final int SLOT_COUNT = MACHINE_SLOTS + 36;

    private final InventoryPlayer playerInventory;
    private final TileEntityStellarCradle tile;
    private final World world;
    private final int posX;
    private final int posY;
    private final int posZ;

    public ContainerStellarCradle(InventoryPlayer playerInventory, TileEntityStellarCradle tile, World world, int x,
        int y, int z) {
        this.playerInventory = playerInventory != null ? playerInventory : new InventoryPlayer(null);
        this.tile = tile != null ? tile : new TileEntityStellarCradle();
        this.world = world;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        addSlotToContainer(new CradleSlot(this.tile, CradleCore.SLOT_SEED, SEED_X, SLOTS_Y, 0));
        addSlotToContainer(new CradleSlot(this.tile, CradleCore.SLOT_MATTER, MATTER_X, SLOTS_Y, 1));
        addSlotToContainer(new CradleSlot(this.tile, CradleCore.SLOT_OUTPUT, OUTPUT_X, SLOTS_Y, 2));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(
                    new Slot(this.playerInventory, column + row * 9 + 9, INV_X + column * 18, INV_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(this.playerInventory, column, INV_X + column * 18, HOTBAR_Y));
        }
    }

    public TileEntityStellarCradle tile() {
        return tile;
    }

    public CradleCore core() {
        return tile == null ? null : tile.core();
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

    public boolean isFor(int x, int y, int z) {
        return posX == x && posY == y && posZ == z;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || tile == null) {
            return false;
        }
        if (!world.blockExists(posX, posY, posZ)) {
            return false;
        }
        return world.getTileEntity(posX, posY, posZ) == tile && tile.isUseableByPlayer(player);
    }

    @SuppressWarnings("unchecked")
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
            moved = ForgeContainerTransfer.move(inventorySlots, stack, MACHINE_SLOTS, inventorySlots.size(), true);
        } else if (CradleCore.isFuel(stack)) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, stack, CradleCore.SLOT_MATTER, CradleCore.SLOT_MATTER + 1, false);
        } else if (CradleBalance.seedStage(stack) != null) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, stack, CradleCore.SLOT_SEED, CradleCore.SLOT_SEED + 1, false);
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

    public void sendAction(int action, int arg, String text) {
        CradleActions.sendAction(posX, posY, posZ, action, arg, text);
    }

    /** Runs one window button or filter click received from the client action packet. */
    public void handleAction(EntityPlayer player, int action, int arg, String text) {
        if (tile == null || !canInteractWith(player)) {
            return;
        }
        if (action == CradleActions.ACTION_FEEDING) {
            tile.toggleFeeding();
        } else if (action == CradleActions.ACTION_KEEP) {
            tile.cycleKeep();
        } else if (action == CradleActions.ACTION_ORDER_FOOD) {
            tile.toggleOrderFood();
        } else if (action == CradleActions.ACTION_FILTER) {
            if (arg < 0 || arg >= CradleCore.FILTER_SLOTS) {
                return;
            }
            Item item = null;
            if (text != null && !text.isEmpty()) {
                item = CradleItems.byId(text);
                if (item == null) {
                    return;
                }
            }
            tile.setFilter(arg, item);
        }
    }

    /** Machine slot enforcing the original slot roles: seed in 0, fuel in 1, output takes nothing. */
    private static final class CradleSlot extends Slot {

        private final int kind;

        CradleSlot(IInventory inventory, int index, int x, int y, int kind) {
            super(inventory, index, x, y);
            this.kind = kind;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            if (kind == 2) {
                return false;
            }
            if (kind == 0) {
                return CradleBalance.seedStage(stack) != null;
            }
            return CradleCore.isFuel(stack);
        }

        @Override
        public int getSlotStackLimit() {
            return 64;
        }
    }
}
