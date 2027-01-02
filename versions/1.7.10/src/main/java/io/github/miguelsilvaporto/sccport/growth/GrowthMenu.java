/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

public class GrowthMenu extends SccContainer {

    public static final int SLOT_X = 14;
    public static final int SEED_Y = 22;
    public static final int SOIL_Y = 46;
    public static final int YIELD_Y = 82;
    public static final int INV_Y = 110;
    public static final int HOTBAR_Y = 168;

    private final TileEntityGrowthCalculator tile;
    private int sent = -1;
    private long sentHarvests;
    private long heard;

    public GrowthMenu(EntityPlayer player, TileEntityGrowthCalculator tile) {
        this.tile = tile;
        addSlotToContainer(new OneSlot(tile, TileEntityGrowthCalculator.SLOT_SEED, SEED_Y));
        addSlotToContainer(new OneSlot(tile, TileEntityGrowthCalculator.SLOT_SOIL, SOIL_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    private static final class OneSlot extends Slot {

        OneSlot(TileEntityGrowthCalculator tile, int index, int y) {
            super(tile.content(), index, SLOT_X, y);
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    public TileEntityGrowthCalculator tile() {
        return tile;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !tile.isInvalid() && player.worldObj.getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile
            && player.getDistanceSq(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (tile.progress() != sent) {
            sent = tile.progress();
            for (Object player : crafters) {
                ((ICrafting) player).sendProgressBarUpdate(this, 0, sent);
            }
        }
        if (tile.harvests() != sentHarvests) {
            sentHarvests = tile.harvests();
            for (Object player : crafters) {
                sendHarvests((ICrafting) player);
            }
        }
    }

    @Override
    public void addCraftingToCrafters(ICrafting player) {
        super.addCraftingToCrafters(player);
        player.sendProgressBarUpdate(this, 0, tile.progress());
        sendHarvests(player);
    }

    /** The game sends only 16 bits of a number. */
    private void sendHarvests(ICrafting player) {
        for (int part = 0; part < 4; part++) {
            player.sendProgressBarUpdate(this, 1 + part, (int) (tile.harvests() >> part * 15 & 0x7FFF));
        }
    }

    @Override
    public void updateProgressBar(int id, int value) {
        if (id == 0) {
            tile.showProgress(value);
        } else if (id >= 1 && id <= 4) {
            int shift = (id - 1) * 15;
            heard = heard & ~(0x7FFFL << shift) | (value & 0x7FFFL) << shift;
            if (id == 4) {
                tile.showHarvests(heard);
            }
        }
    }

    /** One goes in, first as seed, then as soil; the rest of the stack stays with the player. */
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
        if (index < 2) {
            ItemStack before = stack.copy();
            if (!mergeItemStack(stack, 2, inventorySlots.size(), false)) {
                return null;
            }
            slot.putStack(stack.stackSize <= 0 ? null : stack);
            return before;
        }
        for (int to = 0; to < 2; to++) {
            Slot target = (Slot) inventorySlots.get(to);
            if (!target.getHasStack()) {
                target.putStack(stack.splitStack(1));
                if (stack.stackSize <= 0) {
                    slot.putStack(null);
                } else {
                    slot.onSlotChanged();
                }
                return null;
            }
        }
        return null;
    }
}
