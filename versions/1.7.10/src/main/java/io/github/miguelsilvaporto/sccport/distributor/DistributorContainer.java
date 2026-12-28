/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window container of the Stellar Distributor: four module slots, player inventory and actions.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import io.github.miguelsilvaporto.sccport.container.SccContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/** Container of the Stellar Distributor window. */
public class DistributorContainer extends SccContainer {

    public static final int ACTION_MODE = 0;
    public static final int ACTION_BATTERIES = 1;
    public static final int ACTION_RESERVE = 2;
    public static final int ACTION_CLEAR_LINKS = 3;
    public static final int ACTION_CLEAR_EXCLUDED = 4;
    public static final int ACTION_UNLINK = 5;
    public static final int ACTION_EXCLUDE = 6;
    public static final int ACTION_RULE_BLOCK = 7;
    public static final int ACTION_RULE_MOD = 8;

    public static final int[] SLOT_X = { 8, 32, 50, 68 };
    public static final int SLOT_Y = 20;
    public static final int INV_Y = 140;
    public static final int HOTBAR_Y = 198;
    public static final int WIDTH = 176;
    public static final int HEIGHT = 222;

    private final TileEntityStellarDistributor tile;
    private final int x;
    private final int y;
    private final int z;

    public DistributorContainer(EntityPlayer player, TileEntityStellarDistributor tile) {
        this(player == null ? null : player.inventory, tile);
    }

    public DistributorContainer(InventoryPlayer playerInventory, TileEntityStellarDistributor tile) {
        this.tile = tile;
        this.x = tile == null ? 0 : tile.xCoord;
        this.y = tile == null ? 0 : tile.yCoord;
        this.z = tile == null ? 0 : tile.zCoord;
        if (tile == null) {
            return;
        }
        for (int i = 0; i < TileEntityStellarDistributor.SLOTS; i++) {
            final int slot = i;
            addSlotToContainer(new Slot(tile, i, SLOT_X[i], SLOT_Y) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return TileEntityStellarDistributor.fits(slot, stack);
                }

                @Override
                public int getSlotStackLimit() {
                    return TileEntityStellarDistributor.slotLimit(slot);
                }

                @Override
                public void onSlotChanged() {
                    super.onSlotChanged();
                    tile.wake();
                }
            });
        }
        if (playerInventory != null) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, HOTBAR_Y));
            }
        }
    }

    public TileEntityStellarDistributor tile() {
        return tile;
    }

    public boolean isFor(int x, int y, int z) {
        return tile != null && tile.xCoord == x && tile.yCoord == y && tile.zCoord == z;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return tile != null && tile.isUseableByPlayer(player);
    }

    @SuppressWarnings("unchecked")
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = index >= 0 && index < inventorySlots.size() ? (Slot) inventorySlots.get(index) : null;
        if (slot == null || !slot.getHasStack() || tile == null) {
            return null;
        }
        ItemStack current = slot.getStack();
        ItemStack copy = current.copy();
        boolean moved;
        if (index < TileEntityStellarDistributor.SLOTS) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, current, TileEntityStellarDistributor.SLOTS, inventorySlots.size(), false);
        } else {
            moved = ForgeContainerTransfer.move(inventorySlots, current, 0, TileEntityStellarDistributor.SLOTS, false);
        }
        if (!moved) {
            return null;
        }
        if (current.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        tile.wake();
        return copy;
    }

    public void handleAction(EntityPlayer player, int action, int a, int b) {
        if (tile == null || player == null || !canInteractWith(player)) {
            return;
        }
        switch (action) {
            case ACTION_MODE:
                tile.toggleLinkedMode();
                break;
            case ACTION_BATTERIES:
                tile.setIncludeBatteries(!tile.includeBatteries());
                break;
            case ACTION_RESERVE:
                tile.cycleReserve();
                break;
            case ACTION_CLEAR_LINKS:
                tile.clearLinks();
                break;
            case ACTION_CLEAR_EXCLUDED:
                tile.clearExcluded();
                break;
            case ACTION_UNLINK:
                tile.unlinkIndex(a, b);
                break;
            case ACTION_EXCLUDE:
                tile.toggleExcludedRow(a, b);
                break;
            case ACTION_RULE_BLOCK: {
                String block = rowDisplay(a, b);
                String rule = tile.cycleBlockRuleForRow(a, b);
                if (rule != null) {
                    DistributorText.tell(
                        player,
                        "scc.msg.distributor.rule",
                        EnumChatFormatting.GOLD,
                        block,
                        DistributorText.ruleName(rule));
                }
                break;
            }
            case ACTION_RULE_MOD: {
                String block = rowDisplay(a, b);
                String rule = tile.cycleModRuleForRow(a, b);
                if (rule != null) {
                    DistributorText.tell(
                        player,
                        "scc.msg.distributor.rule",
                        EnumChatFormatting.GOLD,
                        block,
                        DistributorText.ruleName(rule));
                }
                break;
            }
            default:
                break;
        }
    }

    private String rowDisplay(int rowIndex, int check) {
        if (tile == null || rowIndex < 0
            || rowIndex >= tile.shown()
                .size()) {
            return "";
        }
        DistributorRow row = tile.shown()
            .get(rowIndex);
        if ((row.check & 0xFFFF) != (check & 0xFFFF)) {
            return "";
        }
        try {
            Object object = Block.blockRegistry.getObject(row.blockName);
            if (object instanceof Block) {
                return ((Block) object).getLocalizedName();
            }
        } catch (Throwable ignored) {
            // fall back to the registry name
        }
        return row.blockName;
    }
}
