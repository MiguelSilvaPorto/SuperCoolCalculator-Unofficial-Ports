package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/** Window of the Star Quarry: 6 card slots, 9 buffer slots, fill and survey slots and actions. */
public class ContainerStarQuarry extends SccContainer {

    public static final int ACTION_RUN = 0;
    public static final int ACTION_RESTART = 1;
    public static final int ACTION_SCAN = 3;
    public static final int ACTION_REFILL = 4;
    public static final int ACTION_REPLACE_FLUIDS = 5;
    public static final int ACTION_FIELD = 100;
    public static final int ACTION_SET = 1000000;
    public static final int ACTION_FILTER = 200;
    public static final int ACTION_FILTER_BLACKLIST = 209;
    public static final int[] STEPS = new int[] { -1, 1, -16, 16, -64, 64, -256, 256 };
    public static final int WIDTH = 292;
    public static final int HEIGHT = 278;
    public static final int INV_X = 65;
    public static final int INV_Y = 198;

    private final TileEntityStarQuarry tile;
    private final int x;
    private final int y;
    private final int z;

    public ContainerStarQuarry(EntityPlayer player, TileEntityStarQuarry tile) {
        this(player.inventory, tile);
    }

    public ContainerStarQuarry(InventoryPlayer playerInventory, TileEntityStarQuarry tile) {
        this.tile = tile;
        this.x = tile.xCoord;
        this.y = tile.yCoord;
        this.z = tile.zCoord;
        for (int i = 0; i < QuarryEngine.CARD_SLOTS; i++) {
            final int cardIndex = i;
            addSlotToContainer(new Slot(tile, i, 8 + i * 18, 94) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return stack != null && stack.getItem() instanceof QuarryCardItem
                        && stack.stackSize == 1
                        && cardIndex < tile.core()
                            .unlockedCards();
                }

                @Override
                public int getSlotStackLimit() {
                    return 1;
                }

                @Override
                public void onSlotChanged() {
                    super.onSlotChanged();
                    tile.syncNow();
                }
            });
        }
        for (int i = 0; i < QuarryEngine.BUFFER_SLOTS; i++) {
            addSlotToContainer(new Slot(tile, QuarryEngine.CARD_SLOTS + i, 124 + i * 18, 94) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return false;
                }
            });
        }
        addSlotToContainer(new Slot(tile, QuarryEngine.FILL_SLOT, 27, 212) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return stack != null && tile.core()
                    .isItemValidForSlot(QuarryEngine.FILL_SLOT, stack);
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }

            @Override
            public void onSlotChanged() {
                super.onSlotChanged();
                tile.syncNow();
            }
        });
        addSlotToContainer(new Slot(tile, QuarryEngine.SURVEY_SLOT, 27, 248) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return stack != null && stack.getItem() instanceof QuarrySurveyItem && stack.stackSize == 1;
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }

            @Override
            public void onSlotChanged() {
                super.onSlotChanged();
                tile.syncNow();
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, INV_X + col * 18, 256));
        }
    }

    public TileEntityStarQuarry tile() {
        return tile;
    }

    public QuarryEngine core() {
        return tile == null ? null : tile.core();
    }

    public boolean isFor(int x, int y, int z) {
        return tile != null && tile.xCoord == x && tile.yCoord == y && tile.zCoord == z;
    }

    public int surveySlotNumber() {
        return QuarryEngine.SURVEY_SLOT;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return tile != null && tile.isUseableByPlayer(player);
    }

    @SuppressWarnings("unchecked")
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = index >= 0 && index < inventorySlots.size() ? (Slot) inventorySlots.get(index) : null;
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack current = slot.getStack();
        ItemStack copy = current.copy();
        boolean moved;
        if (index < QuarryEngine.MACHINE_SLOTS) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, current, QuarryEngine.MACHINE_SLOTS, inventorySlots.size(), false);
        } else if (current.getItem() instanceof QuarrySurveyItem) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, current, QuarryEngine.SURVEY_SLOT, QuarryEngine.SURVEY_SLOT + 1, false);
        } else if (current.getItem() instanceof QuarryCardItem) {
            moved = ForgeContainerTransfer.move(
                inventorySlots,
                current,
                0,
                tile.core()
                    .unlockedCards(),
                false);
        } else if (QuarryEngine.validFill(current.getItem())) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, current, QuarryEngine.FILL_SLOT, QuarryEngine.FILL_SLOT + 1, false);
        } else {
            return null;
        }
        if (!moved) {
            return null;
        }
        if (current.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    public void handleAction(EntityPlayer player, int action, int arg, String text) {
        if (tile == null || core() == null || !canInteractWith(player)) {
            return;
        }
        QuarryEngine engine = core();
        if (action == ACTION_RUN) {
            engine.toggleRunning();
        } else if (action == ACTION_RESTART) {
            engine.restart();
        } else if (action == ACTION_SCAN) {
            engine.requestEstimate();
        } else if (action == ACTION_REFILL) {
            engine.toggleRefill();
        } else if (action == ACTION_REPLACE_FLUIDS) {
            engine.toggleReplaceFluids();
        } else if (action >= ACTION_FIELD && action < ACTION_FIELD + 48) {
            int offset = action - ACTION_FIELD;
            int field = offset / 8;
            int step = offset % 8;
            if (field < QuarryEngine.FIELDS && step < STEPS.length) {
                engine.adjust(field, STEPS[step]);
            }
        } else if (action >= ACTION_SET && action < ACTION_SET + 6 * 10000) {
            int code = action - ACTION_SET;
            int field = code / 10000;
            int value = code % 10000 - 5000;
            if (field >= 0 && field < QuarryEngine.FIELDS) {
                engine.setField(field, value);
            }
        } else if (action >= ACTION_FILTER && action <= ACTION_FILTER_BLACKLIST) {
            if (action == ACTION_FILTER_BLACKLIST) {
                engine.editFilter(-1, text);
            } else {
                engine.editFilter(action - ACTION_FILTER, text);
            }
        }
        engine.requestSync();
        tile.syncNow();
        tile.markDirty();
    }

    public void sendAction(int action, int arg, String text) {
        SkyNetwork.sendAction(x, y, z, action, arg, text);
    }
}
